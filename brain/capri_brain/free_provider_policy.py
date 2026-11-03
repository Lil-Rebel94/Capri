"""Fail-closed free-only upstream policy for Capri.

This policy cannot independently verify a provider's billing terms. Remote
providers require an explicit host allowlist and owner attestation that billing
is disabled / the endpoint is genuinely free. Known billable API hosts are
blocked even if accidentally allowlisted.
"""
from __future__ import annotations

import ipaddress
import os
from urllib.parse import urlsplit


class FreeProviderPolicyError(ValueError):
    """The configured upstream does not satisfy Capri's free-only policy."""


# Block common metered commercial API endpoints to prevent accidental billing.
# A provider with a free tier can still incur charges when billing is enabled;
# use a separate genuinely free/self-hosted endpoint instead.
_BLOCKED_BILLABLE_HOSTS = {
    "api.openai.com",
    "api.anthropic.com",
    "generativelanguage.googleapis.com",
    "api.mistral.ai",
    "api.cohere.com",
    "api.groq.com",
    "api.together.xyz",
    "api.deepseek.com",
    "api.fireworks.ai",
    "api.perplexity.ai",
    "api.x.ai",
}


def _is_private_or_loopback(host: str) -> bool:
    if host == "localhost" or host.endswith(".localhost") or host.endswith(".local"):
        return True
    try:
        address = ipaddress.ip_address(host)
    except ValueError:
        return False
    return address.is_loopback or address.is_private or address.is_link_local


def validate_free_upstream(base_url: str) -> str:
    """Return 'local' or 'owner_attested_remote_free'; otherwise fail closed."""
    value = base_url.strip()
    if not value:
        raise FreeProviderPolicyError("Free-only policy: upstream URL is missing.")
    try:
        parsed = urlsplit(value)
    except ValueError:
        raise FreeProviderPolicyError("Free-only policy: upstream URL is malformed.") from None
    if parsed.scheme not in {"http", "https"} or not parsed.hostname:
        raise FreeProviderPolicyError("Free-only policy: upstream must be an HTTP(S) URL.")
    if parsed.username or parsed.password or parsed.query or parsed.fragment:
        raise FreeProviderPolicyError("Free-only policy: credentials, query strings, and fragments are not allowed in the upstream URL.")
    try:
        parsed.port
    except ValueError:
        raise FreeProviderPolicyError("Free-only policy: upstream URL has an invalid port.") from None
    host = parsed.hostname.lower().rstrip(".")
    if host in _BLOCKED_BILLABLE_HOSTS:
        raise FreeProviderPolicyError("Free-only policy: this metered provider endpoint is blocked.")
    local = _is_private_or_loopback(host)
    if local:
        loopback_name = host == "localhost" or host.endswith(".localhost")
        loopback_ip = _is_ip_address(host) and ipaddress.ip_address(host).is_loopback
        if parsed.scheme != "https" and not (loopback_name or loopback_ip):
            raise FreeProviderPolicyError("Free-only policy: private network endpoints must use HTTPS.")
        return "local"

    if parsed.scheme != "https":
        raise FreeProviderPolicyError("Free-only policy: remote providers must use HTTPS.")
    allowed_hosts = {
        item.strip().lower().rstrip(".")
        for item in os.getenv("CAPRI_FREE_PROVIDER_HOSTS", "").split(",")
        if item.strip()
    }
    if host not in allowed_hosts:
        raise FreeProviderPolicyError("Free-only policy: remote host is not explicitly allowlisted.")
    if os.getenv("CAPRI_REMOTE_PROVIDER_FREE_CONFIRMED", "false").strip().lower() != "true":
        raise FreeProviderPolicyError("Free-only policy: remote provider has not been owner-confirmed as free with billing disabled.")
    return "owner_attested_remote_free"


def _is_ip_address(host: str) -> bool:
    try:
        ipaddress.ip_address(host)
        return True
    except ValueError:
        return False


# Explicitly exclude model families/products originating from OpenAI. This is a
# denylist for known identifiers, not a substitute for checking model lineage.
_BLOCKED_MODEL_MARKERS = (
    "openai/",
    "gpt-oss",
    "gptoss",
    "gpt-4",
    "gpt-5",
    "chatgpt",
    "whisper",
    "dall-e",
)


def validate_model_independence(model_id: str) -> None:
    """Reject known OpenAI model identifiers; unknown lineage needs manual review."""
    normalized = model_id.strip().lower()
    if not normalized:
        raise FreeProviderPolicyError("Provider independence: model identifier is missing.")
    if any(marker in normalized for marker in _BLOCKED_MODEL_MARKERS):
        raise FreeProviderPolicyError(
            "Provider independence: this model identifier belongs to an excluded OpenAI model family."
        )
