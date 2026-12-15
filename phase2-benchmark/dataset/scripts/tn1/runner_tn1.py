#!/usr/bin/env python3
"""White-box 3-phase data collector for TN1 (Setup -> k6 -> 5 live SQL checks & telemetry)."""

from __future__ import annotations

import json
import sys
import time
from pathlib import Path
from typing import Any

import pymysql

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

RETRY_METRIC_NAMES = (
    "byteme.retry.attempts",
    "byteme.retry.succeeded",
    "byteme.retry.exhausted",
    "byteme.retry.budget_rejected",
)
ACTUATOR_METRIC_NAMES = (*RETRY_METRIC_NAMES, *CORE_ACTUATOR_METRICS)

ROUND_CHOICES = ("base", "v1_lock", "v2_order", "v3_retry")
PROFILE_CHOICES = ("full", "smoke")

TN1_ACCOUNTS: dict[str, str | list[str]] = {
    "admin": "admin@byteme.example",
    "employees": ["huong.employee@byteme.example", "nam.employee@byteme.example"],
    "customers": [f"tn1.customer{idx:02d}@byteme.example" for idx in range(1, 56)],
}


def check_db_integrity(
    cfg: dict[str, Any],
    baseline_snapshot: dict[str, Any],
    http_metrics: dict[str, Any],
) -> dict[str, Any]:
    """Run the 5 live SQL integrity checks before the DB is reset for the next round."""
    conn = connect_app_db(cfg)
    try:
        with conn.cursor(pymysql.cursors.DictCursor) as cur:
            cur.execute("SELECT COUNT(*) AS cnt FROM foods WHERE stock_quantity < 0")
            negative_stock_count = int((cur.fetchone() or {}).get("cnt", 0))

            cur.execute("SELECT id, stock_quantity FROM foods WHERE id IN (1, 2, 3, 4, 5, 6) ORDER BY id")
            current_foods = {str(row["id"]): int(row["stock_quantity"]) for row in cur.fetchall()}

            cur.execute(
                """
                SELECT oi.food_id, COALESCE(SUM(oi.quantity), 0) AS active_qty
                FROM order_items oi
                JOIN orders o ON o.id = oi.order_id
                WHERE o.status <> 'CANCELLED'
                GROUP BY oi.food_id
                """
            )
            active_ordered = {str(row["food_id"]): int(row["active_qty"]) for row in cur.fetchall()}

            cur.execute("SELECT COUNT(*) AS cnt FROM orders")
            db_order_count = int((cur.fetchone() or {}).get("cnt", 0))

            cur.execute(
                "SELECT COUNT(*) AS cnt FROM (SELECT user_id FROM carts GROUP BY user_id HAVING COUNT(*) > 1) dup"
            )
            duplicate_cart_users = int((cur.fetchone() or {}).get("cnt", 0))

            cur.execute(
                """
                SELECT
                  (SELECT COUNT(*) FROM orders
                   WHERE status IN ('CONFIRMED', 'PROCESSING', 'SHIPPING', 'COMPLETED')
                     AND (confirmed_by IS NULL OR confirmed_at IS NULL)) AS missing_confirmed,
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
    stock_diffs: dict[str, Any] = {}
    for fid in ("1", "2", "3", "4", "5", "6"):
        initial_qty = int((baseline_foods.get(fid) or {}).get("stock_quantity", 0))
        current_qty = int(current_foods.get(fid, 0))
        ordered_qty = int(active_ordered.get(fid, 0))
        stock_diffs[fid] = {
            "initial": initial_qty,
            "active_ordered": ordered_qty,
            "current": current_qty,
            "diff": initial_qty - ordered_qty - current_qty,
        }

    k6_orders_201 = int(((http_metrics.get("counters") or {}).get("order_create_201_total")) or 0)

    return {
        "no_negative_stock": {
            "negative_stock_count": negative_stock_count,
        },
        "stock_conservation": {
            "total_abs_diff": sum(abs(item["diff"]) for item in stock_diffs.values()),
            "foods": stock_diffs,
        },
        "orders_match_k6_201": {
            "db_orders_count": db_order_count,
            "k6_order_create_201_total": k6_orders_201,
            "diff": db_order_count - k6_orders_201,
        },
        "unique_cart_per_user": {
            "duplicate_cart_users": duplicate_cart_users,
        },
        "order_lifecycle_integrity": {
            "missing_confirmed": int(lifecycle_row.get("missing_confirmed", 0)),
            "missing_cancelled": int(lifecycle_row.get("missing_cancelled", 0)),
            "orders_without_items": int(lifecycle_row.get("orders_without_items", 0)),
        },
    }


def parse_args(argv: list[str] | None = None):
    parser = build_base_arg_parser(
        description="ByteMe TN1 3-phase raw metrics collector (infra paths/DB/Redis configured via env vars)",
        round_choices=ROUND_CHOICES,
        default_round="v3_retry",
        profile_choices=PROFILE_CHOICES,
        default_profile="full",
        default_output_dir="/kaggle/working/artifacts/tn1",
        round_env="BYTEME_TN1_ROUND",
        profile_env="BYTEME_TN1_PROFILE",
        output_dir_env="TN1_OUTPUT_DIR",
    )
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    args = parse_args(argv)
    cfg = load_runtime_config(
        default_k6_script=str(Path(__file__).resolve().parent / "k6_tn1.js"),
        default_seed_sql="/kaggle/input/byteme-phase-2-benchmark-dataset/seed/tn1-seed.sql",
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

    try:
        # Phase 1: White-box setup & account token preparation.
        if not args.skip_db_reset:
            print(f"[TN1 Phase 1] Resetting DB & Redis for round={args.round} ...")
            setup_warnings.extend(reset_db_and_redis(cfg))
        else:
            print("[TN1 Phase 1] Skipping DB & Redis reset (--skip-db-reset).")

        if not args.skip_db_verify or not args.skip_db_reset:
            baseline_snapshot = capture_db_snapshot(cfg)
            (round_dir / "baseline_state.json").write_text(
                json.dumps(baseline_snapshot, indent=2, ensure_ascii=False),
                encoding="utf-8",
            )

        print("[TN1 Phase 1] Authenticating 58 TN1 accounts ...")
        tokens = authenticate_accounts(args.base_url, cfg["account_password"], TN1_ACCOUNTS, tokens_path)
        admin_token = str(tokens["admin"])

        # Phase 2: Capture pre-run Actuator counters, run k6 + background sampler, capture post-run counters.
        print(f"[TN1 Phase 2] Running k6 profile={args.profile} against {args.base_url} ...")
        pre_actuator = fetch_actuator_snapshot(args.base_url, admin_token, ACTUATOR_METRIC_NAMES)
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
        post_actuator = fetch_actuator_snapshot(args.base_url, admin_token, ACTUATOR_METRIC_NAMES)
        telemetry_summary.update(
            compute_actuator_delta(
                pre_actuator,
                post_actuator,
                extra_counter_names=RETRY_METRIC_NAMES,
                extra_group_key="retry_delta",
            )
        )

        http_metrics = k6_result["http_metrics"]
        k6_returncode = int(k6_result["returncode"])

        # Phase 3: Live SQL checks & DB delta before the database is reset.
        if not args.skip_db_verify:
            print("[TN1 Phase 3] Running 5 live SQL integrity checks ...")
            time.sleep(0.5)
            after_snapshot = capture_db_snapshot(cfg)
            (round_dir / "post_state.json").write_text(
                json.dumps(after_snapshot, indent=2, ensure_ascii=False),
                encoding="utf-8",
            )
            db_delta = compute_db_delta(baseline_snapshot, after_snapshot)
            if http_metrics is not None:
                db_checks = check_db_integrity(cfg, baseline_snapshot, http_metrics)
        else:
            print("[TN1 Phase 3] Skipping live SQL checks (--skip-db-verify).")

        run_result, exit_code = build_run_result(
            experiment_id="TN1",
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
        result_path.write_text(json.dumps(run_result, indent=2, ensure_ascii=False), encoding="utf-8")

        print(
            f"[TN1 Done] round={args.round} profile={args.profile} k6_rc={k6_returncode} "
            f"dropped_iterations={run_result['dropped_iterations']} exit_code={exit_code}"
        )
        print(f"  Artifacts written to: {round_dir}")
        return exit_code
    finally:
        tokens_path.unlink(missing_ok=True)


if __name__ == "__main__":
    sys.exit(main())
