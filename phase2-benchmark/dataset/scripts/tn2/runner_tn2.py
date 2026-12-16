#!/usr/bin/env python3
"""White-box data collector for TN2 (Cache-Aside + Logical CQRS on the menu read path).

Phases: setup (reset DB/Redis, tokens) -> k6 main run with background telemetry -> live SQL checks, MySQL status delta,
cache hit counters, read-after-write probe -> optional Redis stop/start phase (cache rounds only).

Pure raw-metrics collector: it never decides PASS/FAIL (see phase2-benchmark-playbook).
"""

from __future__ import annotations

import json
import os
import shlex
import shutil
import subprocess
import sys
import threading
import time
from decimal import Decimal
from pathlib import Path
from typing import Any

import pymysql
import requests

SCRIPTS_DIR = Path(__file__).resolve().parents[1]
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

from common.auth import authenticate_accounts
from common.db import capture_db_snapshot, compute_db_delta, connect_app_db, reset_db_and_redis
from common.k6_runner import (
    build_base_arg_parser,
    build_run_result,
    load_runtime_config,
    resolve_round_output_dir,
    run_k6,
)
from common.telemetry import (
    CORE_ACTUATOR_METRICS,
    TelemetrySampler,
    compute_actuator_delta,
    fetch_actuator_snapshot,
)

ACTUATOR_METRIC_NAMES = (*CORE_ACTUATOR_METRICS, "jvm.gc.pause", "process.cpu.usage")

ROUND_CHOICES = ("base", "v1_cache", "v2_cqrs")
PROFILE_CHOICES = ("full", "smoke")
CACHE_ROUNDS = ("v1_cache", "v2_cqrs")

CACHE_METRIC = "byteme.menu.cache"
CACHE_KINDS = ("meta_version", "meta_list", "meta_detail", "stock_all", "stock_one")
CACHE_RESULTS = ("hit", "miss", "error")

# Com_begin only counts explicit BEGIN statements (JDBC usually sends SET autocommit=0 + COMMIT), so Com_commit and
# Questions are collected as well to count transactions and statements.
MYSQL_STATUS_VARS = (
    "Com_select",
    "Com_begin",
    "Com_commit",
    "Com_rollback",
    "Com_insert",
    "Com_update",
    "Com_delete",
    "Questions",
)

CUSTOMERS_FULL = 320
CUSTOMERS_SMOKE = 5
TN2_SEEDED_FOOD_IDS = tuple(range(1, 201))
TN2_ORDERABLE_FOOD_IDS = tuple(i for i in range(1, 201) if i != 4)

REDIS_PHASE_STOP_AFTER_S = 15.0
REDIS_PHASE_START_AFTER_S = 30.0


def build_accounts(profile: str) -> dict[str, str | list[str]]:
    count = CUSTOMERS_SMOKE if profile == "smoke" else CUSTOMERS_FULL
    return {
        "admin": "admin@byteme.example",
        "employees": ["huong.employee@byteme.example", "nam.employee@byteme.example"],
        "customers": [f"tn2.customer{idx:03d}@byteme.example" for idx in range(1, count + 1)],
    }


def capture_mysql_status(cfg: dict[str, Any]) -> dict[str, int] | None:
    """Read cumulative MySQL global status counters; None when the database is unreachable."""
    try:
        conn = connect_app_db(cfg)
    except Exception:
        return None
    try:
        names = ", ".join(f"'{name}'" for name in MYSQL_STATUS_VARS)
        with conn.cursor(pymysql.cursors.DictCursor) as cur:
            cur.execute(f"SHOW GLOBAL STATUS WHERE Variable_name IN ({names})")
            return {row["Variable_name"]: int(row["Value"]) for row in cur.fetchall()}
    except Exception:
        return None
    finally:
        conn.close()


def mysql_status_delta(pre: dict[str, int] | None, post: dict[str, int] | None) -> dict[str, int | None]:
    if not pre or not post:
        return {name: None for name in MYSQL_STATUS_VARS}
    return {name: post.get(name, 0) - pre.get(name, 0) for name in MYSQL_STATUS_VARS}


def fetch_cache_counters(base_url: str, admin_token: str) -> dict[str, Any]:
    """Read byteme.menu.cache{kind,result} COUNT values; available=False when the metric does not exist (base round)."""
    base = base_url.rstrip("/")
    headers = {"Authorization": f"Bearer {admin_token}"}
    try:
        probe = requests.get(f"{base}/actuator/metrics/{CACHE_METRIC}", headers=headers, timeout=2.0)
    except Exception:
        return {"available": False, "counts": {}}
    if probe.status_code != 200:
        return {"available": False, "counts": {}}

    counts: dict[str, dict[str, float]] = {}
    for kind in CACHE_KINDS:
        counts[kind] = {}
        for result in CACHE_RESULTS:
            value = 0.0
            try:
                resp = requests.get(
                    f"{base}/actuator/metrics/{CACHE_METRIC}",
                    headers=headers,
                    params=[("tag", f"kind:{kind}"), ("tag", f"result:{result}")],
                    timeout=2.0,
                )
                if resp.status_code == 200:
                    for item in resp.json().get("measurements", []):
                        if item.get("statistic") == "COUNT":
                            value = float(item.get("value") or 0.0)
            except Exception:
                value = 0.0
            counts[kind][result] = value
    return {"available": True, "counts": counts}


def cache_counter_delta(pre: dict[str, Any], post: dict[str, Any]) -> dict[str, Any]:
    if not post.get("available"):
        return {"available": False}
    pre_counts = pre.get("counts") or {}
    delta: dict[str, Any] = {"available": True, "kinds": {}}
    for kind in CACHE_KINDS:
        row = {
            result: round(
                float((post["counts"].get(kind) or {}).get(result, 0.0))
                - float((pre_counts.get(kind) or {}).get(result, 0.0)),
                6,
            )
            for result in CACHE_RESULTS
        }
        lookups = row["hit"] + row["miss"]
        row["hit_ratio"] = round(row["hit"] / lookups, 6) if lookups > 0 else None
        delta["kinds"][kind] = row
    return delta


def probe_read_after_write(base_url: str, admin_token: str, attempts: int = 5) -> dict[str, Any]:
    """Update food 4's price, read it back immediately, and count reads that still show the old price."""
    base = base_url.rstrip("/")
    headers = {"Authorization": f"Bearer {admin_token}", "Content-Type": "application/json"}
    mismatches = 0
    put_codes: list[int | None] = []
    get_codes: list[int | None] = []
    observed: list[str | None] = []
    for index in range(attempts):
        price = 40000 + index + 1
        payload = {
            "categoryId": 3,
            "name": "Bánh mì bò",
            "description": f"TN2 read-after-write probe {index}",
            "price": price,
            "imageUrl": None,
            "stockQuantity": None,
            "status": "ACTIVE",
        }
        try:
            put = requests.put(f"{base}/api/foods/4", headers=headers, json=payload, timeout=5.0)
            put_codes.append(put.status_code)
            got = requests.get(f"{base}/api/foods/4", headers=headers, timeout=5.0)
            get_codes.append(got.status_code)
            seen = Decimal(str(got.json().get("price"))) if got.status_code == 200 else None
        except Exception:
            put_codes.append(None)
            get_codes.append(None)
            seen = None
        observed.append(str(seen) if seen is not None else None)
        if seen is None or seen != Decimal(price):
            mismatches += 1
    return {
        "attempts": attempts,
        "mismatches": mismatches,
        "put_status_codes": put_codes,
        "get_status_codes": get_codes,
        "observed_prices": observed,
    }


def check_db_integrity(
    cfg: dict[str, Any],
    baseline_snapshot: dict[str, Any],
    http_metrics: dict[str, Any],
) -> dict[str, Any]:
    """Run the live SQL checks before the DB is reset for the next round (raw numbers only)."""
    conn = connect_app_db(cfg)
    try:
        with conn.cursor(pymysql.cursors.DictCursor) as cur:
            cur.execute("SELECT COUNT(*) AS cnt FROM foods WHERE stock_quantity < 0")
            negative_stock_count = int((cur.fetchone() or {}).get("cnt", 0))

            cur.execute("SELECT id, stock_quantity FROM foods WHERE id <= 200 AND id <> 4 ORDER BY id")
            current_foods = {str(row["id"]): int(row["stock_quantity"]) for row in cur.fetchall()}

            cur.execute(
                """
                SELECT oi.food_id, COALESCE(SUM(oi.quantity), 0) AS active_qty
                FROM order_items oi
                JOIN orders o ON o.id = oi.order_id
                WHERE o.status <> 'CANCELLED' AND oi.food_id <= 200 AND oi.food_id <> 4
                GROUP BY oi.food_id
                """
            )
            active_ordered = {str(row["food_id"]): int(row["active_qty"]) for row in cur.fetchall()}

            cur.execute("SELECT COUNT(*) AS cnt FROM orders")
            db_order_count = int((cur.fetchone() or {}).get("cnt", 0))

            cur.execute("SELECT name FROM foods WHERE id = 4")
            food4_row = cur.fetchone() or {}
            cur.execute("SELECT COUNT(*) AS cnt FROM (SELECT name FROM foods GROUP BY name HAVING COUNT(*) > 1) dup")
            duplicate_name_groups = int((cur.fetchone() or {}).get("cnt", 0))

            cur.execute(
                """
                SELECT
                  (SELECT COUNT(*) FROM orders
                   WHERE status = 'CANCELLED' AND cancelled_at IS NULL) AS missing_cancelled,
                  (SELECT COUNT(*) FROM orders o
                   LEFT JOIN order_items oi ON oi.order_id = o.id
                   WHERE oi.id IS NULL) AS orders_without_items
                """
            )
            lifecycle_row = cur.fetchone() or {}
    finally:
        conn.close()

    baseline_foods = baseline_snapshot.get("foods") or {}
    mismatched_foods: dict[str, Any] = {}
    total_abs_diff = 0
    total_initial = 0
    total_active_ordered = 0
    total_current = 0
    for food_id in TN2_ORDERABLE_FOOD_IDS:
        fid = str(food_id)
        initial_qty = int((baseline_foods.get(fid) or {}).get("stock_quantity", 0))
        current_qty = int(current_foods.get(fid, 0))
        ordered_qty = int(active_ordered.get(fid, 0))
        diff = initial_qty - ordered_qty - current_qty
        total_abs_diff += abs(diff)
        total_initial += initial_qty
        total_active_ordered += ordered_qty
        total_current += current_qty
        if diff != 0:
            mismatched_foods[fid] = {
                "initial": initial_qty,
                "active_ordered": ordered_qty,
                "current": current_qty,
                "diff": diff,
            }

    k6_orders_201 = int(((http_metrics.get("counters") or {}).get("order_create_201_total")) or 0)

    return {
        "no_negative_stock": {"negative_stock_count": negative_stock_count},
        "stock_conservation": {
            "total_abs_diff": total_abs_diff,
            "checked_food_count": len(TN2_ORDERABLE_FOOD_IDS),
            "total_initial": total_initial,
            "total_active_ordered": total_active_ordered,
            "total_current": total_current,
            "mismatched_foods": mismatched_foods,
        },
        "orders_match_k6_201": {
            "db_orders_count": db_order_count,
            "k6_order_create_201_total": k6_orders_201,
            "diff": db_order_count - k6_orders_201,
        },
        "rejected_rename_rolled_back": {
            "food4_name": food4_row.get("name"),
            "duplicate_name_groups": duplicate_name_groups,
        },
        "order_lifecycle_integrity": {
            "missing_cancelled": int(lifecycle_row.get("missing_cancelled", 0)),
            "orders_without_items": int(lifecycle_row.get("orders_without_items", 0)),
        },
    }


def redis_commands(cfg: dict[str, Any]) -> tuple[list[str], list[str]]:
    host, port = cfg["redis_host"], cfg["redis_port"]
    stop_cmd = os.getenv("TN2_REDIS_STOP_CMD") or f"redis-cli -h {host} -p {port} shutdown nosave"
    start_cmd = os.getenv("TN2_REDIS_START_CMD") or (
        f"redis-server --port {port} --bind {host} --daemonize yes --save '' --appendonly no"
    )
    return shlex.split(stop_cmd), shlex.split(start_cmd)


def redis_ping(cfg: dict[str, Any]) -> bool:
    try:
        import redis

        return bool(redis.Redis(host=cfg["redis_host"], port=int(cfg["redis_port"])).ping())
    except Exception:
        return False


def run_redis_phase(
    cfg: dict[str, Any],
    args: Any,
    tokens_path: Path,
    round_dir: Path,
) -> dict[str, Any]:
    """Run a short k6 load while Redis is stopped and started again; report only the raw k6 counters."""
    stop_cmd, start_cmd = redis_commands(cfg)
    missing = [cmd[0] for cmd in (stop_cmd, start_cmd) if not shutil.which(cmd[0])]
    if missing:
        return {"enabled": False, "reason": f"missing_binary:{','.join(sorted(set(missing)))}"}

    phase_dir = round_dir / "_redis_phase_tmp"
    phase_dir.mkdir(parents=True, exist_ok=True)
    summary_path = phase_dir / "http_metrics_redis_phase.json"
    holder: dict[str, Any] = {}

    def _run() -> None:
        holder["k6"] = run_k6(
            k6_bin=cfg["k6_bin"],
            k6_script=cfg["k6_script"],
            env_vars={
                "BASE_URL": args.base_url.rstrip("/"),
                "PROFILE": "redis",
                "ROUND": args.round,
                "TOKENS_FILE": str(tokens_path.resolve()),
                "SUMMARY_PATH": str(summary_path.resolve()),
            },
            summary_path=summary_path,
            round_dir=phase_dir,
        )

    worker = threading.Thread(target=_run, daemon=True)
    started_at = time.monotonic()
    worker.start()

    time.sleep(REDIS_PHASE_STOP_AFTER_S)
    stop_rc = subprocess.run(stop_cmd, capture_output=True, text=True).returncode
    stopped_at = round(time.monotonic() - started_at, 2)
    time.sleep(max(0.0, REDIS_PHASE_START_AFTER_S - REDIS_PHASE_STOP_AFTER_S))
    start_rc = subprocess.run(start_cmd, capture_output=True, text=True).returncode
    restarted_at = round(time.monotonic() - started_at, 2)
    time.sleep(1.0)
    ping_after = redis_ping(cfg)
    worker.join()

    k6_result = holder.get("k6") or {}
    shutil.rmtree(phase_dir, ignore_errors=True)
    return {
        "enabled": True,
        "stop_command_returncode": stop_rc,
        "start_command_returncode": start_rc,
        "redis_stopped_at_s": stopped_at,
        "redis_restarted_at_s": restarted_at,
        "redis_ping_after_restart": ping_after,
        "k6_returncode": k6_result.get("returncode"),
        "http_metrics": k6_result.get("http_metrics"),
    }


def parse_args(argv: list[str] | None = None):
    parser = build_base_arg_parser(
        description="ByteMe TN2 raw metrics collector (infra paths/DB/Redis configured via env vars)",
        round_choices=ROUND_CHOICES,
        default_round="v2_cqrs",
        profile_choices=PROFILE_CHOICES,
        default_profile="full",
        default_output_dir="/kaggle/working/artifacts/tn2",
        round_env="BYTEME_TN2_ROUND",
        profile_env="BYTEME_TN2_PROFILE",
        output_dir_env="TN2_OUTPUT_DIR",
    )
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    args = parse_args(argv)
    cfg = load_runtime_config(
        default_k6_script=str(Path(__file__).resolve().parent / "k6_tn2.js"),
        default_seed_sql="/kaggle/input/byteme-phase-2-benchmark-dataset/seed/tn2-seed.sql",
    )
    round_dir = resolve_round_output_dir(Path(args.output_dir), args.round)
    round_dir.mkdir(parents=True, exist_ok=True)

    tokens_path = round_dir / ".tokens.tmp.json"
    summary_path = round_dir / "http_metrics.json"
    result_path = round_dir / "run_result.json"

    setup_warnings: list[str] = []
    baseline_snapshot: dict[str, Any] = {}
    db_delta: dict[str, Any] = {}
    telemetry_summary: dict[str, Any] = {}
    db_checks: dict[str, Any] | None = None
    extras: dict[str, Any] = {}

    try:
        # Phase 1: setup & account tokens.
        if not args.skip_db_reset:
            print(f"[TN2 Phase 1] Resetting DB & Redis for round={args.round} ...")
            setup_warnings.extend(reset_db_and_redis(cfg))
        else:
            print("[TN2 Phase 1] Skipping DB & Redis reset (--skip-db-reset).")

        if not args.skip_db_verify or not args.skip_db_reset:
            baseline_snapshot = capture_db_snapshot(cfg, food_ids=TN2_SEEDED_FOOD_IDS)
            (round_dir / "baseline_state.json").write_text(
                json.dumps(baseline_snapshot, indent=2, ensure_ascii=False),
                encoding="utf-8",
            )

        accounts = build_accounts(args.profile)
        print(f"[TN2 Phase 1] Authenticating {2 + len(accounts['customers'])} TN2 accounts ...")
        tokens = authenticate_accounts(args.base_url, cfg["account_password"], accounts, tokens_path)
        admin_token = str(tokens["admin"])

        # Phase 2: pre counters -> k6 + sampler -> post counters.
        print(f"[TN2 Phase 2] Running k6 profile={args.profile} against {args.base_url} ...")
        pre_actuator = fetch_actuator_snapshot(args.base_url, admin_token, ACTUATOR_METRIC_NAMES)
        pre_cache = fetch_cache_counters(args.base_url, admin_token)
        pre_mysql = capture_mysql_status(cfg)
        sampler = TelemetrySampler(args.base_url, admin_token, round_dir, metric_names=ACTUATOR_METRIC_NAMES)
        sampler.start()
        try:
            k6_result = run_k6(
                k6_bin=cfg["k6_bin"],
                k6_script=cfg["k6_script"],
                env_vars={
                    "BASE_URL": args.base_url.rstrip("/"),
                    "PROFILE": args.profile,
                    "ROUND": args.round,
                    "TOKENS_FILE": str(tokens_path.resolve()),
                    "SUMMARY_PATH": str(summary_path.resolve()),
                },
                summary_path=summary_path,
                round_dir=round_dir,
            )
        finally:
            telemetry_summary = sampler.stop()
        post_mysql = capture_mysql_status(cfg)
        post_cache = fetch_cache_counters(args.base_url, admin_token)
        post_actuator = fetch_actuator_snapshot(args.base_url, admin_token, ACTUATOR_METRIC_NAMES)
        telemetry_summary.update(compute_actuator_delta(pre_actuator, post_actuator))

        extras["mysql_status_delta"] = mysql_status_delta(pre_mysql, post_mysql)
        extras["cache_counters_delta"] = cache_counter_delta(pre_cache, post_cache)

        http_metrics = k6_result["http_metrics"]
        k6_returncode = int(k6_result["returncode"])

        # Phase 3: live SQL checks, read-after-write probe, optional Redis stop/start phase.
        if not args.skip_db_verify:
            print("[TN2 Phase 3] Running live SQL integrity checks ...")
            time.sleep(0.5)
            after_snapshot = capture_db_snapshot(cfg, food_ids=TN2_SEEDED_FOOD_IDS)
            (round_dir / "post_state.json").write_text(
                json.dumps(after_snapshot, indent=2, ensure_ascii=False),
                encoding="utf-8",
            )
            db_delta = compute_db_delta(baseline_snapshot, after_snapshot)
            if http_metrics is not None:
                db_checks = check_db_integrity(cfg, baseline_snapshot, http_metrics)
        else:
            print("[TN2 Phase 3] Skipping live SQL checks (--skip-db-verify).")

        extras["read_after_write_probe"] = probe_read_after_write(args.base_url, admin_token)

        run_redis = (
            args.round in CACHE_ROUNDS
            and args.profile == "full"
            and os.getenv("TN2_REDIS_PHASE", "1") != "0"
        )
        if run_redis:
            print("[TN2 Phase 3] Running Redis stop/start phase ...")
            extras["redis_phase"] = run_redis_phase(cfg, args, tokens_path, round_dir)
        else:
            extras["redis_phase"] = {"enabled": False, "reason": "not_applicable_for_round_or_profile"}

        run_result, exit_code = build_run_result(
            experiment_id="TN2",
            round_name=args.round,
            profile=args.profile,
            base_url=args.base_url,
            k6_returncode=k6_returncode,
            http_metrics=http_metrics,
            db_checks=db_checks,
            db_delta=db_delta,
            telemetry_summary=telemetry_summary,
            setup_warnings=setup_warnings,
        )
        run_result.update(extras)
        admin_slots = int(os.getenv("ADMIN_SLOTS", "20" if args.profile == "smoke" else "1"))
        order_slots = int(os.getenv("ORDER_SLOTS", "20"))
        run_result["flow_mix"] = {
            "slot_cycle": 1000,
            "admin_slots": admin_slots,
            "order_slots": order_slots,
            "menu_read_slots": max(0, 1000 - admin_slots - order_slots),
        }
        result_path.write_text(json.dumps(run_result, indent=2, ensure_ascii=False), encoding="utf-8")

        print(
            f"[TN2 Done] round={args.round} profile={args.profile} k6_rc={k6_returncode} "
            f"dropped_iterations={run_result['dropped_iterations']} exit_code={exit_code}"
        )
        print(f"  Artifacts written to: {round_dir}")
        return exit_code
    finally:
        tokens_path.unlink(missing_ok=True)


if __name__ == "__main__":
    sys.exit(main())
