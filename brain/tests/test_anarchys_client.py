import asyncio
import json

import pytest

from capri_brain import anarchys_client


class FakeResponse:
    def __init__(self, payload, status_code=200):
        self._payload = payload
        self.status_code = status_code
        self.content = json.dumps(payload).encode()

    def json(self):
        return self._payload


class FakeAsyncClient:
    calls = []
    response = FakeResponse({"choices": [{"message": {"content": "hello"}}]})

    def __init__(self, **kwargs):
        self.kwargs = kwargs

    async def __aenter__(self):
        return self

    async def __aexit__(self, *args):
        return False

    async def post(self, url, headers, json):
        self.calls.append((url, headers, json))
        return self.response


def enable_anarchys(monkeypatch):
    monkeypatch.setenv("CAPRI_FREE_PROVIDER_HOSTS", "api.anarchysai.com")
    monkeypatch.setenv("CAPRI_REMOTE_PROVIDER_FREE_CONFIRMED", "true")
    monkeypatch.setenv("CAPRI_ANARCHYS_ALLOWED_MODELS", "anarchys-32B")


def test_chat_uses_direct_http_and_public_scope_only(monkeypatch):
    enable_anarchys(monkeypatch)
    FakeAsyncClient.calls = []
    FakeAsyncClient.response = FakeResponse({"choices": [{"message": {"content": "A fictional scene."}}]})
    monkeypatch.setattr(anarchys_client.httpx, "AsyncClient", FakeAsyncClient)
    client = anarchys_client.AnarchysClient("test-api-key")

    result = asyncio.run(client.chat(
        model="anarchys-32B",
        messages=[{"role": "user", "content": "Write a fictional scene."}],
        data_scope="public",
        max_tokens=256,
    ))

    assert result == "A fictional scene."
    url, headers, payload = FakeAsyncClient.calls[0]
    assert url == "https://api.anarchysai.com/v1/chat/completions"
    assert headers["Authorization"] == "Bearer test-api-key"
    assert payload["model"] == "anarchys-32B"
    assert payload["stream"] is False


def test_chat_refuses_private_context_before_network_call(monkeypatch):
    enable_anarchys(monkeypatch)
    FakeAsyncClient.calls = []
    monkeypatch.setattr(anarchys_client.httpx, "AsyncClient", FakeAsyncClient)
    client = anarchys_client.AnarchysClient("test-api-key")

    with pytest.raises(ValueError, match="public"):
        asyncio.run(client.chat(
            model="anarchys-32B",
            messages=[{"role": "user", "content": "private owner memory"}],
            data_scope="private",
        ))
    assert FakeAsyncClient.calls == []


def test_chat_rejects_openai_origin_model(monkeypatch):
    enable_anarchys(monkeypatch)
    monkeypatch.setenv("CAPRI_ANARCHYS_ALLOWED_MODELS", "gptoss")
    FakeAsyncClient.calls = []
    monkeypatch.setattr(anarchys_client.httpx, "AsyncClient", FakeAsyncClient)
    client = anarchys_client.AnarchysClient("test-api-key")

    with pytest.raises(ValueError, match="provider-independence"):
        asyncio.run(client.chat(
            model="gptoss",
            messages=[{"role": "user", "content": "Hello"}],
            data_scope="public",
        ))
    assert FakeAsyncClient.calls == []


def test_client_requires_free_provider_allowlist(monkeypatch):
    monkeypatch.delenv("CAPRI_FREE_PROVIDER_HOSTS", raising=False)
    monkeypatch.setenv("CAPRI_REMOTE_PROVIDER_FREE_CONFIRMED", "false")
    with pytest.raises(ValueError, match="free-only policy"):
        anarchys_client.AnarchysClient("test-api-key")


def test_chat_rejects_invalid_response(monkeypatch):
    enable_anarchys(monkeypatch)
    FakeAsyncClient.response = FakeResponse({"error": "bad"})
    monkeypatch.setattr(anarchys_client.httpx, "AsyncClient", FakeAsyncClient)
    client = anarchys_client.AnarchysClient("test-api-key")

    with pytest.raises(anarchys_client.AnarchysError, match="response shape"):
        asyncio.run(client.chat(
            model="anarchys-32B",
            messages=[{"role": "user", "content": "Hello"}],
            data_scope="public",
        ))
