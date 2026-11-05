"""Public-data-only adapter for the free AI Horde community API.

The gateway's dedicated AI Horde routes call this adapter only after
authentication, public-context confirmation, and model-allowlist checks.
It uses direct HTTP, not a vendor SDK.
"""
from __future__ import annotations

import os
import uuid
from typing import Any

import httpx

from .free_provider_policy import FreeProviderPolicyError, validate_free_upstream, validate_model_independence


AI_HORDE_BASE_URL = "https://aihorde.net/api"
AI_HORDE_CLIENT_AGENT = "Capri:0.1.0:https://github.com/Lil-Rebel94/Capri"
ANONYMOUS_API_KEY = "0000000000"
MAX_MESSAGES = 20
MAX_MESSAGE_CHARS = 16_000
MAX_TOTAL_CHARS = 64_000
MAX_OUTPUT_TOKENS = 4096
MAX_RESPONSE_BYTES = 1_000_000


class AIHordeError(RuntimeError):
    """AI Horde request failed or returned an invalid response."""


class AIHordeClient:
    """Minimal async chat submit/status/cancel adapter for AI Horde."""

    def __init__(
        self,
        api_key: str | None = None,
        timeout_seconds: float = 30.0,
        require_model_allowlist: bool = True,
    ):
        try:
            validate_free_upstream(AI_HORDE_BASE_URL)
        except FreeProviderPolicyError:
            raise ValueError("AI Horde is not enabled under Capri's free-only policy.") from None
        self._allowed_models = {
            item.strip() for item in os.getenv("CAPRI_AI_HORDE_ALLOWED_MODELS", "").split(",")
            if item.strip()
        }
        if require_model_allowlist and not self._allowed_models:
            raise ValueError("AI Horde has no owner-approved model allowlist.")
        self._api_key = (api_key or ANONYMOUS_API_KEY).strip()
        if not self._api_key or len(self._api_key) > 256:
            raise ValueError("AI Horde API key is invalid.")
        if not 5.0 <= timeout_seconds <= 300.0:
            raise ValueError("AI Horde timeout must be between 5 and 300 seconds.")
        self._timeout = httpx.Timeout(timeout_seconds, connect=10.0)

    @staticmethod
    def _validate_public_messages(messages: list[dict[str, Any]], data_scope: str) -> list[dict[str, str]]:
        if data_scope != "public":
            raise ValueError("AI Horde may only receive explicitly public, non-private context.")
        if not isinstance(messages, list) or not 1 <= len(messages) <= MAX_MESSAGES:
            raise ValueError("AI Horde messages must contain between 1 and 20 entries.")
        clean: list[dict[str, str]] = []
        total = 0
        for item in messages:
            if not isinstance(item, dict) or set(item) != {"role", "content"}:
                raise ValueError("AI Horde accepts only role/content text messages.")
            role = item["role"]
            content = item["content"]
            if not isinstance(role, str) or role not in {"system", "user", "assistant"} or not isinstance(content, str):
                raise ValueError("AI Horde role/content message is invalid.")
            if not content.strip() or len(content) > MAX_MESSAGE_CHARS:
                raise ValueError("AI Horde message content is empty or exceeds the size limit.")
            total += len(content)
            if total > MAX_TOTAL_CHARS:
                raise ValueError("AI Horde conversation exceeds the public-context size limit.")
            clean.append({"role": role, "content": content})
        return clean

    async def submit_chat(
        self,
        *,
        model: str | list[str],
        messages: list[dict[str, Any]],
        data_scope: str,
        max_tokens: int = 1024,
        temperature: float | None = None,
    ) -> dict[str, Any]:
        if isinstance(model, str):
            model_ids = [model.strip()]
            model_field = "model"
        elif isinstance(model, list) and 1 <= len(model) <= 5:
            model_ids = [item.strip() if isinstance(item, str) else "" for item in model]
            model_field = "model" if len(model_ids) == 1 else "models"
        else:
            raise ValueError("AI Horde requires one model or a list of 1 to 5 models.")
        if (any(not item or len(item) > 200 for item in model_ids)
                or len(set(model_ids)) != len(model_ids)):
            raise ValueError("AI Horde model identifiers are invalid or duplicated.")
        if any(item not in self._allowed_models for item in model_ids):
            raise ValueError("Every AI Horde model must be on Capri's owner-approved model allowlist.")
        try:
            for item in model_ids:
                validate_model_independence(item)
        except FreeProviderPolicyError:
            raise ValueError("AI Horde model is excluded by Capri's provider-independence policy.") from None
        if not isinstance(max_tokens, int) or isinstance(max_tokens, bool) or not 16 <= max_tokens <= MAX_OUTPUT_TOKENS:
            raise ValueError("AI Horde output token limit must be between 16 and 4096.")
        clean_messages = self._validate_public_messages(messages, data_scope)
        payload: dict[str, Any] = {
            model_field: model_ids[0] if model_field == "model" else model_ids,
            "messages": clean_messages,
            "max_tokens": max_tokens,
        }
        if temperature is not None:
            if not isinstance(temperature, (int, float)) or isinstance(temperature, bool) or not 0 <= temperature <= 2:
                raise ValueError("AI Horde temperature must be between 0 and 2.")
            payload["temperature"] = float(temperature)

        async with httpx.AsyncClient(
            timeout=self._timeout,
            follow_redirects=False,
            trust_env=False,
        ) as client:
            response = await client.post(
                f"{AI_HORDE_BASE_URL}/v2/generate/chat/async",
                headers={
                    "apikey": self._api_key,
                    "Client-Agent": AI_HORDE_CLIENT_AGENT,
                    "Content-Type": "application/json",
                },
                json=payload,
            )
        return self._read_json_response(response, require_id=True)

    async def list_available_text_models(self) -> list[dict[str, Any]]:
        """Read the live public catalogue; discovery never approves a model."""
        async with httpx.AsyncClient(
            timeout=self._timeout,
            follow_redirects=False,
            trust_env=False,
        ) as client:
            response = await client.get(
                f"{AI_HORDE_BASE_URL}/v2/status/models?type=text",
                headers={"Client-Agent": AI_HORDE_CLIENT_AGENT},
            )
        if len(response.content) > MAX_RESPONSE_BYTES:
            raise AIHordeError("AI Horde model catalogue exceeded the size limit.")
        if response.status_code < 200 or response.status_code >= 300:
            raise AIHordeError(f"AI Horde returned HTTP {response.status_code}.")
        try:
            payload = response.json()
        except (ValueError, TypeError):
            raise AIHordeError("AI Horde returned an invalid model catalogue.") from None
        if not isinstance(payload, list):
            raise AIHordeError("AI Horde returned an unexpected model catalogue shape.")
        models: list[dict[str, Any]] = []
        for item in payload:
            if not isinstance(item, dict) or not isinstance(item.get("name"), str):
                continue
            name = item["name"].strip()
            if not name or len(name) > 300:
                continue
            models.append({
                "name": name,
                "count": item.get("count") if isinstance(item.get("count"), int) else 0,
                "queued": item.get("queued") if isinstance(item.get("queued"), int) else 0,
            })
        return models

    async def get_chat_status(self, request_id: str) -> dict[str, Any]:
        safe_id = self._validate_request_id(request_id)
        async with httpx.AsyncClient(
            timeout=self._timeout,
            follow_redirects=False,
            trust_env=False,
        ) as client:
            response = await client.get(
                f"{AI_HORDE_BASE_URL}/v2/generate/chat/status/{safe_id}",
                headers={"Client-Agent": AI_HORDE_CLIENT_AGENT},
            )
        return self._read_json_response(response)

    async def cancel_chat(self, request_id: str) -> dict[str, Any]:
        safe_id = self._validate_request_id(request_id)
        async with httpx.AsyncClient(
            timeout=self._timeout,
            follow_redirects=False,
            trust_env=False,
        ) as client:
            response = await client.delete(
                f"{AI_HORDE_BASE_URL}/v2/generate/chat/status/{safe_id}",
                headers={"Client-Agent": AI_HORDE_CLIENT_AGENT},
            )
        return self._read_json_response(response)

    @staticmethod
    def _validate_request_id(request_id: str) -> str:
        try:
            return str(uuid.UUID(request_id))
        except (ValueError, TypeError, AttributeError):
            raise ValueError("AI Horde request ID must be a UUID.") from None

    @staticmethod
    def _read_json_response(response: httpx.Response, require_id: bool = False) -> dict[str, Any]:
        if len(response.content) > MAX_RESPONSE_BYTES:
            raise AIHordeError("AI Horde response exceeded the size limit.")
        if response.status_code < 200 or response.status_code >= 300:
            raise AIHordeError(f"AI Horde returned HTTP {response.status_code}.")
        try:
            payload = response.json()
        except (ValueError, TypeError):
            raise AIHordeError("AI Horde returned invalid JSON.") from None
        if not isinstance(payload, dict):
            raise AIHordeError("AI Horde returned an unexpected response shape.")
        if require_id and not isinstance(payload.get("id"), str):
            raise AIHordeError("AI Horde did not return a request ID.")
        if require_id:
            payload["id"] = AIHordeClient._validate_request_id(payload["id"])
        return payload
