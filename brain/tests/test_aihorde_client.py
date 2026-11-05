import asyncio
import json
import uuid

import pytest

from capri_brain import aihorde_client


class FakeResponse:
    def __init__(self, payload, status_code=202):
        self._payload = payload
        self.status_code = status_code
        self.content = json.dumps(payload).encode()

    def json(self):
        return self._payload


class FakeAsyncClient:
    calls = []
    response = FakeResponse({"id": str(uuid.uuid4())})

    def __init__(self, **kwargs):
        self.kwargs = kwargs

    async def __aenter__(self):
        return self

    async def __aexit__(self, *args):
        return False

    async def post(self, url, headers, json):
        self.calls.append(("POST", url, headers, json))
        return self.response

    async def get(self, url, headers):
        self.calls.append(("GET", url, headers, None))
        return self.response

    async def delete(self, url, headers):
        self.calls.append(("DELETE", url, headers, None))
        return self.response


def enable_horde(monkeypatch):
    monkeypatch.setenv("CAPRI_FREE_PROVIDER_HOSTS", "aihorde.net")
    monkeypatch.setenv("CAPRI_REMOTE_PROVIDER_FREE_CONFIRMED", "true")
    monkeypatch.setenv("CAPRI_AI_HORDE_ALLOWED_MODELS", "example-open-model")


def test_submit_uses_native_horde_chat_api_and_public_scope(monkeypatch):
    enable_horde(monkeypatch)
    FakeAsyncClient.calls = []
    FakeAsyncClient.response = FakeResponse({"id": str(uuid.uuid4())})
    monkeypatch.setattr(aihorde_client.httpx, "AsyncClient", FakeAsyncClient)
    client = aihorde_client.AIHordeClient()

    result = asyncio.run(client.submit_chat(
        model="example-open-model",
        messages=[{"role": "user", "content": "Write a fictional scene."}],
        data_scope="public",
        max_tokens=512,
    ))

    assert result["id"]
    method, url, headers, payload = FakeAsyncClient.calls[0]
    assert method == "POST"
    assert url == "https://aihorde.net/api/v2/generate/chat/async"
    assert headers["apikey"] == "0000000000"
    assert "Client-Agent" in headers
    assert payload["model"] == "example-open-model"
    assert payload["max_tokens"] == 512


def test_submit_rejects_openai_origin_model_before_network_call(monkeypatch):
    enable_horde(monkeypatch)
    monkeypatch.setenv("CAPRI_AI_HORDE_ALLOWED_MODELS", "gptoss")
    FakeAsyncClient.calls = []
    monkeypatch.setattr(aihorde_client.httpx, "AsyncClient", FakeAsyncClient)
    client = aihorde_client.AIHordeClient()

    with pytest.raises(ValueError, match="provider-independence"):
        asyncio.run(client.submit_chat(
            model="gptoss",
            messages=[{"role": "user", "content": "Hello"}],
            data_scope="public",
        ))
    assert FakeAsyncClient.calls == []


def test_submit_refuses_private_context_before_network_call(monkeypatch):
    enable_horde(monkeypatch)
    FakeAsyncClient.calls = []
    monkeypatch.setattr(aihorde_client.httpx, "AsyncClient", FakeAsyncClient)
    client = aihorde_client.AIHordeClient()

    with pytest.raises(ValueError, match="public"):
        asyncio.run(client.submit_chat(
            model="example-open-model",
            messages=[{"role": "user", "content": "private memory"}],
            data_scope="private",
        ))

    assert FakeAsyncClient.calls == []


def test_submit_rejects_tool_messages_and_oversized_context(monkeypatch):
    enable_horde(monkeypatch)
    FakeAsyncClient.calls = []
    monkeypatch.setattr(aihorde_client.httpx, "AsyncClient", FakeAsyncClient)
    client = aihorde_client.AIHordeClient()

    with pytest.raises(ValueError, match="role or content"):
        asyncio.run(client.submit_chat(
            model="example-open-model",
            messages=[{"role": "tool", "content": "tool result"}],
            data_scope="public",
        ))

    with pytest.raises(ValueError, match="size limit"):
        asyncio.run(client.submit_chat(
            model="example-open-model",
            messages=[{"role": "user", "content": "x" * 16001}],
            data_scope="public",
        ))
    assert FakeAsyncClient.calls == []


def test_poll_and_cancel_use_validated_request_uuid(monkeypatch):
    enable_horde(monkeypatch)
    FakeAsyncClient.calls = []
    request_id = str(uuid.uuid4())
    FakeAsyncClient.response = FakeResponse({"done": True, "generations": []}, status_code=200)
    monkeypatch.setattr(aihorde_client.httpx, "AsyncClient", FakeAsyncClient)
    client = aihorde_client.AIHordeClient()

    asyncio.run(client.get_chat_status(request_id))
    asyncio.run(client.cancel_chat(request_id))

    assert FakeAsyncClient.calls[0][0] == "GET"
    assert FakeAsyncClient.calls[1][0] == "DELETE"
    assert request_id in FakeAsyncClient.calls[0][1]
    assert request_id in FakeAsyncClient.calls[1][1]

    with pytest.raises(ValueError, match="UUID"):
        asyncio.run(client.get_chat_status("not-an-id"))


def test_submit_rejects_bad_horde_response(monkeypatch):
    enable_horde(monkeypatch)
    FakeAsyncClient.calls = []
    FakeAsyncClient.response = FakeResponse({"message": "bad"}, status_code=202)
    monkeypatch.setattr(aihorde_client.httpx, "AsyncClient", FakeAsyncClient)
    client = aihorde_client.AIHordeClient()

    with pytest.raises(aihorde_client.AIHordeError, match="request ID"):
        asyncio.run(client.submit_chat(
            model="example-open-model",
            messages=[{"role": "user", "content": "Hello"}],
            data_scope="public",
        ))



def test_submit_can_offer_multiple_owner_approved_models(monkeypatch):
    enable_horde(monkeypatch)
    monkeypatch.setenv("CAPRI_AI_HORDE_ALLOWED_MODELS", "example-open-model,example-alt-model")
    FakeAsyncClient.calls = []
    FakeAsyncClient.response = FakeResponse({"id": str(uuid.uuid4())})
    monkeypatch.setattr(aihorde_client.httpx, "AsyncClient", FakeAsyncClient)
    client = aihorde_client.AIHordeClient()

    asyncio.run(client.submit_chat(
        model=["example-open-model", "example-alt-model"],
        messages=[{"role": "user", "content": "Write a short fictional scene."}],
        data_scope="public",
        max_tokens=256,
    ))

    payload = FakeAsyncClient.calls[0][3]
    assert payload["models"] == ["example-open-model", "example-alt-model"]
    assert "model" not in payload


def test_multi_model_offer_rejects_any_unapproved_model_before_network_call(monkeypatch):
    enable_horde(monkeypatch)
    FakeAsyncClient.calls = []
    monkeypatch.setattr(aihorde_client.httpx, "AsyncClient", FakeAsyncClient)
    client = aihorde_client.AIHordeClient()

    with pytest.raises(ValueError, match="owner-approved"):
        asyncio.run(client.submit_chat(
            model=["example-open-model", "not-approved"],
            messages=[{"role": "user", "content": "Hello"}],
            data_scope="public",
        ))
    assert FakeAsyncClient.calls == []



def test_multi_model_offer_is_limited_to_five_models(monkeypatch):
    enable_horde(monkeypatch)
    monkeypatch.setenv(
        "CAPRI_AI_HORDE_ALLOWED_MODELS",
        "model-a,model-b,model-c,model-d,model-e,model-f",
    )
    FakeAsyncClient.calls = []
    monkeypatch.setattr(aihorde_client.httpx, "AsyncClient", FakeAsyncClient)
    client = aihorde_client.AIHordeClient()

    with pytest.raises(ValueError, match="1 to 5"):
        asyncio.run(client.submit_chat(
            model=["model-a", "model-b", "model-c", "model-d", "model-e", "model-f"],
            messages=[{"role": "user", "content": "Hello"}],
            data_scope="public",
        ))
    assert FakeAsyncClient.calls == []


def test_live_model_catalogue_is_read_only_and_does_not_approve_models(monkeypatch):
    enable_horde(monkeypatch)
    monkeypatch.delenv("CAPRI_AI_HORDE_ALLOWED_MODELS", raising=False)
    FakeAsyncClient.calls = []
    FakeAsyncClient.response = FakeResponse([
        {"name": "aphrodite/IndependentModel-32B", "count": 3, "queued": 4},
        {"name": "gptoss", "count": 1, "queued": 0},
        {"name": "", "count": 2},
        {"unexpected": "invalid"},
    ], status_code=200)
    monkeypatch.setattr(aihorde_client.httpx, "AsyncClient", FakeAsyncClient)
    client = aihorde_client.AIHordeClient(require_model_allowlist=False)

    models = asyncio.run(client.list_available_text_models())

    assert models == [
        {"name": "aphrodite/IndependentModel-32B", "count": 3, "queued": 4},
        {"name": "gptoss", "count": 1, "queued": 0},
    ]
    assert FakeAsyncClient.calls[0][0] == "GET"
    assert FakeAsyncClient.calls[0][1].endswith("/v2/status/models?type=text")
