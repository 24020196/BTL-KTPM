"""Thí nghiệm E5: Phase 1 và Phase 2 dưới đúng kịch bản tải gốc của Phase 1.

Phần 1: kịch bản gốc (50 -> 200 -> 500 VU, 4 API), hai chế độ, xen kẽ nhiều lượt:
- `raw`: nới giới hạn tần suất ở cả hai bản để so sức chịu tải;
- `protected`: cấu hình mặc định, đủ lớp bảo vệ.
Phần 2: tải bậc thang ở chế độ `raw`, tìm mức tải cao nhất còn đạt SLO.

Ngưỡng đạt, khai báo trước khi đo:
- Trên request thành công, Phase 2 có P95 < 500 ms và P99 < 1200 ms ở cả hai chế độ.
- Goodput (request thành công mỗi giây) của Phase 2 ít nhất gấp 1,2 lần Phase 1 ở cả hai chế độ.
- Mức tải cao nhất còn đạt SLO của Phase 2 cao hơn Phase 1. Một bậc đạt SLO khi: P95 request
  thành công < 500 ms, ít nhất 95% request thành công, và hệ thống nhận kịp ít nhất 95% số vòng gửi tới.
"""
import json
import os

import harness

P95_LIMIT_MS = 500
P99_LIMIT_MS = 1200
GOODPUT_FACTOR = 1.2
STEP_SUCCESS_PERCENT = 95.0
REQUESTS_PER_ITERATION = 4

# Mọi request đến từ một IP nên giới hạn mặc định chặn phần lớn lượt đăng nhập.
_HIGH_LOGIN_LIMIT = {"AUTH_LOGIN_IP_LIMIT": "100000000", "AUTH_LOGIN_EMAIL_LIMIT": "100000000"}
_NO_EDGE_LIMIT = {"GATEKEEPER_RATE_LIMIT_ENABLED": "false"}

P1_RAW = harness.variant(harness.PHASE1, "phase1-raw", env=_HIGH_LOGIN_LIMIT)
P2_RAW = harness.variant(harness.PHASE2, "phase2-raw", env=_HIGH_LOGIN_LIMIT, gatekeeper_env=_NO_EDGE_LIMIT)
P1_PROTECTED = harness.variant(harness.PHASE1, "phase1-protected")
P2_PROTECTED = harness.variant(harness.PHASE2, "phase2-protected")

STEP_PLAN = {
    "smoke": {"steps": [10, 40], "seconds": 15},
    "full": {"steps": [10, 20, 40, 60, 80, 120, 160], "seconds": 30},
}


def read_step(summary, rate, seconds):
    metrics = summary["metrics"]

    def value(name, key):
        return metrics.get(name, {}).get("values", {}).get(key, 0)

    name = f"step_{rate}"
    total = value(f"http_reqs{{scenario:{name}}}", "count")
    ok = value(f"http_reqs{{scenario:{name},expected_response:true}}", "count")
    dropped = value(f"dropped_iterations{{scenario:{name}}}", "count")
    offered = rate * seconds
    p95 = value(f"http_req_duration{{scenario:{name},expected_response:true}}", "p(95)")
    success = round(100 * ok / total, 1) if total else 0
    accepted = round(100 * max(offered - dropped, 0) / offered, 1)
    return {
        "iterations_per_s": rate,
        "offered_rps": rate * REQUESTS_PER_ITERATION,
        "goodput_rps": round(ok / seconds, 1),
        "p95_ok_ms": round(p95, 1),
        "success_percent": success,
        "accepted_percent": accepted,
        "meets_slo": bool(ok) and p95 < P95_LIMIT_MS and success >= STEP_SUCCESS_PERCENT
                     and accepted >= STEP_SUCCESS_PERCENT,
    }


def max_sustained(steps):
    """Bậc cao nhất đạt SLO tính liên tiếp từ bậc đầu; 0 nếu bậc đầu đã không đạt."""
    best = 0
    for step in steps:
        if not step["meets_slo"]:
            break
        best = step["offered_rps"]
    return best


def run_steps(dataset_dir, out_dir, spec, profile):
    plan = STEP_PLAN[profile]
    run_dir = os.path.join(out_dir, "steps", spec["name"])
    os.makedirs(run_dir, exist_ok=True)
    print(f"[e5] tải bậc thang {spec['name']}: nạp dữ liệu, khởi động...", flush=True)
    harness.reset_data(dataset_dir, spec["schema"])
    processes = harness.start_app(dataset_dir, spec, run_dir)
    summary_path = os.path.join(run_dir, "k6-summary.json")
    try:
        harness.wait_until_ready(processes)
        harness.warm_up(dataset_dir, profile)
        harness.run_k6(dataset_dir, "k6-e5-step.js", summary_path, os.path.join(run_dir, "k6.log"),
                       k6_env={"STEPS": ",".join(map(str, plan["steps"])),
                               "STEP_SECONDS": str(plan["seconds"])})
    finally:
        harness.stop_app(processes)
    with open(summary_path, encoding="utf-8") as fh:
        summary = json.load(fh)
    steps = [read_step(summary, rate, plan["seconds"]) for rate in plan["steps"]]
    print(f"[e5] {spec['name']}: tải cao nhất đạt SLO = {max_sustained(steps)} request/giây", flush=True)
    return steps


def verdict(summary, steps):
    def median(name, key):
        return summary.get(name, {}).get(key, {}).get("median")

    rows = []
    for mode in ("raw", "protected"):
        p1, p2 = f"phase1-{mode}", f"phase2-{mode}"
        p95, p99 = median(p2, "p95_ok_ms"), median(p2, "p99_ok_ms")
        rows.append((f"[{mode}] Phase 2: P95 < {P95_LIMIT_MS} ms, P99 < {P99_LIMIT_MS} ms (request thành công)",
                     f"P95 {p95} ms, P99 {p99} ms",
                     p95 is not None and p95 < P95_LIMIT_MS and p99 < P99_LIMIT_MS))
        good1, good2 = median(p1, "goodput_rps"), median(p2, "goodput_rps")
        rows.append((f"[{mode}] Goodput Phase 2 >= {GOODPUT_FACTOR} lần Phase 1",
                     f"{good1} -> {good2} request/giây",
                     bool(good1) and good2 >= GOODPUT_FACTOR * good1))
    max1, max2 = max_sustained(steps["phase1-raw"]), max_sustained(steps["phase2-raw"])
    rows.append(("Tải cao nhất còn đạt SLO: Phase 2 > Phase 1", f"{max1} -> {max2} request/giây", max2 > max1))
    return rows


def cost_table(summary):
    """CPU và RAM của cả máy tính trên mỗi 100 request thành công mỗi giây."""
    lines = ["", "## Chi phí tài nguyên", "",
             "| Biến thể | %CPU cho mỗi 100 goodput | MB RAM cho mỗi 100 goodput |", "|---|---|---|"]
    for name, data in summary.items():
        goodput = data.get("goodput_rps", {}).get("median")
        if goodput:
            cpu = data["cpu_avg_percent"]["median"] * 100 / goodput
            memory = data["memory_max_mb"]["median"] * 100 / goodput
            lines.append(f"| {name} | {cpu:.1f} | {memory:.0f} |")
    return lines


def run(dataset_dir, out_dir, profile="full", reps=3):
    summary = harness.run_experiment("e5", [P1_RAW, P2_RAW, P1_PROTECTED, P2_PROTECTED],
                                     dataset_dir, out_dir, profile=profile, reps=reps)
    steps = {spec["name"]: run_steps(dataset_dir, out_dir, spec, profile) for spec in (P1_RAW, P2_RAW)}
    with open(os.path.join(out_dir, "steps.json"), "w", encoding="utf-8") as fh:
        json.dump(steps, fh, indent=2)

    lines = cost_table(summary)
    lines += ["", "## Tải bậc thang (chế độ raw, một lượt)", "",
              "| Biến thể | Tải gửi (req/s) | Goodput | P95 thành công (ms) | % thành công | % nhận kịp | Đạt SLO |",
              "|---|---|---|---|---|---|---|"]
    for name, items in steps.items():
        lines += [f"| {name} | {s['offered_rps']} | {s['goodput_rps']} | {s['p95_ok_ms']} | "
                  f"{s['success_percent']} | {s['accepted_percent']} | {'có' if s['meets_slo'] else 'không'} |"
                  for s in items]
    lines += ["", "## Đối chiếu ngưỡng", "", "| Ngưỡng | Đo được | Kết luận |", "|---|---|---|"]
    lines += [f"| {name} | {value} | {'Đạt' if ok else '**Không đạt**'} |"
              for name, value, ok in verdict(summary, steps)]
    with open(os.path.join(out_dir, "results.md"), "a", encoding="utf-8") as fh:
        fh.write("\n".join(lines) + "\n")
