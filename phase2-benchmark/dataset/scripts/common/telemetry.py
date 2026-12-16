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


def fetch_actuator_metric(
    base_url: str,
    admin_token: str,
    metric_name: str,
    tags: dict[str, str] | None = None,
    timeout: float = 2.0,
) -> dict[str, Any] | None:
    """Read measurements for one Micrometer metric (with optional tag filters) safely."""
    base = base_url.rstrip("/")
    headers = {"Authorization": f"Bearer {admin_token}"}
    params = [("tag", f"{k}:{v}") for k, v in (tags or {}).items()] or None
    try:
        resp = requests.get(
            f"{base}/actuator/metrics/{metric_name}",
            headers=headers,
            params=params,
            timeout=timeout,
        )
        if resp.status_code != 200:
            return None
        return {
            m["statistic"]: m.get("value")
            for m in resp.json().get("measurements", [])
            if m.get("statistic")
        }
    except Exception:
        return None


def fetch_actuator_snapshot(
    base_url: str,
    admin_token: str,
    metric_names: tuple[str, ...] = CORE_ACTUATOR_METRICS,
) -> dict[str, Any]:
    """Read current Micrometer measurements from /actuator/metrics/<name> safely."""
    return {
        metric_name: fetch_actuator_metric(base_url, admin_token, metric_name)
        for metric_name in metric_names
    }


def fetch_tagged_counters(
    base_url: str,
    admin_token: str,
    tagged_specs: dict[str, tuple[str, dict[str, str]]],
) -> dict[str, float | None]:
    """Read COUNT values for tag-filtered Micrometer counters."""
    result: dict[str, float | None] = {}
    for key, (metric_name, tags) in tagged_specs.items():
        meas = fetch_actuator_metric(base_url, admin_token, metric_name, tags=tags)
        val = (meas or {}).get("COUNT")
        result[key] = float(val) if val is not None else None
    return result


def compute_tagged_delta(
    pre_tagged: dict[str, float | None] | None,
    post_tagged: dict[str, float | None] | None,
) -> dict[str, float | None]:
    """Compute post - pre deltas for tag-filtered counter snapshots."""
    pre = pre_tagged or {}
    post = post_tagged or {}
    deltas: dict[str, float | None] = {}
    for key, post_val in post.items():
        if post_val is None:
            deltas[key] = None
            continue
        pre_val = pre.get(key)
        deltas[key] = round(float(post_val) - float(pre_val or 0.0), 6)
    return deltas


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
        extra_peak_metrics: tuple[tuple[str, str], ...] = (),
    ) -> None:
        self.base_url = base_url
        self.admin_token = admin_token
        self.output_dir = output_dir
        self.metric_names = metric_names
        self.interval_s = interval_s
        self.extra_peak_metrics = extra_peak_metrics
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

        summary: dict[str, Any] = {
            "sample_count": len(self.samples),
            "peak_tomcat_threads_busy": _peak("tomcat.threads.busy"),
            "peak_hikaricp_connections_active": _peak("hikaricp.connections.active"),
            "peak_hikaricp_connections_pending": _peak("hikaricp.connections.pending"),
            "os_logs": list(self._os_log_names),
        }
        for summary_key, metric_name in self.extra_peak_metrics:
            summary[summary_key] = _peak(metric_name)
        return summary
