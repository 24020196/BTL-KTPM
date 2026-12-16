#!/usr/bin/env python3
"""White-box 3-phase data collector for TN3 (Auth Resilience: Bulkhead & Rate Limiting on locked DB base)."""

from __future__ import annotations

import json
import os
import socket
import sys
import time
from pathlib import Path
from typing import Any

import pymysql
import redis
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
    compute_tagged_delta,
    fetch_actuator_snapshot,
    fetch_tagged_counters,
)

AUTH_GAUGE_NAMES = (
    "auth.bcrypt.active",
)
AUTH_COUNTER_NAMES = (
    "auth.bcrypt.rejected.503",
    "auth.rate_limit.429",
)
ACTUATOR_METRIC_NAMES = (*AUTH_GAUGE_NAMES, *AUTH_COUNTER_NAMES, *CORE_ACTUATOR_METRICS)

EXTRA_PEAK_METRICS = (
    ("peak_auth_bcrypt_active", "auth.bcrypt.active"),
)

AUTH_RATE_LIMIT_TAGGED_SPECS: dict[str, tuple[str, dict[str, str]]] = {
    "login_ip": ("auth.rate_limit.429", {"route": "login", "dimension": "ip"}),
    "login_email": ("auth.rate_limit.429", {"route": "login", "dimension": "email"}),
    "register_ip": ("auth.rate_limit.429", {"route": "register", "dimension": "ip"}),
}

ROUND_CHOICES = ("base", "v1_bulkhead", "v2_ratelimit")
PROFILE_CHOICES = ("full", "smoke")


def build_accounts_spec(profile: str) -> dict[str, str | list[str]]:
    customer_count = 5 if profile == "smoke" else 15
    return {
        "admin": "admin@byteme.example",
        "customers": [f"tn3.customer{idx:02d}@byteme.example" for idx in range(1, customer_count + 1)],
    }


def clear_redis_rate_limit_keys(cfg: dict[str, Any]) -> str | None:
    """Clear byteme:rl:* keys after pre-auth so setup logins do not consume round quota."""
    try:
        client = redis.Redis(
            host=cfg["redis_host"],
            port=int(cfg["redis_port"]),
            socket_connect_timeout=1.0,
            socket_timeout=1.0,
            decode_responses=True,
        )
        keys = list(client.scan_iter(match="byteme:rl:*", count=200))
        if keys:
            client.delete(*keys)
        return None
    except Exception as exc:
        return f"redis_rl_clear_skipped:{type(exc).__name__}"


def inspect_redis_rate_limit_keys(cfg: dict[str, Any]) -> dict[str, Any]:
    """Inspect remaining byteme:rl:* keys and verify every key carries a finite TTL."""
    try:
        client = redis.Redis(
            host=cfg["redis_host"],
            port=int(cfg["redis_port"]),
            socket_connect_timeout=1.0,
            socket_timeout=1.0,
            decode_responses=True,
        )
        keys = list(client.scan_iter(match="byteme:rl:*", count=500))
        ip_keys = sum(1 for k in keys if k.startswith("byteme:rl:ip:"))
        email_keys = sum(1 for k in keys if k.startswith("byteme:rl:email:"))
        keys_without_ttl = 0
        if keys:
            pipe = client.pipeline(transaction=False)
            for key in keys:
                pipe.ttl(key)
            for ttl_val in pipe.execute():
                if ttl_val == -1:
                    keys_without_ttl += 1
        return {
            "available": True,
            "total_keys": len(keys),
            "ip_keys": ip_keys,
            "email_keys": email_keys,
            "keys_without_ttl": keys_without_ttl,
        }
    except Exception as exc:
        return {
            "available": False,
            "error": type(exc).__name__,
        }


def extract_gauge_value(snapshot: dict[str, Any] | None, metric_name: str) -> float | None:
    val = ((snapshot or {}).get(metric_name) or {}).get("VALUE")
    return float(val) if val is not None else None


def probe_loopback_bind(probe_ips: tuple[str, ...] = ("127.0.1.1", "127.0.2.1")) -> tuple[bool, str | None]:
    """Check whether Linux loopback aliases can be bound as source IPs for k6."""
    if not sys.platform.startswith("linux"):
        return False, "non_linux_platform"
    for ip in probe_ips:
        sock = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        try:
            sock.bind((ip, 0))
        except OSError as exc:
            return False, f"bind_failed:{ip}:{exc.errno}"
        finally:
            sock.close()
    return True, None


def build_tn3_local_ips(profile: str, mode: str) -> tuple[str | None, dict[str, Any]]:
    """Build a deterministic 80/20 (legit/attacker) K6_LOCAL_IPS pool across TN3 VUs."""
    vu_count = 5 if profile == "smoke" else 200
    attacker_ip = "127.0.2.1"
    if mode != "auto":
        return None, {
            "enabled": False,
            "mode": mode,
            "reason": "disabled_by_flag",
            "pool_size": 0,
            "legit_ip_count": 0,
            "attacker_ip": None,
        }
    ok, err = probe_loopback_bind()
    if not ok:
        return None, {
            "enabled": False,
            "mode": mode,
            "reason": err,
            "pool_size": 0,
            "legit_ip_count": 0,
            "attacker_ip": None,
        }
    pool: list[str] = []
    legit_idx = 0
    for vu in range(1, vu_count + 1):
        if vu % 5 == 0:
            pool.append(attacker_ip)
        else:
            legit_idx += 1
            pool.append(f"127.0.1.{legit_idx}")
    return ",".join(pool), {
        "enabled": True,
        "mode": mode,
        "reason": "ok",
        "pool_size": len(pool),
        "legit_ip_count": legit_idx,
        "attacker_vu_slots": vu_count - legit_idx,
        "attacker_ip": attacker_ip,
    }


def check_db_and_redis_integrity(
    cfg: dict[str, Any],
    baseline_snapshot: dict[str, Any],
    after_snapshot: dict[str, Any],
    http_metrics: dict[str, Any],
    post_actuator: dict[str, Any],
) -> dict[str, Any]:
    """Run TN3 live SQL (including stock conservation), permit-leak, menu-isolation, and Redis TTL checks."""
    conn = connect_app_db(cfg)
    try:
        with conn.cursor(pymysql.cursors.DictCursor) as cur:
            cur.execute("SELECT COUNT(*) AS cnt FROM users")
            post_users = int((cur.fetchone() or {}).get("cnt", 0))
            cur.execute("SELECT COUNT(*) AS cnt FROM orders")
            db_order_count = int((cur.fetchone() or {}).get("cnt", 0))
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
    finally:
        conn.close()

    baseline_users = int(((baseline_snapshot.get("counts") or {}).get("total_users")) or 0)
    new_registered_users = post_users - baseline_users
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

    counters = http_metrics.get("counters") or {}
    k6_register_201 = int(counters.get("auth_register_201_total") or 0)
    k6_orders_201 = int(counters.get("order_create_201_total") or 0)

    return {
        "registered_users_integrity": {
            "baseline_users": baseline_users,
            "post_users": post_users,
            "new_registered_users": new_registered_users,
            "k6_auth_register_201_total": k6_register_201,
            "diff": new_registered_users - k6_register_201,
        },
        "orders_match_k6_201": {
            "db_orders_count": db_order_count,
            "k6_order_create_201_total": k6_orders_201,
            "diff": db_order_count - k6_orders_201,
        },
        "no_negative_stock": {
            "negative_stock_count": negative_stock_count,
        },
        "stock_conservation": {
            "total_abs_diff": sum(abs(item["diff"]) for item in stock_diffs.values()),
            "foods": stock_diffs,
        },
        "permit_leak_check": {
            "post_auth_bcrypt_active": extract_gauge_value(post_actuator, "auth.bcrypt.active"),
        },
        "menu_isolation_check": {
            "foods_503_leak_total": int(counters.get("foods_503_leak_total") or 0),
            "orders_503_leak_total": int(counters.get("orders_503_leak_total") or 0),
        },
        "redis_rate_limit_keys": inspect_redis_rate_limit_keys(cfg),
    }


def run_redis_fallback_probe(base_url: str, cfg: dict[str, Any]) -> dict[str, Any]:
    """Optional standalone probe (outside benchmark round) checking auth rate-limit availability when Redis is down."""
    redis_reachable = False
    try:
        client = redis.Redis(
            host=cfg["redis_host"],
            port=int(cfg["redis_port"]),
            socket_connect_timeout=1.0,
            socket_timeout=1.0,
        )
        redis_reachable = bool(client.ping())
    except Exception:
        redis_reachable = False

    base = base_url.rstrip("/")
    statuses: dict[str, int] = {}
    with requests.Session() as session:
        for idx in range(35):
            resp = session.post(
                f"{base}/api/auth/register",
                json={
                    "fullName": f"Fallback Probe {idx}",
                    "email": f"tn3.fallback.{idx}@byteme.example",
                    "phone": f"097{idx:07d}",
                    "password": cfg["account_password"],
                    "confirmPassword": cfg["account_password"],
                },
                timeout=5.0,
            )
            key = str(resp.status_code)
            statuses[key] = statuses.get(key, 0) + 1
    return {
        "redis_reachable_during_probe": redis_reachable,
        "register_probe_requests": 35,
        "status_counts": statuses,
    }


def parse_args(argv: list[str] | None = None):
    parser = build_base_arg_parser(
        description="ByteMe TN3 3-phase raw metrics collector (Auth Resilience: Bulkhead & Rate Limiting)",
        round_choices=ROUND_CHOICES,
        default_round="v2_ratelimit",
        profile_choices=PROFILE_CHOICES,
        default_profile="full",
        default_output_dir="/kaggle/working/artifacts/tn3",
        round_env="BYTEME_TN3_ROUND",
        profile_env="BYTEME_TN3_PROFILE",
        output_dir_env="TN3_OUTPUT_DIR",
    )
    parser.add_argument(
        "--verify-redis-fallback",
        action="store_true",
        help="Run standalone post-round /api/auth/register probe (intended when Redis is manually stopped)",
    )
    parser.add_argument(
        "--local-ips-mode",
        choices=("auto", "off"),
        default=os.getenv("TN3_LOCAL_IPS_MODE", "auto"),
        help="Assign multi-loopback K6_LOCAL_IPS on Linux (80% legit IPs / 20% attacker IP) or disable",
    )
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    args = parse_args(argv)
    cfg = load_runtime_config(
        default_k6_script=str(Path(__file__).resolve().parent / "k6_tn3.js"),
        default_seed_sql="/kaggle/input/byteme-phase-2-benchmark-dataset/seed/tn3-seed.sql",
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
            print(f"[TN3 Phase 1] Resetting DB & Redis for round={args.round} ...")
            setup_warnings.extend(reset_db_and_redis(cfg))
        else:
            print("[TN3 Phase 1] Skipping DB & Redis reset (--skip-db-reset).")

        if not args.skip_db_verify or not args.skip_db_reset:
            baseline_snapshot = capture_db_snapshot(cfg)
            (round_dir / "baseline_state.json").write_text(
                json.dumps(baseline_snapshot, indent=2, ensure_ascii=False),
                encoding="utf-8",
            )

        accounts_spec = build_accounts_spec(args.profile)
        total_accounts = 1 + len(accounts_spec["customers"])
        print(f"[TN3 Phase 1] Authenticating {total_accounts} TN3 setup accounts ...")
        tokens = authenticate_accounts(args.base_url, cfg["account_password"], accounts_spec, tokens_path)
        admin_token = str(tokens["admin"])

        if not args.skip_db_reset:
            rl_warn = clear_redis_rate_limit_keys(cfg)
            if rl_warn:
                setup_warnings.append(rl_warn)

        # Phase 2: Capture pre-run Actuator snapshots, run k6 + background TelemetrySampler, capture post-run snapshots.
        print(f"[TN3 Phase 2] Running k6 profile={args.profile} against {args.base_url} ...")
        k6_local_ips, local_ips_meta = build_tn3_local_ips(args.profile, args.local_ips_mode)
        print(f"[TN3 Phase 2] localIPs config: {json.dumps(local_ips_meta, ensure_ascii=False)}")
        pre_actuator = fetch_actuator_snapshot(args.base_url, admin_token, ACTUATOR_METRIC_NAMES)
        pre_tagged_rl = fetch_tagged_counters(args.base_url, admin_token, AUTH_RATE_LIMIT_TAGGED_SPECS)

        sampler = TelemetrySampler(
            args.base_url,
            admin_token,
            round_dir,
            metric_names=ACTUATOR_METRIC_NAMES,
            extra_peak_metrics=EXTRA_PEAK_METRICS,
        )
        sampler.start()
        try:
            k6_env_vars = {
                "BASE_URL": args.base_url.rstrip("/"),
                "PROFILE": args.profile,
                "ROUND": args.round,
                "TOKENS_FILE": str(tokens_path.resolve()),
                "SUMMARY_PATH": str(summary_path.resolve()),
                "ACCOUNT_PASSWORD": cfg["account_password"],
                "LOCAL_IPS_ENABLED": "true" if k6_local_ips else "false",
            }
            if k6_local_ips:
                k6_env_vars["K6_LOCAL_IPS"] = k6_local_ips
            k6_result = run_k6(
                k6_bin=cfg["k6_bin"],
                k6_script=cfg["k6_script"],
                env_vars=k6_env_vars,
                summary_path=summary_path,
                round_dir=round_dir,
            )
        finally:
            telemetry_summary = sampler.stop()

        telemetry_summary["local_ips_config"] = local_ips_meta

        time.sleep(0.5)
        post_actuator = fetch_actuator_snapshot(args.base_url, admin_token, ACTUATOR_METRIC_NAMES)
        post_tagged_rl = fetch_tagged_counters(args.base_url, admin_token, AUTH_RATE_LIMIT_TAGGED_SPECS)

        telemetry_summary.update(
            compute_actuator_delta(
                pre_actuator,
                post_actuator,
                extra_counter_names=AUTH_COUNTER_NAMES,
                extra_group_key="auth_delta",
            )
        )
        telemetry_summary["auth_rate_limit_429_by_tag_delta"] = compute_tagged_delta(pre_tagged_rl, post_tagged_rl)
        telemetry_summary["post_active_permits"] = {
            "auth.bcrypt.active": extract_gauge_value(post_actuator, "auth.bcrypt.active"),
        }

        http_metrics = k6_result["http_metrics"]
        k6_returncode = int(k6_result["returncode"])

        # Phase 3: Live SQL, permit-leak & Redis TTL checks before DB reset.
        if not args.skip_db_verify:
            print("[TN3 Phase 3] Running live SQL, permit-leak & Redis TTL checks ...")
            after_snapshot = capture_db_snapshot(cfg)
            (round_dir / "post_state.json").write_text(
                json.dumps(after_snapshot, indent=2, ensure_ascii=False),
                encoding="utf-8",
            )
            db_delta = compute_db_delta(baseline_snapshot, after_snapshot)
            if http_metrics is not None:
                db_checks = check_db_and_redis_integrity(
                    cfg, baseline_snapshot, after_snapshot, http_metrics, post_actuator
                )
        else:
            print("[TN3 Phase 3] Skipping live SQL/Redis checks (--skip-db-verify).")

        if args.verify_redis_fallback:
            print("[TN3 Extra] Running standalone Redis fallback probe (--verify-redis-fallback) ...")
            telemetry_summary["redis_fallback_probe"] = run_redis_fallback_probe(args.base_url, cfg)

        run_result, exit_code = build_run_result(
            experiment_id="TN3",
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
            f"[TN3 Done] round={args.round} profile={args.profile} k6_rc={k6_returncode} "
            f"dropped_iterations={run_result['dropped_iterations']} exit_code={exit_code}"
        )
        print(f"  Artifacts written to: {round_dir}")
        return exit_code
    finally:
        tokens_path.unlink(missing_ok=True)


if __name__ == "__main__":
    sys.exit(main())
