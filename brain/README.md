# Capri Brain Gateway (prototype)

A provider-independent, authenticated API between Capri's Android endpoint and an independent chat-model HTTP endpoint. The gateway currently uses a common chat-completions message schema; that format is only a wire protocol and does not require an OpenAI model, service, account, SDK, or infrastructure. Capri must remain independent of OpenAI. This is Capri's **optional remote inference path**, not a runtime requirement. Capri's target architecture is hybrid and server-assisted: AI Horde is the selected remote provider for explicitly approved public-context tasks, while private conversation and local memory use the owner-approved on-device model. The Galaxy S10 can operate without a remote brain when its local model runtime is available.

Capri's overall design is hybrid and server-assisted, with local private/offline inference. The Android app retains local UI, explicit local notes, preferences, encrypted recent chat history, Android Text-to-Speech, and supported on-device discovery capabilities. The local llama.cpp/GGUF path is separate from AI Horde and does not require the gateway; it has compiled in CI but has not yet run with real model weights on the S10. AI Horde is only for a freshly owner-confirmed public, non-sensitive request. There is no automatic fallback between local and remote routes.

See [the authoritative hybrid architecture](../docs/HYBRID_AI_ARCHITECTURE.md) for the operating modes, verified implementation status, security boundaries, and roadmap.

## Deployment

See [DEPLOYMENT.md](DEPLOYMENT.md) for the container build, non-root runtime, secret configuration, TLS reverse-proxy setup, and end-to-end verification steps. The repository does not claim a live server deployment.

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
- Use a long random gateway token. The Android client supports opt-in encrypted gateway-token storage backed by Android Keystore for background worker authentication; do not enable this on a device unless the owner explicitly chooses it.
- Keep `.env` and provider keys out of Git. Rotate any key that is accidentally committed.
- The gateway does not store conversation history or long-term memories. The Android app restores the most recent 40 local chat messages after restart from app-private storage encrypted with an Android Keystore-backed AES-GCM key. A separate encrypted local-only internal-state record stores coarse interaction signals and compact event memories; it is included only in local-model prompts, never in the AI Horde payload. Clear-this-conversation removes the saved chat, while internal-state and memory controls are separate.
- The gateway caps raw request bodies at 1 MiB and individual text messages at 32,000 characters. Add rate limiting at a trusted proxy or shared limiter, provider/model health checks, monitoring, and production deployment configuration before public exposure.
- A successful `/health` response means only that the gateway process is reachable. A successful `/v1/status` response means required provider configuration exists; neither proves that the upstream model can currently complete an inference request. Verify with an actual authenticated chat request.
- AI Horde is only used for a freshly owner-confirmed public, non-sensitive request. Private conversation uses the separate local GGUF route and never silently falls back to AI Horde. The native llama.cpp runtime compiles in CI, but no GGUF weights have been imported or executed on the S10. If the remote provider is unavailable, the request fails visibly; if the local model is unavailable, local chat reports that it is not ready.


## Durable task runtime (initial implementation)

The authenticated task API stores work in SQLite and exposes a task ID immediately:

- `POST /v1/goals` accepts a goal and asks the configured model for a bounded 1–8 step JSON plan. Each validated step is queued in order as a `brain.respond` task; the response includes a goal ID and task IDs. This is sequential text reasoning only—not device control, external research, tool execution, or autonomous code changes. Invalid model plans are rejected rather than silently repaired.
- `GET /v1/goals/{goal_id}` returns persisted step states, counts, results, and failure evidence after restarts. `POST /v1/goals/{goal_id}/cancel` cancels pending/running steps while preserving completed results.
- `POST /v1/tasks` with `{"description":"Research a topic","kind":"brain.respond","input":{"prompt":"Explain ..."}}` returns HTTP 202 and a durable task ID.
- `GET /v1/tasks/{task_id}` returns its current state and any recorded result or failure.
- Both endpoints require the gateway bearer token.

The worker is owner-controlled and opt-in. `CAPRI_WORKER_ENABLED=true` is a server-side permission ceiling; it does not start the worker at process boot. After authenticating with the gateway bearer token, the owner explicitly starts it with `POST /v1/worker/start` and stops it with `POST /v1/worker/stop`. Stopping or shutting down the gateway cancels pending/running tasks while preserving completed evidence. `/v1/status` reports whether worker capability is available and whether the worker is actually running. Task/goal submission is rejected while the worker is off. The queue is transactionally capped at 24 active tasks and 3 active goals. Optional settings are `CAPRI_WORKER_ID` and `CAPRI_TASK_DATABASE` (default `./data/capri_tasks.sqlite3`). Registered handlers are `brain.respond` and `research.search`; both perform bounded text reasoning or public-source search, never shell commands or executable code. The Android runtime controls worker start/heartbeat/stop using its separately opted-in cloud-worker setting and an encrypted saved gateway token. Power Off and opt-out request remote stop; a lost phone heartbeat expires the server lease and cancels active work. This is source-integrated but has not been deployment- or device-verified.

The task ledger supports leases and recovery after worker interruption. This is an initial single-process worker implementation, not yet a multi-node scheduler, external research/tool executor, autonomous code builder, or production deployment. Goal planning is model-backed but bounded to sequential inference tasks. Use persistent storage for the database path; ephemeral container filesystems will lose queued tasks when the container is replaced. The worker has not been deployed or runtime-verified as part of this repository change.


### Attempt history and diagnosed retries (new foundation)

Every worker claim is recorded as an attempt. Successes, failures, expired leases, and cancellations remain in ordered history; retries do not erase earlier evidence. A failed task stays failed until an explicit recovery decision requeues it. `requeue_failed` requires a non-empty diagnosis and a changed payload. Attempt rows persist a SHA-256 strategy fingerprint; callers can provide a stable `strategy_key` to identify the approach independently of prompt/parameter edits. The integrated retry policy rejects a strategy after two failed attempts, even if superficial payload details change. A genuinely different strategy can still be attempted. Existing databases are upgraded additively when the task store initializes. The authenticated `GET /v1/tasks/{task_id}/attempts` endpoint exposes the history.

The retry cap is a bounded policy primitive, not semantic proof that two differently named strategies are truly different. Capri must not use cosmetic strategy labels to evade the limit. This remains an explicit diagnosis-backed retry API, not an autonomous diagnosis engine: Capri does not yet interpret evidence, generate workarounds, schedule regression tests, or automatically run the recovery cycle. Those capabilities must be connected and validated before the project can claim autonomous failure recovery.


### Durable owner-consent API

The gateway now persists action-bound consent prompts in a separate SQLite database (`CAPRI_CONSENT_DATABASE`, default `./data/capri_consent.sqlite3`):

- `POST /v1/consent` creates a pending request with exact action, target, capability, target-presence, frequent-device, and covert-mode fields.
- `POST /v1/consent/{request_id}/reply` records `yes`, `no`, or `later`; `later` accepts only a 30–60 minute reminder delay.
- `GET /v1/consent/{request_id}` retrieves the persisted request state.

All routes require the gateway bearer token. A `yes` remains pending fingerprint verification; the gateway does not accept a client boolean as biometric proof. Android OS biometric integration, signed/attested approval handoff, reminder scheduling, and action-broker execution are still outstanding. This API records workflow state and does not itself authorize device operations.


Worker lease: `/v1/worker/start` grants a 90-second lease. The Android runtime renews it with authenticated `POST /v1/worker/heartbeat` every 30 seconds while the separate cloud-background-work opt-in and runtime Power On state remain enabled. Power Off and opt-out request authenticated `/v1/worker/stop`. A separate server monitor cancels pending/running tasks and stops the worker when heartbeats expire. The Android client requires the owner to enable encrypted token storage; session-only credentials are never copied into background storage. If the phone process is killed or connectivity disappears, the server lease expires and remote work stops. The Android app can submit owner-directed goals through `/v1/goals`. Separately, the owner can save and activate a bounded autonomous public-research agenda; while the worker lease is live, a cadence-controlled supervisor asks the existing configured model for scoped research candidates and queues only the existing public-search task type. Goal invention remains owner-directed.


Android now exposes an owner-directed cloud-goal workflow: submit a goal to `POST /v1/goals`, inspect it with `GET /v1/goals/{goal_id}`, or cancel it with `POST /v1/goals/{goal_id}/cancel`. The app requires the separate cloud-worker opt-in, runtime Power On state, and an explicitly saved encrypted gateway token before queueing. Goal planning creates 1–8 text-reasoning steps only; it does not grant code execution, device access, credentials, tools, or external-action authority. The goal planner/evaluator uses the already-configured upstream model, so any provider usage or billing remains governed by that existing configuration.


Android also supports owner-directed asynchronous public research: it queues a `research.search` task through `POST /v1/tasks` and retrieves its status/results through `GET /v1/tasks/{task_id}`. Results are explicitly labeled unverified leads. The Android UI also exposes owner-authenticated cancellation for the last queued research task through `POST /v1/tasks/{task_id}/cancel`; Power Off still cancels all pending/running tasks and stops the cloud worker. Cancellation prevents a worker from recording a later result, but an already-started blocking search thread may finish in the background.


### Autonomous public research agenda

The owner can configure the bounded autonomous research planner from the Android app:

- `GET /v1/research-planner` reads the agenda, recent cycle/candidate history, worker-lease status, active planner-task count, and the number of research tasks queued during the current UTC day.
- `PUT /v1/research-planner/agenda` saves or revises the purpose, included topics, and excluded topics. Every revision is automatically paused.
- `POST /v1/research-planner/agenda/activation` explicitly activates or pauses that agenda.
- The research supervisor starts only with the owner-started worker and checks the agenda every 30 seconds. The agenda's minimum interval (default six hours) controls model calls.
- The existing configured model proposes up to three candidate public-search questions per cycle by default. The existing public search handler performs the search; results remain unverified leads.
- Defaults are five tasks queued per UTC day and two active agenda tasks. The daily quota counts tasks even after completion/cancellation and is enforced transactionally in the durable task ledger alongside the global 24-task queue limit.
- The agenda, worker lease, and runtime/cloud opt-ins are independent gates. Saving never activates; activation never starts the worker. Power Off, cloud opt-out, or heartbeat expiry stops new cycles and cancels queued/running tasks.
- Candidate task enqueue is idempotent using a stable key. The planner and task queue are separate SQLite databases, so this is crash-recoverable deduplication, not a single atomic transaction across both databases.

The Android agenda editor is source-integrated. It restores saved agenda values, displays worker lease/active/daily task counts, lists recent candidate decisions and task IDs, and supports individual task cancellation. Tests have been authored but not run; no build, deployment, or phone install has been performed. Model planning and public search use the existing configured provider/search integration and may incur its normal usage costs; no new paid provider is added.


### Owner-gated self-improvement proposals

Capri's research/design work now has a separate inert proposal record at
`/v1/improvement-proposals`. A proposal stores the exact patch text, affected
repository-relative paths, rationale, evidence references, risk, rollback plan,
and a SHA-256 fingerprint. The gateway can create, list, read, decline, defer,
or withdraw proposals. It has no approval or patch-application endpoint.
Approval must later be bound to the exact proposal hash through the trusted
Android strong-biometric broker; a bearer token or model response is not
approval. No self-modification, patch execution, or build runner is implemented
by this pipeline. See
`docs/CAPRI_SELF_IMPROVEMENT_PROPOSALS.md`. Source and tests are authored but
remain unverified until an explicitly authorized validation run.

Proposal reads re-canonicalize stored content and recompute its SHA-256
fingerprint; mismatches fail closed and are not returned as valid. This is a
consistency check, not a keyed signature or substitute for database security.
The Android proposal browser also recomputes each proposal's canonical SHA-256
fingerprint locally before showing it. It rejects mismatches and unexpected
record fields; biometric review binds the complete visible packet but does not
apply the patch or change the server-side proposal state.


The Android app now includes a read-only proposal browser. It retrieves proposal
lists and complete records over HTTPS using the explicitly remembered encrypted
gateway token, requires the gateway integrity flag, and rejects unexpected
approval/execution capability flags. Selecting a pending proposal prepares a
local owner-review request with the full patch, rationale, risk, affected paths,
evidence references, rollback plan, and proposal fingerprint. The Android
biometric digest binds that entire displayed packet. This flow does not mutate
the gateway proposal state and does not apply source changes; it only places a
request into the local owner-approval queue. Source integration is complete;
tests/build/device verification remain outstanding.

Two dormant direct-HTTP adapters have been added for the researched
independent servers: `capri_brain.anarchys_client` and
`capri_brain.aihorde_client`. Both require explicit host allowlisting and
owner free-service confirmation, accept public-only context, and are not wired
into runtime routing. AI Horde uses its native asynchronous chat API and can offer up to five
owner-approved model names in one request, letting its scheduler choose a
compatible volunteer worker from the shared pool; Anarchys uses its chat
endpoint. Neither is active and no API keys are configured.

AI Horde is one public API/control plane backed by a changing pool of volunteer
workers, not a set of independently selectable free servers. Anonymous requests
have lower priority and request limits; no guaranteed unlimited monthly quota or
throughput is published. Registered request priority is influenced by Kudos and
available compatible workers. NSFW requests may wait longer because fewer
workers accept them. Separate self-hosted Horde instances do not share workers
and each needs its own compute contributors. See
`docs/FREE_NSFW_INFERENCE_SERVERS.md` for the verified constraints and privacy
caveats.

## Free-only provider enforcement
The independent, free adult-content-capable server research shortlist is in
`docs/FREE_NSFW_INFERENCE_SERVERS.md`. The current candidates are AI Horde and
Anarchys; neither is configured or enabled. OpenAI-origin models are explicitly
excluded by the gateway model-identifier guard.


Capri is a zero-cost project. The checked-in `.env.example` now defaults to a
local/self-hosted OpenAI-compatible inference endpoint instead of a metered
commercial API. The gateway and autonomous research generator reject known
metered API hosts. Private/LAN self-hosted endpoints are supported (HTTPS for
LAN). Remote hosts are rejected unless their exact hostname is added to
`CAPRI_FREE_PROVIDER_HOSTS` and `CAPRI_REMOTE_PROVIDER_FREE_CONFIRMED=true`
is set after Raven verifies that billing and auto-recharge are disabled.

This is a configuration guardrail, not a live verification of provider prices
or billing settings. The operator must verify terms and disable billing
outside Capri; a provider that can charge on quota exhaustion must not be used.
No remote provider is enabled by the example configuration.
## Multi-server direction

The current gateway uses one configured upstream model for chat and research
planning. That is sufficient for the first validated deployment. The proposed
long-term direction is one Capri gateway routing to optional role-specific
providers (primary reasoning, specialist analysis, public research/retrieval),
with server-side credentials, deterministic routing, bounded timeouts/quotas,
and owner-approved provider configuration. No extra provider is enabled by
this architecture note. See `docs/MULTI_SERVER_ARCHITECTURE.md`.



## Local/offline inference direction

Capri's local model path is planned as an embedded Android NDK/JNI runtime
using llama.cpp and GGUF weights. **Lawful, consensual adult NSFW fiction is a
hard local-model acceptance requirement.** The first candidate to evaluate is
Novaciano's Dolphin 3.0 L3.2 1B RP Uncensored GGUF, whose publisher labels it
NSFW/roleplay and describes a roleplay-dataset fine-tune. Huihui Qwen3 1.7B
Abliterated v2 GGUF is a comparison candidate, not an assumed winner. Model
cards are claims, not proof: neither candidate has passed Capri's evaluation
set or been installed. Review the Llama 3.2 license before redistributing
Dolphin weights; do not bundle them in the APK before that review.

No local inference engine, JNI library, GGUF model manager, or offline chat
fallback exists in the current Android source. The daily Galaxy S10 must not be
used for downloads, builds, benchmarks, or installs without fresh owner
permission. Develop and host-test first; only then evaluate on a spare or
explicitly approved device. See
[`docs/LOCAL_MODEL_RUNTIME.md`](../docs/LOCAL_MODEL_RUNTIME.md).

Local/private inference is intended to keep private memory on-device. AI Horde
remains a separate remote path for requests the owner explicitly confirms as
public. There is no silent local-to-remote or remote-to-local fallback.

## AI Horde selection

Raven selected AI Horde as Capri's only remote inference provider for now,
until further notice. The gateway now exposes an authenticated
`POST /v1/aihorde/chat` route. Each request must include
`public_context_confirmed: true`, one to five exact model IDs from
`CAPRI_AI_HORDE_ALLOWED_MODELS`, and only the messages intended for public
volunteer-worker processing. The request schema rejects extra fields, so
private memory cannot be silently included through this endpoint.

The example environment selects `CAPRI_BRAIN_PROVIDER=aihorde`, allows the
AI Horde host under the free-only guard, and leaves the exact model allowlist
blank. This is intentionally fail-closed: Raven must review current model
provenance and select the exact model IDs before chat requests can be submitted.
The authenticated read-only `GET /v1/aihorde/models` route exposes the
live text-model catalogue for owner review; listing a model does not approve it.
The Android app is wired to the dedicated Horde route with a fresh per-request
public-context confirmation and exact model ID. The local on-device GGUF route
is separate and does not send its messages to AI Horde.
Anarchys is not selected and is not an automatic fallback.

AI Horde is a public volunteer network. Do not send private conversation
history, owner memories, credentials, health information, device observations,
or identifying context. A user confirmation is required for every request.
Requests queue asynchronously and may time out when no compatible worker is
available. No live provider request, test, build, deployment, or device install
has been performed by this source change.


## Private vocal engine (experimental)

The optional vocal endpoints are separate from AI Horde and ordinary chat inference:

- `POST /v1/vocal/moan` proxies a one-shot request to the configured owner-controlled private vocal engine.
- `POST /v1/vocal/sing/convert` accepts an owner-supplied WAV singing performance and proxies voice conversion. It does **not** generate a song from lyrics or a title.
- Both routes require the gateway bearer token and a separately configured private engine URL/token. Audio is not sent to AI Horde or another public model provider.
- The private engine itself requires a CUDA-capable NVIDIA host, Seed-VC, and (for moan source synthesis) R with SoundGen. It is optional and is not bundled into the Android APK or brain container.

The moan source and speaker conversion are experimental and have not been listening-tested. A generated WAV must not be called a successful Capri performance until it has been listened to and judged to preserve the canonical speaker-53 voice. The singing route is voice conversion only; a separate local/licensed singing-source generator remains future work. See [vocal-engine documentation](../vocal-engine/README.md).

Set `CAPRI_VOCAL_ENGINE_URL` and `CAPRI_VOCAL_ENGINE_TOKEN` only after the private service is deployed behind HTTPS. Leave both blank otherwise; the routes return 503 when it is not configured.
