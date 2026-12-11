"""Thí nghiệm E3: Cache-Aside bật, tắt, và Redis sập giữa chừng.

Phần 1: so `cache-off` với `cache-on` dưới cùng tải (xen kẽ, nhiều lượt).
Phần 2: chạy `cache-on`, tắt Redis giữa lúc đang tải rồi bật lại.

Cách đo được khai báo trước ở đây, không chỉnh theo kết quả:
- Hit ratio = hit / (hit + miss) của metric byteme.menu.cache, mọi loại khóa; báo thêm riêng khóa thông tin món.
- Số SQL = mức tăng biến Com_select của MySQL trong lúc đo (chỉ ứng dụng dùng database này).
- Phục hồi = số giây kể từ lúc bật lại Redis đến khi, trong 5 giây liên tiếp, hit ratio >= 80%
  và P95 đọc thực đơn <= max(1,5 x P95 trước sự cố; P95 trước sự cố + 20 ms).
"""
import csv
import json
import os
import subprocess
import threading
import time
import urllib.error
import urllib.request

import harness

SCRIPT = "k6-e3-cache.js"
HIT_RATIO_TARGET = 80.0
RECOVERY_LIMIT_S = 30
NOT_FOUND_REPEATS = 100
META_KINDS = ("meta_list", "meta_detail")

# Tắt giới hạn tần suất ở Gatekeeper vì mọi request đến từ cùng một IP.
_COMMON = {"gatekeeper_env": {"GATEKEEPER_RATE_LIMIT_ENABLED": "false"}}
CACHE_OFF = harness.variant(harness.PHASE2, "cache-off", env={"BYTEME_CACHE_ENABLED": "false"}, **_COMMON)
CACHE_ON = harness.variant(harness.PHASE2, "cache-on", **_COMMON)

# Thời lượng (giây): tải ở phần 1; trước sự cố / Redis tắt / sau khi bật lại ở phần 2.
TIMING = {
    "smoke": {"load": 30, "before": 25, "down": 20, "after": 40},
    "full": {"load": 120, "before": 60, "down": 60, "after": 60},
}


def http_json(path, token=None, body=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    data = json.dumps(body).encode() if body is not None else None
    request = urllib.request.Request(harness.BASE_URL + path, data=data, headers=headers)
    with urllib.request.urlopen(request, timeout=10) as response:
        return json.load(response)


def admin_token():
    return http_json("/api/auth/token",
                     body={"email": "admin@byteme.example", "password": "ByteMeDemo!2026"})["accessToken"]


def cache_count(token, **tags):
    query = "&".join(f"tag={key}:{value}" for key, value in tags.items())
    try:
        data = http_json(f"/actuator/metrics/byteme.menu.cache?{query}", token)
    except urllib.error.HTTPError as error:
        if error.code == 404:  # chưa có lượt tra cache nào (ví dụ khi cache tắt)
            return 0.0
        raise
    return data["measurements"][0]["value"]


def cache_counters(token):
    counts = {("all", result): cache_count(token, result=result) for result in ("hit", "miss")}
    for result in ("hit", "miss"):
        counts[("meta", result)] = sum(cache_count(token, kind=kind, result=result) for kind in META_KINDS)
    return counts


def ratio_percent(hit, miss):
    return round(100 * hit / (hit + miss), 2) if hit + miss > 0 else None


def sql_selects():
    output = harness.sh(["mysql", "-u", "root", "-N", "-e", "SHOW GLOBAL STATUS LIKE 'Com_select'"]).stdout
    return int(output.split()[1])


def selects_since(before):
    """Số SELECT kể từ lần đọc `before`. Trừ 1 vì client mysql tự chạy một câu SELECT
    (@@version_comment) mỗi lần kết nối, kể cả lần kết nối để đọc bộ đếm."""
    return sql_selects() - before - 1


def repeated_404_sql():
    """Số SQL phát sinh khi hỏi lại nhiều lần một món không tồn tại (sau lần hỏi đầu)."""
    def ask():
        try:
            urllib.request.urlopen(f"{harness.BASE_URL}/api/foods/888888", timeout=5).close()
        except urllib.error.HTTPError as error:
            if error.code != 404:
                raise

    ask()
    before = sql_selects()
    for _ in range(NOT_FOUND_REPEATS):
        ask()
    return selects_since(before)


class CacheProbe:
    """Đo hit ratio, số SQL và SQL lặp do 404 quanh mỗi lượt tải."""

    def before_load(self):
        self.token = admin_token()
        self.counters = cache_counters(self.token)
        self.selects = sql_selects()

    def after_load(self):
        selects = selects_since(self.selects)
        after = cache_counters(self.token)
        delta = {key: after[key] - self.counters[key] for key in after}
        result = {"sql_selects": selects}
        for scope, name in (("all", "hit_ratio_percent"), ("meta", "meta_hit_ratio_percent")):
            value = ratio_percent(delta[(scope, "hit")], delta[(scope, "miss")])
            if value is not None:
                result[name] = value
        result["sql_for_100_repeated_404"] = repeated_404_sql()
        return result


# ---------------------------------------------------------------- Redis sập giữa chừng

def start_redis():
    harness.sh(["redis-server", "--daemonize", "yes", "--bind", "127.0.0.1", "--port", "6379"])


def percentile(values, percent):
    if not values:
        return None
    ordered = sorted(values)
    return ordered[min(len(ordered) - 1, int(len(ordered) * percent / 100))]


def analyse_outage(requests, samples, down_at, up_at):
    """requests: [(giây, tên, mã trạng thái, ms)]; samples: [(giây, hit, miss)] cộng dồn."""
    menu = [r for r in requests if r[1] == "menu"]
    before = [r[3] for r in menu if r[0] < down_at]
    during = [r for r in requests if down_at <= r[0] < up_at]
    baseline_p95 = percentile(before, 95)
    p95_limit = max(1.5 * baseline_p95, baseline_p95 + 20) if baseline_p95 is not None else None

    recovery = None
    last = int(max((r[0] for r in menu), default=up_at))
    for start in range(int(up_at) + 1, last - 4):
        window = [r[3] for r in menu if start <= r[0] < start + 5]
        points = [s for s in samples if start <= s[0] <= start + 5]
        if not window or len(points) < 2:
            continue
        ratio = ratio_percent(points[-1][1] - points[0][1], points[-1][2] - points[0][2])
        if ratio is not None and ratio >= HIT_RATIO_TARGET and percentile(window, 95) <= p95_limit:
            recovery = round(start + 5 - up_at, 1)
            break

    errors = [r for r in during if r[2] >= 500 or r[2] == 0]
    return {
        "p95_before_ms": baseline_p95,
        "p95_during_outage_ms": percentile([r[3] for r in during if r[1] == "menu"], 95),
        "p95_after_ms": percentile([r[3] for r in menu if r[0] >= up_at], 95),
        "requests_during_outage": len(during),
        "errors_during_outage": len(errors),
        "errors_whole_run": sum(1 for r in requests if r[2] >= 500 or r[2] == 0),
        "recovery_seconds": recovery,
    }


def read_k6_csv(path):
    with open(path, newline="", encoding="utf-8") as fh:
        return [(float(row["timestamp"]), row["name"], int(row["status"] or 0), float(row["metric_value"]))
                for row in csv.DictReader(fh) if row["metric_name"] == "http_req_duration"]


def run_outage(dataset_dir, out_dir, profile):
    timing = TIMING[profile]
    run_dir = os.path.join(out_dir, "outage")
    os.makedirs(run_dir, exist_ok=True)
    csv_path, summary_path = f"{run_dir}/requests.csv", f"{run_dir}/k6-summary.json"
    print("[e3] Redis sập: nạp dữ liệu, khởi động...", flush=True)
    harness.reset_data(dataset_dir, CACHE_ON["schema"])
    processes = harness.start_app(dataset_dir, CACHE_ON, run_dir)
    samples, events, stop = [], {}, threading.Event()
    try:
        harness.wait_until_ready(processes)
        print("[e3] warm-up...", flush=True)
        harness.warm_up(dataset_dir, profile)  # để P95 trước sự cố không bị JVM nguội làm cao giả
        token = admin_token()

        def sample():
            while not stop.wait(1):
                try:
                    samples.append((time.time(), cache_count(token, result="hit"),
                                    cache_count(token, result="miss")))
                except (OSError, ValueError, KeyError):
                    pass  # bỏ qua mẫu lỗi; thiếu mẫu không làm sai các mẫu còn lại

        total = timing["before"] + timing["down"] + timing["after"]
        env = dict(os.environ, SUMMARY_PATH=summary_path, DURATION=f"{total}s")
        with open(f"{run_dir}/k6.log", "w", encoding="utf-8") as log:
            k6 = subprocess.Popen(["k6", "run", "--quiet", "--out", f"csv={csv_path}",
                                   os.path.join(dataset_dir, SCRIPT)], env=env, stdout=log, stderr=log)
            sampler = threading.Thread(target=sample, daemon=True)
            sampler.start()
            time.sleep(timing["before"])
            print("[e3] tắt Redis", flush=True)
            events["redis_down_at"] = time.time()
            harness.sh(["redis-cli", "shutdown", "nosave"], check=False)
            time.sleep(timing["down"])
            print("[e3] bật lại Redis", flush=True)
            start_redis()
            events["redis_up_at"] = time.time()
            k6.wait(timeout=timing["after"] + 300)
            stop.set()
            sampler.join()
        if k6.returncode not in (0, 99):
            raise RuntimeError(f"k6 lỗi (exit={k6.returncode}), xem {run_dir}/k6.log")
    finally:
        stop.set()
        harness.stop_app(processes)
        if harness.sh(["redis-cli", "ping"], check=False).returncode != 0:
            start_redis()
    result = analyse_outage(read_k6_csv(csv_path), samples, events["redis_down_at"], events["redis_up_at"])
    os.remove(csv_path)  # file thô rất lớn, kết quả đã được rút ra
    return result


# ---------------------------------------------------------------- kết luận

def verdict(summary, outage):
    def median(name, key):
        return summary.get(name, {}).get(key, {}).get("median")

    on_ratio = median("cache-on", "hit_ratio_percent")
    sql_on, sql_off = median("cache-on", "sql_selects"), median("cache-off", "sql_selects")
    p95_on, p95_off = median("cache-on", "p95_ms_menu"), median("cache-off", "p95_ms_menu")
    sql_404 = median("cache-on", "sql_for_100_repeated_404")
    recovery = outage["recovery_seconds"]
    return [
        ("Hit ratio >= 80%", f"{on_ratio}%", on_ratio is not None and on_ratio >= HIT_RATIO_TARGET),
        ("Cache giảm số SQL", f"{sql_off} -> {sql_on}", sql_on < sql_off),
        ("Cache giảm P95 đọc thực đơn", f"{p95_off} ms -> {p95_on} ms", p95_on < p95_off),
        ("0 SQL lặp khi hỏi lại món không tồn tại", f"{sql_404} SQL / {NOT_FOUND_REPEATS} request", sql_404 == 0),
        ("Redis tắt: không có lỗi 5xx",
         f"{outage['errors_during_outage']} lỗi / {outage['requests_during_outage']} request",
         outage["errors_during_outage"] == 0),
        (f"Phục hồi <= {RECOVERY_LIMIT_S} giây", "không phục hồi" if recovery is None else f"{recovery} giây",
         recovery is not None and recovery <= RECOVERY_LIMIT_S),
    ]


def run(dataset_dir, out_dir, profile="full", reps=3):
    duration = f"{TIMING[profile]['load']}s"
    summary = harness.run_experiment("e3", [CACHE_OFF, CACHE_ON], dataset_dir, out_dir, script=SCRIPT,
                                     profile=profile, reps=reps, probe=CacheProbe(),
                                     k6_env={"DURATION": duration}, use_stages=False)
    outage = run_outage(dataset_dir, out_dir, profile)
    with open(os.path.join(out_dir, "outage.json"), "w", encoding="utf-8") as fh:
        json.dump(outage, fh, indent=2)
    lines = ["", "## Redis sập giữa chừng", "", "| Số đo | Giá trị |", "|---|---|"]
    lines += [f"| `{key}` | {value} |" for key, value in outage.items()]
    lines += ["", "## Đối chiếu ngưỡng", "", "| Ngưỡng | Đo được | Kết luận |", "|---|---|---|"]
    lines += [f"| {name} | {value} | {'Đạt' if ok else '**Không đạt**'} |"
              for name, value, ok in verdict(summary, outage)]
    with open(os.path.join(out_dir, "results.md"), "a", encoding="utf-8") as fh:
        fh.write("\n".join(lines) + "\n")
