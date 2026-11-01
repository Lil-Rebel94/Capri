import pytest

from capri_brain.task_runtime import CapriTaskStore


def test_task_survives_store_restart(tmp_path):
    path = tmp_path / "capri.sqlite3"
    first = CapriTaskStore(path)
    task = first.enqueue("Inspect the device inventory", {"target": "paired-device"})
    second = CapriTaskStore(path)
    restored = second.get(task.task_id)
    assert restored is not None
    assert restored.status == "pending"
    assert restored.payload == {"target": "paired-device"}


def test_claim_complete_and_reject_wrong_worker(tmp_path):
    store = CapriTaskStore(tmp_path / "tasks.db")
    task = store.enqueue("Summarize verified observations")
    claimed = store.claim_next("worker-a", lease_seconds=30)
    assert claimed.task_id == task.task_id
    assert claimed.status == "running"
    assert claimed.attempts == 1
    with pytest.raises(ValueError):
        store.complete(task.task_id, "worker-b", {"summary": "wrong owner"})
    done = store.complete(task.task_id, "worker-a", {"summary": "verified"})
    assert done.status == "completed"
    assert done.result == {"summary": "verified"}
    assert store.claim_next("worker-b") is None


def test_expired_lease_recovers_task_for_another_worker(tmp_path):
    now = [1000.0]
    store = CapriTaskStore(tmp_path / "tasks.db", clock=lambda: now[0])
    task = store.enqueue("Resume after worker interruption")
    first = store.claim_next("worker-a", lease_seconds=5)
    assert first.task_id == task.task_id
    now[0] += 6
    second = store.claim_next("worker-b", lease_seconds=10)
    assert second.task_id == task.task_id
    assert second.lease_owner == "worker-b"
    assert second.attempts == 2
    with pytest.raises(ValueError):
        store.complete(task.task_id, "worker-a", {"incorrect": True})


def test_failure_preserves_error_evidence(tmp_path):
    store = CapriTaskStore(tmp_path / "tasks.db")
    task = store.enqueue("Run a bounded test")
    store.claim_next("worker-a")
    failed = store.fail(task.task_id, "worker-a", "TimeoutError: worker unavailable")
    assert failed.status == "failed"
    assert failed.error == "TimeoutError: worker unavailable"


def test_cancel_and_input_validation(tmp_path):
    store = CapriTaskStore(tmp_path / "tasks.db")
    with pytest.raises(ValueError):
        store.enqueue("   ")
    task = store.enqueue("Do not execute this task")
    cancelled = store.cancel(task.task_id)
    assert cancelled.status == "cancelled"
    with pytest.raises(ValueError):
        store.cancel(task.task_id)
    with pytest.raises(ValueError):
        store.claim_next("worker-a", lease_seconds=0)



def test_goal_tasks_are_persistently_grouped_and_cancelled(tmp_path):
    path = tmp_path / "goals.db"
    store = CapriTaskStore(path)
    first = store.enqueue("Step one", {"goal_id": "goal-a", "step": 1})
    second = store.enqueue("Step two", {"goal_id": "goal-a", "step": 2})
    other = store.enqueue("Unrelated", {"goal_id": "goal-b", "step": 1})
    restored = CapriTaskStore(path)
    assert [task.task_id for task in restored.list_goal_tasks("goal-a")] == [
        first.task_id, second.task_id
    ]
    cancelled = restored.cancel_goal("goal-a")
    assert [task.status for task in cancelled] == ["cancelled", "cancelled"]
    assert restored.get(other.task_id).status == "pending"
