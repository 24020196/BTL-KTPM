"""Shared MySQL & Redis setup, reset, snapshot, and delta helpers for Phase 2 benchmarks."""

from __future__ import annotations

from pathlib import Path
from typing import Any

import pymysql
import redis

INNODB_MONITOR_METRICS = ("lock_deadlocks", "lock_timeouts", "lock_row_lock_time_max")
DEFAULT_FOOD_IDS = (1, 2, 3, 4, 5, 6)


def connect_app_db(cfg: dict[str, Any], autocommit: bool = False, multi_statements: bool = False):
    """Open a MySQL connection as the application benchmark user."""
    client_flag = pymysql.constants.CLIENT.MULTI_STATEMENTS if multi_statements else 0
    return pymysql.connect(
        host=cfg["db_host"],
        port=int(cfg["db_port"]),
        user=cfg["db_user"],
        password=cfg["db_password"],
        database=cfg["db_name"],
        charset="utf8mb4",
        client_flag=client_flag,
        autocommit=autocommit,
    )


def connect_root_socket(cfg: dict[str, Any]):
    """Open a MySQL root connection via Unix socket when available, else None."""
    socket_path = cfg.get("mysql_socket")
    if not socket_path or not Path(socket_path).exists():
        return None
    return pymysql.connect(
        unix_socket=str(socket_path),
        user="root",
        charset="utf8mb4",
        autocommit=True,
    )


def execute_sql_file(cfg: dict[str, Any], sql_path: Path) -> None:
    """Execute a multi-statement SQL file atomically against the configured app database."""
    if not sql_path.exists():
        raise FileNotFoundError(f"SQL file not found: {sql_path}")
    sql_text = sql_path.read_text(encoding="utf-8")
    conn = connect_app_db(cfg, autocommit=False, multi_statements=True)
    try:
        with conn.cursor() as cur:
            cur.execute(sql_text)
            while cur.nextset():
                pass
        conn.commit()
    finally:
        conn.close()


def reset_db_and_redis(
    cfg: dict[str, Any],
    *,
    lock_wait_timeout: int | None = None,
    require_root_socket: bool = False,
    strict_redis: bool = False,
) -> list[str]:
    """Reload schema & seed SQL, optionally adjust lock wait timeout, reset InnoDB monitors, and flush Redis."""
    warnings: list[str] = []
    execute_sql_file(cfg, Path(cfg["schema_sql"]))
    execute_sql_file(cfg, Path(cfg["seed_sql"]))

    conn_root = connect_root_socket(cfg)
    if conn_root is not None:
        try:
            with conn_root.cursor() as cur:
                if lock_wait_timeout is not None:
                    cur.execute("SET GLOBAL innodb_lock_wait_timeout = %s", (int(lock_wait_timeout),))
                for metric_name in INNODB_MONITOR_METRICS:
                    cur.execute("SET GLOBAL innodb_monitor_disable = %s", (metric_name,))
                    cur.execute("SET GLOBAL innodb_monitor_reset = %s", (metric_name,))
                    cur.execute("SET GLOBAL innodb_monitor_enable = %s", (metric_name,))
        finally:
            conn_root.close()
    elif require_root_socket:
        raise FileNotFoundError(f"MySQL root socket not found: {cfg.get('mysql_socket')}")
    else:
        warnings.append("mysql_socket_unavailable_skipped_innodb_monitor_reset")

    try:
        redis.Redis(host=cfg["redis_host"], port=int(cfg["redis_port"]), decode_responses=True).flushall()
    except Exception as exc:
        if strict_redis:
            raise
        warnings.append(f"redis_flush_skipped:{type(exc).__name__}")

    return warnings


def capture_db_snapshot(
    cfg: dict[str, Any],
    food_ids: tuple[int, ...] = DEFAULT_FOOD_IDS,
) -> dict[str, Any]:
    """Capture table counts, stock levels for target foods, and InnoDB row-lock counters."""
    conn = connect_app_db(cfg)
    try:
        with conn.cursor(pymysql.cursors.DictCursor) as cur:
            cur.execute(
                """
                SELECT
                  (SELECT COUNT(*) FROM users) AS total_users,
                  (SELECT COUNT(*) FROM users WHERE role = 'CUSTOMER' AND status = 'ACTIVE') AS active_customers,
                  (SELECT COUNT(*) FROM carts) AS total_carts,
                  (SELECT COUNT(*) FROM cart_items) AS total_cart_items,
                  (SELECT COUNT(*) FROM orders) AS total_orders,
                  (SELECT COUNT(*) FROM order_items) AS total_order_items
                """
            )
            counts = cur.fetchone() or {}

            foods: dict[str, dict[str, Any]] = {}
            if food_ids:
                placeholders = ", ".join(["%s"] * len(food_ids))
                cur.execute(
                    f"SELECT id, stock_quantity, status FROM foods WHERE id IN ({placeholders}) ORDER BY id",
                    tuple(food_ids),
                )
                foods = {
                    str(row["id"]): {"stock_quantity": int(row["stock_quantity"]), "status": row["status"]}
                    for row in cur.fetchall()
                }

            cur.execute("SHOW GLOBAL STATUS LIKE 'Innodb_row_lock%'")
            innodb_row_lock_status = {row["Variable_name"]: row["Value"] for row in cur.fetchall()}
    finally:
        conn.close()

    innodb_metrics: dict[str, Any] | None = None
    query_conn = connect_root_socket(cfg) or connect_app_db(cfg)
    try:
        with query_conn.cursor(pymysql.cursors.DictCursor) as cur:
            cur.execute(
                """
                SELECT NAME, COUNT, STATUS
                FROM information_schema.INNODB_METRICS
                WHERE NAME IN ('lock_deadlocks', 'lock_timeouts', 'lock_row_lock_time_max')
                ORDER BY NAME
                """
            )
            innodb_metrics = {
                row["NAME"]: {"count": int(row["COUNT"]), "status": row["STATUS"]}
                for row in cur.fetchall()
            }
    except Exception:
        innodb_metrics = None
    finally:
        query_conn.close()

    return {
        "counts": counts,
        "foods": foods,
        "innodb_row_lock_status": innodb_row_lock_status,
        "innodb_metrics": innodb_metrics,
    }


def compute_db_delta(before: dict[str, Any] | None, after: dict[str, Any] | None) -> dict[str, Any]:
    """Compute post - pre InnoDB lock contention deltas (preserving max gauges)."""
    if not before or not after:
        return {}
    delta: dict[str, Any] = {}
    before_status = before.get("innodb_row_lock_status") or {}
    after_status = after.get("innodb_row_lock_status") or {}
    for key in ("Innodb_row_lock_waits", "Innodb_row_lock_time", "Innodb_row_lock_time_max"):
        if key in before_status and key in after_status:
            try:
                b_val, a_val = int(before_status[key]), int(after_status[key])
                delta[key] = a_val if key.endswith("_max") else (a_val - b_val)
            except (TypeError, ValueError):
                pass

    b_metrics = before.get("innodb_metrics") or {}
    a_metrics = after.get("innodb_metrics") or {}
    for name in INNODB_MONITOR_METRICS:
        if name in b_metrics and name in a_metrics:
            b_cnt = int(b_metrics[name].get("count", 0))
            a_cnt = int(a_metrics[name].get("count", 0))
            delta[name] = a_cnt if name.endswith("_max") else (a_cnt - b_cnt)
    return delta
