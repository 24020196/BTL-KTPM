"""Thí nghiệm E6: chi phí và tác dụng của Gatekeeper.

Phần 1 (độ trễ cộng thêm): cùng một tải nhẹ chạy trên ba cấu hình xen kẽ:
phase1 (gọi thẳng), phase2-direct (Phase 2 bỏ Gatekeeper), phase2-gateway (Phase 2 đầy đủ).
Overhead của Gatekeeper = phase2-gateway - phase2-direct, vì hai bản chỉ khác đúng Gatekeeper.

Phần 2 (chặn tại biên): bật Phase 2 với cấu hình mặc định rồi gửi các request xấu:
token rác (401), thân request > 1 MB (413), spam tìm kiếm vượt 120 lần/phút (429),
gọi thẳng backend để né Gatekeeper (403). Ngưỡng: chặn đủ 100%.

Phần cảnh báo OWASP ZAP/BOLA không đo ở đây, xem docs/security-report.md.
"""
import http.client
import json
import os
import urllib.error
import urllib.request

import e2
import e3
import harness

SCRIPT = "k6-e6-overhead.js"
DURATION = {"smoke": "30s", "full": "90s"}
BAD_REQUESTS = 100
SEARCH_LIMIT = 120  # mặc định của gatekeeper.rate-limit.search-ip-limit, cửa sổ 60 giây
SEARCH_SPAM = 200
BACKEND_PORT = 8081

_NO_LOGIN_LIMIT = {"AUTH_LOGIN_IP_LIMIT": "100000000", "AUTH_LOGIN_EMAIL_LIMIT": "100000000"}
_NO_EDGE_LIMIT = {"GATEKEEPER_RATE_LIMIT_ENABLED": "false"}
PHASE1 = harness.variant(harness.PHASE1, "phase1", env=_NO_LOGIN_LIMIT)
DIRECT = harness.variant(harness.PHASE2, "phase2-direct", env=_NO_LOGIN_LIMIT, gatekeeper=False)
GATEWAY = harness.variant(harness.PHASE2, "phase2-gateway", env=_NO_LOGIN_LIMIT, gatekeeper_env=_NO_EDGE_LIMIT)
DEFAULTS = harness.variant(harness.PHASE2, "edge-defaults")


def post_large_body(size):
    """Gửi thân request lớn. Server được phép trả lời rồi đóng kết nối khi còn đang gửi."""
    connection = http.client.HTTPConnection("127.0.0.1", 8080, timeout=20)
    try:
        try:
            connection.request("POST", "/api/auth/token", body=b"x" * size,
                               headers={"Content-Type": "application/json"})
        except (BrokenPipeError, ConnectionResetError):
            pass
        response = connection.getresponse()
        response.read()
        return response.status
    except (OSError, http.client.HTTPException):
        return 0
    finally:
        connection.close()


def call_backend_directly(path, headers):
    request = urllib.request.Request(f"http://127.0.0.1:{BACKEND_PORT}{path}", headers=headers)
    try:
        with urllib.request.urlopen(request, timeout=10) as response:
            return response.status
    except urllib.error.HTTPError as error:
        return error.code
    except OSError:
        return 0


def backend_count(token, status):
    """Số request mang mã `status` mà backend đã nhận, để biết request xấu có lọt qua biên không."""
    code, _, body = e2.call("GET", f"/actuator/metrics/http.server.requests?tag=status:{status}", token)
    if code == 404:
        return 0
    if code != 200:
        raise RuntimeError(f"Không đọc được metric của backend (HTTP {code})")
    return next(m["value"] for m in body["measurements"] if m["statistic"] == "COUNT")


def run_edge_checks(dataset_dir, out_dir):
    run_dir = os.path.join(out_dir, "edge")
    os.makedirs(run_dir, exist_ok=True)
    harness.reset_data(dataset_dir, DEFAULTS["schema"])
    processes = harness.start_app(dataset_dir, DEFAULTS, run_dir)
    try:
        harness.wait_until_ready(processes)
        admin = e3.admin_token()
        rows = []

        def check(name, expected_status, statuses, expected_count, backend_status=None, before=0):
            blocked = statuses.count(expected_status)
            reached = None if backend_status is None else backend_count(admin, backend_status) - before
            rows.append({"case": name, "expected_status": expected_status, "sent": len(statuses),
                         "should_block": expected_count, "blocked": blocked, "reached_backend": reached,
                         "statuses": {str(s): statuses.count(s) for s in sorted(set(statuses))}})
            print(f"[e6] {name}: chặn {blocked}/{expected_count}", flush=True)

        before = backend_count(admin, 401)
        check("Token rác", 401, [e2.call("GET", "/api/cart", "khong.phai.token")[0] for _ in range(BAD_REQUESTS)],
              BAD_REQUESTS, 401, before)

        before = backend_count(admin, 413)
        check("Thân request > 1 MB", 413, [post_large_body(1_100_000) for _ in range(20)], 20, 413, before)

        before = backend_count(admin, 429)
        check("Spam tìm kiếm", 429, [e2.call("GET", "/api/foods/search?q=ph")[0] for _ in range(SEARCH_SPAM)],
              SEARCH_SPAM - SEARCH_LIMIT, 429, before)

        forged = {"X-Forwarded-For": "10.0.0.1", "X-Gateway-Signature": "gia-mao", "X-Gateway-Timestamp": "0"}
        direct = [call_backend_directly("/api/foods", {}) for _ in range(BAD_REQUESTS // 2)]
        direct += [call_backend_directly("/api/foods", forged) for _ in range(BAD_REQUESTS // 2)]
        check("Né Gatekeeper, gọi thẳng backend", 403, direct, BAD_REQUESTS)

        # Đối chứng: request hợp lệ phải đi qua được.
        valid = [e2.call("GET", "/api/foods")[0] for _ in range(20)]
    finally:
        harness.stop_app(processes)
    return {"cases": rows, "valid_sent": len(valid), "valid_ok": valid.count(200)}


def report_lines(summary, edge):
    def median(name, key):
        return summary[name][key]["median"]

    lines = ["", "## Độ trễ Gatekeeper cộng thêm (phase2-gateway - phase2-direct)", "",
             "| Request | P50 (ms) | P95 (ms) | P99 (ms) |", "|---|---|---|---|"]
    for label, name in (("Đọc thực đơn", "menu"), ("Xem giỏ hàng (có token)", "cart")):
        cells = [round(median(GATEWAY["name"], f"{p}_ms_{name}") - median(DIRECT["name"], f"{p}_ms_{name}"), 1)
                 for p in ("p50", "p95", "p99")]
        lines.append(f"| {label} | " + " | ".join(map(str, cells)) + " |")
    lines += ["", "Số âm hoặc dao động lớn giữa các lượt nghĩa là chênh lệch nhỏ hơn nhiễu của máy đo.",
              "", "## Chặn tại biên", "",
              "| Trường hợp | Mã mong đợi | Cần chặn | Đã chặn | Lọt tới backend | Kết luận |",
              "|---|---|---|---|---|---|"]
    for row in edge["cases"]:
        reached = row["reached_backend"]
        ok = row["blocked"] == row["should_block"] and not reached
        lines.append(f"| {row['case']} | {row['expected_status']} | {row['should_block']} | {row['blocked']} | "
                     f"{'-' if reached is None else reached} | {'Đạt' if ok else '**Không đạt**'} |")
    lines.append(f"\nĐối chứng: {edge['valid_ok']}/{edge['valid_sent']} request hợp lệ đi qua được.")
    return lines


def run(dataset_dir, out_dir, profile="full", reps=3):
    summary = harness.run_experiment("e6", [PHASE1, DIRECT, GATEWAY], dataset_dir, out_dir, script=SCRIPT,
                                     profile=profile, reps=reps, k6_env={"DURATION": DURATION[profile]},
                                     use_stages=False)
    edge = run_edge_checks(dataset_dir, out_dir)
    with open(os.path.join(out_dir, "edge.json"), "w", encoding="utf-8") as fh:
        json.dump(edge, fh, indent=2, ensure_ascii=False)
    with open(os.path.join(out_dir, "results.md"), "a", encoding="utf-8") as fh:
        fh.write("\n".join(report_lines(summary, edge)) + "\n")
