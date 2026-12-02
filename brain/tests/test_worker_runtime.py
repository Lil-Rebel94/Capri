import asyncio

import pytest

from capri_brain.task_runtime import CapriTaskStore
from capri_brain.worker_runtime import CapriWorker


def test_worker_executes_only_registered_handler(tmp_path):
    store = CapriTaskStore(tmp_path / 'worker.db')
    task = store.enqueue('Add two numbers', {'kind': 'math.add', 'input': {'a': 2, 'b': 3}})
    worker = CapriWorker(
        store, worker_id='worker-1',
        handlers={'math.add': lambda data: {'sum': data['a'] + data['b']}},
    )
    completed = asyncio.run(worker.run_once())
    assert completed.task_id == task.task_id
    assert completed.status == 'completed'
    assert completed.result == {'sum': 5}


def test_worker_records_unknown_handler_as_failure(tmp_path):
    store = CapriTaskStore(tmp_path / 'worker.db')
    task = store.enqueue('Unknown operation', {'kind': 'not.registered', 'input': {}})
    worker = CapriWorker(store, worker_id='worker-1', handlers={})
    failed = asyncio.run(worker.run_once())
    assert failed.task_id == task.task_id
    assert failed.status == 'failed'
    assert 'No registered handler' in failed.error


def test_worker_records_handler_exception(tmp_path):
    store = CapriTaskStore(tmp_path / 'worker.db')
    task = store.enqueue('Fail deliberately', {'kind': 'test.fail', 'input': {}})

    def fail(_data):
        raise RuntimeError('test failure evidence')

    worker = CapriWorker(store, worker_id='worker-1', handlers={'test.fail': fail})
    failed = asyncio.run(worker.run_once())
    assert failed.task_id == task.task_id
    assert failed.status == 'failed'
    assert 'RuntimeError: test failure evidence' == failed.error


def test_worker_accepts_async_handler(tmp_path):
    store = CapriTaskStore(tmp_path / 'worker.db')
    store.enqueue('Async operation', {'kind': 'test.async', 'input': {'value': 7}})

    async def handler(data):
        return {'value': data['value'] * 2}

    worker = CapriWorker(store, worker_id='worker-1', handlers={'test.async': handler})
    result = asyncio.run(worker.run_once())
    assert result.status == 'completed'
    assert result.result == {'value': 14}


def test_worker_rejects_non_object_result(tmp_path):
    store = CapriTaskStore(tmp_path / 'worker.db')
    store.enqueue('Bad handler result', {'kind': 'test.bad', 'input': {}})
    worker = CapriWorker(store, worker_id='worker-1', handlers={'test.bad': lambda _data: 'not-json-object'})
    result = asyncio.run(worker.run_once())
    assert result.status == 'failed'
    assert 'must return a JSON-object' in result.error



def test_worker_renews_lease_during_long_async_handler(tmp_path):
    store = CapriTaskStore(tmp_path / 'heartbeat.db')
    task = store.enqueue('Long async operation', {'kind': 'test.slow', 'input': {}})

    async def slow_handler(_data):
        await asyncio.sleep(0.9)
        return {'finished': True}

    # Generous lease so loaded CI runners cannot delay a heartbeat past expiry.
    worker = CapriWorker(
        store, worker_id='worker-heartbeat',
        handlers={'test.slow': slow_handler}, lease_seconds=0.3,
    )
    result = asyncio.run(worker.run_once())
    assert result.task_id == task.task_id
    assert result.status == 'completed'
    assert result.result == {'finished': True}


def test_worker_stops_handler_after_lease_is_cancelled(tmp_path):
    store = CapriTaskStore(tmp_path / 'lost-lease.db')
    task = store.enqueue('Cancellable operation', {'kind': 'test.wait', 'input': {}})
    started = asyncio.Event()
    cancelled = asyncio.Event()

    async def waiting_handler(_data):
        started.set()
        try:
            await asyncio.sleep(5)
        except asyncio.CancelledError:
            cancelled.set()
            raise

    async def scenario():
        worker = CapriWorker(
            store, worker_id='worker-lost',
            handlers={'test.wait': waiting_handler}, lease_seconds=0.15,
        )
        running = asyncio.create_task(worker.run_once())
        await started.wait()
        await asyncio.to_thread(store.cancel, task.task_id)
        result = await asyncio.wait_for(running, timeout=1)
        assert result.status == 'cancelled'
        assert cancelled.is_set()

    asyncio.run(scenario())


def test_worker_stop_cancels_and_drains_active_async_handler(tmp_path):
    store = CapriTaskStore(tmp_path / 'stop-running.db')
    task = store.enqueue('Stop active work', {'kind': 'test.wait', 'input': {}})
    started = asyncio.Event()
    cancelled = asyncio.Event()

    async def waiting_handler(_data):
        started.set()
        try:
            await asyncio.sleep(5)
        except asyncio.CancelledError:
            cancelled.set()
            raise

    async def scenario():
        worker = CapriWorker(
            store, worker_id='worker-stop',
            handlers={'test.wait': waiting_handler}, lease_seconds=10,
        )
        running = asyncio.create_task(worker.run_forever())
        await asyncio.wait_for(started.wait(), timeout=1)
        worker.stop()
        await asyncio.wait_for(running, timeout=1)
        assert cancelled.is_set()

    asyncio.run(scenario())
    current = store.get(task.task_id)
    assert current.status == 'running'
    assert current.lease_owner == 'worker-stop'


def test_supervisor_cancellation_drains_active_worker_child(tmp_path):
    store = CapriTaskStore(tmp_path / "supervisor-cancel.db")
    task = store.enqueue("Cancel the worker supervisor", {"kind": "test.wait", "input": {}})
    started = asyncio.Event()
    cancelled = asyncio.Event()

    async def waiting_handler(_data):
        started.set()
        try:
            await asyncio.sleep(5)
        except asyncio.CancelledError:
            cancelled.set()
            raise

    async def scenario():
        worker = CapriWorker(
            store, worker_id="worker-supervisor-cancel",
            handlers={"test.wait": waiting_handler},
        )
        supervisor = asyncio.create_task(worker.run_forever())
        await asyncio.wait_for(started.wait(), timeout=1)
        supervisor.cancel()
        with pytest.raises(asyncio.CancelledError):
            await asyncio.wait_for(supervisor, timeout=1)
        assert cancelled.is_set()

    asyncio.run(scenario())
    current = store.get(task.task_id)
    assert current.status == "running"
    assert current.lease_owner == "worker-supervisor-cancel"

def test_worker_shutdown_cancels_and_drains_async_handler(tmp_path):
    store = CapriTaskStore(tmp_path / 'shutdown.db')
    task = store.enqueue('Wait for shutdown', {'kind': 'test.wait', 'input': {}})
    started = asyncio.Event()
    cancelled = asyncio.Event()

    async def waiting_handler(_data):
        started.set()
        try:
            await asyncio.sleep(5)
        except asyncio.CancelledError:
            cancelled.set()
            raise

    async def scenario():
        worker = CapriWorker(store, worker_id='worker-shutdown',
                             handlers={'test.wait': waiting_handler})
        running = asyncio.create_task(worker.run_once())
        await started.wait()
        running.cancel()
        with pytest.raises(asyncio.CancelledError):
            await running
        assert cancelled.is_set()
        # Shutdown does not falsely complete/fail the task; its lease is left for
        # normal expiry recovery by the next worker.
        current = store.get(task.task_id)
        assert current.status == 'running'
        assert current.lease_owner == 'worker-shutdown'

    asyncio.run(scenario())
