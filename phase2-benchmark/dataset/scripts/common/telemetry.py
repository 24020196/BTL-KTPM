"""Shared Actuator polling, counter delta, and raw OS log capture helpers."""

from __future__ import annotations

import json
import shutil
import subprocess
import threading
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

import requests

CORE_ACTUATOR_METRICS = (
    "hikaricp.connections.active",
    "hikaricp.connections.pending",
    "hikaricp.connections.acquire",
    "tomcat.threads.busy",
    "http.server.requests",
)

OS_LOG_PROBES = (
    ("vmstat", ["vmstat", "1"], "os_vmstat.log"),
    ("pidstat", ["pidstat", "-u", "-r", "1"], "os_pidstat.log"),
)


def fetch_actuator_snapshot(
    base_url: str,
    admin_token: str,
    metric_names: tuple[str, ...] = CORE_ACTUATOR_METRICS,
) -> dict[str, Any]:
    """Read current Micrometer measurements from /actuator/metrics/<name> safely."""
    base = base_url.rstrip("/")
    headers = {"Authorization": f"Bearer {admin_token}"}
    snapshot: dict[str, Any] = {}
    for metric_name in metric_names:
        try:
            resp = requests.get(f"{base}/actuator/metrics/{metric_name}", headers=headers, timeout=2.0)
            if resp.status_code != 200:
                snapshot[metric_name] = None
                continue
            snapshot[metric_name] = {
                m["statistic"]: m.get("value")
                for m in resp.json().get("measurements", [])
                if m.get("statistic")
            }
        except Exception:
            snapshot[metric_name] = None
    return snapshot


def metric_count_delta(pre_snapshot: dict[str, Any], post_snapshot: dict[str, Any], metric_name: str) -> float | None:
    """Return post - pre COUNT for a cumulative Micrometer counter, or None when unavailable."""
    post_val = (post_snapshot.get(metric_name) or {}).get("COUNT")
    if post_val is None:
        return None
    pre_val = (pre_snapshot.get(metric_name) or {}).get("COUNT")
    if pre_val is None:
        return round(float(post_val), 6)
    return round(float(post_val) - float(pre_val), 6)


def compute_actuator_delta(
    pre_snapshot: dict[str, Any] | None,
    post_snapshot: dict[str, Any] | None,
    *,
    extra_counter_names: tuple[str, ...] = (),
    extra_group_key: str = "retry_delta",
) -> dict[str, Any]:
    """Compute post - pre deltas for http.server.requests and experiment-specific counters."""
    pre = pre_snapshot or {}
    post = post_snapshot or {}
    result: dict[str, Any] = {
        "http_server_requests_delta": metric_count_delta(pre, post, "http.server.requests"),
    }
    if extra_counter_names:
        result[extra_group_key] = {
            name: metric_count_delta(pre, post, name) for name in extra_counter_names
        }
    return result


class TelemetrySampler:
    """Background sampler for Actuator gauges/counters plus raw Linux OS logs (vmstat/pidstat)."""

    def __init__(
        self,
        base_url: str,
        admin_token: str,
        output_dir: Path,
        *,
        metric_names: tuple[str, ...] = CORE_ACTUATOR_METRICS,
        interval_s: float = 1.0,
    ) -> None:
        self.base_url = base_url
        self.admin_token = admin_token
        self.output_dir = output_dir
        self.metric_names = metric_names
        self.interval_s = interval_s
        self._stop_event = threading.Event()
        self._thread: threading.Thread | None = None
        self._os_procs: list[tuple[subprocess.Popen[str], Any]] = []
        self._os_log_names: list[str] = []
        self.samples: list[dict[str, Any]] = []

    def start(self) -> None:
        for tool, cmd, log_name in OS_LOG_PROBES:
            if shutil.which(tool):
                fh = (self.output_dir / log_name).open("w", encoding="utf-8")
                proc = subprocess.Popen(cmd, stdout=fh, stderr=subprocess.STDOUT, text=True)
                self._os_procs.append((proc, fh))
                self._os_log_names.append(log_name)

        self._thread = threading.Thread(target=self._poll_loop, daemon=True)
        self._thread.start()

    def _poll_loop(self) -> None:
        while not self._stop_event.is_set():
            self.samples.append(
                {
                    "timestamp": datetime.now(timezone.utc).isoformat(),
                    "metrics": fetch_actuator_snapshot(self.base_url, self.admin_token, self.metric_names),
                }
            )
            self._stop_event.wait(self.interval_s)

    def stop(self) -> dict[str, Any]:
        self._stop_event.set()
        if self._thread is not None:
            self._thread.join(timeout=5.0)

        for proc, fh in self._os_procs:
            try:
                proc.terminate()
                proc.wait(timeout=3.0)
            except Exception:
                try:
                    proc.kill()
                except Exception:
                    pass
            try:
                fh.close()
            except Exception:
                pass

        (self.output_dir / "telemetry_samples.json").write_text(
            json.dumps(self.samples, indent=2, ensure_ascii=False),
            encoding="utf-8",
        )
        return self.summarize()

    def summarize(self) -> dict[str, Any]:
        def _peak(metric_name: str) -> float | None:
            vals = [
                float((s.get("metrics") or {}).get(metric_name, {}).get("VALUE"))
                for s in self.samples
                if ((s.get("metrics") or {}).get(metric_name) or {}).get("VALUE") is not None
            ]
            return max(vals) if vals else None

        return {
            "sample_count": len(self.samples),
            "peak_tomcat_threads_busy": _peak("tomcat.threads.busy"),
            "peak_hikaricp_connections_active": _peak("hikaricp.connections.active"),
            "peak_hikaricp_connections_pending": _peak("hikaricp.connections.pending"),
            "os_logs": list(self._os_log_names),
        }
