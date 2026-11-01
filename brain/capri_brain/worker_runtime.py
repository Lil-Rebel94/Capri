"""Explicit-handler worker loop for Capri's durable task queue.

Only task kinds registered by application code can execute. Unknown kinds fail
with an auditable error; payloads are never interpreted as shell commands/code.
"""
from __future__ import annotations

import asyncio
import inspect
import logging
from collections.abc import Awaitable, Callable
from typing import Any

from .task_runtime import CapriTask, CapriTaskStore

logger = logging.getLogger(__name__)
TaskHandler = Callable[[dict[str, Any]], dict[str, Any] | Awaitable[dict[str, Any]]]


class CapriWorker:
    def __init__(
        self,
        store: CapriTaskStore,
        *,
        worker_id: str,
        handlers: dict[str, TaskHandler],
        poll_seconds: float = 1.0,
        lease_seconds: float = 120.0,
    ) -> None:
        if not worker_id.strip():
            raise ValueError("Worker ID is required.")
        if poll_seconds <= 0 or lease_seconds <= 0:
            raise ValueError("Polling and lease durations must be positive.")
        self.store = store
        self.worker_id = worker_id
        self.handlers = dict(handlers)
        self.poll_seconds = poll_seconds
        self.lease_seconds = lease_seconds
        self._stop = asyncio.Event()

    async def run_once(self) -> CapriTask | None:
        task = await asyncio.to_thread(
            self.store.claim_next, self.worker_id, lease_seconds=self.lease_seconds
        )
        if task is None:
            return None

        kind = task.payload.get("kind")
        handler = self.handlers.get(kind) if isinstance(kind, str) else None
        if handler is None:
            error = f"No registered handler for task kind: {kind!r}"
            await asyncio.to_thread(self.store.fail, task.task_id, self.worker_id, error)
            return self.store.get(task.task_id)

        try:
            outcome = handler(task.payload.get("input", {}))
            if inspect.isawaitable(outcome):
                outcome = await outcome
            if not isinstance(outcome, dict):
                raise TypeError("Task handler must return a JSON-object result.")
            return await asyncio.to_thread(
                self.store.complete, task.task_id, self.worker_id, outcome
            )
        except asyncio.CancelledError:
            # Leave the lease intact; it expires and is recoverable by another worker.
            raise
        except Exception as exc:
            logger.exception("Capri task handler failed (task_id=%s)", task.task_id)
            evidence = f"{type(exc).__name__}: {exc}"[:4000]
            try:
                return await asyncio.to_thread(
                    self.store.fail, task.task_id, self.worker_id, evidence
                )
            except ValueError:
                # Lease may have expired while the handler was running.
                logger.warning("Task lease expired before failure could be recorded: %s", task.task_id)
                return self.store.get(task.task_id)

    async def run_forever(self) -> None:
        self._stop.clear()
        while not self._stop.is_set():
            task = await self.run_once()
            if task is None:
                try:
                    await asyncio.wait_for(self._stop.wait(), timeout=self.poll_seconds)
                except asyncio.TimeoutError:
                    pass

    def stop(self) -> None:
        self._stop.set()
