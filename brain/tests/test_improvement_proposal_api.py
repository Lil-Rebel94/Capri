from __future__ import annotations

from fastapi.testclient import TestClient

from capri_brain import main


def configured(monkeypatch, tmp_path):
    monkeypatch.setenv("CAPRI_GATEWAY_TOKEN", "proposal-test-token")
    monkeypatch.setenv(
        "CAPRI_IMPROVEMENT_PROPOSALS_DATABASE",
        str(tmp_path / "improvement-proposals.sqlite3"),
    )
    main._improvement_proposal_store = None
    main._improvement_proposal_store_path = None


def payload():
    return {
        "title": "Safer planner recovery",
        "summary": "Reconcile durable tasks and planner history.",
        "rationale": "Two databases do not share a transaction.",
        "patch": "diff --git a/a.py b/a.py\n",
        "affected_files": ["brain/capri_brain/main.py"],
        "evidence": ["task_runtime.py durable task ledger"],
        "risk": "Could affect task state.",
        "rollback": "Revert the change and restore a verified backup.",
    }


def test_proposal_api_requires_auth(monkeypatch, tmp_path):
    configured(monkeypatch, tmp_path)
    with TestClient(main.app) as client:
        response = client.post("/v1/improvement-proposals", json=payload())
    assert response.status_code == 401


def test_proposal_create_read_list_and_decline(monkeypatch, tmp_path):
    configured(monkeypatch, tmp_path)
    headers = {"Authorization": "Bearer proposal-test-token"}
    with TestClient(main.app) as client:
        created = client.post("/v1/improvement-proposals", headers=headers, json=payload())
        assert created.status_code == 201
        body = created.json()
        assert body["status"] == "pending_owner_review"
        assert body["approval"] == "not_granted"
        assert body["execution"] == "not_available"
        assert body["integrity_verified"] is True
        assert len(body["content_hash"]) == 64

        fetched = client.get(
            f"/v1/improvement-proposals/{body['proposal_id']}", headers=headers
        )
        assert fetched.status_code == 200
        assert fetched.json()["content_hash"] == body["content_hash"]

        listed = client.get("/v1/improvement-proposals", headers=headers)
        assert listed.status_code == 200
        assert len(listed.json()["proposals"]) == 1
        assert listed.json()["approval_available"] is False
        assert listed.json()["patch_application_available"] is False

        declined = client.post(
            f"/v1/improvement-proposals/{body['proposal_id']}/review",
            headers=headers,
            json={"status": "declined"},
        )
        assert declined.status_code == 200
        assert declined.json()["status"] == "declined"


def test_proposal_api_cannot_record_approval(monkeypatch, tmp_path):
    configured(monkeypatch, tmp_path)
    headers = {"Authorization": "Bearer proposal-test-token"}
    with TestClient(main.app) as client:
        created = client.post("/v1/improvement-proposals", headers=headers, json=payload())
        proposal_id = created.json()["proposal_id"]
        response = client.post(
            f"/v1/improvement-proposals/{proposal_id}/review",
            headers=headers,
            json={"status": "approved"},
        )
    assert response.status_code == 422

def test_corrupt_proposal_is_not_returned_as_valid(monkeypatch, tmp_path):
    import sqlite3

    configured(monkeypatch, tmp_path)
    headers = {"Authorization": "Bearer proposal-test-token"}
    database = tmp_path / "improvement-proposals.sqlite3"
    with TestClient(main.app) as client:
        created = client.post("/v1/improvement-proposals", headers=headers, json=payload())
        proposal_id = created.json()["proposal_id"]
        with sqlite3.connect(database) as db:
            db.execute(
                "UPDATE improvement_proposals SET canonical_json=? WHERE proposal_id=?",
                ('{"title":"changed after approval"}', proposal_id),
            )
        response = client.get(
            f"/v1/improvement-proposals/{proposal_id}", headers=headers
        )
    assert response.status_code == 500
    assert response.json()["detail"] == "Stored proposal integrity check failed."
