"""Durable SQLite storage for Capri's pending owner-consent requests.

This stores workflow state only. It does not authenticate biometrics or execute
actions; the Android endpoint must verify biometrics with the OS and the guarded
executor must independently enforce the resulting approval.
"""
from __future__ import annotations

import json
import os
import sqlite3
import threading
from dataclasses import asdict
from pathlib import Path

from .consent import ConsentRequest, Reply, State, create_request, reply, mark_reminded, on_reencounter


class ConsentStore:
    def __init__(self, path: str | None = None) -> None:
        self.path = path or os.getenv("CAPRI_CONSENT_DATABASE", "./data/capri_consent.sqlite3")
        self._lock = threading.RLock()
        if self.path != ":memory:":
            Path(self.path).parent.mkdir(parents=True, exist_ok=True)
        with self._connect() as db:
            db.execute("""
                CREATE TABLE IF NOT EXISTS consent_requests (
                    request_id TEXT PRIMARY KEY,
                    state_json TEXT NOT NULL,
                    updated_at REAL NOT NULL
                )
            """)

    def _connect(self):
        db = sqlite3.connect(self.path, timeout=10)
        db.row_factory = sqlite3.Row
        return db

    @staticmethod
    def _encode(request: ConsentRequest) -> str:
        data = asdict(request)
        data["state"] = request.state.value
        return json.dumps(data, separators=(",", ":"), sort_keys=True)

    @staticmethod
    def _decode(raw: str) -> ConsentRequest:
        data = json.loads(raw)
        data["state"] = State(data["state"])
        return ConsentRequest(**data)

    def save(self, request: ConsentRequest, *, now: float) -> ConsentRequest:
        with self._lock, self._connect() as db:
            db.execute(
                """INSERT INTO consent_requests(request_id,state_json,updated_at)
                   VALUES(?,?,?) ON CONFLICT(request_id) DO UPDATE SET
                   state_json=excluded.state_json, updated_at=excluded.updated_at""",
                (request.request_id, self._encode(request), now),
            )
        return request

    def get(self, request_id: str) -> ConsentRequest | None:
        with self._lock, self._connect() as db:
            row = db.execute(
                "SELECT state_json FROM consent_requests WHERE request_id=?",
                (request_id,),
            ).fetchone()
        return self._decode(row["state_json"]) if row else None

    def create(self, *, request_id: str, action_id: str, target_id: str,
               capability_id: str, now: float, target_present: bool,
               frequently_encountered: bool = False,
               covert_mode: bool = False) -> ConsentRequest:
        if self.get(request_id) is not None:
            raise ValueError("Consent request ID already exists.")
        request = create_request(
            request_id=request_id, action_id=action_id, target_id=target_id,
            capability_id=capability_id, now=now, target_present=target_present,
            frequently_encountered=frequently_encountered,
            covert_mode=covert_mode,
        )
        return self.save(request, now=now)

    def answer(self, request_id: str, answer: Reply, *, now: float,
               reminder_after_seconds: int = 1800) -> ConsentRequest | None:
        current = self.get(request_id)
        if current is None:
            return None
        updated = reply(current, answer, now=now,
                        reminder_after_seconds=reminder_after_seconds)
        return self.save(updated, now=now)

    def remind(self, request_id: str, *, now: float,
               target_present: bool) -> ConsentRequest | None:
        current = self.get(request_id)
        if current is None:
            return None
        from .consent import reminder_due
        if not reminder_due(current, now=now, target_present=target_present):
            return current
        updated = mark_reminded(current, now=now, target_present=target_present)
        return self.save(updated, now=now)

    def reencounter(self, request_id: str, *, target_id: str,
                    target_present: bool, now: float) -> ConsentRequest | None:
        current = self.get(request_id)
        if current is None:
            return None
        updated = on_reencounter(
            current, target_id=target_id, target_present=target_present, now=now,
        )
        return self.save(updated, now=now)
