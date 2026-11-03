import pytest

from capri_brain.free_provider_policy import (
    FreeProviderPolicyError,
    validate_free_upstream,
)


def test_allows_loopback_self_hosted_endpoint(monkeypatch):
    monkeypatch.delenv("CAPRI_FREE_PROVIDER_HOSTS", raising=False)
    monkeypatch.delenv("CAPRI_REMOTE_PROVIDER_FREE_CONFIRMED", raising=False)
    assert validate_free_upstream("http://127.0.0.1:8000/v1") == "local"
    assert validate_free_upstream("http://localhost:8000/v1") == "local"


def test_allows_private_lan_self_hosted_endpoint_over_https():
    assert validate_free_upstream("https://192.168.1.20:8443/v1") == "local"


@pytest.mark.parametrize("url", [
    "http://192.168.1.20:8000/v1",
    "http://capri-host.local:8000/v1",
    "https://free.example:invalid/v1",
    "https://[invalid-ipv6/v1",
])
def test_rejects_non_loopback_http_and_invalid_ports(monkeypatch, url):
    monkeypatch.setenv("CAPRI_FREE_PROVIDER_HOSTS", "free.example")
    monkeypatch.setenv("CAPRI_REMOTE_PROVIDER_FREE_CONFIRMED", "true")
    with pytest.raises(FreeProviderPolicyError):
        validate_free_upstream(url)


@pytest.mark.parametrize("url", [
    "https://api.openai.com/v1",
    "https://api.anthropic.com/v1",
    "https://generativelanguage.googleapis.com/v1",
    "https://api.groq.com/openai/v1",
])
def test_blocks_known_metered_provider_hosts_even_if_allowlisted(monkeypatch, url):
    host = url.split("/")[2]
    monkeypatch.setenv("CAPRI_FREE_PROVIDER_HOSTS", host)
    monkeypatch.setenv("CAPRI_REMOTE_PROVIDER_FREE_CONFIRMED", "true")
    with pytest.raises(FreeProviderPolicyError, match="metered provider"):
        validate_free_upstream(url)


def test_candidate_free_server_hosts_require_explicit_owner_confirmation(monkeypatch):
    from capri_brain.free_provider_policy import validate_free_upstream

    monkeypatch.setenv(
        "CAPRI_FREE_PROVIDER_HOSTS",
        "api.anarchysai.com,aihorde.net",
    )
    monkeypatch.setenv("CAPRI_REMOTE_PROVIDER_FREE_CONFIRMED", "true")
    assert validate_free_upstream("https://api.anarchysai.com/v1") == "owner_attested_remote_free"
    assert validate_free_upstream("https://aihorde.net/api") == "owner_attested_remote_free"


def test_remote_host_requires_allowlist_and_owner_free_attestation(monkeypatch):
    monkeypatch.delenv("CAPRI_FREE_PROVIDER_HOSTS", raising=False)
    monkeypatch.delenv("CAPRI_REMOTE_PROVIDER_FREE_CONFIRMED", raising=False)
    with pytest.raises(FreeProviderPolicyError, match="not explicitly allowlisted"):
        validate_free_upstream("https://free.example/v1")

    monkeypatch.setenv("CAPRI_FREE_PROVIDER_HOSTS", "free.example")
    with pytest.raises(FreeProviderPolicyError, match="not been owner-confirmed"):
        validate_free_upstream("https://free.example/v1")

    monkeypatch.setenv("CAPRI_REMOTE_PROVIDER_FREE_CONFIRMED", "true")
    assert validate_free_upstream("https://free.example/v1") == "owner_attested_remote_free"


@pytest.mark.parametrize("url", [
    "http://free.example/v1",
    "https://user:pass@free.example/v1",
    "https://free.example/v1?key=secret",
    "ftp://free.example/v1",
])
def test_rejects_unsafe_remote_url_forms(monkeypatch, url):
    monkeypatch.setenv("CAPRI_FREE_PROVIDER_HOSTS", "free.example")
    monkeypatch.setenv("CAPRI_REMOTE_PROVIDER_FREE_CONFIRMED", "true")
    with pytest.raises(FreeProviderPolicyError):
        validate_free_upstream(url)


def test_rejects_empty_upstream():
    with pytest.raises(FreeProviderPolicyError, match="missing"):
        validate_free_upstream("")



@pytest.mark.parametrize("model_id", [
    "gpt-oss",
    "gptoss",
    "openai/gpt-4.1",
    "gpt-5-mini",
    "whisper-large-v3",
    "dall-e-3",
])
def test_rejects_openai_model_families(model_id):
    from capri_brain.free_provider_policy import validate_model_independence

    with pytest.raises(FreeProviderPolicyError, match="excluded OpenAI"):
        validate_model_independence(model_id)


@pytest.mark.parametrize("model_id", [
    "qwen3.8-free",
    "anarchys-32B",
    "llama-3.3-70b",
])
def test_allows_independent_model_ids(model_id):
    from capri_brain.free_provider_policy import validate_model_independence

    validate_model_independence(model_id)
