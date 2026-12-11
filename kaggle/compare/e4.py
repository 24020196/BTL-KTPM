"""Thí nghiệm E4: tắt và bật Bulkhead / Load Shedding khi bị dồn tải.

Dòng thời gian mỗi lượt: bình thường -> bão (đăng nhập, đăng ký, tìm kiếm, ghi giỏ hàng)
-> dừng bão. Đọc thực đơn và nghiệp vụ nhân viên chạy suốt để xem có bị vạ lây không.

Cách đo được khai báo trước ở đây, không chỉnh theo kết quả:
- Ngưỡng cho bản bật bulkhead: trong lúc bão P95 thực đơn và P95 nghiệp vụ đều < 500 ms;
  auth.bcrypt.active không quá 8; sau bão không còn permit nào bị giữ; phục hồi <= 15 giây.
- Phục hồi = số giây từ lúc dừng bão đến hết cửa sổ 5 giây đầu tiên không có 503 nào và P95
  của thực đơn lẫn nghiệp vụ <= max(1,5 x P95 trước bão; P95 trước bão + 20 ms).

Giới hạn tần suất theo IP được tắt ở cả hai bản: mọi request đến từ một IP nên nếu bật,
nó chặn gần hết cơn bão trước khi tới bulkhead.
"""
import json
import os
import threading
import time

import e2
import e3
import harness

SCRIPT = "k6-e4-storm.js"
CSV_PATH = "/tmp/byteme-e4.csv"
P95_LIMIT_MS = 500
BCRYPT_LIMIT = 8
RECOVERY_LIMIT_S = 15
NOT_RECOVERED = 9999
PERMIT_GAUGES = ("auth.bcrypt.active", "byteme.bulkhead.lane.active?tag=lane:search",
                 "byteme.bulkhead.lane.active?tag=lane:customer_write")

TIMING = {
    "smoke": {"BASELINE_SECONDS": 15, "STORM_SECONDS": 20, "RECOVERY_SECONDS": 25},
    "full": {"BASELINE_SECONDS": 30, "STORM_SECONDS": 60, "RECOVERY_SECONDS": 45},
}

_NO_RATE_LIMIT = {
    "AUTH_LOGIN_IP_LIMIT": "100000000",
    "AUTH_LOGIN_EMAIL_LIMIT": "100000000",
    "AUTH_REGISTER_IP_LIMIT": "100000000",
}
ON = harness.variant(harness.PHASE2, "bulkhead-on", env=_NO_RATE_LIMIT,
                     gatekeeper_env={"GATEKEEPER_RATE_LIMIT_ENABLED": "false"})
OFF = harness.variant(ON, "bulkhead-off", env={
    "BYTEME_BULKHEAD_LANES_ENABLED": "false",
    "BYTEME_BULKHEAD_DUAL_POOL_ENABLED": "false",
    "AUTH_BCRYPT_MAX_CONCURRENT": "10000",
    "AUTH_MAX_IN_FLIGHT": "10000",
}, gatekeeper_env={"GATEKEEPER_BULKHEAD_ENABLED": "false"})


def gauge(token, name):
    status, _, body = e2.call("GET", f"/actuator/metrics/{name}", token)
    return body["measurements"][0]["value"] if status == 200 else None


def analyse(requests, timing):
    """requests: [(giây, tên, mã trạng thái, ms)]."""
    requests = [r for r in requests if r[1] != "setup"]
    start = min(r[0] for r in requests if r[1] == "menu")
    storm_start = start + timing["BASELINE_SECONDS"]
    storm_end = storm_start + timing["STORM_SECONDS"]

    def p95(name, begin, end):
        value = e3.percentile([r[3] for r in requests if r[1] == name and begin <= r[0] < end], 95)
        return None if value is None else round(value, 1)

    result, limits = {}, {}
    for name in ("menu", "ops"):
        before = p95(name, start, storm_start)
        during = [r for r in requests if r[1] == name and storm_start <= r[0] < storm_end]
        result[f"{name}_p95_before_ms"] = before
        result[f"{name}_p95_storm_ms"] = p95(name, storm_start, storm_end)
        result[f"{name}_success_storm_percent"] = round(
            100 * sum(1 for r in during if 200 <= r[2] < 300) / len(during), 2) if during else 0
        limits[name] = max(1.5 * before, before + 20)

    stormy = [r for r in requests if r[1] in ("login", "register", "search", "customer_write")]
    result["storm_requests"] = len(stormy)
    result["storm_2xx"] = sum(1 for r in stormy if 200 <= r[2] < 300)
    result["storm_429"] = sum(1 for r in stormy if r[2] == 429)
    result["storm_503"] = sum(1 for r in stormy if r[2] == 503)
    result["storm_timeout_or_dropped"] = sum(1 for r in stormy if r[2] in (0, 502, 504))

    recovery = NOT_RECOVERED
    last = int(max(r[0] for r in requests))
    for begin in range(int(storm_end), last - 4):
        window = [r for r in requests if begin <= r[0] < begin + 5]
        if not window or any(r[2] == 503 for r in window):
            continue
        values = {n: p95(n, begin, begin + 5) for n in limits}
        if all(values[n] is not None and values[n] <= limits[n] for n in limits):
            recovery = round(begin + 5 - storm_end, 1)
            break
    result["recovery_seconds"] = recovery
    return result


class StormProbe:
    """Theo dõi auth.bcrypt.active trong lúc tải, và đọc dòng thời gian request sau đó."""

    def __init__(self, timing):
        self.timing = timing

    def before_load(self):
        self.token = e3.admin_token()
        self.bcrypt = []
        self.stop = threading.Event()

        def sample():
            while not self.stop.wait(0.5):
                value = gauge(self.token, "auth.bcrypt.active")
                if value is not None:
                    self.bcrypt.append(value)

        self.thread = threading.Thread(target=sample, daemon=True)
        self.thread.start()

    def after_load(self):
        self.stop.set()
        self.thread.join()
        result = analyse(e3.read_k6_csv(CSV_PATH), self.timing)
        os.remove(CSV_PATH)  # file thô rất lớn, kết quả đã được rút ra
        time.sleep(3)
        held = [gauge(self.token, name) for name in PERMIT_GAUGES]
        if any(value is None for value in held):
            raise RuntimeError(f"Không đọc được gauge permit: {dict(zip(PERMIT_GAUGES, held))}")
        result["bcrypt_active_max"] = max(self.bcrypt, default=0)
        result["bcrypt_samples"] = len(self.bcrypt)
        result["permits_held_after"] = sum(held)
        return result


def verdict(runs):
    """Xét lượt xấu nhất của bản bật bulkhead."""
    on = [r["metrics"] for r in runs if r["variant"] == ON["name"]]

    def worst(key):
        return max(m[key] for m in on)

    recovery = worst("recovery_seconds")
    return [
        (f"P95 thực đơn lúc bão < {P95_LIMIT_MS} ms", f"{worst('menu_p95_storm_ms')} ms",
         worst("menu_p95_storm_ms") < P95_LIMIT_MS),
        (f"P95 nghiệp vụ nhân viên lúc bão < {P95_LIMIT_MS} ms", f"{worst('ops_p95_storm_ms')} ms",
         worst("ops_p95_storm_ms") < P95_LIMIT_MS),
        (f"auth.bcrypt.active <= {BCRYPT_LIMIT}", f"cao nhất {worst('bcrypt_active_max')}",
         worst("bcrypt_active_max") <= BCRYPT_LIMIT),
        ("Không rò rỉ permit", f"{worst('permits_held_after')} permit còn giữ",
         worst("permits_held_after") == 0),
        (f"Phục hồi <= {RECOVERY_LIMIT_S} giây",
         "không phục hồi" if recovery == NOT_RECOVERED else f"{recovery} giây",
         recovery <= RECOVERY_LIMIT_S),
    ]


def run(dataset_dir, out_dir, profile="full", reps=3):
    timing = TIMING[profile]
    env = {key: str(value) for key, value in timing.items()}
    env["K6_OUT"] = f"csv={CSV_PATH}"
    harness.run_experiment("e4", [OFF, ON], dataset_dir, out_dir, script=SCRIPT, profile=profile,
                           reps=reps, probe=StormProbe(timing), k6_env=env, use_stages=False)
    with open(os.path.join(out_dir, "results.json"), encoding="utf-8") as fh:
        data = json.load(fh)
    lines = ["", "## Đối chiếu ngưỡng (bản bật bulkhead, lượt xấu nhất)", "",
             "| Ngưỡng | Đo được | Kết luận |", "|---|---|---|"]
    lines += [f"| {n} | {v} | {'Đạt' if ok else '**Không đạt**'} |" for n, v, ok in verdict(data["runs"])]
    # 503 theo mã lỗi lấy từ bộ đếm của k6.
    lines += ["", "## 503 theo loại", "", "| Lượt | AUTH_BUSY | SERVICE_OVERLOADED |", "|---|---|---|"]
    for item in data["runs"]:
        label = f"{item['variant']}-rep{item['rep']}"
        with open(os.path.join(out_dir, "runs", label, "k6-summary.json"), encoding="utf-8") as fh:
            metrics = json.load(fh)["metrics"]
        counts = [metrics.get(n, {}).get("values", {}).get("count", 0)
                  for n in ("shed_auth_busy", "shed_service_overloaded")]
        lines.append(f"| {label} | {counts[0]} | {counts[1]} |")
    with open(os.path.join(out_dir, "results.md"), "a", encoding="utf-8") as fh:
        fh.write("\n".join(lines) + "\n")
