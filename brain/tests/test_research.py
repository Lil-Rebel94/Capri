from __future__ import annotations

from fastapi.testclient import TestClient

from capri_brain import main
from capri_brain import research


def test_search_public_web_normalizes_and_limits_results(monkeypatch):
    class FakeDDGS:
        def text(self, query, max_results):
            assert query == "Capri AI"
            assert max_results == 2
            return [
                {"title": "One", "href": "https://example.com/one", "body": "Snippet one"},
                {"title": "Bad scheme", "href": "javascript:alert(1)", "body": "Ignore"},
                {"title": "Two", "url": "https://example.org/two", "snippet": "Snippet two"},
                {"title": "Three", "href": "https://example.net/three", "body": "Snippet three"},
            ]

    monkeypatch.setattr(research, "DDGS", FakeDDGS, raising=False)
    # The production import is lazy; inject a lightweight module for this test.
    import sys
    import types
    monkeypatch.setitem(sys.modules, "ddgs", types.SimpleNamespace(DDGS=FakeDDGS))
    results = research.search_public_web("Capri AI", 2)
    assert results == [
        {"title": "One", "url": "https://example.com/one", "snippet": "Snippet one"},
        {"title": "Two", "url": "https://example.org/two", "snippet": "Snippet two"},
    ]


def test_search_public_web_rejects_invalid_bounds():
    import pytest
    with pytest.raises(ValueError):
        research.search_public_web("x")
    with pytest.raises(ValueError):
        research.search_public_web("valid query", True)


def test_research_endpoint_requires_gateway_auth(monkeypatch):
    monkeypatch.setenv("CAPRI_GATEWAY_TOKEN", "research-secret")
    with TestClient(main.app) as client:
        response = client.post("/v1/research", json={"query": "Capri AI"})
    assert response.status_code == 401


def test_research_endpoint_returns_provenance_and_marks_unverified(monkeypatch):
    monkeypatch.setenv("CAPRI_GATEWAY_TOKEN", "research-secret")
    monkeypatch.setattr(main, "search_public_web", lambda query, count: [
        {"title": "Example", "url": "https://example.com", "snippet": "A result"}
    ])
    with TestClient(main.app) as client:
        response = client.post(
            "/v1/research",
            headers={"Authorization": "Bearer research-secret"},
            json={"query": "Capri AI", "max_results": 1},
        )
    assert response.status_code == 200
    data = response.json()
    assert data["source_count"] == 1
    assert data["sources"][0]["url"] == "https://example.com"
    assert data["evidence_status"] == "unverified_search_results"


def test_research_worker_handler_returns_sources(monkeypatch):
    monkeypatch.setattr(main, "search_public_web", lambda query, count: [
        {"title": "Example", "url": "https://example.com", "snippet": "A result"}
    ])
    import asyncio
    result = asyncio.run(main._research_search({"query": "Capri AI", "max_results": 1}))
    assert result["source_count"] == 1
    assert result["evidence_status"] == "unverified_search_results"
