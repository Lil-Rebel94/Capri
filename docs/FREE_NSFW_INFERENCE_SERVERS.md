# Free, permissive inference-server shortlist

Status: AI Horde selected by Raven; authenticated gateway routes are source-integrated, but Android chat is not wired and no live inference has been verified.
No account has been created, no registered API key has been requested, and no
live inference endpoint has been activated. Prices, model availability, policies,
and worker capacity can change. Re-check official terms immediately before use.

## Hard selection rules

- $0 ongoing cost: no card, prepaid credits, trial conversion, metered billing,
  automatic recharge, or paid fallback.
- Independent of OpenAI: no OpenAI models, API endpoints, accounts, SDK dependency,
  hosted services, or infrastructure in Capri.
- Adult-content tolerance: provider policy must explicitly allow lawful adult
  fictional content, or the model/worker policy must be clearly permissive.
  Silence in a terms page is not proof of permission.
- Privacy: never send owner secrets, personal memories, credentials, device data,
  or private conversation history to a volunteer or unreviewed remote worker.
- No policy circumvention: use only documented model selection and NSFW flags;
  never attempt to defeat a provider's filters or access controls.
- Keep each upstream disabled until Raven reviews and approves that exact endpoint,
  model, data scope, and privacy exposure.

## Best current candidates

### 1. AI Horde — strongest free distributed option

- Service: https://aihorde.net/
- API: https://aihorde.net/api/
- Model/status information: https://aihorde.net/status/
- Price: community-run and free; no payment is required for ordinary use.
  Kudos are non-monetary priority credits and cannot be bought or sold.
- Usage limits: the official docs do not publish a universal monthly token
  allowance or a guaranteed unlimited throughput promise. Anonymous access is
  explicitly subject to request limits and receives the lowest priority when
  concurrent demand is high. Registered accounts use an API key and priority
  is influenced by Kudos; queue capacity, model-specific worker availability,
  and NSFW worker participation still constrain throughput. Treat this as
  best-effort community capacity, not unlimited compute.
- Architecture: the public service has one API/control plane which dispatches
  jobs across independent volunteer worker machines. It is already distributed
  behind one endpoint; adding duplicate URLs does not create extra capacity.
- Chat API: POST /api/v2/generate/chat/async, then poll
  /api/v2/generate/chat/status/{id}; DELETE the same status path to cancel.
  The API accepts either one model or a list of up to five model names in a
  single request. The scheduler can send the job to any compatible online
  worker serving one of those models; the result identifies which model served
  it. This is a better way to broaden model/worker availability than pretending
  there are multiple independent public Horde servers. Image generation has
  its own async API.
- Request failures/limits: the API documents HTTP 429 for "Too Many Prompts",
  HTTP 503 when maintenance or chat admission is disabled, HTTP 404 for an
  unknown/unserved model, and HTTP 403 when no eligible worker exists. Chat
  requests are queued asynchronously; the API does not promise a worker will
  be available. Its chat request options include a fail-fast availability mode
  and an optional Kudos ceiling. The published docs do not state one universal
  numeric per-minute or monthly token quota for chat.
- Adult content: the official FAQ explicitly says NSFW text is allowed and that
  the Horde itself does not censor text generations. Individual volunteer
  workers may have their own censorship rules; this can reduce the available
  pool and increase wait time. The image NSFW flag is image-specific.
- Privacy: the official FAQ says prompts/results are held transiently by the
  Horde and warns that a technically modified volunteer worker can inspect or
  save prompts and outputs. The separate privacy policy says usage data may
  include IP addresses and image-generation prompts, with ordinary records
  anonymized after 365 days (moderation records can be treated differently).
  These statements describe different layers/data categories; do not assume
  every text request has zero retention. Treat every request as public. Do not
  send private Capri memory.
- Reliability: worker availability is volunteer-driven. Queue length, model
  availability, and latency vary. NSFW requests have a smaller eligible worker
  pool and can wait longer. The live status page should be checked before use.
- Multiple Horde instances: the project can be self-hosted, but each private
  Horde must maintain its own workers; separate Hordes do not share workers.
  That is not a free way to multiply public compute. Capri should target the
  single public Horde API unless Raven later supplies and approves an
  independently operated instance with its own worker capacity.
- Fit: best for optional public/unclassified adult-fiction generation, creative
  writing, and image generation. Not suitable for secrets, owner memory, or
  latency-critical always-on conversation.

### 2. Anarchys — free uncensored-model gateway

- Service: https://anarchysai.com/
- Documentation: https://anarchysai.com/docs
- API endpoint advertised by the service: https://api.anarchysai.com/v1
- Price: advertises free access, no card, no paid tier, best-effort shared hardware.
- Current catalogue observed during research: qwen3.8-free, gptoss,
  anarchys-32B, anarchys-35B. The catalogue and available slots change.
- Session model: one active session per account across the catalogue. The
  service advertises unlimited requests within a one-hour session, followed
  by a 30-minute cooldown for that model; other models cannot be used
  concurrently during the active session. Shared model slots can still be full.
- Explicit exclusion: do not select `gptoss` / GPT-OSS. It is an OpenAI-origin
  model family and violates Capri's provider-independence requirement. The
  gateway code now rejects common OpenAI model identifiers.
- Adult-content tolerance: the gateway says it has both censored and uncensored
  models, adds no prompt/output filter of its own, and forwards messages as
  submitted. The selected model's own alignment determines responses.
- Limits: one active model session per account at a time; a session lasts one
  hour, then that model has a 30-minute cooldown. Slots are shared across users.
  It is not a multi-model parallel pool for one account.
- Privacy: the gateway states it does not retain prompts or responses, but the
  upstream model host receives the request and applies its own terms. Do not
  send confidential content.
- Important uncertainty: no clearly discoverable formal Terms of Service or
  detailed privacy policy was located in the public material reviewed. The
  service's homepage/docs claims are not a substitute for legal terms.
- Fit: promising secondary model endpoint for public/unclassified adult fiction
  and experimentation, pending a direct policy/privacy review. Do not make it
  Capri's primary brain yet.

### Other free inference options checked

### OpenRouter free models

- Service: https://openrouter.ai/
- It offers a rotating catalogue of free model variants and a convenient
  multi-provider gateway. Its current published free-model limit is 20
  requests/minute and 50 requests/day; the 1,000/day allowance requires
  purchasing at least $10 of credits, which Capri will not do.
- Free-model providers can change, and each upstream model/provider has its
  own content rules and data handling. The free tier does not guarantee an
  uncensored model or a stable provider/model pairing.
- Verdict: useful for ordinary experimentation, but not a better fit than
  AI Horde for Capri's uncensored adult-fiction requirement and hard $0 rule.

### GroqCloud free tier

- Service: https://groq.com/
- Its free tier publishes rate limits, including Qwen 3.8 27B at 30 requests
  per minute, 1,000 per day, 8,000 tokens/minute and 200,000 tokens/day in
  the published table. Requests beyond free limits are rate-limited rather
  than charged while the account remains on Free; upgrading requires a
  payment method and starts metered billing.
- Its AUP prohibits illegal sexually explicit content, rather than stating a
  blanket ban on all lawful adult fiction. However, that does not guarantee
  that the hosted Qwen model will produce NSFW material; model alignment can
  still refuse. It is a fast general-model candidate, not a verified
  uncensored endpoint.
- More importantly, the current Groq Services Agreement says its Cloud
  Services are not for consumer use and restricts using the service to develop
  or improve offerings similar to or competitive with Groq's services.
  That makes it a poor legal/terms fit for Capri's personal assistant project.
- Verdict: do not integrate unless Groq clarifies in writing that Capri's
  intended personal use is permitted. It is not selected.

### Google AI Studio / Gemini API

- Google's Generative AI Prohibited Use Policy explicitly prohibits generating
  sexually explicit content, including pornography or content created for
  sexual gratification.
- Verdict: not suitable for Capri's adult-fiction requirement, regardless of
  its free quota.

## Not approved as permissive providers

### Logfare

- Free, no card, with published request limits and multiple models.
- However, its terms say all requests and responses are logged and used in
  internal evaluation datasets unless opted out; the docs expose a
  content_policy_violation response for moderation. Its catalogue also includes
  models from providers Raven has explicitly excluded.
- Not selected for Capri.

### FreeInference

- Free research inference with no card required.
- Its terms say prompts/responses may be logged and requests may be routed to
  third-party providers. The terms do not explicitly guarantee lawful adult
  NSFW output, and upstream model/provider policies can still apply.
- Not selected until explicit adult-content and data-handling assurances exist.

### Hugging Face ZeroGPU

- Free accounts have a daily GPU quota (currently documented as five minutes)
  and can host up to two ZeroGPU Spaces.
- Beyond the included quota, paid credits can be consumed. It is too constrained
  for Capri's persistent runtime and is not an always-on server.
- Not selected as a primary inference host.

### Google Colab

- Free GPU sessions are temporary and interactive.
- Google's current FAQ disallows persistent web-service hosting and says content
  generation through a web UI on managed free runtimes may be terminated.
- Not suitable for Capri's always-on server role.

### Chutes

- Decentralized GPU inference and confidential-compute options, but current
  public inference is metered per token and private deployments are billed per
  second. There is no free tier in the published pricing.
- Not selected under the $0 hard requirement, even though it offers interesting
  independent compute and privacy features.

### Trial-credit NSFW APIs

Services that advertise uncensored adult output but provide only a small
expiring trial credit before metered or prepaid billing do not meet the
free-only rule. They are excluded even when signup requires no card.

## Recommended multi-server arrangement

1. **Capri gateway/control plane** — the only service the S10 talks to. It keeps
   owner controls, task queues, identity, memory access policy, and audit state.
2. **Primary local/self-hosted model endpoint** — private data and ordinary
   conversations when suitable hardware becomes available. This is a target,
   not currently installed or validated.
3. **AI Horde** — optional community-distributed creative/NSFW text and image
   worker pool, with public/unclassified prompts only.
4. **Anarchys** — optional secondary uncensored model endpoint, also restricted
   to public/unclassified prompts until terms and privacy are verified.
5. **Independent specialist** — not yet selected. Do not add a third hosted
   provider merely to increase the count; require a genuinely free, explicit
   adult-content policy, clear privacy terms, and a useful distinct capability.

## Current owner decision (2026-11-03)

Raven has selected **AI Horde as Capri's sole remote inference provider for now,
until further notice**. Anarchys remains researched but is not selected,
configured, or eligible for automatic fallback. Do not add another hosted
provider unless Raven changes this decision.

AI Horde is the strongest verified match for free, explicitly permissive
adult-fiction inference. It is one distributed public service, not unlimited
compute: anonymous requests have lower priority and request limits; compatible
volunteer capacity and NSFW worker availability vary. No hosted service found
so far is simultaneously unrestricted, private, guaranteed available, and
unlimited at $0.

This selection is an architecture decision, not blanket permission to send
private conversation data. AI Horde receives only request content explicitly
classified and approved as public/unclassified. Private memory, identity,
credentials, health information, device observations, and owner-specific
context must never be forwarded. Keep model selection fail-closed until the
specific model identifiers have been checked for independent origin and
Raven-approved in the exact-model allowlist.

For Capri's eventual primary brain, a model served on hardware Raven controls
is the better long-term answer. That requires suitable hardware and is not
currently available on the damaged S10 or the weak loaner PC. Until then,
AI Horde is a reasonable optional creative endpoint, while Anarchys remains
an experimental second candidate after its terms are clarified.

The gateway must route by data classification. Private memory, identity,
credentials, health information, device observations, and owner-specific context
must stay local or on a server Raven controls. Remote NSFW endpoints receive only
the minimum fictional scene/context necessary for that request. Remote results
are untrusted text and cannot issue tools, access devices, or alter Capri.

## Integration status and remaining work

- AI Horde is now the owner-selected remote provider until further notice.
- The direct-HTTP adapter implements native async chat submit, status polling,
  cancellation, and read-only live text-model discovery.
- The authenticated gateway exposes `GET /v1/aihorde/models` for live model
  discovery and `POST /v1/aihorde/chat` for explicit public-context requests.
- The chat route requires `public_context_confirmed: true`, one to five exact
  model IDs in the owner-approved allowlist, and rejects extra fields (including
  a private-memory field). It waits up to ten minutes and cancels on timeout.
- The example configuration selects AI Horde and allowlists only its fixed host.
  The model allowlist remains blank, so generation intentionally fails closed
  until Raven reviews and approves exact model IDs.
- The Android app is not yet wired to either Horde route. Its existing generic
  chat route is blocked while AI Horde is selected, preventing silent fallback
  to the local model path.
- Anarchys remains unselected and is not an automatic fallback.
- Mocked adapter and gateway tests have been authored but not executed.
- Add Android-side explicit public-context confirmation, live model selection,
  queue/cancellation feedback, and a status panel before end-to-end use.
- Keep Capri-side request concurrency conservative; do not evade anonymous
  request limits by rotating identities, keys, or IP addresses.
- Never auto-fallback private context to a public volunteer worker.
- Do not store API keys in the Android app; keep credentials server-side.
- No AI Horde account, registered API key, live inference request, deployment,
  build, or phone install has been performed.

## Research sources

- OpenRouter free model catalogue and limits:
  https://openrouter.ai/collections/free-models/
- OpenRouter free plan pricing and rate limits:
  https://openrouter.ai/pricing
- Groq free-tier model limits:
  https://console.groq.com/docs/rate-limits
- Groq service agreement (consumer-use and competing-service restrictions):
  https://console.groq.com/docs/legal/services-agreement
- Groq acceptable-use policy:
  https://console.groq.com/docs/legal/ai-policy
- Groq inference data retention:
  https://console.groq.com/docs/your-data
- Google Generative AI prohibited-use policy:
  https://policies.google.com/terms/generative-ai/use-policy
- AI Horde FAQ (NSFW text policy, worker privacy, Kudos, private-Horde workers):
  https://github.com/Haidra-Org/AI-Horde/blob/main/FAQ.md
- AI Horde privacy policy (usage data, image-prompt handling, retention):
  https://aihorde.net/privacy/
- AI Horde quickstart (anonymous request limits and priority):
  https://github.com/Haidra-Org/AI-Horde/blob/main/index_stable.md
- AI Horde API Swagger (chat model lists, async queue, 429/503 responses):
  https://aihorde.net/api/swagger.json
- AI Horde terms:
  https://aihorde.net/terms/
- AI Horde status:
  https://aihorde.net/status/
- Anarchys homepage and current service claims:
  https://anarchysai.com/
- Anarchys model catalogue, routing, session limits, and privacy claims:
  https://anarchysai.com/docs
- Logfare terms and privacy caveats:
  https://logfare.ai/tos
- Logfare API docs and moderation error behavior:
  https://logfare.ai/docs
- FreeInference terms:
  https://freeinference.org/terms
- Hugging Face ZeroGPU quotas:
  https://huggingface.co/docs/hub/en/spaces-zerogpu
- Google Colab restrictions:
  https://research.google.com/colaboratory/faq.html
