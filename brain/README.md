# Capri Brain Gateway (prototype)

A small, provider-independent API between Capri's Android app and an OpenAI-compatible chat-completions endpoint. It keeps provider credentials on the server and applies Capri's personality prompt on each request.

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

The model name and upstream credentials are server-controlled; client-supplied system messages are ignored so they cannot accidentally replace Capri's character prompt. Upstream error bodies and timeout details are not forwarded to clients. Streaming is intentionally rejected until implemented correctly.

## Security and current limits

- Use HTTPS in any remote deployment. Do not expose this service directly to the public internet without TLS, firewalling, and rate limits.
- Use a long random gateway token. The Android client must eventually store its token using Android Keystore-backed storage.
- Keep `.env` and provider keys out of Git. Rotate any key that is accidentally committed.
- The gateway does not store conversation history or long-term memories. The client must send relevant conversation context with each request.
- The Android app now has a basic HTTPS chat client, but a gateway must be deployed and configured before it can connect. The gateway caps raw request bodies at 1 MiB and individual text messages at 32,000 characters. Add rate limiting at a trusted proxy or shared limiter, provider/model health checks, and production deployment configuration before public exposure.
