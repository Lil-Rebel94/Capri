import pytest
from capri_brain.research_planner import ResearchPlannerStore


def test_agenda_requires_owner_activation_and_all_runtime_gates(tmp_path):
    store = ResearchPlannerStore(tmp_path / "planner.db")
    store.save_agenda(purpose="Approved study", included_topics=["AI architecture"])
    with pytest.raises(ValueError):
        store.begin_cycle(worker_lease_valid=True, runtime_on=True, cloud_work_enabled=True)
    store.set_active(True)
    with pytest.raises(ValueError):
        store.begin_cycle(worker_lease_valid=False, runtime_on=True, cloud_work_enabled=True)
    cycle = store.begin_cycle(worker_lease_valid=True, runtime_on=True, cloud_work_enabled=True)
    assert cycle["agenda"]["active"]


def test_duplicate_candidates_are_rejected(tmp_path):
    store = ResearchPlannerStore(tmp_path / "planner.db")
    store.save_agenda(purpose="Approved study", included_topics=["AI architecture"])
    store.set_active(True)
    cycle = store.begin_cycle(worker_lease_valid=True, runtime_on=True, cloud_work_enabled=True)
    first = store.record_candidate(cycle_id=cycle["cycle_id"], topic="AI architecture",
        decision="accepted", reason="In scope", task_id="task-a")
    second = store.record_candidate(cycle_id=cycle["cycle_id"], topic=" ai   ARCHITECTURE ",
        decision="accepted", reason="Duplicate", task_id="task-b")
    assert first["decision"] == "accepted"
    assert second["decision"] == "rejected"


def test_candidate_limits_and_revision_pause(tmp_path):
    store = ResearchPlannerStore(tmp_path / "planner.db")
    store.save_agenda(purpose="Approved study", included_topics=["AI architecture"],
                      max_per_cycle=1, max_daily=1, max_active=1)
    store.set_active(True)
    cycle = store.begin_cycle(worker_lease_valid=True, runtime_on=True, cloud_work_enabled=True)
    store.record_candidate(cycle_id=cycle["cycle_id"], topic="First subject",
        decision="accepted", reason="In scope", task_id="task-a")
    with pytest.raises(ValueError, match="Per-cycle"):
        store.record_candidate(cycle_id=cycle["cycle_id"], topic="Second subject",
            decision="accepted", reason="In scope", task_id="task-b")
    revised = store.save_agenda(purpose="New scope", included_topics=["New subject"])
    assert revised["revision"] == 2
    assert revised["active"] is False


def test_agenda_survives_restart_and_expiration_pauses_it(tmp_path):
    now = [1000.0]
    path = tmp_path / "planner.db"
    store = ResearchPlannerStore(path, clock=lambda: now[0])
    store.save_agenda(purpose="Temporary study", included_topics=["Topic"], expires_at=1010.0)
    store.set_active(True)
    cycle = store.begin_cycle(worker_lease_valid=True, runtime_on=True, cloud_work_enabled=True)
    store.record_candidate(cycle_id=cycle["cycle_id"], topic="Recorded topic",
        decision="accepted", reason="In scope", task_id="task-a")
    restored = ResearchPlannerStore(path, clock=lambda: now[0])
    assert restored.get_agenda()["active"]
    now[0] = 1011.0
    with pytest.raises(ValueError, match="expired"):
        restored.begin_cycle(worker_lease_valid=True, runtime_on=True, cloud_work_enabled=True)
    assert not restored.get_agenda()["active"]


def test_daily_usage_and_cycle_cadence_are_durable(tmp_path):
    now = [100_000.0]
    store = ResearchPlannerStore(tmp_path / "planner-cadence.db", clock=lambda: now[0])
    store.save_agenda(
        purpose="Study Capri memory", included_topics=["Capri memory"],
        max_daily=1, min_interval_seconds=3600,
    )
    store.set_active(True)
    first_cycle = store.begin_cycle(
        worker_lease_valid=True, runtime_on=True, cloud_work_enabled=True
    )
    store.record_candidate(
        cycle_id=first_cycle["cycle_id"], topic="Capri memory architecture",
        decision="accepted", reason="In scope", task_id="task-a",
    )
    assert store.daily_accepted_count("owner-research-agenda") == 1
    with pytest.raises(ValueError, match="Minimum interval"):
        store.begin_cycle(worker_lease_valid=True, runtime_on=True, cloud_work_enabled=True)

    now[0] += 3601
    second_cycle = store.begin_cycle(
        worker_lease_valid=True, runtime_on=True, cloud_work_enabled=True
    )
    assert second_cycle["cycle_id"] != first_cycle["cycle_id"]
    now[0] = (int(now[0] // 86400) + 1) * 86400
    assert store.daily_accepted_count("owner-research-agenda") == 0
