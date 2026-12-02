"""Immutable owner-review proposals for Capri self-improvement.

Drafts are records only: this module never writes source files, applies patches,
runs code, or grants permissions. Approval belongs to the trusted Android
biometric broker and is intentionally not exposed by this gateway API.
"""
from __future__ import annotations

import hashlib
import hmac
import json
import re
import sqlite3
import time
import uuid
from contextlib import closing
from pathlib import Path
from typing import Any


class ProposalIntegrityError(RuntimeError):
    """Raised when stored proposal bytes no longer match their fingerprint."""


class ImprovementProposalStore:
    STATUSES = {"pending_owner_review", "declined", "deferred", "withdrawn"}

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
                CREATE TABLE IF NOT EXISTS improvement_proposals (
                    proposal_id TEXT PRIMARY KEY,
                    content_hash TEXT NOT NULL UNIQUE,
                    canonical_json TEXT NOT NULL,
                    status TEXT NOT NULL CHECK(status IN
                      ('pending_owner_review','declined','deferred','withdrawn')),
                    created_at REAL NOT NULL,
                    updated_at REAL NOT NULL
                )
            """)
            db.execute("CREATE INDEX IF NOT EXISTS idx_improvement_status_created ON improvement_proposals(status, created_at)")

    @staticmethod
    def _canonical(payload: dict[str, Any]) -> str:
        return json.dumps(payload, ensure_ascii=False, sort_keys=True,
                          separators=(",", ":"), allow_nan=False)

    @staticmethod
    def _public(row: sqlite3.Row) -> dict[str, Any]:
        raw = row["canonical_json"]
        try:
            body = json.loads(raw)
            expected_keys = {
                "title", "summary", "rationale", "patch", "affected_files",
                "evidence", "risk", "rollback",
            }
            if not isinstance(body, dict) or set(body) != expected_keys:
                raise ValueError("Stored proposal schema is invalid.")
            if (any(not isinstance(body[key], str) for key in
                    ("title", "summary", "rationale", "patch", "risk", "rollback"))
                    or not isinstance(body["affected_files"], list)
                    or not isinstance(body["evidence"], list)):
                raise ValueError("Stored proposal field types are invalid.")
            canonical = ImprovementProposalStore._canonical(body)
            fingerprint = hashlib.sha256(canonical.encode("utf-8")).hexdigest()
        except (TypeError, ValueError, json.JSONDecodeError) as exc:
            raise ProposalIntegrityError("Stored proposal content failed its integrity check: not valid canonical JSON.") from exc
        if canonical != raw or not hmac.compare_digest(fingerprint, row["content_hash"]):
            raise ProposalIntegrityError("Stored proposal content failed its SHA-256 integrity check.")
        return {
            "proposal_id": row["proposal_id"],
            "content_hash": row["content_hash"],
            "status": row["status"],
            "created_at": row["created_at"],
            "updated_at": row["updated_at"],
            **body,
            "approval": "not_granted",
            "execution": "not_available",
            "integrity_verified": True,
        }

    def create(self, *, title: str, summary: str, rationale: str,
               patch: str, affected_files: list[str], evidence: list[str],
               risk: str, rollback: str) -> dict[str, Any]:
        values = [title, summary, rationale, patch, risk, rollback]
        if any(not isinstance(v, str) or not v.strip() for v in values):
            raise ValueError("Every proposal text field must be non-empty.")
        if len(title) > 160 or len(summary) > 2000 or len(rationale) > 4000:
            raise ValueError("Proposal title, summary, or rationale exceeds its limit.")
        if len(patch) > 40000 or len(risk) > 3000 or len(rollback) > 3000:
            raise ValueError("Proposal patch, risk, or rollback exceeds its limit.")
        if not isinstance(affected_files, list) or not isinstance(evidence, list):
            raise ValueError("Affected files and evidence must be lists.")
        if not 1 <= len(affected_files) <= 20 or len(evidence) > 20:
            raise ValueError("Proposal must list 1–20 affected files and at most 20 evidence references.")
        safe_path = re.compile(r"[A-Za-z0-9_.-]+(?:/[A-Za-z0-9_.-]+)*")
        if any(not isinstance(p, str) or not p.strip() or len(p) > 240
               or not safe_path.fullmatch(p)
               or any(part in {".", ".."} for part in p.split("/"))
               for p in affected_files):
            raise ValueError("Affected file paths must be safe repository-relative paths.")
        if len(set(affected_files)) != len(affected_files):
            raise ValueError("Affected file paths must be unique.")
        if any(not isinstance(e, str) or not e.strip() or len(e) > 1000 for e in evidence):
            raise ValueError("Evidence references must be non-empty and at most 1000 characters.")
        body = {
            "title": title.strip(), "summary": summary.strip(),
            "rationale": rationale.strip(), "patch": patch,
            "affected_files": affected_files, "evidence": evidence,
            "risk": risk.strip(), "rollback": rollback.strip(),
        }
        canonical = self._canonical(body)
        fingerprint = hashlib.sha256(canonical.encode("utf-8")).hexdigest()
        now = self.clock()
        proposal_id = str(uuid.uuid4())
        with closing(self._connect()) as db:
            db.execute("BEGIN IMMEDIATE")
            try:
                db.execute(
                    """INSERT INTO improvement_proposals
                       (proposal_id,content_hash,canonical_json,status,created_at,updated_at)
                       VALUES(?,?,?,'pending_owner_review',?,?)""",
                    (proposal_id, fingerprint, canonical, now, now),
                )
            except sqlite3.IntegrityError:
                db.rollback()
                raise ValueError("An identical proposal already exists.") from None
            db.commit()
            row = db.execute(
                "SELECT * FROM improvement_proposals WHERE proposal_id=?",
                (proposal_id,),
            ).fetchone()
        return self._public(row)

    def get(self, proposal_id: str) -> dict[str, Any] | None:
        with closing(self._connect()) as db:
            row = db.execute(
                "SELECT * FROM improvement_proposals WHERE proposal_id=?",
                (proposal_id,),
            ).fetchone()
        return self._public(row) if row else None

    def list_recent(self, *, limit: int = 30) -> list[dict[str, Any]]:
        if not 1 <= limit <= 100:
            raise ValueError("Proposal list limit must be between 1 and 100.")
        with closing(self._connect()) as db:
            rows = db.execute(
                "SELECT * FROM improvement_proposals ORDER BY created_at DESC LIMIT ?",
                (limit,),
            ).fetchall()
        return [self._public(row) for row in rows]

    def set_review_state(self, proposal_id: str, status: str) -> dict[str, Any] | None:
        """Record decline/defer/withdraw only; approval is deliberately absent."""
        if status not in {"declined", "deferred", "withdrawn"}:
            raise ValueError("Only decline, defer, or withdraw can be recorded here.")
        now = self.clock()
        with closing(self._connect()) as db:
            db.execute("BEGIN IMMEDIATE")
            row = db.execute(
                "SELECT * FROM improvement_proposals WHERE proposal_id=?",
                (proposal_id,),
            ).fetchone()
            if row is None:
                db.rollback()
                return None
            # Do not mutate even a non-approval status if stored proposal bytes
            # no longer match the fingerprint Raven would be reviewing.
            self._public(row)
            if row["status"] != "pending_owner_review":
                db.rollback()
                raise ValueError("Only a pending proposal can change review state.")
            db.execute(
                "UPDATE improvement_proposals SET status=?,updated_at=? WHERE proposal_id=?",
                (status, now, proposal_id),
            )
            db.commit()
        return self.get(proposal_id)
