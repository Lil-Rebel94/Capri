"""Dormant, public-data-only adapter for the free Anarchys model gateway.

Uses direct HTTP requests. It does not use a vendor SDK and is not wired into
Capri's runtime router. The upstream host and model identity are pinned/checked.
"""
from __future__ import annotations

from typing import Any

import httpx

from .free_provider_policy import (
    FreeProviderPolicyError,
    validate_free_upstream,
    validate_model_independence,
)


ANARCHYS_BASE_URL = "https://api.anarchysai.com/v1"
MAX_MESSAGES = 20
MAX_MESSAGE_CHARS = 16_000
MAX_TOTAL_CHARS = 64_000
MAX_OUTPUT_TOKENS = 4096
MAX_RESPONSE_BYTES = 1_000_000


class AnarchysError(RuntimeError):
    """Anarchys request failed or returned an invalid response."""


class AnarchysClient:
    """Optional uncensored-model adapter restricted to public fictional context."""

    def __init__(self, api_key: str, timeout_seconds: float = 60.0):
        self._api_key = api_key.strip()
        if not self._api_key or len(self._api_key) > 512:
            raise ValueError("Anarchys API key is missing or invalid.")
        if not 5.0 <= timeout_seconds <= 300.0:
            raise ValueError("Anarchys timeout must be between 5 and 300 seconds.")
        try:
            validate_free_upstream(ANARCHYS_BASE_URL)
        except FreeProviderPolicyError:
            raise ValueError("Anarchys is not enabled under Capri's free-only policy.") from None
        self._allowed_models = {
            item.strip() for item in __import__("os").getenv("CAPRI_ANARCHYS_ALLOWED_MODELS", "").split(",")
            if item.strip()
        }
        if not self._allowed_models:
            raise ValueError("Anarchys has no owner-approved model allowlist.")
        self._timeout = httpx.Timeout(timeout_seconds, connect=10.0)

    @staticmethod
    def _validate_public_messages(messages: list[dict[str, Any]], data_scope: str) -> list[dict[str, str]]:
        if data_scope != "public":
            raise ValueError("Anarchys may only receive explicitly public, non-private context.")
        if not isinstance(messages, list) or not 1 <= len(messages) <= MAX_MESSAGES:
            raise ValueError("Anarchys messages must contain between 1 and 20 entries.")
        clean: list[dict[str, str]] = []
        total = 0
        for item in messages:
            if not isinstance(item, dict) or set(item) != {"role", "content"}:
                raise ValueError("Anarchys accepts only role/content text messages.")
            role, content = item["role"], item["content"]
            if not isinstance(role, str) or role not in {"system", "user", "assistant"}:
                raise ValueError("Anarchys message role is invalid.")
            if not isinstance(content, str) or not content.strip() or len(content) > MAX_MESSAGE_CHARS:
                raise ValueError("Anarchys message content is empty or too large.")
            total += len(content)
            if total > MAX_TOTAL_CHARS:
                raise ValueError("Anarchys conversation exceeds the public-context size limit.")
            clean.append({"role": role, "content": content})
        return clean

    async def chat(
        self,
        *,
        model: str,
        messages: list[dict[str, Any]],
        data_scope: str,
        max_tokens: int = 1024,
        temperature: float = 0.8,
    ) -> str:
        model_id = model.strip() if isinstance(model, str) else ""
        if model_id not in self._allowed_models:
            raise ValueError("Anarchys model is not on Capri's owner-approved model allowlist.")
        try:
            validate_model_independence(model_id)
        except FreeProviderPolicyError:
            raise ValueError("Anarchys model is excluded by Capri's provider-independence policy.") from None
        if not isinstance(max_tokens, int) or isinstance(max_tokens, bool) or not 16 <= max_tokens <= MAX_OUTPUT_TOKENS:
            raise ValueError("Anarchys output token limit must be between 16 and 4096.")
        if not isinstance(temperature, (int, float)) or isinstance(temperature, bool) or not 0 <= temperature <= 2:
            raise ValueError("Anarchys temperature must be between 0 and 2.")
        clean_messages = self._validate_public_messages(messages, data_scope)

        async with httpx.AsyncClient(
            timeout=self._timeout,
            follow_redirects=False,
            trust_env=False,
        ) as client:
            response = await client.post(
                f"{ANARCHYS_BASE_URL}/chat/completions",
                headers={
                    "Authorization": f"Bearer {self._api_key}",
                    "Content-Type": "application/json",
                },
                json={
                    "model": model_id,
                    "messages": clean_messages,
                    "max_tokens": max_tokens,
                    "temperature": float(temperature),
                    "stream": False,
                },
            )
        if len(response.content) > MAX_RESPONSE_BYTES:
            raise AnarchysError("Anarchys response exceeded the size limit.")
        if response.status_code < 200 or response.status_code >= 300:
            raise AnarchysError(f"Anarchys returned HTTP {response.status_code}.")
        try:
            payload = response.json()
            content = payload["choices"][0]["message"]["content"]
        except (ValueError, TypeError, KeyError, IndexError):
            raise AnarchysError("Anarchys returned an unexpected response shape.") from None
        if not isinstance(content, str):
            raise AnarchysError("Anarchys returned non-text message content.")
        return content
