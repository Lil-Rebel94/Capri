from __future__ import annotations

import pytest

from capri_brain.improvement_proposals import ImprovementProposalStore


def draft(**overrides):
    body = {
        "title": "Improve planner recovery",
        "summary": "Reconcile orphaned task records.",
        "rationale": "Separate SQLite writes can leave task records without planner history.",
        "patch": "diff --git a/example.py b/example.py\n",
        "affected_files": ["brain/capri_brain/main.py"],
        "evidence": ["task_runtime.py: durable task ledger"],
        "risk": "Incorrect reconciliation could cancel valid research.",
        "rollback": "Revert the isolated commit and restore the prior database backup.",
    }
    body.update(overrides)
    return body


def test_create_is_immutable_and_pending(tmp_path):
    store = ImprovementProposalStore(tmp_path / "proposals.db")
    proposal = store.create(**draft())
    assert proposal["status"] == "pending_owner_review"
    assert proposal["approval"] == "not_granted"
    assert proposal["execution"] == "not_available"
    assert len(proposal["content_hash"]) == 64
    assert store.get(proposal["proposal_id"]) == proposal


def test_identical_content_is_rejected(tmp_path):
    store = ImprovementProposalStore(tmp_path / "proposals.db")
    store.create(**draft())
    with pytest.raises(ValueError, match="identical"):
        store.create(**draft())


def test_unsafe_paths_are_rejected(tmp_path):
    store = ImprovementProposalStore(tmp_path / "proposals.db")
    with pytest.raises(ValueError, match="safe repository-relative"):
        store.create(**draft(affected_files=["../secrets.txt"]))


def test_approval_state_cannot_be_set_through_store(tmp_path):
    store = ImprovementProposalStore(tmp_path / "proposals.db")
    proposal = store.create(**draft())
    with pytest.raises(ValueError, match="Only decline"):
        store.set_review_state(proposal["proposal_id"], "approved")


@pytest.mark.parametrize("status", ["declined", "deferred", "withdrawn"])
def test_nonapproval_review_states_are_one_way(tmp_path, status):
    store = ImprovementProposalStore(tmp_path / "proposals.db")
    proposal = store.create(**draft())
    updated = store.set_review_state(proposal["proposal_id"], status)
    assert updated["status"] == status
    with pytest.raises(ValueError, match="pending proposal"):
        store.set_review_state(proposal["proposal_id"], "deferred")
