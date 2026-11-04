# Capri multi-server architecture decision

Status: proposed architecture only. This document does not deploy services,
add providers, change credentials, or authorize spending.

## Non-negotiable free-only constraint

Every Capri component and every optional server must operate at zero monetary
cost. No paid API subscriptions, paid inference, paid hosting, paid storage,
paid search, usage billing, auto-recharge, or trial that later converts to a
paid plan. A free tier is acceptable only when its billing is disabled and
exceeding its free quota cannot create a charge. If that cannot be guaranteed,
Capri must not use it.

Prefer local/self-hosted open-source models and services first. Remote free
services are optional and must be verified individually for current limits,
retention, training use, licensing, availability, and no-billing behavior.
A provider's "free tier" label alone is not enough.

The gateway enforces a fail-closed configuration policy: local/private
self-hosted endpoints are permitted (HTTPS required for LAN endpoints); remote
hosts must be explicitly allowlisted and require a separate owner confirmation.
Known metered commercial API hosts are blocked. This is a guardrail, not a
billing guarantee: the operator must independently disable billing and
auto-recharge at the provider. If a provider changes its terms or billing
behavior, remove it from the allowlist immediately.

## Short answer

Capri can use multiple servers and multiple model providers at the same time.
The recommended design is one trusted Capri gateway/control plane with
several optional, role-specific upstream services behind it. The Android S10
remains the owner-facing endpoint and offline fallback. For AI Horde specifically,
Capri should initially use the single public API endpoint: that endpoint already
dispatches across a changing volunteer worker pool. Running additional private
Horde instances would require separately supplied workers and would not share
the public Horde's capacity.

One reliable inference endpoint is enough for the first working version.
Multiple servers become useful when they provide a measurable benefit:
specialist capability, independent research, availability, throughput, or
privacy-controlled storage. Simply duplicating identical servers does not
automatically make the model more intelligent.

## Current repository baseline

The gateway currently reads one upstream configuration:
- CAPRI_UPSTREAM_BASE_URL
- CAPRI_UPSTREAM_API_KEY
- CAPRI_UPSTREAM_MODEL

The same configured upstream is used by normal chat and autonomous research
candidate generation. The gateway also hosts the durable task queue, worker
lease, research planner, consent records, and improvement-proposal store.
The Android client talks to the gateway rather than directly to a model
provider. The current task queue is local SQLite and caps active tasks at 24.

This is a single-upstream design today, not a multi-provider router. The upstream is configurable and the gateway uses direct HTTP calls; no OpenAI-hosted model or account is required. A generic request/response schema does not make the upstream provider-owned.

## Independent free-server research

The current shortlist found two plausible remote options that meet the $0 requirement
and explicitly support less-restricted adult-fiction use: AI Horde (one public API
dispatching to distributed volunteer workers; explicit NSFW text support) and Anarchys
(free uncensored-model gateway). They have materially different privacy and availability
trade-offs, and neither is enabled. See `docs/FREE_NSFW_INFERENCE_SERVERS.md` for
current terms, limits, risks, and source links. AI Horde does not publish a guaranteed
unlimited quota: anonymous requests have lower priority and request limits, while
registered priority depends partly on Kudos and available workers. Its NSFW worker pool
can be smaller. Separate self-hosted Horde instances do not share workers; each needs
its own compute contributors. Duplicating Horde URLs is therefore not a capacity plan.
AI Horde workers may inspect prompts; Anarchys' upstream model hosts receive requests
and its public legal/privacy terms remain unclear. Neither should receive private owner
memory, secrets, device data, or personal context.

## Recommended topology

```text
Galaxy S10 / Capri Android
  - voice, UI, owner controls, notifications
  - local notes and offline fallback
             |
        HTTPS + owner auth
             |
      Capri Gateway / Control Plane
      - identity and policy boundary
      - request routing and quotas
      - durable task/goal queues
      - audit and health state
      - owner approval gate
        /       |        \
       /        |         \
 Primary LLM  Specialist  Research/search
 conversation coding      public sources
 reasoning     analysis   retrieval
       \        |         /
        \       |        /
        approved, bounded results
             |
      Capri local memory store
      (separate role; not automatically
       exposed to every provider)
```

The gateway remains the only service the phone needs to know. Provider
credentials stay server-side. Upstream services do not receive direct device
permissions, owner approval authority, or arbitrary access to the task store.

## Server roles

1. Primary reasoning/model endpoint
   - Conversation, personality, planning and synthesis.
   - One endpoint initially; a second can be a fallback or a separately
     evaluated alternative model.

2. Specialist model endpoint (optional)
   - Coding, long-context analysis, structured extraction, or another proven
     specialty.
   - Called only for matching task types; the primary model remains the
     coordinator.

3. Research/retrieval service (optional)
   - Public web search, document retrieval, indexing and source metadata.
   - Search results remain unverified evidence until reviewed and synthesized.
   - It must not receive private credentials or authenticated browsing sessions.

4. Memory service (optional later)
   - Encrypted, owner-controlled retrieval/indexing.
   - Separate access policy and retention controls.
   - Only the minimum relevant memory should be sent to a model for a request.
   - A dedicated server is not required merely to store the first version's
     local memory.

5. Health/monitoring endpoint (optional)
   - Availability, latency, queue depth and error rates.
   - No conversation contents, secrets or sensitive memory in routine logs.

## Routing strategy

- Start with deterministic task routing: chat -> primary; code analysis ->
  specialist when configured; public lookup -> research service.
- Use explicit per-role timeouts, bounded response sizes, and concurrency
  limits. Return a clear unavailable state rather than silently switching to
  an unknown service.
- Use fallback only to a model/provider Raven has explicitly configured and
  evaluated. A fallback must preserve Capri's system instructions and output
  contract.
- Parallel model calls should be opt-in per task. They can improve comparison
  or verification, but multiply latency, compute use, and data disclosure.
- Do not use majority voting as a substitute for evidence or owner review.
- Keep provider adapters replaceable; do not bind Capri's identity or memory
  format to one vendor.

## Privacy and authority boundaries

- Provider API keys remain in server-side secret storage; never send them to
  the Android app or include them in prompts, logs, or proposals.
- Only the gateway may route requests. Each service receives only the data
  required for its assigned task.
- No provider gets access to the S10 microphone, camera, files, contacts,
  accounts, or other devices by virtue of being connected.
- No model or server can approve its own code changes, change permissions,
  deploy a new provider, or expand the owner-approved research agenda.
- Research outputs and specialist suggestions are untrusted data. They cannot
  issue tool commands or override policy.
- Every new server requires an owner-approved purpose, endpoint, provider
  terms/privacy review, authentication method, proof of zero monetary cost,
  a hard $0 spend ceiling, data scope, timeout, and removal/rollback plan.

## Costs and trade-offs

More servers can add specialist capacity, redundancy, and throughput. They
also add operational complexity, failure modes, security boundaries, network
latency, and possible provider charges. Multiple API endpoints may be more
useful and cheaper than renting multiple physical machines. A single physical
server can also host several isolated services if it has sufficient resources.

Do not assume "free" from an API endpoint or server listing. Check inference
limits, rate limits, storage, egress, uptime, data retention, and whether
commercial use or background automation is allowed.

## Phased rollout

Phase 0 — current baseline
- Keep one primary upstream model and the existing gateway.
- Measure real chat latency, failures, quality, and resource use.
- Keep S10 local fallback and owner controls intact.

Phase 1 — multi-provider-ready gateway
- Add a typed provider registry and role-to-provider configuration.
- Add per-provider health, timeout, response-size and concurrency controls.
- Add tests for routing, disabled providers, failure, fallback and secret
  redaction. Do not activate a provider just because configuration exists.

Phase 2 — optional specialist
- Add one specialist endpoint only after an evaluation demonstrates a real
  gain on Capri's coding or analysis tasks.
- Keep it disabled by default until Raven explicitly configures it.

Phase 3 — research and memory services
- Separate retrieval/indexing from model inference where it materially helps.
- Keep research sources unverified and memory owner-controlled.
- Measure whether the added service is better than the current simple setup.

Phase 4 — resilience and parallel verification
- Add a configured fallback and optional independent review calls.
- Apply cost ceilings, concurrency limits, cancellation, and visible status.
- Never parallelize every conversation by default.

## Recommendation

Do not rent or connect several servers just to increase a server count.
AI Horde is already a distributed worker network behind one public API; its
published documentation does not promise unlimited requests or throughput.
Anonymous use has lower priority and request limits, registered priority uses
Kudos, and actual throughput depends on available compatible workers. A private
Horde instance is separate and must supply its own workers. Finish and validate
the one-gateway/one-primary-provider path first. Design
the gateway so a specialist or fallback can be added without changing the
Android app or Capri's identity. One server is enough to get Capri running;
a modular multi-server backend is the better long-term architecture when
measured needs justify it.

No provider, hosting service, model, or paid plan is selected by this document.
All future providers and servers remain subject to the hard free-only constraint,
including CI, storage, network egress, and background compute.


## Current provider decision

As of 2026-11-03, Raven selected AI Horde as Capri's only remote inference
provider until further notice. Anarchys is not selected and must not be used
as automatic fallback. The gateway has a dedicated authenticated AI Horde
chat route with explicit public-context confirmation and exact model
allowlisting. Its environment example selects AI Horde but intentionally leaves
the model allowlist blank until model provenance and current availability are
reviewed. The Android app is not yet wired to this route; this is not a claim
that live inference is operational.
