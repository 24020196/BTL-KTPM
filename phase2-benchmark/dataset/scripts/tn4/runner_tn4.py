#!/usr/bin/env python3
"""White-box 3-phase data collector for TN4 (Gatekeeper Edge Isolation, 5 GlobalFilters & Kaggle Parity)."""

from __future__ import annotations

import http.client
import json
import os
import sys
import time
import urllib.parse
from pathlib import Path
from typing import Any

import pymysql
import redis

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
    metric_count_delta,
)

TN4_GAUGE_NAMES = (
    "auth.bcrypt.active",
    "auth.load_shedding.active",
    "jvm.memory.used",
)
TN4_COUNTER_NAMES = (
    "auth.bcrypt.rejected.503",
    "auth.load_shedding.rejected.503",
    "auth.rate_limit.429",
)
TN4_TIMER_NAMES = ("jvm.gc.pause",)
ACTUATOR_METRIC_NAMES = (*TN4_GAUGE_NAMES, *TN4_COUNTER_NAMES, *TN4_TIMER_NAMES, *CORE_ACTUATOR_METRICS)

EXTRA_PEAK_METRICS = (
    ("peak_auth_bcrypt_active", "auth.bcrypt.active"),
    ("peak_auth_load_shedding_active", "auth.load_shedding.active"),
    ("peak_jvm_memory_used_bytes", "jvm.memory.used"),
)

MENU_CACHE_TAGGED_SPECS: dict[str, tuple[str, dict[str, str]]] = {
    "meta_list_hit": ("byteme.menu.cache", {"kind": "meta_list", "result": "hit"}),
    "meta_list_miss": ("byteme.menu.cache", {"kind": "meta_list", "result": "miss"}),
    "meta_detail_hit": ("byteme.menu.cache", {"kind": "meta_detail", "result": "hit"}),
    "meta_detail_miss": ("byteme.menu.cache", {"kind": "meta_detail", "result": "miss"}),
    "stock_all_hit": ("byteme.menu.cache", {"kind": "stock_all", "result": "hit"}),
    "stock_all_miss": ("byteme.menu.cache", {"kind": "stock_all", "result": "miss"}),
    "stock_one_hit": ("byteme.menu.cache", {"kind": "stock_one", "result": "hit"}),
    "stock_one_miss": ("byteme.menu.cache", {"kind": "stock_one", "result": "miss"}),
}

ROUND_CHOICES = ("base", "v1_gateway", "v2_filters", "v3_parity")
PROFILE_CHOICES = ("full", "smoke")
ORDER_FOOD_IDS = (1, 2, 3, 5, 6)


def build_accounts_spec(profile: str) -> dict[str, str | list[str]]:
    customer_count = 5 if profile == "smoke" else 55
    return {
        "admin": "admin@byteme.example",
        "employee": "huong.employee@byteme.example",
        "customers": [f"tn4.customer{idx:02d}@byteme.example" for idx in range(1, customer_count + 1)],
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


def inspect_redis_edge_rl_keys(cfg: dict[str, Any]) -> dict[str, Any]:
    """Inspect remaining byteme:rl:* keys (edge + backend) and confirm finite TTL on every key."""
    try:
        client = redis.Redis(
            host=cfg["redis_host"],
            port=int(cfg["redis_port"]),
            socket_connect_timeout=1.0,
            socket_timeout=1.0,
            decode_responses=True,
        )
        keys = list(client.scan_iter(match="byteme:rl:*", count=500))
        edge_ip_keys = sum(1 for k in keys if k.startswith("byteme:rl:ip:edge-"))
        backend_ip_keys = sum(1 for k in keys if k.startswith("byteme:rl:ip:") and not k.startswith("byteme:rl:ip:edge-"))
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
            "edge_ip_keys": edge_ip_keys,
            "backend_ip_keys": backend_ip_keys,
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


def run_post_round_edge_probes(base_url: str, customer_token: str) -> dict[str, Any]:
    """Run deterministic post-round Transfer-Encoding: chunked >1MB and header sanitization probes."""
    parsed = urllib.parse.urlparse(base_url.rstrip("/"))
    host = parsed.hostname or "127.0.0.1"
    port = parsed.port or (443 if parsed.scheme == "https" else 80)
    conn_cls = http.client.HTTPSConnection if parsed.scheme == "https" else http.client.HTTPConnection

    # Probe 1: genuine HTTP/1.1 Transfer-Encoding: chunked > 1 MB payload (k6 always sets Content-Length).
    chunked_result: dict[str, Any]
    conn = conn_cls(host, port, timeout=10.0)
    try:
        prefix = b'{"orderType":"DINE_IN","tableNumber":"T01","paymentMethod":"CASH","note":"'
        fill_chunk = b"A" * 65536
        suffix = b'"}'
        conn.putrequest("POST", "/api/orders")
        conn.putheader("Host", parsed.netloc or f"{host}:{port}")
        conn.putheader("Authorization", f"Bearer {customer_token}")
        conn.putheader("Content-Type", "application/json")
        conn.putheader("Transfer-Encoding", "chunked")
        conn.endheaders()

        def _send_chunk(data: bytes) -> None:
            if data:
                conn.send(f"{len(data):X}\r\n".encode("ascii") + data + b"\r\n")

        _send_chunk(prefix)
        for _ in range(18):  # 18 * 64 KiB = 1.125 MiB > 1 MB max-body-bytes
            _send_chunk(fill_chunk)
        _send_chunk(suffix)
        conn.send(b"0\r\n\r\n")

        resp = conn.getresponse()
        raw_body = resp.read().decode("utf-8", errors="replace")
        body_code = None
        try:
            body_code = json.loads(raw_body).get("code")
        except Exception:
            pass
        chunked_result = {
            "status": resp.status,
            "code": body_code,
            "cache_control": resp.getheader("Cache-Control"),
        }
    except Exception as exc:
        chunked_result = {"status": None, "code": None, "error": type(exc).__name__}
    finally:
        conn.close()

    # Probe 2: header sanitization + fresh X-Correlation-Id replacement.
    sanitization_result: dict[str, Any]
    conn2 = conn_cls(host, port, timeout=5.0)
    try:
        conn2.request(
            "GET",
            "/api/foods",
            headers={
                "X-Correlation-Id": "spoofed-corr-id-tn4",
                "X-Gateway-Signature": "0" * 64,
                "X-Gateway-Timestamp": "1700000000",
                "X-Real-Client-Ip": "198.51.100.42",
                "X-Forwarded-For": "203.0.113.99",
                "Forwarded": "for=203.0.113.99;proto=https",
            },
        )
        resp2 = conn2.getresponse()
        resp2.read()
        corr_id = resp2.getheader("X-Correlation-Id")
        sanitization_result = {
            "status": resp2.status,
            "correlation_id_present": bool(corr_id and corr_id.strip()),
            "correlation_id_replaced": bool(corr_id and corr_id.strip() and corr_id.strip() != "spoofed-corr-id-tn4"),
        }
    except Exception as exc:
        sanitization_result = {"status": None, "error": type(exc).__name__}
    finally:
        conn2.close()

    return {
        "chunked_413_probe": chunked_result,
        "header_sanitization_probe": sanitization_result,
    }


def check_db_and_redis_integrity(
    cfg: dict[str, Any],
    baseline_snapshot: dict[str, Any],
    after_snapshot: dict[str, Any],
    http_metrics: dict[str, Any],
) -> dict[str, Any]:
    """Run TN4 live SQL stock conservation, order/user reconciliation, and Redis TTL checks."""
    conn = connect_app_db(cfg)
    try:
        with conn.cursor(pymysql.cursors.DictCursor) as cur:
            cur.execute("SELECT COUNT(*) AS cnt FROM foods WHERE stock_quantity < 0")
            negative_stock_count = int((cur.fetchone() or {}).get("cnt", 0))

            cur.execute("SELECT COUNT(*) AS cnt FROM orders")
            db_order_count = int((cur.fetchone() or {}).get("cnt", 0))

            cur.execute("SELECT COUNT(*) AS cnt FROM users")
            post_users = int((cur.fetchone() or {}).get("cnt", 0))

            cur.execute(
                """
                SELECT oi.food_id, COALESCE(SUM(oi.quantity), 0) AS active_ordered_qty
                FROM order_items oi
                JOIN orders o ON o.id = oi.order_id
                WHERE o.status <> 'CANCELLED'
                GROUP BY oi.food_id
                ORDER BY oi.food_id
                """
            )
            ordered_by_food = {int(row["food_id"]): int(row["active_ordered_qty"]) for row in cur.fetchall()}
    finally:
        conn.close()

    before_foods = baseline_snapshot.get("foods") or {}
    after_foods = after_snapshot.get("foods") or {}
    per_food_diff: dict[str, int] = {}
    total_abs_stock_diff = 0
    for fid in ORDER_FOOD_IDS:
        key = str(fid)
        initial_stock = int((before_foods.get(key) or {}).get("stock_quantity") or 0)
        current_stock = int((after_foods.get(key) or {}).get("stock_quantity") or 0)
        ordered_qty = ordered_by_food.get(fid, 0)
        diff = initial_stock - ordered_qty - current_stock
        per_food_diff[key] = diff
        total_abs_stock_diff += abs(diff)

    food4_stock = int((after_foods.get("4") or {}).get("stock_quantity") or 0)
    counters = http_metrics.get("counters") or {}
    k6_orders_201 = int(counters.get("order_create_201_total") or 0)
    k6_register_201 = int(counters.get("auth_register_201_total") or 0)
    baseline_users = int(((baseline_snapshot.get("counts") or {}).get("total_users")) or 0)
    new_registered_users = post_users - baseline_users

    return {
        "negative_stock_count": negative_stock_count,
        "stock_conservation": {
            "total_abs_diff": total_abs_stock_diff,
            "per_food_diff": per_food_diff,
            "isolated_food4_stock": food4_stock,
        },
        "orders_match_k6_201": {
            "db_orders_count": db_order_count,
            "k6_order_create_201_total": k6_orders_201,
            "diff": db_order_count - k6_orders_201,
        },
        "registered_users_integrity": {
            "baseline_users": baseline_users,
            "post_users": post_users,
            "new_registered_users": new_registered_users,
            "k6_auth_register_201_total": k6_register_201,
            "diff": new_registered_users - k6_register_201,
        },
        "redis_edge_rl_keys": inspect_redis_edge_rl_keys(cfg),
    }


def parse_args(argv: list[str] | None = None):
    parser = build_base_arg_parser(
        description="ByteMe TN4 3-phase raw metrics collector (Gatekeeper Edge & Kaggle Parity)",
        round_choices=ROUND_CHOICES,
        default_round="v3_parity",
        profile_choices=PROFILE_CHOICES,
        default_profile="full",
        default_output_dir="/kaggle/working/artifacts/tn4",
        round_env="BYTEME_TN4_ROUND",
        profile_env="BYTEME_TN4_PROFILE",
        output_dir_env="TN4_OUTPUT_DIR",
    )
    parser.add_argument(
        "--internal-backend-url",
        default=os.getenv("INTERNAL_BACKEND_URL", ""),
        help="Direct backend URL for bypass probe (e.g. http://127.0.0.1:8081); defaults to --base-url",
    )
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    args = parse_args(argv)
    cfg = load_runtime_config(
        default_k6_script=str(Path(__file__).resolve().parent / "k6_tn4.js"),
        default_seed_sql="/kaggle/input/byteme-phase-2-benchmark-dataset/seed/tn4-seed.sql",
    )
    internal_backend_url = (args.internal_backend_url or args.base_url).rstrip("/")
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
            print(f"[TN4 Phase 1] Resetting DB & Redis for round={args.round} ...")
            setup_warnings.extend(reset_db_and_redis(cfg))
        else:
            print("[TN4 Phase 1] Skipping DB & Redis reset (--skip-db-reset).")

        if not args.skip_db_verify or not args.skip_db_reset:
            baseline_snapshot = capture_db_snapshot(cfg)
            (round_dir / "baseline_state.json").write_text(
                json.dumps(baseline_snapshot, indent=2, ensure_ascii=False),
                encoding="utf-8",
            )

        accounts_spec = build_accounts_spec(args.profile)
        total_accounts = 2 + len(accounts_spec["customers"])
        print(f"[TN4 Phase 1] Authenticating {total_accounts} TN4 setup accounts ...")
        tokens = authenticate_accounts(args.base_url, cfg["account_password"], accounts_spec, tokens_path)
        admin_token = str(tokens["admin"])
        first_customer_token = str(tokens["customers"][0])

        if not args.skip_db_reset:
            rl_warn = clear_redis_rate_limit_keys(cfg)
            if rl_warn:
                setup_warnings.append(rl_warn)

        # Phase 2: Capture pre-run Actuator snapshots, run k6 + TelemetrySampler, capture post-run snapshots.
        print(
            f"[TN4 Phase 2] Running k6 profile={args.profile} against {args.base_url} "
            f"(bypass probe -> {internal_backend_url}) ..."
        )
        pre_actuator = fetch_actuator_snapshot(args.base_url, admin_token, ACTUATOR_METRIC_NAMES)
        pre_cache_tagged = fetch_tagged_counters(args.base_url, admin_token, MENU_CACHE_TAGGED_SPECS)

        sampler = TelemetrySampler(
            args.base_url,
            admin_token,
            round_dir,
            metric_names=ACTUATOR_METRIC_NAMES,
            extra_peak_metrics=EXTRA_PEAK_METRICS,
        )
        sampler.start()
        try:
            k6_result = run_k6(
                k6_bin=cfg["k6_bin"],
                k6_script=cfg["k6_script"],
                env_vars={
                    "BASE_URL": args.base_url.rstrip("/"),
                    "INTERNAL_BACKEND_URL": internal_backend_url,
                    "PROFILE": args.profile,
                    "ROUND": args.round,
                    "TOKENS_FILE": str(tokens_path.resolve()),
                    "SUMMARY_PATH": str(summary_path.resolve()),
                    "ACCOUNT_PASSWORD": cfg["account_password"],
                },
                summary_path=summary_path,
                round_dir=round_dir,
            )
        finally:
            telemetry_summary = sampler.stop()

        time.sleep(0.5)
        post_actuator = fetch_actuator_snapshot(args.base_url, admin_token, ACTUATOR_METRIC_NAMES)
        post_cache_tagged = fetch_tagged_counters(args.base_url, admin_token, MENU_CACHE_TAGGED_SPECS)

        telemetry_summary.update(
            compute_actuator_delta(
                pre_actuator,
                post_actuator,
                extra_counter_names=TN4_COUNTER_NAMES,
                extra_group_key="auth_delta",
            )
        )
        telemetry_summary["menu_cache_by_tag_delta"] = compute_tagged_delta(pre_cache_tagged, post_cache_tagged)
        telemetry_summary["jvm_gc_pause_count_delta"] = metric_count_delta(pre_actuator, post_actuator, "jvm.gc.pause")
        telemetry_summary["post_jvm_memory_used_bytes"] = extract_gauge_value(post_actuator, "jvm.memory.used")
        telemetry_summary["internal_backend_url"] = internal_backend_url

        # Run deterministic post-round edge probes after post_actuator capture so http.server.requests delta stays pure.
        telemetry_summary["edge_probes"] = run_post_round_edge_probes(args.base_url, first_customer_token)

        http_metrics = k6_result["http_metrics"]
        k6_returncode = int(k6_result["returncode"])

        # Phase 3: Live SQL stock conservation, order/user reconciliation, and Redis TTL checks.
        if not args.skip_db_verify:
            print("[TN4 Phase 3] Running live SQL & Redis TTL checks ...")
            after_snapshot = capture_db_snapshot(cfg)
            (round_dir / "post_state.json").write_text(
                json.dumps(after_snapshot, indent=2, ensure_ascii=False),
                encoding="utf-8",
            )
            db_delta = compute_db_delta(baseline_snapshot, after_snapshot)
            if http_metrics is not None:
                db_checks = check_db_and_redis_integrity(
                    cfg, baseline_snapshot, after_snapshot, http_metrics
                )
        else:
            print("[TN4 Phase 3] Skipping live SQL/Redis checks (--skip-db-verify).")

        run_result, exit_code = build_run_result(
            experiment_id="TN4",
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
            f"[TN4 Done] round={args.round} profile={args.profile} k6_rc={k6_returncode} "
            f"dropped_iterations={run_result['dropped_iterations']} exit_code={exit_code}"
        )
        print(f"  Artifacts written to: {round_dir}")
        return exit_code
    finally:
        tokens_path.unlink(missing_ok=True)


if __name__ == "__main__":
    sys.exit(main())
