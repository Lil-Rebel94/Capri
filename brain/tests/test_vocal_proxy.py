from __future__ import annotations

from fastapi.testclient import TestClient
from capri_brain import main

WAV = bytearray(64)
WAV[0:4] = b"RIFF"
WAV[4:8] = (56).to_bytes(4, "little")
WAV[8:12] = b"WAVE"
WAV[12:16] = b"fmt "
WAV[16:20] = (16).to_bytes(4, "little")
WAV[20:22] = (1).to_bytes(2, "little")
WAV[22:24] = (1).to_bytes(2, "little")
WAV[24:28] = (24000).to_bytes(4, "little")
WAV[28:32] = (48000).to_bytes(4, "little")
WAV[32:34] = (2).to_bytes(2, "little")
WAV[34:36] = (16).to_bytes(2, "little")
WAV[36:40] = b"data"
WAV[40:44] = (20).to_bytes(4, "little")
WAV = bytes(WAV)


class FakeVocalResponse:
    status_code = 200
    content = WAV


class FakeVocalClient:
    last_request = None

    def __init__(self, *args, **kwargs):
        pass

    async def __aenter__(self):
        return self

    async def __aexit__(self, *args):
        return False

    async def post(self, url, headers, **kwargs):
        FakeVocalClient.last_request = {"url": url, "headers": headers, "kwargs": kwargs}
        return FakeVocalResponse()


def configure(monkeypatch):
    monkeypatch.setenv("CAPRI_GATEWAY_TOKEN", "gateway-secret")
    monkeypatch.setenv("CAPRI_VOCAL_ENGINE_URL", "https://private-engine.example")
    monkeypatch.setenv("CAPRI_VOCAL_ENGINE_TOKEN", "engine-secret")
    monkeypatch.setattr(main.httpx, "AsyncClient", FakeVocalClient)


def test_vocal_moan_requires_gateway_authentication(monkeypatch):
    configure(monkeypatch)
    with TestClient(main.app) as client:
        response = client.post("/v1/vocal/moan")
    assert response.status_code == 401


def test_vocal_moan_requires_private_engine_configuration(monkeypatch):
    monkeypatch.setenv("CAPRI_GATEWAY_TOKEN", "gateway-secret")
    monkeypatch.delenv("CAPRI_VOCAL_ENGINE_URL", raising=False)
    monkeypatch.delenv("CAPRI_VOCAL_ENGINE_TOKEN", raising=False)
    with TestClient(main.app) as client:
        response = client.post(
            "/v1/vocal/moan",
            headers={"Authorization": "Bearer gateway-secret"},
        )
    assert response.status_code == 503


def test_vocal_moan_forwards_only_to_configured_private_engine(monkeypatch):
    configure(monkeypatch)
    with TestClient(main.app) as client:
        response = client.post(
            "/v1/vocal/moan",
            headers={"Authorization": "Bearer gateway-secret"},
        )
    assert response.status_code == 200
    assert response.headers["content-type"] == "audio/wav"
    assert response.content == WAV
    assert FakeVocalClient.last_request["url"] == "https://private-engine.example/v1/moan"
    assert FakeVocalClient.last_request["headers"]["Authorization"] == "Bearer engine-secret"


def test_nonverbal_vocalizations_forward_to_private_engine(monkeypatch):
    configure(monkeypatch)
    with TestClient(main.app) as client:
        for kind in ("moan", "laugh", "kiss", "sigh", "gasp"):
            response = client.post(
                f"/v1/vocalize/{kind}",
                headers={"Authorization": "Bearer gateway-secret"},
            )
            assert response.status_code == 200
            assert response.content == WAV
            assert FakeVocalClient.last_request["url"] == (
                f"https://private-engine.example/v1/vocalize/{kind}"
            )
            assert FakeVocalClient.last_request["headers"]["Authorization"] == "Bearer engine-secret"


def test_nonverbal_vocalization_rejects_unknown_kind(monkeypatch):
    configure(monkeypatch)
    with TestClient(main.app) as client:
        response = client.post(
            "/v1/vocalize/not-a-real-sound",
            headers={"Authorization": "Bearer gateway-secret"},
        )
    assert response.status_code == 404


def test_vocal_engine_rejects_plain_http(monkeypatch):
    configure(monkeypatch)
    monkeypatch.setenv("CAPRI_VOCAL_ENGINE_URL", "http://private-engine.example")
    with TestClient(main.app) as client:
        response = client.post(
            "/v1/vocal/moan",
            headers={"Authorization": "Bearer gateway-secret"},
        )
    assert response.status_code == 503


def test_singing_proxy_requires_wav_and_uses_private_token(monkeypatch):
    configure(monkeypatch)
    with TestClient(main.app) as client:
        rejected = client.post(
            "/v1/vocal/sing/convert",
            headers={"Authorization": "Bearer gateway-secret"},
            files={"audio": ("singing.mp3", b"not wav", "audio/mpeg")},
        )
        response = client.post(
            "/v1/vocal/sing/convert",
            headers={"Authorization": "Bearer gateway-secret"},
            files={"audio": ("singing.wav", WAV, "audio/wav")},
        )
    assert rejected.status_code == 415
    assert response.status_code == 200
    assert response.content == WAV
    assert FakeVocalClient.last_request["url"] == "https://private-engine.example/v1/sing/convert"
    assert FakeVocalClient.last_request["headers"]["Authorization"] == "Bearer engine-secret"
    assert "audio" in FakeVocalClient.last_request["kwargs"]["files"]
