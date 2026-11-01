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
