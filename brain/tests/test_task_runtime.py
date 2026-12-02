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



def test_task_payload_rejects_non_finite_json_numbers_before_persisting(tmp_path):
    store = CapriTaskStore(tmp_path / "strict-json.db")
    with pytest.raises(ValueError):
        store.enqueue("Reject NaN", {"measurement": float("nan")})
    with pytest.raises(ValueError):
        store.enqueue_many([
            ("Valid task", {"value": 1}),
            ("Reject infinity", {"measurement": float("inf")}),
        ])
    assert store.list_tasks() == []


def test_task_result_rejects_non_finite_json_numbers_without_finishing_task(tmp_path):
    store = CapriTaskStore(tmp_path / "strict-result.json.db")
    task = store.enqueue("Complete with strict JSON")
    store.claim_next("worker-a")
    with pytest.raises(ValueError):
        store.complete(task.task_id, "worker-a", {"measurement": float("nan")})
    assert store.get(task.task_id).status == "running"
    completed = store.complete(task.task_id, "worker-a", {"measurement": 1.0})
    assert completed.status == "completed"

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



def test_goal_steps_wait_for_previous_step_to_complete(tmp_path):
    store = CapriTaskStore(tmp_path / "dependencies.db")
    steps = store.enqueue_many([
        ("Goal step one", {"goal_id": "ordered", "step": 1}),
        ("Goal step two", {"goal_id": "ordered", "step": 2}),
    ])
    first = store.claim_next("worker-a")
    assert first.task_id == steps[0].task_id
    # A second worker cannot claim step two while step one is running.
    assert store.claim_next("worker-b") is None
    store.complete(first.task_id, "worker-a", {"evidence": "step one complete"})
    second = store.claim_next("worker-b")
    assert second.task_id == steps[1].task_id


def test_enqueue_many_validates_before_persisting_any_task(tmp_path):
    store = CapriTaskStore(tmp_path / "atomic.db")
    with pytest.raises(ValueError):
        store.enqueue_many([
            ("Valid first task", {"ok": True}),
            ("   ", {"ok": False}),
        ])
    assert store.list_tasks() == []



def test_lease_renewal_extends_only_current_unexpired_owner(tmp_path):
    now = [100.0]
    store = CapriTaskStore(tmp_path / "renew.db", clock=lambda: now[0])
    task = store.enqueue("Long-running work")
    claimed = store.claim_next("worker-a", lease_seconds=5)
    assert claimed.task_id == task.task_id
    assert store.renew_lease(task.task_id, "worker-a", lease_seconds=20)
    assert store.get(task.task_id).lease_until == 120.0
    assert not store.renew_lease(task.task_id, "worker-b", lease_seconds=20)
    now[0] = 121.0
    assert not store.renew_lease(task.task_id, "worker-a", lease_seconds=20)


def test_failure_history_and_diagnosed_retry(tmp_path):
    store = CapriTaskStore(tmp_path / "retry.db")
    task = store.enqueue("Perform bounded operation", {"method": "A"})
    store.claim_next("worker-a")
    store.fail(task.task_id, "worker-a", "TimeoutError: method A timed out")
    with pytest.raises(ValueError):
        store.requeue_failed(task.task_id, diagnosis=" ", revised_payload={"method": "B"})
    with pytest.raises(ValueError):
        store.requeue_failed(task.task_id, diagnosis="Same method failed.", revised_payload={"method": "A"})
    pending = store.requeue_failed(
        task.task_id,
        diagnosis="Method A timed out; use method B and verify the response.",
        revised_payload={"method": "B"},
    )
    assert pending.status == "pending"
    assert pending.attempts == 1
    history = store.list_attempts(task.task_id)
    assert len(history) == 1
    assert history[0]["outcome"] == "failed"
    assert "method B" in history[0]["diagnosis"]
    second = store.claim_next("worker-b")
    assert second.attempts == 2
    store.complete(task.task_id, "worker-b", {"verified": True})
    assert [item["outcome"] for item in store.list_attempts(task.task_id)] == ["failed", "completed"]


def test_expired_lease_is_preserved_in_attempt_history(tmp_path):
    now = [100.0]
    store = CapriTaskStore(tmp_path / "lease-history.db", clock=lambda: now[0])
    task = store.enqueue("Recover interrupted work")
    store.claim_next("worker-a", lease_seconds=5)
    now[0] = 106.0
    recovered = store.claim_next("worker-b", lease_seconds=10)
    assert recovered.task_id == task.task_id
    history = store.list_attempts(task.task_id)
    assert history[0]["outcome"] == "lease_expired"
    assert history[0]["error"]



def test_retry_policy_limits_repeated_strategy_even_when_payload_changes(tmp_path):
    store = CapriTaskStore(tmp_path / "strategy-limit.db")
    task = store.enqueue("Recover with an alternate method", {
        "strategy_key": "method-a", "prompt": "initial"
    })

    first = store.claim_next("worker-a")
    store.fail(first.task_id, "worker-a", "method A failed")
    store.requeue_failed(
        task.task_id,
        diagnosis="Method A failed; switch to method B.",
        revised_payload={"strategy_key": "method-b", "prompt": "alternate route"},
    )

    second = store.claim_next("worker-b")
    store.fail(second.task_id, "worker-b", "method B failed once")
    store.requeue_failed(
        task.task_id,
        diagnosis="Method B failed once; adjust its parameters and gather evidence.",
        revised_payload={"strategy_key": "method-b", "prompt": "alternate route with adjusted parameters"},
    )

    third = store.claim_next("worker-c")
    store.fail(third.task_id, "worker-c", "method B failed twice")
    with pytest.raises(ValueError, match="repeat limit"):
        store.requeue_failed(
            task.task_id,
            diagnosis="The same method still failed; do not loop.",
            revised_payload={"strategy_key": "method-b", "prompt": "one more minor variation"},
        )
    assert store.get(task.task_id).status == "failed"
    assert len(store.list_attempts(task.task_id)) == 3


def test_cancelled_running_task_closes_attempt_history(tmp_path):
    store = CapriTaskStore(tmp_path / "cancel-history.db")
    task = store.enqueue("Cancel this operation")
    store.claim_next("worker-a")
    cancelled = store.cancel(task.task_id)
    assert cancelled.status == "cancelled"
    attempt = store.list_attempts(task.task_id)[0]
    assert attempt["outcome"] == "cancelled"
    assert attempt["finished_at"] is not None
    # A late worker response must not overwrite the owner's terminal cancellation.
    with pytest.raises(ValueError, match="not actively leased"):
        store.complete(task.task_id, "worker-a", {"late_result": True})
    assert store.get(task.task_id).status == "cancelled"


def test_goal_index_survives_store_restart(tmp_path):
    path = tmp_path / "goal-index.db"
    first = CapriTaskStore(path)
    first.enqueue_goal("goal-index", "Inspect the authorized device inventory", [
        {"title": "Inventory", "prompt": "List known, permitted devices."}
    ])
    second = CapriTaskStore(path)
    goals = second.list_goals()
    assert len(goals) == 1
    assert goals[0]["goal_id"] == "goal-index"
    assert goals[0]["goal"] == "Inspect the authorized device inventory"
    assert goals[0]["evaluation"] is None
    assert len(second.list_goal_tasks("goal-index")) == 1

def test_active_task_quota_is_enforced_transactionally(tmp_path):
    store = CapriTaskStore(tmp_path / "task-quota.db")
    first = store.enqueue("First task", max_active_tasks=1)
    assert first.status == "pending"
    with pytest.raises(ValueError, match="capacity is full"):
        store.enqueue("Second task", max_active_tasks=1)
    assert len(store.list_tasks()) == 1


def test_goal_task_and_goal_quotas_are_enforced(tmp_path):
    store = CapriTaskStore(tmp_path / "goal-quota.db")
    store.enqueue_goal("goal-one", "First goal", [
        {"title": "Step one", "prompt": "Reason about the first step."},
    ], max_active_tasks=2, max_active_goals=1)
    with pytest.raises(ValueError, match="active goal limit"):
        store.enqueue_goal("goal-two", "Second goal", [
            {"title": "Step one", "prompt": "Reason about the second step."},
        ], max_active_tasks=2, max_active_goals=1)
    assert len(store.list_goals()) == 1


def test_owner_stop_cancels_pending_and_running_tasks(tmp_path):
    now = [1000.0]
    store = CapriTaskStore(tmp_path / "owner-stop.db", clock=lambda: now[0])
    running = store.enqueue("Running work")
    now[0] += 1
    pending = store.enqueue("Pending work")
    store.claim_next("worker-a")
    cancelled_count = store.cancel_active_tasks(reason="Owner powered Capri off.")
    assert cancelled_count == 2
    assert store.get(pending.task_id).status == "cancelled"
    assert store.get(running.task_id).status == "cancelled"
    attempts = store.list_attempts(running.task_id)
    assert attempts[0]["outcome"] == "cancelled"
    assert attempts[0]["error"] == "Owner powered Capri off."



def test_invalid_goal_quotas_roll_back_transaction(tmp_path):
    store = CapriTaskStore(tmp_path / "invalid-goal-quota.db")
    step = [{"title": "Step one", "prompt": "Reason about a bounded question."}]
    with pytest.raises(ValueError, match="smaller than this goal plan"):
        store.enqueue_goal("too-many-steps", "Invalid task quota", step, max_active_tasks=0)
    with pytest.raises(ValueError, match="goal limit must be positive"):
        store.enqueue_goal("invalid-goal-cap", "Invalid goal quota", step,
                           max_active_tasks=2, max_active_goals=0)
    assert store.list_goals() == []
    assert store.list_tasks() == []

def test_active_research_task_count_comes_from_durable_task_ledger(tmp_path):
    store = CapriTaskStore(tmp_path / "research-active-count.db")
    first = store.enqueue("Research one", {"research_agenda_id": "agenda-a"})
    second = store.enqueue("Research two", {"research_agenda_id": "agenda-a"})
    store.enqueue("Other agenda", {"research_agenda_id": "agenda-b"})
    store.enqueue("Unrelated task", {"goal_id": "goal-a"})
    assert store.count_active_research_tasks("agenda-a") == 2
    store.claim_next("worker-a")
    store.cancel(first.task_id)
    assert store.count_active_research_tasks("agenda-a") == 1
    assert store.count_active_research_tasks("agenda-b") == 1
    assert store.count_active_research_tasks("missing") == 0
    with pytest.raises(ValueError):
        store.count_active_research_tasks(" ")


def test_research_enqueue_is_idempotent_and_enforces_agenda_quota(tmp_path):
    store = CapriTaskStore(tmp_path / "research-enqueue.db")
    first, created = store.enqueue_research_task(
        agenda_id="agenda-a", cycle_id="cycle-one",
        candidate_key="stable-candidate-key", topic="Capri architecture",
        query="Capri architecture research", max_active_tasks=4,
        max_agenda_active_tasks=1, max_daily_tasks=1,
    )
    assert created is True
    assert first.status == "pending"
    assert first.payload["research_agenda_id"] == "agenda-a"
    assert store.count_active_research_tasks("agenda-a") == 1
    assert store.count_daily_research_tasks("agenda-a") == 1

    restored, created_again = store.enqueue_research_task(
        agenda_id="agenda-a", cycle_id="cycle-retry",
        candidate_key="stable-candidate-key", topic="Capri architecture",
        query="Capri architecture research", max_active_tasks=4,
        max_agenda_active_tasks=1, max_daily_tasks=1,
    )
    assert created_again is False
    assert restored.task_id == first.task_id
    assert len(store.list_tasks()) == 1

    # While the first task is still active, a second candidate hits the agenda cap.
    with pytest.raises(ValueError, match="agenda active-task capacity"):
        store.enqueue_research_task(
            agenda_id="agenda-a", cycle_id="cycle-two",
            candidate_key="second-candidate-key", topic="Capri memory",
            query="Capri memory architecture research", max_active_tasks=4,
            max_agenda_active_tasks=1, max_daily_tasks=2,
        )
    assert len(store.list_tasks()) == 1

    store.cancel(first.task_id)
    assert store.count_active_research_tasks("agenda-a") == 0
    assert store.count_daily_research_tasks("agenda-a") == 1
    with pytest.raises(ValueError, match="daily task quota"):
        store.enqueue_research_task(
            agenda_id="agenda-a", cycle_id="cycle-three",
            candidate_key="third-candidate-key", topic="Capri runtime",
            query="Capri runtime architecture", max_active_tasks=4,
            max_agenda_active_tasks=1, max_daily_tasks=1,
        )
    assert len(store.list_tasks()) == 1


def test_research_daily_quota_resets_at_utc_day_boundary(tmp_path):
    now = [86_399.0]
    store = CapriTaskStore(tmp_path / "research-daily-boundary.db", clock=lambda: now[0])
    first, created = store.enqueue_research_task(
        agenda_id="agenda-a", cycle_id="cycle-one",
        candidate_key="candidate-one", topic="Capri memory",
        query="Capri memory architecture", max_active_tasks=4,
        max_agenda_active_tasks=2, max_daily_tasks=1,
    )
    assert created is True
    assert store.count_daily_research_tasks("agenda-a") == 1

    now[0] = 86_400.0
    assert store.count_daily_research_tasks("agenda-a") == 0
    second, created_second = store.enqueue_research_task(
        agenda_id="agenda-a", cycle_id="cycle-two",
        candidate_key="candidate-two", topic="Capri runtime",
        query="Capri runtime architecture", max_active_tasks=4,
        max_agenda_active_tasks=2, max_daily_tasks=1,
    )
    assert created_second is True
    assert second.task_id != first.task_id
    assert store.count_daily_research_tasks("agenda-a") == 1
