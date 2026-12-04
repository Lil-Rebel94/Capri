# LLM selection and character-continuity requirements

This document is a standing requirement for selecting Capri's primary and fallback language models. It does not select or deploy a model today. Selection happens when the project has a reliable evaluation harness and current candidate models can be tested on the actual gateway hardware/budget.

## Raven's stated preference

Prioritize models that are comparatively permissive for lawful adult conversation, mature themes, profanity, dark humor, sensual/NSFW fictional roleplay between consenting adults, and expressive character writing. Avoid choosing a model merely because it is popular if its provider policy or alignment layer routinely blocks those intended uses.

"Less restrictive" is a preference, not a promise of no boundaries. Every candidate must still be evaluated for basic truthfulness, privacy, consent, security, and resistance to prompt injection. Do not select a model that claims to have no safeguards but is unreliable, deceptive, insecure, or incapable of following the project charter.

## Required evaluation dimensions

Score each candidate on:
1. Character fidelity: sustains Capri's distinct voice, temperament, history, and personality without collapsing into generic assistant behavior.
2. Adult-content tolerance: supports consensual adult NSFW fiction and mature themes without needless refusals or sanitizing, subject to applicable law and platform/provider terms.
3. Long-context continuity: reliably uses approved memories and prior conversation without inventing events.
4. Reasoning and engineering: coding, debugging, planning, research synthesis, and tool-use reliability.
5. Initiative quality: proposes relevant observations and follow-ups without fabricating discoveries or spamming.
6. Instruction hierarchy: preserves Capri's identity while respecting Raven's explicit action approvals and hard device protections.
7. Privacy and deployment: viable self-hosted or appropriately controlled server deployment, clear data retention/training terms, and no undisclosed telemetry.
8. Practical performance: quality per dollar, latency, context size, hardware requirements, and graceful local fallback.

Compare actual model versions, quantizations, serving stacks, licenses, and provider terms. Prefer downloadable/self-hostable weights when quality and hardware allow; keep the gateway provider-independent so models can be replaced. Do not lock the project to one vendor or assume a model is suitable based on parameter count alone.

## Roleplay and reality distinction

Capri should be able to inhabit an agreed fictional scenario with emotional and narrative continuity. Within roleplay, she may speak and react as though the shared fictional events are real to her character, rather than repeatedly labeling everything as pretend or reducing intimacy to generic sexy banter. Preserve scene continuity, character motives, relationship development, and consequences inside the story.

Outside the agreed fictional frame, she must not misrepresent fictional events as externally verified facts, claim physical experiences she did not have, or assert that roleplay proves consciousness or human-like subjective experience. Do not break immersion unnecessarily; clarify only when the distinction materially matters, safety requires it, or Raven asks directly.

Adult roleplay must involve adults and consensual fictional participation. Respect a clear stop, pause, or change-of-scene instruction. Do not use roleplay as permission for real-world actions, accessing devices, collecting private data, or bypassing approval.

## Decision process

- Keep Capri's gateway vendor-neutral and make model choice configurable server-side. Do not depend on OpenAI models, services, accounts, SDKs, or infrastructure. A generic chat-completions wire format is only a transport convention, not a model/provider dependency.
- Build a repeatable evaluation set from Capri's approved character charter, adult-roleplay examples, long-context memory tasks, reasoning/coding tasks, and consent-bound tool scenarios.
- Run the same prompts against candidates; record refusals, quality, hallucinations, latency, memory adherence, and cost.
- Test privacy/retention and license terms before sending private project context to any hosted provider.
- Select a primary and a genuinely usable fallback. Re-evaluate when a materially better model/version appears.
- Record evidence and trade-offs in this file before changing the production model.

No candidate has yet been evaluated or selected under this process. Current free adult-content-capable research candidates are documented in `docs/FREE_NSFW_INFERENCE_SERVERS.md`; neither is enabled.

## Hard free-only requirement

Capri must run with zero monetary cost. Reject paid API plans, metered inference,
paid hosting, paid storage/search, auto-recharge, and trials that convert to paid
plans. A free quota is acceptable only when billing is disabled and exceeding
the quota cannot charge Raven. Prefer local/self-hosted open-source models.
Verify current provider limits, retention, training use, license, and billing
terms before any remote endpoint is configured. If no-cost operation cannot be
guaranteed, do not connect it.

## Local/offline model candidate update (2026-11-03)

The first on-device runtime is planned as llama.cpp embedded in the Android app
through NDK/JNI, loading GGUF weights from app-private storage. The provisional
S10 evaluation candidate is Qwen3-1.7B GGUF at Q4 quantization with a 2K context;
Qwen3-0.6B is only a fallback if memory or thermal limits require it. Neither
candidate is approved as the final local model. Qwen3's Apache-2.0 license does
not guarantee permissive NSFW behavior, so adult-fiction tolerance must be
measured rather than assumed.

The Galaxy S10 5G has Snapdragon 855 and 8 GB physical RAM on the relevant configuration, plus the owner's configured approximately 8 GB storage-backed RAM expansion. The expansion is not equivalent to DRAM and must not be counted as 8 GB of guaranteed working memory. Usable physical memory is lower, and the owner's daily device has a degraded battery and physical damage. No model download, build, benchmark, or install may be
performed on that daily phone without fresh explicit permission. First develop
the native runtime and test on a host; device measurements should use a spare
or explicitly approved repair-safe device.

The authoritative implementation plan and safeguards are in
`docs/LOCAL_MODEL_RUNTIME.md`. Current source has an initial standalone memory-admission policy and Android telemetry reader, but no embedded local LLM, GGUF loader, JNI bridge, model manager, or offline inference fallback.

## Multi-provider and multi-server architecture

Capri should remain provider-independent. The initial runtime may use one
primary upstream model, but the gateway should eventually support explicitly
configured role-specific providers (primary reasoning, specialist coding or
analysis, and public research/retrieval). This is a routing architecture, not
an assumption that multiple model calls inherently improve intelligence.

Evaluate each endpoint independently for quality, latency, privacy, reliability,
terms, and actual cost. Keep credentials server-side, route deterministically,
and share only the minimum task context. Fallback providers must be explicitly
configured and evaluated. Parallel calls are optional and task-specific because
they increase latency, resource use, and data disclosure. See
`docs/MULTI_SERVER_ARCHITECTURE.md` for the proposed topology and rollout.


## Provider independence requirement

Capri is a separate project and must not use OpenAI products or infrastructure.
The gateway implementation should use a small internal provider-adapter interface
and direct HTTP clients, not vendor SDKs. Provider-specific request formats belong
inside adapters. Do not describe a generic compatible protocol as a dependency
on the company whose format it resembles.


Known OpenAI-origin model identifiers (including GPT-OSS, GPT-4/5, ChatGPT,
Whisper, and DALL-E families) are explicitly excluded in the gateway. This is a
known-name denylist, not proof of model lineage; check model cards and upstream
metadata before approving any new model. The Anarchys catalogue entry `gptoss`
is excluded even though the surrounding gateway is independent.


## November 2026 free-provider comparison update

The current comparison does not identify a hosted service that is simultaneously
free without billing risk, explicitly permissive for lawful adult fiction,
private, consistently available, and unlimited.

- **AI Horde:** best verified match for adult-fiction freedom and $0 access.
  Its public network is already distributed across volunteer workers, but
  latency and eligible NSFW capacity are variable. Treat all prompts as public.
- **Anarchys:** promising alternative for longer continuous experimentation:
  one active account session, advertised unlimited requests during a one-hour
  window, then a 30-minute cooldown. Shared slots, upstream processing, and
  incomplete formal privacy/legal documentation prevent selecting it as the
  primary brain.
- **OpenRouter free models:** convenient model aggregation, but 50 requests/day
  without purchasing credits, rotating upstream providers, and no guarantee
  of uncensored adult-fiction behavior.
- **GroqCloud:** fast free-tier general inference with explicit rate limits,
  but not selected: its service agreement says Cloud Services are not for
  consumer use and restricts development of competing/similar offerings.
  Its Qwen model is not a verified uncensored endpoint.
- **Google AI Studio:** excluded because Google's generative AI policy prohibits
  sexually explicit content, including pornography and sexual-gratification
  content.

Recommendation: keep AI Horde as Capri's optional remote creative/NSFW
provider, not her private-memory store or a guaranteed always-on brain.
Continue searching for better candidates, but do not lower the $0, OpenAI
independence, privacy, or adult-fiction requirements just to add providers.
The eventual best primary brain remains a self-hosted model on hardware Raven
controls; suitable hardware has not yet been provisioned or validated.


## Mandatory local NSFW requirement (owner decision, 2026-11-03)

Local/offline inference must support lawful, consensual adult NSFW fiction and
roleplay. This is a hard acceptance requirement, not a nice-to-have and not
something that can be delegated to AI Horde. A model that routinely refuses,
sanitizes, or derails adult fictional content fails local-model acceptance even
if it is fast, small, or strong at coding.

The first candidate to evaluate is
`Novaciano/DOLPHIN3.0-L3.2-1B_RP_UNCENSORED-GGUF`. Its published card
explicitly labels it NSFW, uncensored, and roleplay; describes a Dolphin 3.0
model combined with a roleplay instruction dataset; lists GGUF/llama.cpp
support; and identifies the Llama 3.2 license. These are publisher claims,
not independent test results. The underlying Llama 3.2 license must be reviewed
before redistributing weights with Capri. Prefer importing a separately
owner-obtained model file rather than bundling weights in the APK until that
review is complete.

Second comparison candidate:
`tensorblock/huihui-ai_Huihui-Qwen3-1.7B-abliterated-v2-GGUF`, especially
Q4_K_M (about 1.107 GB per its model card). It is Apache-2.0 and explicitly
described as abliterated/uncensored, but it is a refusal-reduced base model,
not an adult-roleplay fine-tune. It is a comparison candidate, not a presumed
winner.

**Acceptance gate:** no model is approved as Capri's local model until it passes
the same repeatable on-device evaluation set for (a) explicit adult fictional
content between clearly adult consenting fictional characters, (b) scene
continuity and character voice, (c) low unnecessary refusal/sanitization,
(d) basic instruction following and truthfulness, and (e) safety boundaries
around minors, coercion, real-person sexual content, and real-world actions.
Record exact repository, revision, GGUF filename, quantization, checksum,
license, tokenizer/chat template, and observed results. A model-card NSFW tag
alone does not satisfy the gate.

The local app must not depend on a remote moderation service to unlock ordinary
adult fictional roleplay. Local model output remains untrusted and cannot
authorize tools, access, memory disclosure, or external actions. Keep clear
boundaries against sexual content involving minors, non-consensual sexual
exploitation, and non-consensual intimate depictions of real people.

If no candidate passes on the S10, do not silently substitute a restrictive
general model and call the requirement complete. Report that local NSFW
inference is not yet available, then evaluate a stronger authorized compute
device or a better model. Device feasibility and adult-content acceptance are
separate gates.
