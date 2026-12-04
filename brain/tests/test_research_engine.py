import asyncio
import json

import pytest

from capri_brain import research_engine


class FakeResponse:
    status_code = 200

    def __init__(self, content):
        self.content = content

    def json(self):
        return {"choices": [{"message": {"content": json.dumps(self.content)}}]}


class FakeAsyncClient:
    response_content = None

    def __init__(self, *args, **kwargs):
        pass

    async def __aenter__(self):
        return self

    async def __aexit__(self, *args):
        return False

    async def post(self, *args, **kwargs):
        return FakeResponse(self.response_content)


def agenda():
    return {
        "purpose": "Research Capri's memory architecture",
        "included_topics": ["Capri memory", "local persistence"],
        "excluded_topics": ["private accounts"],
        "max_per_cycle": 3,
    }


def test_candidate_generation_validates_and_deduplicates_model_output(monkeypatch):
    monkeypatch.setenv("CAPRI_UPSTREAM_BASE_URL", "https://brain.example/v1")
    monkeypatch.setenv("CAPRI_FREE_PROVIDER_HOSTS", "brain.example")
    monkeypatch.setenv("CAPRI_REMOTE_PROVIDER_FREE_CONFIRMED", "true")
    monkeypatch.setenv("CAPRI_UPSTREAM_API_KEY", "test-key")
    monkeypatch.setenv("CAPRI_UPSTREAM_MODEL", "test-model")
    FakeAsyncClient.response_content = {
        "candidates": [
            {"topic": "Capri memory architecture", "query": "Capri memory architecture"},
            {"topic": " capri   MEMORY architecture ", "query": "duplicate query"},
            {"topic": "Local persistence", "query": "local persistence patterns"},
        ]
    }
    monkeypatch.setattr(research_engine.httpx, "AsyncClient", FakeAsyncClient)

    result = asyncio.run(research_engine.generate_research_candidates(agenda()))

    assert result == [
        {"topic": "Capri memory architecture", "query": "Capri memory architecture"},
        {"topic": "Local persistence", "query": "local persistence patterns"},
    ]


def test_candidate_generation_refuses_openai_model_identifier(monkeypatch):
    monkeypatch.setenv("CAPRI_UPSTREAM_BASE_URL", "http://127.0.0.1:8000/v1")
    monkeypatch.setenv("CAPRI_UPSTREAM_API_KEY", "local-no-key-required")
    monkeypatch.setenv("CAPRI_UPSTREAM_MODEL", "gpt-oss")
    monkeypatch.setattr(research_engine.httpx, "AsyncClient", FakeAsyncClient)

    with pytest.raises(RuntimeError, match="free-only policy"):
        asyncio.run(research_engine.generate_research_candidates(agenda()))


def test_candidate_generation_refuses_non_free_provider(monkeypatch):
    monkeypatch.setenv("CAPRI_UPSTREAM_BASE_URL", "https://api.openai.com/v1")
    monkeypatch.setenv("CAPRI_UPSTREAM_API_KEY", "test-key")
    monkeypatch.setenv("CAPRI_UPSTREAM_MODEL", "test-model")
    monkeypatch.setenv("CAPRI_FREE_PROVIDER_HOSTS", "api.openai.com")
    monkeypatch.setenv("CAPRI_REMOTE_PROVIDER_FREE_CONFIRMED", "true")
    monkeypatch.setattr(research_engine.httpx, "AsyncClient", FakeAsyncClient)

    with pytest.raises(RuntimeError, match="free-only policy"):
        asyncio.run(research_engine.generate_research_candidates(agenda()))


def test_candidate_generation_rejects_malformed_or_over_limit_output(monkeypatch):
    monkeypatch.setenv("CAPRI_UPSTREAM_BASE_URL", "https://brain.example/v1")
    monkeypatch.setenv("CAPRI_FREE_PROVIDER_HOSTS", "brain.example")
    monkeypatch.setenv("CAPRI_REMOTE_PROVIDER_FREE_CONFIRMED", "true")
    monkeypatch.setenv("CAPRI_UPSTREAM_API_KEY", "test-key")
    monkeypatch.setenv("CAPRI_UPSTREAM_MODEL", "test-model")
    FakeAsyncClient.response_content = {
        "candidates": [
            {"topic": "One", "query": "valid query"},
            {"topic": "Two", "query": "valid query"},
            {"topic": "Three", "query": "valid query"},
            {"topic": "Four", "query": "valid query"},
        ]
    }
    monkeypatch.setattr(research_engine.httpx, "AsyncClient", FakeAsyncClient)

    with pytest.raises(RuntimeError, match="agenda limit"):
        asyncio.run(research_engine.generate_research_candidates(agenda()))

    FakeAsyncClient.response_content = {"candidates": [{"topic": "Missing query"}]}
    with pytest.raises(RuntimeError, match="invalid research candidate"):
        asyncio.run(research_engine.generate_research_candidates(agenda()))
