"""Durable, owner-gated research agenda ledger.

This module records approved research scope and bounded planning decisions.
It does not call models, search the web, or start background work.
"""
from __future__ import annotations

import hashlib
import json
import re
import sqlite3
import time
import uuid
from contextlib import closing
from pathlib import Path
from typing import Any


DEFAULT_MAX_CANDIDATES_PER_CYCLE = 3
DEFAULT_MAX_DAILY_TASKS = 5
DEFAULT_MAX_ACTIVE_TASKS = 2
DEFAULT_MIN_INTERVAL_SECONDS = 6 * 60 * 60
HARD_MAX_DAILY_TASKS = 20
HARD_MAX_ACTIVE_TASKS = 8
HARD_MAX_CANDIDATES_PER_CYCLE = 5


def _clean_text(value: str, *, field: str, limit: int) -> str:
    if not isinstance(value, str):
        raise ValueError(f"{field} must be text.")
    clean = value.strip()
    if not clean or len(clean) > limit:
        raise ValueError(f"{field} must contain 1 to {limit} characters.")
    return clean


def _fingerprint(topic: str) -> str:
    normalized = re.sub(r"\s+", " ", topic.casefold()).strip()
    return hashlib.sha256(normalized.encode("utf-8")).hexdigest()


class ResearchPlannerStore:
    """SQLite persistence for one explicitly owner-activated research agenda."""

    def __init__(self, database: str | Path, *, clock=time.time) -> None:
        self.database = str(database)
        self.clock = clock
        if self.database != ":memory:":
            Path(self.database).parent.mkdir(parents=True, exist_ok=True)
        self._initialize()

    def _connect(self) -> sqlite3.Connection:
        db = sqlite3.connect(self.database, timeout=10, isolation_level=None)
        db.row_factory = sqlite3.Row
        return db

    def _initialize(self) -> None:
        with closing(self._connect()) as db:
            db.execute("""
                CREATE TABLE IF NOT EXISTS research_agenda (
                    agenda_id TEXT PRIMARY KEY,
                    revision INTEGER NOT NULL,
                    purpose TEXT NOT NULL,
                    included_json TEXT NOT NULL,
                    excluded_json TEXT NOT NULL,
                    max_per_cycle INTEGER NOT NULL,
                    max_daily INTEGER NOT NULL,
                    max_active INTEGER NOT NULL,
                    min_interval REAL NOT NULL,
                    expires_at REAL,
                    active INTEGER NOT NULL DEFAULT 0,
                    updated_at REAL NOT NULL
                )
            """)
            db.execute("""
                CREATE TABLE IF NOT EXISTS research_cycles (
                    cycle_id TEXT PRIMARY KEY,
                    agenda_id TEXT NOT NULL,
                    agenda_revision INTEGER NOT NULL,
                    started_at REAL NOT NULL,
                    outcome TEXT NOT NULL,
                    candidate_count INTEGER NOT NULL DEFAULT 0
                )
            """)
            db.execute("""
                CREATE TABLE IF NOT EXISTS research_candidates (
                    candidate_id TEXT PRIMARY KEY,
                    agenda_id TEXT NOT NULL,
                    agenda_revision INTEGER NOT NULL,
                    cycle_id TEXT NOT NULL,
                    topic TEXT NOT NULL,
                    fingerprint TEXT NOT NULL,
                    decision TEXT NOT NULL,
                    reason TEXT NOT NULL,
                    task_id TEXT,
                    created_at REAL NOT NULL,
                    UNIQUE(agenda_id, agenda_revision, fingerprint)
                )
            """)
            db.execute("""
                CREATE INDEX IF NOT EXISTS idx_research_candidate_daily
                ON research_candidates(agenda_id, created_at, decision)
            """)

    @staticmethod
    def _agenda_public(row: sqlite3.Row) -> dict[str, Any]:
        return {
            "agenda_id": row["agenda_id"], "revision": row["revision"],
            "purpose": row["purpose"], "included_topics": json.loads(row["included_json"]),
            "excluded_topics": json.loads(row["excluded_json"]),
            "max_per_cycle": row["max_per_cycle"], "max_daily": row["max_daily"],
            "max_active": row["max_active"], "min_interval_seconds": row["min_interval"],
            "expires_at": row["expires_at"], "active": bool(row["active"]),
            "updated_at": row["updated_at"],
        }

    def save_agenda(
        self, *, purpose: str, included_topics: list[str], excluded_topics: list[str] | None = None,
        max_per_cycle: int = DEFAULT_MAX_CANDIDATES_PER_CYCLE,
        max_daily: int = DEFAULT_MAX_DAILY_TASKS,
        max_active: int = DEFAULT_MAX_ACTIVE_TASKS,
        min_interval_seconds: float = DEFAULT_MIN_INTERVAL_SECONDS,
        expires_at: float | None = None,
    ) -> dict[str, Any]:
        clean_purpose = _clean_text(purpose, field="Purpose", limit=2000)
        if not isinstance(included_topics, list) or not 1 <= len(included_topics) <= 20:
            raise ValueError("One to 20 included topics are required.")
        included = [_clean_text(item, field="Included topic", limit=200) for item in included_topics]
        excluded_raw = excluded_topics or []
        if not isinstance(excluded_raw, list) or len(excluded_raw) > 20:
            raise ValueError("At most 20 excluded topics are allowed.")
        excluded = [_clean_text(item, field="Excluded topic", limit=200) for item in excluded_raw]
        if (isinstance(max_per_cycle, bool) or not isinstance(max_per_cycle, int)
                or not 1 <= max_per_cycle <= HARD_MAX_CANDIDATES_PER_CYCLE):
            raise ValueError("Per-cycle candidate limit exceeds the hard ceiling.")
        if (isinstance(max_daily, bool) or not isinstance(max_daily, int)
                or not 1 <= max_daily <= HARD_MAX_DAILY_TASKS):
            raise ValueError("Daily task limit exceeds the hard ceiling.")
        if (isinstance(max_active, bool) or not isinstance(max_active, int)
                or not 1 <= max_active <= HARD_MAX_ACTIVE_TASKS):
            raise ValueError("Active task limit exceeds the hard ceiling.")
        if isinstance(min_interval_seconds, bool) or not isinstance(min_interval_seconds, (int, float)) or min_interval_seconds < 3600:
            raise ValueError("Planning interval must be at least one hour.")
        if expires_at is not None and (isinstance(expires_at, bool) or not isinstance(expires_at, (int, float))):
            raise ValueError("Expiration must be a timestamp or null.")
        now = self.clock()
        agenda_id = "owner-research-agenda"
        with closing(self._connect()) as db:
            db.execute("BEGIN IMMEDIATE")
            existing = db.execute("SELECT revision FROM research_agenda WHERE agenda_id=?", (agenda_id,)).fetchone()
            revision = existing["revision"] + 1 if existing else 1
            db.execute("""
                INSERT INTO research_agenda(
                    agenda_id,revision,purpose,included_json,excluded_json,max_per_cycle,
                    max_daily,max_active,min_interval,expires_at,active,updated_at
                ) VALUES(?,?,?,?,?,?,?,?,?,?,0,?)
                ON CONFLICT(agenda_id) DO UPDATE SET
                    revision=excluded.revision,purpose=excluded.purpose,
                    included_json=excluded.included_json,excluded_json=excluded.excluded_json,
                    max_per_cycle=excluded.max_per_cycle,max_daily=excluded.max_daily,
                    max_active=excluded.max_active,min_interval=excluded.min_interval,
                    expires_at=excluded.expires_at,active=0,updated_at=excluded.updated_at
            """, (agenda_id, revision, clean_purpose, json.dumps(included), json.dumps(excluded),
                  max_per_cycle, max_daily, max_active, float(min_interval_seconds), expires_at, now))
            row = db.execute("SELECT * FROM research_agenda WHERE agenda_id=?", (agenda_id,)).fetchone()
            db.commit()
        return self._agenda_public(row)

    def get_agenda(self) -> dict[str, Any] | None:
        with closing(self._connect()) as db:
            row = db.execute("SELECT * FROM research_agenda ORDER BY updated_at DESC LIMIT 1").fetchone()
        return self._agenda_public(row) if row else None

    def set_active(self, active: bool) -> dict[str, Any]:
        if not isinstance(active, bool):
            raise ValueError("Agenda activation must be explicit.")
        now = self.clock()
        with closing(self._connect()) as db:
            changed = db.execute(
                "UPDATE research_agenda SET active=?, updated_at=? WHERE agenda_id='owner-research-agenda'",
                (int(active), now),
            ).rowcount
            if changed != 1:
                raise ValueError("No owner research agenda exists.")
            row = db.execute("SELECT * FROM research_agenda WHERE agenda_id='owner-research-agenda'").fetchone()
        return self._agenda_public(row)

    def daily_accepted_count(self, agenda_id: str) -> int:
        """Count accepted planner reservations for the current UTC day."""
        clean_id = _clean_text(agenda_id, field="Agenda ID", limit=128)
        day_start = int(self.clock() // 86400) * 86400
        with closing(self._connect()) as db:
            count = db.execute(
                """SELECT COUNT(*) FROM research_candidates
                   WHERE agenda_id=? AND decision='accepted' AND created_at>=?""",
                (clean_id, day_start),
            ).fetchone()[0]
        return int(count)

    def begin_cycle(self, *, worker_lease_valid: bool, runtime_on: bool, cloud_work_enabled: bool) -> dict[str, Any]:
        """Create a cycle only when every independent owner/runtime gate is true."""
        now = self.clock()
        with closing(self._connect()) as db:
            db.execute("BEGIN IMMEDIATE")
            row = db.execute("SELECT * FROM research_agenda ORDER BY updated_at DESC LIMIT 1").fetchone()
            if row is None or not row["active"] or not worker_lease_valid or not runtime_on or not cloud_work_enabled:
                db.rollback()
                raise ValueError("Research agenda is not currently authorized to run.")
            if row["expires_at"] is not None and row["expires_at"] <= now:
                db.execute("UPDATE research_agenda SET active=0, updated_at=? WHERE agenda_id=?", (now, row["agenda_id"]))
                db.commit()
                raise ValueError("Research agenda has expired and was paused.")
            last = db.execute(
                "SELECT MAX(started_at) AS last_started FROM research_cycles WHERE agenda_id=?",
                (row["agenda_id"],),
            ).fetchone()["last_started"]
            if last is not None and now - last < row["min_interval"]:
                db.rollback()
                raise ValueError("Minimum interval between research cycles has not elapsed.")
            cycle_id = str(uuid.uuid4())
            db.execute(
                "INSERT INTO research_cycles(cycle_id,agenda_id,agenda_revision,started_at,outcome) VALUES(?,?,?,?,?)",
                (cycle_id, row["agenda_id"], row["revision"], now, "planning"),
            )
            db.commit()
            return {"cycle_id": cycle_id, "agenda": self._agenda_public(row), "started_at": now}

    def record_candidate(
        self, *, cycle_id: str, topic: str, decision: str, reason: str, task_id: str | None = None,
        active_planner_tasks: int = 0,
    ) -> dict[str, Any]:
        clean_topic = _clean_text(topic, field="Topic", limit=300)
        clean_reason = _clean_text(reason, field="Reason", limit=500)
        if decision not in {"accepted", "out_of_scope", "rejected", "capacity_limited"}:
            raise ValueError("Invalid candidate decision.")
        if decision == "accepted" and (not isinstance(task_id, str) or not task_id.strip()):
            raise ValueError("Accepted candidates require a linked task ID.")
        if isinstance(active_planner_tasks, bool) or not isinstance(active_planner_tasks, int) or active_planner_tasks < 0:
            raise ValueError("Active task count must be a non-negative integer.")
        now = self.clock()
        fingerprint = _fingerprint(clean_topic)
        with closing(self._connect()) as db:
            db.execute("BEGIN IMMEDIATE")
            cycle = db.execute("""
                SELECT cycle.*, agenda.active, agenda.max_daily, agenda.max_active, agenda.max_per_cycle
                FROM research_cycles AS cycle JOIN research_agenda AS agenda
                ON agenda.agenda_id=cycle.agenda_id
                WHERE cycle_id=?
            """, (cycle_id,)).fetchone()
            if cycle is None or not cycle["active"] or cycle["agenda_revision"] != db.execute(
                "SELECT revision FROM research_agenda WHERE agenda_id=?", (cycle["agenda_id"],)
            ).fetchone()["revision"]:
                db.rollback()
                raise ValueError("Cycle is stale or its agenda is paused.")
            cycle_count = db.execute(
                "SELECT candidate_count FROM research_cycles WHERE cycle_id=?", (cycle_id,)
            ).fetchone()["candidate_count"]
            prior = db.execute(
                "SELECT candidate_id FROM research_candidates WHERE agenda_id=? AND fingerprint=?",
                (cycle["agenda_id"], fingerprint),
            ).fetchone()
            final_decision, final_reason = decision, clean_reason
            if cycle_count >= cycle["max_per_cycle"]:
                db.rollback()
                raise ValueError("Per-cycle candidate limit reached.")
            if prior:
                # The fingerprint is unique within an agenda revision. Record the
                # duplicate in the cycle count, but do not attempt a second row that
                # would violate the durable uniqueness constraint.
                db.execute(
                    "UPDATE research_cycles SET candidate_count=candidate_count+1 WHERE cycle_id=?",
                    (cycle_id,),
                )
                db.commit()
                return {
                    "candidate_id": prior["candidate_id"], "topic": clean_topic,
                    "decision": "rejected",
                    "reason": "Duplicate topic already recorded for this agenda.",
                    "task_id": None,
                }
            elif decision == "accepted":
                day_start = int(now // 86400) * 86400
                daily = db.execute("""
                    SELECT COUNT(*) FROM research_candidates
                    WHERE agenda_id=? AND decision='accepted' AND created_at>=?
                """, (cycle["agenda_id"], day_start)).fetchone()[0]
                if daily >= cycle["max_daily"] or active_planner_tasks >= cycle["max_active"]:
                    final_decision = "capacity_limited"
                    final_reason = "Daily or active planner-task limit reached."
            candidate_id = str(uuid.uuid4())
            db.execute("""
                INSERT INTO research_candidates(
                    candidate_id,agenda_id,agenda_revision,cycle_id,topic,fingerprint,
                    decision,reason,task_id,created_at
                ) VALUES(?,?,?,?,?,?,?,?,?,?)
            """, (candidate_id, cycle["agenda_id"], cycle["agenda_revision"], cycle_id,
                  clean_topic, fingerprint, final_decision, final_reason,
                  task_id if final_decision == "accepted" else None, now))
            db.execute("""
                UPDATE research_cycles SET candidate_count=candidate_count+1
                WHERE cycle_id=?
            """, (cycle_id,))
            db.commit()
        return {"candidate_id": candidate_id, "topic": clean_topic,
                "decision": final_decision, "reason": final_reason,
                "task_id": task_id if final_decision == "accepted" else None}

    def finish_cycle(self, cycle_id: str, outcome: str) -> None:
        clean = _clean_text(outcome, field="Outcome", limit=100)
        with closing(self._connect()) as db:
            changed = db.execute(
                "UPDATE research_cycles SET outcome=? WHERE cycle_id=? AND outcome='planning'",
                (clean, cycle_id),
            ).rowcount
        if changed != 1:
            raise ValueError("Cycle does not exist or is already terminal.")

    def list_recent(self, *, limit: int = 50) -> dict[str, list[dict[str, Any]]]:
        if isinstance(limit, bool) or not isinstance(limit, int) or not 1 <= limit <= 200:
            raise ValueError("History limit must be between 1 and 200.")
        with closing(self._connect()) as db:
            cycles = db.execute(
                "SELECT * FROM research_cycles ORDER BY started_at DESC LIMIT ?", (limit,)
            ).fetchall()
            candidates = db.execute(
                "SELECT * FROM research_candidates ORDER BY created_at DESC LIMIT ?", (limit * HARD_MAX_CANDIDATES_PER_CYCLE,)
            ).fetchall()
        return {
            "cycles": [dict(row) for row in cycles],
            "candidates": [dict(row) for row in candidates],
        }
