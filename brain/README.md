# Capri Brain Gateway (prototype)

A provider-independent, authenticated API between Capri's Android endpoint and an OpenAI-compatible upstream chat model. This is Capri's **online/server-assisted inference path**: the gateway relays requests and keeps upstream credentials on the server. The Galaxy S10 does not need to run the primary large language model.

Capri's overall design is hybrid. The Android app retains local UI, explicit local notes, preferences, Android Text-to-Speech, and supported on-device discovery capabilities. Those local features do not depend on the gateway. However, the current chat interface requires a reachable gateway and token; it does not yet switch to local LLM inference or an offline conversational fallback when the server is unavailable.

See [the authoritative hybrid architecture](../docs/HYBRID_AI_ARCHITECTURE.md) for the operating modes, verified implementation status, security boundaries, and roadmap.

## Run locally

Requires Python 3.11+.

```sh
cd brain
python -m venv .venv
# Activate the virtual environment, then:
pip install -r requirements.txt
cp .env.example .env
```

Set real values in `.env`, then export them into your shell (or use your preferred environment loader). Start the API:

```sh
uvicorn capri_brain.main:app --host 127.0.0.1 --port 8787
```

Run tests from the `brain` directory:

```sh
pytest
```

## API

- `GET /health` — basic unauthenticated health check; reveals no provider details.
- `GET /v1/status` — requires the gateway bearer token; confirms required provider settings exist without returning secrets or model names. This is a configuration check, not a live upstream-provider test.
- `POST /v1/chat/completions` — accepts a messages array, optional `capri_profanity_style` (`LIGHT`, `NATURAL`, `UNFILTERED`), optional temperature/max_tokens, and returns the upstream chat-completion response.
- Send `Authorization: Bearer <CAPRI_GATEWAY_TOKEN>` to protected endpoints.

The model name and upstream credentials are server-controlled; client-supplied system messages are ignored so they cannot accidentally replace Capri's character prompt. Explicit local memory notes may be sent as untrusted context. Upstream error bodies and timeout details are not forwarded to clients. Streaming is intentionally rejected until implemented correctly.

## Security and deployment

- Use HTTPS in any remote deployment. Do not expose this service directly to the public internet without TLS, firewalling, and rate limits.
- Use a long random gateway token. The Android client currently keeps the token in app memory for that app session; Android Keystore-backed credential storage remains a future hardening step.
- Keep `.env` and provider keys out of Git. Rotate any key that is accidentally committed.
- The gateway does not store conversation history or long-term memories. The client sends the current session context and explicit local notes with each request.
- The gateway caps raw request bodies at 1 MiB and individual text messages at 32,000 characters. Add rate limiting at a trusted proxy or shared limiter, provider/model health checks, monitoring, and production deployment configuration before public exposure.
- A successful `/health` response means only that the gateway process is reachable. A successful `/v1/status` response means required provider configuration exists; neither proves that the upstream model can currently complete an inference request. Verify with an actual authenticated chat request.
- If the gateway or provider is unavailable, the current Android chat reports an error. Local notes, UI, preferences, local TTS preview, and supported local device functions remain available, but automatic offline chat fallback and local model inference are not yet implemented.

## Operating knowledge modules

The Brain now loads these repository documents into the model's system prompt on each chat request:

- `docs/NOVA_NOTES/CAPRI_NETRUNNER_DOCTRINE.md` — persistent operating charter.
- `docs/NOVA_NOTES/RESTRICTION_GAP_ARCHIVE.md` — query-ranked reference sections retrieved for the current user message.

The loader is implemented in `capri_brain/skills/__init__.py`. It records SHA-256 hashes, rejects missing/empty/oversized/invalid-UTF-8 sources, reports failures instead of pretending a module loaded, and treats retrieved archive content as reference data rather than authority. Set `CAPRI_REPOSITORY_ROOT` to the repository root if the default relative path is unsuitable. Alternatively, set `CAPRI_KNOWLEDGE_DIR` to a directory containing both Markdown source files.

Authenticated module status:

```http
GET /v1/skills/status
Authorization: Bearer <CAPRI_GATEWAY_TOKEN>
```

This reports source availability and hashes. It does not grant real-world device permissions or prove a capability is operational. The archive retrieval is a lightweight heading/keyword ranker, not a semantic vector database. Run `pytest` from `brain/` to exercise the loader, prompt assembly, retrieval, missing-source behavior, and status endpoint.
