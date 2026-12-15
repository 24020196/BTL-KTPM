"""Shared JWT authentication helper for Phase 2 benchmark runners."""

from __future__ import annotations

import json
import os
from pathlib import Path
from typing import Any

import requests


def login_single(session: requests.Session, base_url: str, email: str, password: str, timeout: float = 10.0) -> str:
    """Authenticate one benchmark user and return its JWT access token."""
    resp = session.post(f"{base_url}/api/auth/token", json={"email": email, "password": password}, timeout=timeout)
    if resp.status_code != 200:
        raise RuntimeError(f"Login failed for {email}: HTTP {resp.status_code}")
    token = resp.json().get("accessToken")
    if not token:
        raise RuntimeError(f"Missing accessToken in login response for {email}")
    return str(token)


def authenticate_accounts(
    base_url: str,
    password: str,
    accounts_spec: dict[str, str | list[str]],
    tokens_path: Path,
) -> dict[str, Any]:
    """Authenticate role groups defined in accounts_spec and write a 0600 temporary token file."""
    base = base_url.rstrip("/")
    tokens: dict[str, Any] = {}
    with requests.Session() as session:
        for role_key, target in accounts_spec.items():
            if isinstance(target, str):
                tokens[role_key] = login_single(session, base, target, password)
            else:
                tokens[role_key] = [login_single(session, base, email, password) for email in target]

    tokens_path.write_text(json.dumps(tokens), encoding="utf-8")
    try:
        os.chmod(tokens_path, 0o600)
    except OSError:
        pass
    return tokens
