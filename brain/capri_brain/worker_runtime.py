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
# Synchronous handlers run in a thread and cannot be forcibly stopped by asyncio.
# Keep them bounded and side-effect-free; use async handlers for work that must
# respond promptly to cancellation or lease loss.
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

    async def _renew_until_stopped(self, task_id: str) -> bool:
        """Return False if this worker loses its lease while a handler is running."""
        interval = max(0.005, self.lease_seconds / 3)
        while True:
            await asyncio.sleep(interval)
            renewed = await asyncio.to_thread(
                self.store.renew_lease, task_id, self.worker_id,
                lease_seconds=self.lease_seconds,
            )
            if not renewed:
                return False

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

        handler_task = asyncio.create_task(self._invoke_handler(handler, task.payload.get("input", {})))
        heartbeat_task = asyncio.create_task(self._renew_until_stopped(task.task_id))
        try:
            done, _ = await asyncio.wait(
                {handler_task, heartbeat_task}, return_when=asyncio.FIRST_COMPLETED
            )
            if heartbeat_task in done and handler_task not in done:
                # Ownership was lost (for example, task cancellation or lease expiry).
                # Stop this handler and never publish its result as authoritative.
                handler_task.cancel()
                try:
                    await handler_task
                except asyncio.CancelledError:
                    pass
                logger.warning("Worker lost task lease; discarded handler outcome: %s", task.task_id)
                return self.store.get(task.task_id)
            outcome = await handler_task
            if not isinstance(outcome, dict):
                raise TypeError("Task handler must return a JSON-object result.")
            return await asyncio.to_thread(
                self.store.complete, task.task_id, self.worker_id, outcome
            )
        except asyncio.CancelledError:
            # Stop and drain the async handler before propagating shutdown. The lease
            # remains intact so another worker can recover it after expiry; a late
            # handler result is never published by this worker.
            handler_task.cancel()
            await asyncio.gather(handler_task, return_exceptions=True)
            raise
        except Exception as exc:
            logger.exception("Capri task handler failed (task_id=%s)", task.task_id)
            evidence = f"{type(exc).__name__}: {exc}"[:4000]
            try:
                return await asyncio.to_thread(
                    self.store.fail, task.task_id, self.worker_id, evidence
                )
            except ValueError:
                logger.warning("Task lease expired before failure could be recorded: %s", task.task_id)
                return self.store.get(task.task_id)
        finally:
            heartbeat_task.cancel()
            try:
                await heartbeat_task
            except asyncio.CancelledError:
                pass

    @staticmethod
    async def _invoke_handler(handler: TaskHandler, task_input: dict[str, Any]) -> Any:
        # Async handlers can cooperate with cancellation. A sync handler is
        # isolated in a thread for event-loop responsiveness, not termination.
        if inspect.iscoroutinefunction(handler):
            return await handler(task_input)
        outcome = await asyncio.to_thread(handler, task_input)
        if inspect.isawaitable(outcome):
            return await outcome
        return outcome

    async def run_forever(self) -> None:
        self._stop.clear()
        while not self._stop.is_set():
            running = asyncio.create_task(self.run_once())
            stopping = asyncio.create_task(self._stop.wait())
            try:
                done, _ = await asyncio.wait(
                    {running, stopping}, return_when=asyncio.FIRST_COMPLETED
                )
                if stopping in done and self._stop.is_set():
                    # stop() must interrupt an active async handler, not merely
                    # prevent the next poll. run_once drains cancellation safely.
                    running.cancel()
                    await asyncio.gather(running, return_exceptions=True)
                    break

                stopping.cancel()
                await asyncio.gather(stopping, return_exceptions=True)
                task = await running
            finally:
                # If the supervisor itself is cancelled or run_once raises,
                # asyncio.wait does not clean up its child tasks automatically.
                for child in (running, stopping):
                    if not child.done():
                        child.cancel()
                await asyncio.gather(running, stopping, return_exceptions=True)

            if task is None and not self._stop.is_set():
                try:
                    await asyncio.wait_for(self._stop.wait(), timeout=self.poll_seconds)
                except asyncio.TimeoutError:
                    pass

    def stop(self) -> None:
        self._stop.set()
