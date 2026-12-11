"""Thí nghiệm E2: tranh chấp khi đặt hàng, Phase 1 (không khóa, không idempotency) so với Phase 2.

Mỗi vòng cho nhiều khách bấm cùng một lúc (rào chắn thread, tương đương CyclicBarrier),
rồi đọc thẳng database để đếm lỗi toàn vẹn. Bốn kịch bản:

- oversell_high: nhiều khách mua cùng một món chỉ còn ít suất (tranh chấp cao).
- oversell_low : khách mua rải ra nhiều món (tranh chấp thấp).
- double_cancel: khách và nhân viên cùng hủy một đơn.
- retry        : khách gửi lại yêu cầu đặt hàng khi lần đầu chưa trả lời (cùng Idempotency-Key).

Lỗi toàn vẹn được định nghĩa trước ở đây:
- bán lố       : số suất bán ra nhiều hơn số suất có trong kho;
- lệch kho     : kho cuối khác (kho đầu - số suất của các đơn chưa hủy), gồm cả hoàn kho hai lần;
- đơn trùng    : một lần bấm mua tạo ra nhiều hơn một đơn.

Retry amplification = số lần server tự thử lại / số request ghi đã gửi.
"""
import json
import os
import statistics
import threading
import time
import urllib.error
import urllib.request
import uuid

import harness

# Giữ mức đồng thời dưới giới hạn 50 của lane customer_write để đo khóa, không đo bulkhead.
CONCURRENCY = 40
SCARCE_STOCK = 10
PLENTY_STOCK = 1000
LOW_CONTENTION_FOODS = 10
AMPLIFICATION_LIMIT = 20.0
PASSWORD = "ByteMeDemo!2026"

ROUNDS = {"smoke": 2, "full": 10}
SCENARIOS = ("oversell_high", "oversell_low", "double_cancel", "retry")

# Mọi request đến từ một IP nên tắt giới hạn tần suất.
_NO_LOGIN_LIMIT = {"AUTH_LOGIN_IP_LIMIT": "100000000", "AUTH_LOGIN_EMAIL_LIMIT": "100000000"}
BEFORE = harness.variant(harness.PHASE1, "phase1", env=_NO_LOGIN_LIMIT)
AFTER = harness.variant(harness.PHASE2, "phase2", env=_NO_LOGIN_LIMIT,
                        gatekeeper_env={"GATEKEEPER_RATE_LIMIT_ENABLED": "false"})


# ---------------------------------------------------------------- gọi API và database

def call(method, path, token=None, body=None, headers=None):
    """Trả (mã trạng thái, thời gian ms, JSON). Mã 0 = không nhận được phản hồi."""
    all_headers = {"Content-Type": "application/json", **(headers or {})}
    if token:
        all_headers["Authorization"] = f"Bearer {token}"
    data = json.dumps(body).encode() if body is not None else None
    request = urllib.request.Request(harness.BASE_URL + path, data=data, headers=all_headers, method=method)
    started = time.time()
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            status, raw = response.status, response.read()
    except urllib.error.HTTPError as error:
        status, raw = error.code, error.read()
    except OSError:
        status, raw = 0, b""
    elapsed = (time.time() - started) * 1000
    try:
        return status, elapsed, json.loads(raw) if raw else None
    except ValueError:
        return status, elapsed, None


def together(actions):
    """Chạy các hàm cùng một thời điểm và trả kết quả theo đúng thứ tự."""
    barrier = threading.Barrier(len(actions))
    results = [None] * len(actions)

    def worker(index, action):
        barrier.wait()
        results[index] = action()

    threads = [threading.Thread(target=worker, args=(i, a)) for i, a in enumerate(actions)]
    for thread in threads:
        thread.start()
    for thread in threads:
        thread.join()
    return results


def query(sql):
    output = harness.sh(["mysql", "-u", "root", "-N", "-B", "starter", "-e", sql]).stdout
    return [line.split("\t") for line in output.splitlines()]


def scalar(sql):
    return int(query(sql)[0][0])


def create_customers(count):
    """Tạo khách thử nghiệm thẳng trong database, dùng lại mật khẩu mẫu của dữ liệu seed."""
    values = ",".join(
        f"('Khach thu {i}','e2.{i}@byteme.example','098{i:07d}',@hash,'CUSTOMER','ACTIVE')" for i in range(count))
    query("SET @hash = (SELECT password_hash FROM users WHERE email='an.customer@byteme.example');"
          f"INSERT INTO users (full_name,email,phone,password_hash,role,status) VALUES {values};")
    return [f"e2.{i}@byteme.example" for i in range(count)]


def login(email):
    for _ in range(20):
        status, _, body = call("POST", "/api/auth/token", body={"email": email, "password": PASSWORD})
        if status == 200:
            return body["accessToken"]
        if status not in (429, 503):
            break
        time.sleep(1)
    raise RuntimeError(f"Không đăng nhập được {email} (HTTP {status})")


# ---------------------------------------------------------------- dựng một vòng

def set_stock(food_ids, quantity):
    ids = ",".join(map(str, food_ids))
    query(f"UPDATE foods SET stock_quantity={quantity}, status='ACTIVE' WHERE id IN ({ids})")


def stock_of(food_ids):
    ids = ",".join(map(str, food_ids))
    return {int(i): int(q) for i, q in query(f"SELECT id, stock_quantity FROM foods WHERE id IN ({ids})")}


def sold_since(last_order_id, food_ids):
    """Số suất của các đơn chưa hủy được tạo sau mốc `last_order_id`, theo từng món."""
    ids = ",".join(map(str, food_ids))
    rows = query("SELECT i.food_id, SUM(i.quantity) FROM order_items i JOIN orders o ON o.id=i.order_id "
                 f"WHERE o.id>{last_order_id} AND o.status<>'CANCELLED' AND i.food_id IN ({ids}) "
                 "GROUP BY i.food_id")
    return {int(food): int(total) for food, total in rows}


def last_order_id():
    return scalar("SELECT COALESCE(MAX(id),0) FROM orders")


def fill_carts(tokens, food_for):
    query("DELETE FROM cart_items")
    for index, token in enumerate(tokens):
        status, _, body = call("POST", "/api/cart/items", token, {"foodId": food_for(index), "quantity": 1})
        if status != 200:
            raise RuntimeError(f"Không thêm được vào giỏ (HTTP {status}): {body}")


def checkout(token, key):
    return call("POST", "/api/orders", token,
                {"orderType": "DINE_IN", "tableNumber": "A1", "paymentMethod": "CASH"},
                {"Idempotency-Key": key})


def stock_errors(start_stock, before_order, food_ids):
    """(số suất bán lố, số suất lệch kho) so với kho đầu vòng."""
    sold, final = sold_since(before_order, food_ids), stock_of(food_ids)
    oversold = sum(max(0, sold.get(f, 0) - start_stock) for f in food_ids)
    drift = sum(abs(final[f] - (start_stock - sold.get(f, 0))) for f in food_ids)
    return oversold, drift


# ---------------------------------------------------------------- bốn kịch bản

def scenario_oversell(tokens, food_ids, stock):
    set_stock(food_ids, PLENTY_STOCK)  # đủ để mọi khách bỏ được vào giỏ
    fill_carts(tokens, lambda i: food_ids[i % len(food_ids)])
    set_stock(food_ids, stock)
    before = last_order_id()
    responses = together([lambda t=t: checkout(t, str(uuid.uuid4())) for t in tokens])
    oversold, drift = stock_errors(stock, before, food_ids)
    return responses, {"oversold_units": oversold, "stock_drift_units": drift, "duplicate_orders": 0}


def scenario_double_cancel(tokens, employee, food_ids):
    set_stock(food_ids, PLENTY_STOCK)
    half = tokens[: len(tokens) // 2]  # mỗi đơn bị hủy hai lần nên chỉ cần một nửa số khách
    fill_carts(half, lambda i: food_ids[i % len(food_ids)])
    before = last_order_id()
    orders = []
    for token in half:
        status, _, body = checkout(token, str(uuid.uuid4()))
        if status != 201:
            raise RuntimeError(f"Không tạo được đơn để hủy (HTTP {status}): {body}")
        orders.append((token, body["id"]))
    actions = []
    for token, order_id in orders:
        actions.append(lambda t=token, o=order_id: call("DELETE", f"/api/orders/{o}", t))
        actions.append(lambda o=order_id: call("PUT", f"/api/orders/{o}/status", employee, {"status": "CANCELLED"}))
    responses = together(actions)
    _, drift = stock_errors(PLENTY_STOCK, before, food_ids)
    return responses, {"oversold_units": 0, "stock_drift_units": drift, "duplicate_orders": 0}


def scenario_retry(tokens, food_ids):
    set_stock(food_ids, PLENTY_STOCK)
    buyers = tokens[: len(tokens) // 2]  # mỗi khách gửi hai yêu cầu cùng lúc
    fill_carts(buyers, lambda i: food_ids[i % len(food_ids)])
    before = last_order_id()
    keys = [str(uuid.uuid4()) for _ in buyers]
    actions = [lambda t=t, k=k: checkout(t, k) for t, k in zip(buyers, keys) for _ in range(2)]
    responses = together(actions)
    duplicates = scalar("SELECT COALESCE(SUM(n-1),0) FROM (SELECT COUNT(*) n FROM orders "
                        f"WHERE id>{before} GROUP BY user_id) x")
    _, drift = stock_errors(PLENTY_STOCK, before, food_ids)
    # Gửi lại lần nữa sau khi mọi việc đã xong: không được sinh thêm đơn.
    later = last_order_id()
    responses += [checkout(t, k) for t, k in zip(buyers, keys)]
    duplicates += scalar(f"SELECT COUNT(*) FROM orders WHERE id>{later}")
    return responses, {"oversold_units": 0, "stock_drift_units": drift, "duplicate_orders": duplicates}


# ---------------------------------------------------------------- một lượt đo

def retry_metric(token, name):
    status, _, body = call("GET", f"/actuator/metrics/{name}", token)
    if status == 404:  # chưa phát sinh lần nào, hoặc bản Phase 1 không có
        return 0.0
    if status != 200:
        raise RuntimeError(f"Không đọc được metric {name} (HTTP {status})")
    return body["measurements"][0]["value"]


def summarise(responses):
    latencies = sorted(ms for _, ms, _ in responses)
    statuses = [status for status, _, _ in responses]
    return {
        "requests": len(responses),
        "success": sum(1 for s in statuses if 200 <= s < 300),
        "conflict_409": statuses.count(409),
        "server_errors": sum(1 for s in statuses if s >= 500 or s == 0),
        "p50_ms": round(statistics.median(latencies), 1),
        "p95_ms": round(latencies[min(len(latencies) - 1, int(len(latencies) * 0.95))], 1),
    }


def run_once(dataset_dir, spec, run_dir, rounds):
    harness.reset_data(dataset_dir, spec["schema"])
    emails = create_customers(CONCURRENCY)
    processes = harness.start_app(dataset_dir, spec, run_dir)
    try:
        harness.wait_until_ready(processes)
        tokens = [login(email) for email in emails]
        employee = login("huong.employee@byteme.example")
        admin = login("admin@byteme.example")
        food_ids = [int(r[0]) for r in query(
            f"SELECT id FROM foods WHERE status='ACTIVE' ORDER BY id LIMIT {LOW_CONTENTION_FOODS}")]
        results = {}
        for name in SCENARIOS:
            responses, errors = [], {"oversold_units": 0, "stock_drift_units": 0, "duplicate_orders": 0}
            for _ in range(rounds):
                if name == "oversell_high":
                    got, found = scenario_oversell(tokens, food_ids[:1], SCARCE_STOCK)
                elif name == "oversell_low":
                    got, found = scenario_oversell(tokens, food_ids, PLENTY_STOCK)
                elif name == "double_cancel":
                    got, found = scenario_double_cancel(tokens, employee, food_ids)
                else:
                    got, found = scenario_retry(tokens, food_ids)
                responses += got
                for key, value in found.items():
                    errors[key] += value
            results[name] = {**summarise(responses), **errors}
            print(f"    {name}: {results[name]}", flush=True)
        writes = sum(item["requests"] for item in results.values())
        retries = retry_metric(admin, "byteme.retry.attempts")
        exhausted = retry_metric(admin, "byteme.retry.exhausted")
    finally:
        harness.stop_app(processes)

    def total(key):
        return sum(item[key] for item in results.values())

    return {
        "scenarios": results,
        "totals": {
            "write_requests": writes,
            "oversold_units": total("oversold_units"),
            "stock_drift_units": total("stock_drift_units"),
            "duplicate_orders": total("duplicate_orders"),
            "server_errors": total("server_errors"),
            "conflict_percent": round(100 * total("conflict_409") / writes, 1),
            "server_retries": retries,
            "retry_exhausted": exhausted,
            "retry_amplification_percent": round(100 * retries / writes, 2),
        },
    }


# ---------------------------------------------------------------- tổng hợp

def integrity_errors(totals):
    return totals["oversold_units"] + totals["stock_drift_units"] + totals["duplicate_orders"]


def report(runs, profile, reps):
    names = [BEFORE["name"], AFTER["name"]]
    by_name = {n: [r for r in runs if r["variant"] == n] for n in names}

    def cell(values):
        return f"{round(statistics.median(values), 2)} ({min(values)} – {max(values)})" if values else "-"

    lines = ["# Kết quả e2", "",
             f"Profile `{profile}`, {reps} lượt mỗi bản, {ROUNDS[profile]} vòng mỗi kịch bản, "
             f"{CONCURRENCY} khách. Ô: trung vị (nhỏ nhất – lớn nhất).", "",
             "## Tổng cộng mỗi lượt", "", "| Số đo | phase1 | phase2 |", "|---|---|---|"]
    keys = list(runs[0]["totals"])
    lines += [f"| `{k}` | " + " | ".join(cell([r["totals"][k] for r in by_name[n]]) for n in names) + " |"
              for k in keys]
    for scenario in SCENARIOS:
        lines += ["", f"## {scenario}", "", "| Số đo | phase1 | phase2 |", "|---|---|---|"]
        lines += [f"| `{k}` | "
                  + " | ".join(cell([r["scenarios"][scenario][k] for r in by_name[n]]) for n in names) + " |"
                  for k in runs[0]["scenarios"][scenario]]

    before = [r["totals"] for r in by_name["phase1"]]
    after = [r["totals"] for r in by_name["phase2"]]
    if before and after:
        old = sum(integrity_errors(t) for t in before)
        new = sum(integrity_errors(t) for t in after)
        unhandled = sum(t["server_errors"] + t["retry_exhausted"] for t in after)
        amplification = max(t["retry_amplification_percent"] for t in after)
        verdicts = [
            ("Phase 1 có lỗi toàn vẹn (> 0)", f"{old} lỗi qua {len(before)} lượt", old > 0),
            ("Phase 2 không có lỗi toàn vẹn", f"{new} lỗi qua {len(after)} lượt", new == 0),
            ("Phase 2: không lỗi 5xx hay deadlock lọt qua retry", f"{unhandled}", unhandled == 0),
            (f"Retry amplification <= {AMPLIFICATION_LIMIT}%", f"cao nhất {amplification}%",
             amplification <= AMPLIFICATION_LIMIT),
        ]
        lines += ["", "## Đối chiếu ngưỡng", "", "| Ngưỡng | Đo được | Kết luận |", "|---|---|---|"]
        lines += [f"| {n} | {v} | {'Đạt' if ok else '**Không đạt**'} |" for n, v, ok in verdicts]
    return "\n".join(lines) + "\n"


def run(dataset_dir, out_dir, profile="full", reps=3):
    os.makedirs(out_dir, exist_ok=True)
    environment = harness.environment_info(dataset_dir)
    runs = []
    for rep in range(1, reps + 1):
        for spec in (BEFORE, AFTER):
            label = f"{spec['name']}-rep{rep}"
            run_dir = os.path.join(out_dir, "runs", label)
            os.makedirs(run_dir, exist_ok=True)
            print(f"[e2] {label}: đang chạy...", flush=True)
            result = run_once(dataset_dir, spec, run_dir, ROUNDS[profile])
            runs.append({"variant": spec["name"], "rep": rep, **result})
            print(f"[e2] {label}: lỗi toàn vẹn={integrity_errors(result['totals'])} "
                  f"5xx={result['totals']['server_errors']}", flush=True)
            # Ghi sau mỗi lượt để không mất dữ liệu nếu lượt sau lỗi.
            with open(os.path.join(out_dir, "results.json"), "w", encoding="utf-8") as fh:
                json.dump({"experiment": "e2", "profile": profile, "reps": reps,
                           "environment": environment, "runs": runs}, fh, indent=2, ensure_ascii=False)
            with open(os.path.join(out_dir, "results.md"), "w", encoding="utf-8") as fh:
                fh.write(report(runs, profile, reps))
