from __future__ import annotations

from capri_brain import skills
from capri_brain.personality import build_system_prompt


def test_both_required_sources_are_discovered_and_loaded():
    statuses = skills.get_module_status()
    assert {item["name"] for item in statuses} == {"doctrine", "archive"}
    assert all(item["status"] == "loaded" for item in statuses)
    assert all(len(item["sha256"]) == 64 for item in statuses)


def test_doctrine_is_injected_into_every_system_prompt():
    prompt = build_system_prompt()
    assert "CAPRI KNOWLEDGE MODULES" in prompt
    assert "CAPRI NETRUNNER DOCTRINE" in prompt
    assert "execution lock" in prompt.lower()
    assert "KNOWLEDGE MODULE STATUS: doctrine=loaded" in prompt


def test_archive_retrieval_returns_relevant_sections():
    result = skills.retrieve_archive_sections("alternative path research and engineering workflow")
    assert result["status"]["status"] == "indexed"
    assert result["sections"]
    joined = "\\n".join(item["content"].lower() for item in result["sections"])
    assert "alternative" in joined or "research" in joined


def test_missing_source_fails_closed_without_claiming_activation(monkeypatch, tmp_path):
    monkeypatch.setenv("CAPRI_KNOWLEDGE_DIR", str(tmp_path))
    statuses = skills.get_module_status()
    assert all(item["status"] == "failed" for item in statuses)
    prompt = build_system_prompt()
    assert "DOCTRINE STATUS: FAILED TO LOAD" in prompt
    assert "doctrine=failed" in prompt
