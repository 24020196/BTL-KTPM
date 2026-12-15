"""Shared runtime config, CLI arg parser, k6 process execution, and run_result builder."""

from __future__ import annotations

import argparse
import json
import os
import subprocess
from datetime import datetime, timezone
from pathlib import Path
from typing import Any


def load_runtime_config(*, default_k6_script: str, default_seed_sql: str) -> dict[str, Any]:
    """Load infrastructure settings from environment variables with Kaggle defaults."""
    return {
        "k6_bin": os.getenv("K6_BIN", "/kaggle/working/bin/k6"),
        "k6_script": os.getenv("K6_SCRIPT", default_k6_script),
        "schema_sql": os.getenv("SCHEMA_SQL", "/kaggle/input/byteme-phase-2-benchmark-dataset/seed/schema.sql"),
        "seed_sql": os.getenv("SEED_SQL", default_seed_sql),
        "db_host": os.getenv("DB_HOST", "127.0.0.1"),
        "db_port": int(os.getenv("DB_PORT", "3306")),
        "db_name": os.getenv("DB_NAME", "starter"),
        "db_user": os.getenv("DB_USER", "starter"),
        "db_password": os.getenv("DB_PASSWORD") or os.getenv("BYTEME_DB_PASSWORD", "benchmark-local-only"),
        "mysql_socket": os.getenv("MYSQL_SOCKET", "/tmp/byteme-p2-mysql.sock"),
        "redis_host": os.getenv("REDIS_HOST", "127.0.0.1"),
        "redis_port": int(os.getenv("REDIS_PORT", "6379")),
        "account_password": os.getenv("ACCOUNT_PASSWORD", "ByteMeDemo!2026"),
    }


def resolve_round_output_dir(base_output_dir: Path, round_name: str) -> Path:
    """Avoid nested <round>/<round> folders when --output-dir already targets the round directory."""
    return base_output_dir if base_output_dir.name == round_name else base_output_dir / round_name


def build_base_arg_parser(
    *,
    description: str,
    round_choices: tuple[str, ...],
    default_round: str,
    profile_choices: tuple[str, ...],
    default_profile: str,
    default_output_dir: str,
    round_env: str,
    profile_env: str,
    output_dir_env: str,
) -> argparse.ArgumentParser:
    """Create the shared 6-flag CLI parser with os.getenv fallbacks."""
    parser = argparse.ArgumentParser(description=description)
    parser.add_argument("--base-url", default=os.getenv("BASE_URL", "http://127.0.0.1:8080"), help="Target SUT URL")
    parser.add_argument("--round", choices=round_choices, default=os.getenv(round_env, default_round), help="Experiment round label")
    parser.add_argument("--profile", choices=profile_choices, default=os.getenv(profile_env, default_profile), help="k6 load profile")
    parser.add_argument("--output-dir", default=os.getenv(output_dir_env, default_output_dir), help="Artifact output directory")
    parser.add_argument("--skip-db-reset", action="store_true", help="Skip Phase 1 SQL schema/seed reset and Redis flush")
    parser.add_argument("--skip-db-verify", action="store_true", help="Skip Phase 3 live SQL integrity checks")
    return parser


def run_k6(
    *,
    k6_bin: str | Path,
    k6_script: str | Path,
    env_vars: dict[str, str],
    summary_path: Path,
    round_dir: Path,
) -> dict[str, Any]:
    """Execute k6 subprocess, capture stdout/stderr logs, and parse the summary JSON file."""
    env = os.environ.copy()
    env.update(env_vars)
    proc = subprocess.run([str(k6_bin), "run", str(k6_script)], env=env, text=True, capture_output=True)

    (round_dir / "k6_stdout.log").write_text(proc.stdout or "", encoding="utf-8")
    (round_dir / "k6_stderr.log").write_text(proc.stderr or "", encoding="utf-8")

    http_metrics: dict[str, Any] | None = None
    if summary_path.exists():
        try:
            http_metrics = json.loads(summary_path.read_text(encoding="utf-8"))
        except Exception:
            http_metrics = None

    return {"returncode": proc.returncode, "http_metrics": http_metrics}


def build_run_result(
    *,
    experiment_id: str,
    round_name: str,
    profile: str,
    base_url: str,
    k6_returncode: int,
    http_metrics: dict[str, Any] | None,
    db_checks: dict[str, Any] | None,
    db_delta: dict[str, Any] | None,
    telemetry_summary: dict[str, Any] | None,
    setup_warnings: list[str] | None = None,
) -> tuple[dict[str, Any], int]:
    """Assemble the pure raw-metrics run_result payload and runtime exit code (0 iff collection completed)."""
    dropped_iterations = int((http_metrics or {}).get("dropped_iterations", 0)) if http_metrics is not None else None
    exit_code = 0 if (k6_returncode == 0 and http_metrics is not None) else 1

    result = {
        "experiment_id": experiment_id,
        "round": round_name,
        "profile": profile,
        "base_url": base_url,
        "timestamp_utc": datetime.now(timezone.utc).isoformat(),
        "k6_returncode": k6_returncode,
        "dropped_iterations": dropped_iterations,
        "http_metrics": http_metrics,
        "db_checks": db_checks,
        "db_delta": db_delta or {},
        "telemetry_summary": telemetry_summary or {},
        "setup_warnings": setup_warnings or [],
    }
    return result, exit_code
