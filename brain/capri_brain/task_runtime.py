"""Durable task ledger for Capri's autonomous worker.

This module stores work and execution state; it does not invent a planner,
invoke tools, or claim that a task succeeded without a worker result.
SQLite transactions make task claiming safe across competing workers.
"""
from __future__ import annotations

import json
from contextlib import closing
import sqlite3
import time
import uuid
from dataclasses import dataclass
from pathlib import Path
from typing import Any


@dataclass(frozen=True)
class CapriTask:
    task_id: str
    description: str
    payload: dict[str, Any]
    status: str
    created_at: float
    updated_at: float
    attempts: int
    lease_owner: str | None
    lease_until: float | None
    result: dict[str, Any] | None
    error: str | None


class CapriTaskStore:
    """SQLite-backed queue with leases and crash recovery."""

    def __init__(self, database: str | Path, *, clock=time.time) -> None:
        self.database = str(database)
        self.clock = clock
        if self.database != ":memory:":
            Path(self.database).parent.mkdir(parents=True, exist_ok=True)
        self._initialize()

    def _connect(self) -> sqlite3.Connection:
        connection = sqlite3.connect(self.database, timeout=10, isolation_level=None)
        connection.row_factory = sqlite3.Row
        return connection

    def _initialize(self) -> None:
        with closing(self._connect()) as db:
            db.execute("""
                CREATE TABLE IF NOT EXISTS tasks (
                    task_id TEXT PRIMARY KEY,
                    description TEXT NOT NULL,
                    payload_json TEXT NOT NULL,
                    status TEXT NOT NULL CHECK(status IN
                        ('pending','running','completed','failed','cancelled')),
                    created_at REAL NOT NULL,
                    updated_at REAL NOT NULL,
                    attempts INTEGER NOT NULL DEFAULT 0,
                    lease_owner TEXT,
                    lease_until REAL,
                    result_json TEXT,
                    error TEXT
                )
            """)
            db.execute("CREATE INDEX IF NOT EXISTS idx_tasks_status_created ON tasks(status, created_at)")

    @staticmethod
    def _decode(row: sqlite3.Row) -> CapriTask:
        return CapriTask(
            task_id=row["task_id"], description=row["description"],
            payload=json.loads(row["payload_json"]), status=row["status"],
            created_at=row["created_at"], updated_at=row["updated_at"],
            attempts=row["attempts"], lease_owner=row["lease_owner"],
            lease_until=row["lease_until"],
            result=json.loads(row["result_json"]) if row["result_json"] else None,
            error=row["error"],
        )

    def enqueue(self, description: str, payload: dict[str, Any] | None = None) -> CapriTask:
        description = description.strip()
        if not description:
            raise ValueError("Task description cannot be empty.")
        body = payload or {}
        # Validate serializability before changing persistent state.
        encoded = json.dumps(body, ensure_ascii=False, separators=(",", ":"))
        now = self.clock()
        task_id = str(uuid.uuid4())
        with closing(self._connect()) as db:
            db.execute(
                """INSERT INTO tasks(task_id,description,payload_json,status,created_at,updated_at)
                   VALUES(?,?,?,'pending',?,?)""",
                (task_id, description, encoded, now, now),
            )
            row = db.execute("SELECT * FROM tasks WHERE task_id=?", (task_id,)).fetchone()
        return self._decode(row)

    def enqueue_many(self, tasks: list[tuple[str, dict[str, Any]]]) -> list[CapriTask]:
        """Atomically persist a batch; either every task is created or none are."""
        if not tasks:
            raise ValueError("At least one task is required.")
        prepared = []
        now = self.clock()
        for description, payload in tasks:
            clean_description = description.strip()
            if not clean_description:
                raise ValueError("Task description cannot be empty.")
            encoded = json.dumps(payload or {}, ensure_ascii=False, separators=(",", ":"))
            prepared.append((str(uuid.uuid4()), clean_description, encoded, now, now))
        with closing(self._connect()) as db:
            db.execute("BEGIN IMMEDIATE")
            db.executemany(
                """INSERT INTO tasks(task_id,description,payload_json,status,created_at,updated_at)
                   VALUES(?,?,?,'pending',?,?)""",
                prepared,
            )
            ids = [item[0] for item in prepared]
            placeholders = ",".join("?" for _ in ids)
            rows = db.execute(
                f"SELECT * FROM tasks WHERE task_id IN ({placeholders})", ids
            ).fetchall()
            db.commit()
        by_id = {row["task_id"]: self._decode(row) for row in rows}
        return [by_id[task_id] for task_id in ids]

    def claim_next(self, worker_id: str, *, lease_seconds: float = 120) -> CapriTask | None:
        worker_id = worker_id.strip()
        if not worker_id or lease_seconds <= 0:
            raise ValueError("A worker ID and positive lease duration are required.")
        now = self.clock()
        with closing(self._connect()) as db:
            db.execute("BEGIN IMMEDIATE")
            # Expired work returns to the queue; the previous worker no longer owns it.
            db.execute(
                """UPDATE tasks SET status='pending', lease_owner=NULL, lease_until=NULL,
                   updated_at=? WHERE status='running' AND lease_until<=?""",
                (now, now),
            )
            row = db.execute(
                """SELECT candidate.* FROM tasks AS candidate
                   WHERE candidate.status='pending'
                   AND (
                     json_extract(candidate.payload_json, '$.goal_id') IS NULL
                     OR NOT EXISTS (
                       SELECT 1 FROM tasks AS prior
                       WHERE json_extract(prior.payload_json, '$.goal_id') =
                             json_extract(candidate.payload_json, '$.goal_id')
                         AND CAST(json_extract(prior.payload_json, '$.step') AS INTEGER) <
                             CAST(json_extract(candidate.payload_json, '$.step') AS INTEGER)
                         AND prior.status != 'completed'
                     )
                   )
                   ORDER BY candidate.created_at, candidate.task_id LIMIT 1"""
            ).fetchone()
            if row is None:
                db.commit()
                return None
            until = now + lease_seconds
            changed = db.execute(
                """UPDATE tasks SET status='running', attempts=attempts+1,
                   lease_owner=?, lease_until=?, updated_at=?
                   WHERE task_id=? AND status='pending'""",
                (worker_id, until, now, row["task_id"]),
            ).rowcount
            if changed != 1:
                db.rollback()
                return None
            claimed = db.execute("SELECT * FROM tasks WHERE task_id=?", (row["task_id"],)).fetchone()
            db.commit()
        return self._decode(claimed)

    def renew_lease(self, task_id: str, worker_id: str, *, lease_seconds: float = 120) -> bool:
        """Extend an unexpired lease owned by this worker; never revive a stale lease."""
        if not worker_id.strip() or lease_seconds <= 0:
            raise ValueError("A worker ID and positive lease duration are required.")
        now = self.clock()
        with closing(self._connect()) as db:
            changed = db.execute(
                """UPDATE tasks SET lease_until=?, updated_at=?
                   WHERE task_id=? AND status='running' AND lease_owner=? AND lease_until>?""",
                (now + lease_seconds, now, task_id, worker_id, now),
            ).rowcount
        return changed == 1

    def complete(self, task_id: str, worker_id: str, result: dict[str, Any]) -> CapriTask:
        return self._finish(task_id, worker_id, "completed", result=result)

    def fail(self, task_id: str, worker_id: str, error: str) -> CapriTask:
        if not error.strip():
            raise ValueError("Failure evidence cannot be empty.")
        return self._finish(task_id, worker_id, "failed", error=error[:4000])

    def _finish(self, task_id: str, worker_id: str, status: str, *,
                result: dict[str, Any] | None = None, error: str | None = None) -> CapriTask:
        encoded = json.dumps(result, ensure_ascii=False, separators=(",", ":")) if result is not None else None
        now = self.clock()
        with closing(self._connect()) as db:
            changed = db.execute(
                """UPDATE tasks SET status=?, result_json=?, error=?, lease_owner=NULL,
                   lease_until=NULL, updated_at=?
                   WHERE task_id=? AND status='running' AND lease_owner=? AND lease_until>?""",
                (status, encoded, error, now, task_id, worker_id, now),
            ).rowcount
            if changed != 1:
                raise ValueError("Task is not actively leased to this worker.")
            row = db.execute("SELECT * FROM tasks WHERE task_id=?", (task_id,)).fetchone()
        return self._decode(row)

    def cancel(self, task_id: str) -> CapriTask:
        now = self.clock()
        with closing(self._connect()) as db:
            changed = db.execute(
                """UPDATE tasks SET status='cancelled', lease_owner=NULL, lease_until=NULL,
                   updated_at=? WHERE task_id=? AND status IN ('pending','running')""",
                (now, task_id),
            ).rowcount
            if changed != 1:
                raise ValueError("Task does not exist or is already terminal.")
            row = db.execute("SELECT * FROM tasks WHERE task_id=?", (task_id,)).fetchone()
        return self._decode(row)

    def get(self, task_id: str) -> CapriTask | None:
        with closing(self._connect()) as db:
            row = db.execute("SELECT * FROM tasks WHERE task_id=?", (task_id,)).fetchone()
        return self._decode(row) if row else None

    def list_tasks(self, *, limit: int = 100) -> list[CapriTask]:
        if not 1 <= limit <= 1000:
            raise ValueError("Limit must be between 1 and 1000.")
        with closing(self._connect()) as db:
            rows = db.execute(
                "SELECT * FROM tasks ORDER BY created_at DESC, task_id LIMIT ?", (limit,)
            ).fetchall()
        return [self._decode(row) for row in rows]


    def list_goal_tasks(self, goal_id: str) -> list[CapriTask]:
        """Return every task belonging to a goal, in declared step order."""
        with closing(self._connect()) as db:
            rows = db.execute(
                """SELECT * FROM tasks
                   WHERE json_extract(payload_json, '$.goal_id')=?
                   ORDER BY CAST(json_extract(payload_json, '$.step') AS INTEGER), created_at""",
                (goal_id,),
            ).fetchall()
        return [self._decode(row) for row in rows]

    def cancel_goal(self, goal_id: str) -> list[CapriTask]:
        """Cancel all pending/running steps; completed evidence remains untouched."""
        now = self.clock()
        with closing(self._connect()) as db:
            db.execute("BEGIN IMMEDIATE")
            db.execute(
                """UPDATE tasks SET status='cancelled', lease_owner=NULL, lease_until=NULL,
                   updated_at=?
                   WHERE json_extract(payload_json, '$.goal_id')=?
                   AND status IN ('pending','running')""",
                (now, goal_id),
            )
            rows = db.execute(
                """SELECT * FROM tasks WHERE json_extract(payload_json, '$.goal_id')=?
                   ORDER BY CAST(json_extract(payload_json, '$.step') AS INTEGER), created_at""",
                (goal_id,),
            ).fetchall()
            db.commit()
        return [self._decode(row) for row in rows]
