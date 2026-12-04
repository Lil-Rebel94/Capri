"""Durable task ledger for Capri's autonomous worker.

This module stores work and execution state; it does not invent a planner,
invoke tools, or claim that a task succeeded without a worker result.
SQLite transactions make task claiming safe across competing workers.
"""
from __future__ import annotations

import hashlib
import json
from contextlib import closing
import sqlite3
import time
import uuid
from dataclasses import dataclass
from pathlib import Path
from typing import Any

from .recovery_policy import evaluate_retry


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
            db.execute("""
                CREATE TABLE IF NOT EXISTS task_attempts (
                    task_id TEXT NOT NULL REFERENCES tasks(task_id),
                    attempt_number INTEGER NOT NULL,
                    worker_id TEXT NOT NULL,
                    started_at REAL NOT NULL,
                    finished_at REAL,
                    outcome TEXT,
                    error TEXT,
                    result_json TEXT,
                    diagnosis TEXT,
                    strategy_fingerprint TEXT,
                    PRIMARY KEY(task_id, attempt_number)
                )
            """)
            columns = {row["name"] for row in db.execute("PRAGMA table_info(task_attempts)")}
            if "strategy_fingerprint" not in columns:
                db.execute("ALTER TABLE task_attempts ADD COLUMN strategy_fingerprint TEXT")

            db.execute("""
                CREATE TABLE IF NOT EXISTS goals (
                    goal_id TEXT PRIMARY KEY,
                    goal_text TEXT NOT NULL,
                    plan_json TEXT NOT NULL,
                    created_at REAL NOT NULL,
                    evaluation_json TEXT,
                    evaluated_at REAL
                )
            """)

    @staticmethod
    def _strategy_fingerprint(payload: dict[str, Any]) -> str:
        # Callers may supply a stable strategy label. Otherwise the complete
        # canonical payload is the conservative identity of the approach.
        strategy = payload.get("strategy_key")
        basis = {"strategy_key": strategy} if isinstance(strategy, str) and strategy.strip() else payload
        canonical = json.dumps(basis, ensure_ascii=False, sort_keys=True, separators=(",", ":"), allow_nan=False)
        return hashlib.sha256(canonical.encode("utf-8")).hexdigest()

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

    def enqueue(self, description: str, payload: dict[str, Any] | None = None,
                *, max_active_tasks: int | None = None) -> CapriTask:
        description = description.strip()
        if not description:
            raise ValueError("Task description cannot be empty.")
        body = payload or {}
        encoded = json.dumps(body, ensure_ascii=False, separators=(",", ":"), allow_nan=False)
        now = self.clock()
        task_id = str(uuid.uuid4())
        with closing(self._connect()) as db:
            db.execute("BEGIN IMMEDIATE")
            if max_active_tasks is not None:
                if max_active_tasks < 1:
                    raise ValueError("The active task limit must be positive.")
                active = db.execute("SELECT COUNT(*) FROM tasks WHERE status IN ('pending','running')").fetchone()[0]
                if active >= max_active_tasks:
                    db.rollback()
                    raise ValueError("Background task capacity is full. Finish or cancel existing work first.")
            db.execute(
                """INSERT INTO tasks(task_id,description,payload_json,status,created_at,updated_at)
                   VALUES(?,?,?,'pending',?,?)""",
                (task_id, description, encoded, now, now),
            )
            row = db.execute("SELECT * FROM tasks WHERE task_id=?", (task_id,)).fetchone()
            db.commit()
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
            encoded = json.dumps(payload or {}, ensure_ascii=False, separators=(",", ":"), allow_nan=False)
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
            # Record interrupted leases before making their tasks claimable again.
            expired = db.execute(
                "SELECT task_id, attempts FROM tasks WHERE status='running' AND lease_until<=?",
                (now,),
            ).fetchall()
            for item in expired:
                db.execute(
                    """UPDATE task_attempts SET finished_at=?, outcome='lease_expired',
                       error='Worker lease expired before a result was recorded.'
                       WHERE task_id=? AND attempt_number=? AND finished_at IS NULL""",
                    (now, item["task_id"], item["attempts"]),
                )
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
            db.execute(
                """INSERT INTO task_attempts(
                       task_id,attempt_number,worker_id,started_at,strategy_fingerprint
                   ) VALUES(?,?,?,?,?)""",
                (row["task_id"], claimed["attempts"], worker_id, now,
                 self._strategy_fingerprint(json.loads(claimed["payload_json"]))),
            )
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
        encoded = json.dumps(result, ensure_ascii=False, separators=(",", ":"), allow_nan=False) if result is not None else None
        now = self.clock()
        with closing(self._connect()) as db:
            db.execute("BEGIN IMMEDIATE")
            changed = db.execute(
                """UPDATE tasks SET status=?, result_json=?, error=?, lease_owner=NULL,
                   lease_until=NULL, updated_at=?
                   WHERE task_id=? AND status='running' AND lease_owner=? AND lease_until>?""",
                (status, encoded, error, now, task_id, worker_id, now),
            ).rowcount
            if changed != 1:
                db.rollback()
                raise ValueError("Task is not actively leased to this worker.")
            row = db.execute("SELECT * FROM tasks WHERE task_id=?", (task_id,)).fetchone()
            db.execute(
                """UPDATE task_attempts SET finished_at=?, outcome=?, error=?, result_json=?
                   WHERE task_id=? AND attempt_number=? AND worker_id=? AND finished_at IS NULL""",
                (now, status, error, encoded, task_id, row["attempts"], worker_id),
            )
            db.commit()
        return self._decode(row)

    def list_attempts(self, task_id: str) -> list[dict[str, Any]]:
        """Return each execution attempt and its preserved diagnosis."""
        with closing(self._connect()) as db:
            rows = db.execute(
                "SELECT * FROM task_attempts WHERE task_id=? ORDER BY attempt_number",
                (task_id,),
            ).fetchall()
        return [{
            "attempt_number": row["attempt_number"], "worker_id": row["worker_id"],
            "started_at": row["started_at"], "finished_at": row["finished_at"],
            "outcome": row["outcome"], "error": row["error"],
            "result": json.loads(row["result_json"]) if row["result_json"] else None,
            "diagnosis": row["diagnosis"],
        } for row in rows]

    def requeue_failed(self, task_id: str, *, diagnosis: str,
                       revised_payload: dict[str, Any]) -> CapriTask:
        """Retry a failed task only after diagnosis and a changed strategy."""
        clean_diagnosis = diagnosis.strip()
        if not clean_diagnosis:
            raise ValueError("A diagnosis is required before retrying.")
        encoded = json.dumps(revised_payload, ensure_ascii=False, separators=(",", ":"), allow_nan=False)
        now = self.clock()
        with closing(self._connect()) as db:
            db.execute("BEGIN IMMEDIATE")
            row = db.execute("SELECT * FROM tasks WHERE task_id=?", (task_id,)).fetchone()
            if row is None or row["status"] != "failed":
                db.rollback()
                raise ValueError("Only a failed task can be requeued.")
            previous_payload = json.loads(row["payload_json"])
            if encoded == row["payload_json"]:
                db.rollback()
                raise ValueError("Retry strategy must change; identical retries are forbidden.")
            fingerprint = self._strategy_fingerprint(revised_payload)
            prior_same_strategy_failures = db.execute(
                """SELECT COUNT(*) FROM task_attempts
                   WHERE task_id=? AND outcome='failed' AND strategy_fingerprint=?""",
                (task_id, fingerprint),
            ).fetchone()[0]
            decision = evaluate_retry(
                previous_payload=previous_payload,
                revised_payload=revised_payload,
                diagnosis=clean_diagnosis,
                prior_same_strategy_failures=prior_same_strategy_failures,
            )
            if not decision.allowed:
                db.rollback()
                raise ValueError(decision.reason)
            changed = db.execute(
                """UPDATE task_attempts SET diagnosis=?
                   WHERE task_id=? AND attempt_number=? AND outcome='failed'""",
                (clean_diagnosis[:4000], task_id, row["attempts"]),
            ).rowcount
            if changed != 1:
                db.rollback()
                raise ValueError("Failed attempt evidence is missing; retry refused.")
            db.execute(
                """UPDATE tasks SET payload_json=?, status='pending', error=NULL,
                   result_json=NULL, updated_at=? WHERE task_id=? AND status='failed'""",
                (encoded, now, task_id),
            )
            updated = db.execute("SELECT * FROM tasks WHERE task_id=?", (task_id,)).fetchone()
            db.commit()
        return self._decode(updated)

    def enqueue_research_task(
        self, *, agenda_id: str, cycle_id: str, candidate_key: str,
        topic: str, query: str, max_active_tasks: int,
        max_agenda_active_tasks: int, max_daily_tasks: int,
    ) -> tuple[CapriTask, bool]:
        """Idempotently enqueue one planner candidate under durable task quotas.

        The stable candidate key makes a retry after a process crash return the
        existing task instead of creating duplicate public research work.
        """
        values = (agenda_id, cycle_id, candidate_key, topic, query)
        if any(not isinstance(value, str) or not value.strip() for value in values):
            raise ValueError("Research task metadata and query are required.")
        if len(query.strip()) > 300 or len(topic.strip()) > 300:
            raise ValueError("Research task topic or query is too long.")
        if (isinstance(max_active_tasks, bool) or not isinstance(max_active_tasks, int) or max_active_tasks < 1
                or isinstance(max_agenda_active_tasks, bool) or not isinstance(max_agenda_active_tasks, int) or max_agenda_active_tasks < 1
                or isinstance(max_daily_tasks, bool) or not isinstance(max_daily_tasks, int) or max_daily_tasks < 1):
            raise ValueError("Research task limits must be positive integers.")
        now = self.clock()
        day_start = int(now // 86400) * 86400
        payload = {
            "kind": "research.search",
            "input": {"query": query.strip(), "max_results": 5},
            "research_agenda_id": agenda_id,
            "research_cycle_id": cycle_id,
            "research_candidate_key": candidate_key,
        }
        encoded = json.dumps(payload, ensure_ascii=False, separators=(",", ":"), allow_nan=False)
        with closing(self._connect()) as db:
            db.execute("BEGIN IMMEDIATE")
            existing = db.execute(
                """SELECT * FROM tasks
                   WHERE json_extract(payload_json, '$.research_candidate_key')=?
                   LIMIT 1""",
                (candidate_key,),
            ).fetchone()
            if existing is not None:
                db.commit()
                return self._decode(existing), False
            daily_queued = db.execute(
                """SELECT COUNT(*) FROM tasks
                   WHERE json_extract(payload_json, '$.research_agenda_id')=?
                     AND created_at>=?""",
                (agenda_id, day_start),
            ).fetchone()[0]
            if daily_queued >= max_daily_tasks:
                db.rollback()
                raise ValueError("Research agenda daily task quota is full.")
            global_active = db.execute(
                "SELECT COUNT(*) FROM tasks WHERE status IN ('pending','running')"
            ).fetchone()[0]
            agenda_active = db.execute(
                """SELECT COUNT(*) FROM tasks
                   WHERE json_extract(payload_json, '$.research_agenda_id')=?
                     AND status IN ('pending','running')""",
                (agenda_id,),
            ).fetchone()[0]
            if global_active >= max_active_tasks:
                db.rollback()
                raise ValueError("Global background task capacity is full.")
            if agenda_active >= max_agenda_active_tasks:
                db.rollback()
                raise ValueError("Research agenda active-task capacity is full.")
            task_id = str(uuid.uuid4())
            db.execute(
                """INSERT INTO tasks(task_id,description,payload_json,status,created_at,updated_at)
                   VALUES(?,?,?,'pending',?,?)""",
                (task_id, f"Public research: {topic.strip()}", encoded, now, now),
            )
            row = db.execute("SELECT * FROM tasks WHERE task_id=?", (task_id,)).fetchone()
            db.commit()
        return self._decode(row), True

    def count_daily_research_tasks(self, agenda_id: str) -> int:
        """Count planner-created tasks queued today, including terminal outcomes."""
        clean_id = agenda_id.strip()
        if not clean_id or len(clean_id) > 128:
            raise ValueError("A valid research agenda ID is required.")
        day_start = int(self.clock() // 86400) * 86400
        with closing(self._connect()) as db:
            row = db.execute(
                """SELECT COUNT(*) FROM tasks
                   WHERE json_extract(payload_json, '$.research_agenda_id')=?
                     AND created_at>=?""",
                (clean_id, day_start),
            ).fetchone()
        return int(row[0])

    def count_active_research_tasks(self, agenda_id: str) -> int:
        """Count active tasks tied to one research agenda from the durable ledger."""
        clean_id = agenda_id.strip()
        if not clean_id or len(clean_id) > 128:
            raise ValueError("A valid research agenda ID is required.")
        with closing(self._connect()) as db:
            row = db.execute(
                """SELECT COUNT(*) FROM tasks
                   WHERE json_extract(payload_json, '$.research_agenda_id')=?
                   AND status IN ('pending','running')""",
                (clean_id,),
            ).fetchone()
        return int(row[0])
    def cancel(self, task_id: str) -> CapriTask:
        now = self.clock()
        with closing(self._connect()) as db:
            db.execute("BEGIN IMMEDIATE")
            changed = db.execute(
                """UPDATE tasks SET status='cancelled', lease_owner=NULL, lease_until=NULL,
                   updated_at=? WHERE task_id=? AND status IN ('pending','running')""",
                (now, task_id),
            ).rowcount
            if changed != 1:
                db.rollback()
                raise ValueError("Task does not exist or is already terminal.")
            row = db.execute("SELECT * FROM tasks WHERE task_id=?", (task_id,)).fetchone()
            db.execute(
                """UPDATE task_attempts SET finished_at=?, outcome='cancelled',
                   error='Task cancelled by owner.'
                   WHERE task_id=? AND attempt_number=? AND finished_at IS NULL""",
                (now, task_id, row["attempts"]),
            )
            db.commit()
        return self._decode(row)

    def cancel_active_tasks(self, *, reason: str = "Background work stopped by owner.") -> int:
        """Cancel every pending/running task when the owner disables background work."""
        now = self.clock()
        with closing(self._connect()) as db:
            db.execute("BEGIN IMMEDIATE")
            active = db.execute(
                "SELECT task_id, attempts FROM tasks WHERE status IN ('pending','running')"
            ).fetchall()
            db.execute(
                """UPDATE tasks SET status='cancelled', lease_owner=NULL, lease_until=NULL,
                   updated_at=? WHERE status IN ('pending','running')""",
                (now,),
            )
            for item in active:
                db.execute(
                    """UPDATE task_attempts SET finished_at=?, outcome='cancelled', error=?
                       WHERE task_id=? AND attempt_number=? AND finished_at IS NULL""",
                    (now, reason[:1000], item['task_id'], item['attempts']),
                )
            db.commit()
        return len(active)

    def get(self, task_id: str) -> CapriTask | None:
        with closing(self._connect()) as db:
            row = db.execute("SELECT * FROM tasks WHERE task_id=?", (task_id,)).fetchone()
        return self._decode(row) if row else None

    def list_tasks(self, *, limit: int = 100) -> list[CapriTask]:
        if not 1 <= limit <= 1000:
            raise ValueError("Limit must be between 1 and 1000.")
        with closing(self._connect()) as db:
            rows = db.execute(
                "SELECT * FROM tasks ORDER BY created_at DESC, rowid DESC LIMIT ?", (limit,)
            ).fetchall()
        return [self._decode(row) for row in rows]


    def enqueue_goal(self, goal_id: str, goal_text: str,
                     steps: list[dict[str, str]], *,
                     max_active_tasks: int | None = None,
                     max_active_goals: int | None = None) -> list[CapriTask]:
        """Persist a goal, its plan, and every reasoning task in one transaction."""
        if not goal_id.strip() or not goal_text.strip() or not 1 <= len(steps) <= 8:
            raise ValueError("A goal ID, goal text, and 1 to 8 steps are required.")
        plan_json = json.dumps(steps, ensure_ascii=False, separators=(",", ":"), allow_nan=False)
        now = self.clock()
        prepared = []
        for index, step in enumerate(steps, start=1):
            title, prompt = step.get("title"), step.get("prompt")
            if not isinstance(title, str) or not title.strip() or not isinstance(prompt, str) or not prompt.strip():
                raise ValueError("Every goal step requires a title and prompt.")
            description = f"Goal {goal_id} · {index}/{len(steps)} · {title.strip()}"
            payload = {"kind": "brain.respond", "input": {
                "prompt": f"Overall goal: {goal_text.strip()}\nStep {index}/{len(steps)}: {title.strip()}\n{prompt.strip()}"
            }, "goal_id": goal_id, "step": index, "step_count": len(steps)}
            prepared.append((str(uuid.uuid4()), description,
                             json.dumps(payload, ensure_ascii=False, separators=(",", ":"), allow_nan=False),
                             now, now))
        with closing(self._connect()) as db:
            db.execute("BEGIN IMMEDIATE")
            if max_active_tasks is not None:
                if max_active_tasks < len(prepared):
                    db.rollback()
                    raise ValueError("The active task limit is smaller than this goal plan.")
                active_tasks = db.execute(
                    "SELECT COUNT(*) FROM tasks WHERE status IN ('pending','running')"
                ).fetchone()[0]
                if active_tasks + len(prepared) > max_active_tasks:
                    db.rollback()
                    raise ValueError("Background task capacity is full. Finish or cancel existing work first.")
            if max_active_goals is not None:
                if max_active_goals < 1:
                    db.rollback()
                    raise ValueError("The active goal limit must be positive.")
                active_goals = db.execute(
                    """SELECT COUNT(*) FROM goals AS goal WHERE EXISTS (
                           SELECT 1 FROM tasks AS task
                           WHERE json_extract(task.payload_json, '$.goal_id')=goal.goal_id
                             AND task.status IN ('pending','running')
                       )"""
                ).fetchone()[0]
                if active_goals >= max_active_goals:
                    db.rollback()
                    raise ValueError("The active goal limit is full. Finish or cancel an existing goal first.")
            db.execute("INSERT INTO goals(goal_id,goal_text,plan_json,created_at) VALUES(?,?,?,?)",
                       (goal_id, goal_text.strip(), plan_json, now))
            db.executemany(
                """INSERT INTO tasks(task_id,description,payload_json,status,created_at,updated_at)
                   VALUES(?,?,?,'pending',?,?)""", prepared)
            ids = [item[0] for item in prepared]
            rows = db.execute(
                f"SELECT * FROM tasks WHERE task_id IN ({','.join('?' for _ in ids)})", ids
            ).fetchall()
            db.commit()
        by_id = {row["task_id"]: self._decode(row) for row in rows}
        return [by_id[item[0]] for item in prepared]

    def list_goals(self) -> list[dict[str, Any]]:
        """Return persisted goals in creation order for the autonomous supervisor."""
        with closing(self._connect()) as db:
            rows = db.execute("SELECT * FROM goals ORDER BY created_at, goal_id").fetchall()
        return [{
            "goal_id": row["goal_id"], "goal": row["goal_text"],
            "plan": json.loads(row["plan_json"]), "created_at": row["created_at"],
            "evaluation": json.loads(row["evaluation_json"]) if row["evaluation_json"] else None,
            "evaluated_at": row["evaluated_at"],
        } for row in rows]

    def get_goal(self, goal_id: str) -> dict[str, Any] | None:
        with closing(self._connect()) as db:
            row = db.execute("SELECT * FROM goals WHERE goal_id=?", (goal_id,)).fetchone()
        if row is None:
            return None
        return {
            "goal_id": row["goal_id"], "goal": row["goal_text"],
            "plan": json.loads(row["plan_json"]), "created_at": row["created_at"],
            "evaluation": json.loads(row["evaluation_json"]) if row["evaluation_json"] else None,
            "evaluated_at": row["evaluated_at"],
        }

    def save_goal_evaluation(self, goal_id: str, evaluation: dict[str, Any]) -> dict[str, Any]:
        """Save one validated evaluation only after every reasoning step completed."""
        encoded = json.dumps(evaluation, ensure_ascii=False, separators=(",", ":"), allow_nan=False)
        now = self.clock()
        with closing(self._connect()) as db:
            db.execute("BEGIN IMMEDIATE")
            goal = db.execute("SELECT evaluation_json FROM goals WHERE goal_id=?", (goal_id,)).fetchone()
            if goal is None:
                db.rollback()
                raise ValueError("Goal not found.")
            if goal["evaluation_json"] is not None:
                db.rollback()
                raise ValueError("Goal already has a recorded evaluation.")
            states = db.execute(
                """SELECT status, COUNT(*) AS count FROM tasks
                   WHERE json_extract(payload_json, '$.goal_id')=? GROUP BY status""",
                (goal_id,),
            ).fetchall()
            if not states or any(row["status"] != "completed" for row in states):
                db.rollback()
                raise ValueError("Every goal step must be completed before evaluation.")
            changed = db.execute(
                """UPDATE goals SET evaluation_json=?, evaluated_at=?
                   WHERE goal_id=? AND evaluation_json IS NULL""",
                (encoded, now, goal_id),
            ).rowcount
            if changed != 1:
                db.rollback()
                raise ValueError("Goal evaluation could not be recorded.")
            db.commit()
        return self.get_goal(goal_id)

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
            active = db.execute(
                """SELECT task_id, attempts FROM tasks
                   WHERE json_extract(payload_json, '$.goal_id')=?
                   AND status IN ('pending','running')""",
                (goal_id,),
            ).fetchall()
            db.execute(
                """UPDATE tasks SET status='cancelled', lease_owner=NULL, lease_until=NULL,
                   updated_at=?
                   WHERE json_extract(payload_json, '$.goal_id')=?
                   AND status IN ('pending','running')""",
                (now, goal_id),
            )
            for item in active:
                db.execute(
                    """UPDATE task_attempts SET finished_at=?, outcome='cancelled',
                       error='Goal cancelled by owner.'
                       WHERE task_id=? AND attempt_number=? AND finished_at IS NULL""",
                    (now, item["task_id"], item["attempts"]),
                )
            rows = db.execute(
                """SELECT * FROM tasks WHERE json_extract(payload_json, '$.goal_id')=?
                   ORDER BY CAST(json_extract(payload_json, '$.step') AS INTEGER), created_at""",
                (goal_id,),
            ).fetchall()
            db.commit()
        return [self._decode(row) for row in rows]
