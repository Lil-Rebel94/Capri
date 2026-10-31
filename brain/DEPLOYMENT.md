# Deploy the Capri Brain Gateway

This deploys the Python gateway process. It does **not** provision a model provider, create a server, configure DNS, or provide public HTTPS by itself.

## 1. Prepare a server

Use a maintained Linux server with Docker Engine and Compose/plugin support. Keep the gateway behind a TLS reverse proxy or private VPN. Do not expose port 8787 directly to the public internet.

## 2. Configure secrets

From the `brain/` directory:

```sh
cp .env.example .env
```

Edit `.env` and set:
- `CAPRI_GATEWAY_TOKEN`: a long, unique random token for the Android app.
- `CAPRI_UPSTREAM_BASE_URL`: the provider's OpenAI-compatible API base URL.
- `CAPRI_UPSTREAM_API_KEY`: the provider credential.
- `CAPRI_UPSTREAM_MODEL`: the exact model identifier supported by that provider.

Keep `.env` private. Do not commit it, bake it into the image, paste it into logs, or put the upstream provider key in Capri's Android app. Restrict file access (for example, `chmod 600 .env`).

## 3. Build and run

From `brain/`:

```sh
docker build -t capri-brain-gateway:local .
docker run -d \
  --name capri-brain-gateway \
  --restart unless-stopped \
  --env-file .env \
  -p 127.0.0.1:8787:8787 \
  capri-brain-gateway:local
```

The container runs as an unprivileged user and has a process health check. Binding to `127.0.0.1` keeps the gateway reachable only from the server itself; configure your TLS reverse proxy to forward to `http://127.0.0.1:8787`.

## 4. Verify the gateway

On the server:

```sh
curl --fail http://127.0.0.1:8787/health
curl --fail -H "Authorization: Bearer $CAPRI_GATEWAY_TOKEN" \
  http://127.0.0.1:8787/v1/status
```

The first check proves only that the gateway process responds. The authenticated status check proves that required provider settings are present; it does **not** prove the provider can complete inference.

After configuring TLS and a DNS name, enter the HTTPS gateway base address and `CAPRI_GATEWAY_TOKEN` in Capri. Use **Test gateway connection**, then send an actual chat message. Only a successful chat response verifies the full inference path.

## 5. Operational cautions

- Configure TLS, firewall rules, rate limiting, monitoring, and backups for server configuration before remote use.
- Rotate the gateway token and provider key if either is exposed.
- Do not publish container port 8787 directly.
- The gateway currently does not persist chat history or memories. The Android app keeps its current conversation in app memory and explicit notes in local app storage.
- No live server deployment or provider inference is claimed by this repository document.
