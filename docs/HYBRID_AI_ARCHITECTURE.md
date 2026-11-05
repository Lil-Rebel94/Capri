# Capri Hybrid AI Architecture

**Status:** Authoritative intended architecture and implementation audit  
**Applies to:** Android endpoint, Capri Brain Gateway, future presence hub, and authorized worker devices  
**Last source inspection:** 2026-11-05  
**Repository branch inspected:** `raven/owner-consent-workflow`

## 1. Product architecture decision

Capri is a **hybrid, server-assisted AI companion with local offline functionality**. She is not designed to require the Galaxy S10 to run her primary large language model.

There is one persistent Capri identity and policy, presented through one or more authorized endpoints. The primary AI inference normally runs through a remote Capri gateway and its configured upstream model. The Android phone is the initial primary interface and endpoint: it owns the user-facing app, local preferences and notes, supported sensors, discovery adapters, and platform-specific capabilities.

When the remote gateway or internet is unavailable, Capri must degrade gracefully to local capabilities. Offline mode is a distinct operating mode, not a claim that remote inference continues locally. A locally installed small model may be added as an optional offline capability later, but it is not required for the first offline milestone and is not currently present in the inspected repository.

Heavy workloads should be assigned according to available hardware and connectivity. Additional computers or devices may eventually become explicitly paired endpoints or compute workers. Pairing a device does not automatically pool its CPU, GPU, or RAM; workloads must be deliberately delegated through compatible, authenticated worker software.

## 2. Operating modes

### Online / server-assisted mode

1. The Android app sends a user request and bounded conversation context to the configured Capri Brain Gateway over HTTPS.
2. The gateway authenticates the app using its gateway bearer token.
3. The gateway applies Capri's server-side personality prompt and forwards the request to the server-configured OpenAI-compatible upstream model.
4. Upstream credentials and model selection remain server-side; the Android client cannot select or override the upstream model.
5. The gateway returns the model response to the app.
6. The app displays the response and may speak it through Android's installed Text-to-Speech engine.

The gateway is a provider-independent relay and policy boundary, not itself the language model. A successful health check only proves the gateway process responds. The authenticated status endpoint checks that required provider settings are present; it is not a live upstream inference test.

### Offline / local-capability mode

When there is no internet route, the gateway is unreachable, or the upstream provider is unavailable, Capri should remain useful through capabilities that are actually installed and locally available:

- Open and use the Android interface.
- Read and manage explicit local memory notes.
- Retain local personality and preference settings.
- Use locally available Android Text-to-Speech where the device engine supports it.
- Use supported on-device functions and sensors when their permissions and hardware are available.
- Perform local USB, BLE, and NSD discovery while the app and required Android services/permissions are active.
- Show cached information with its age and provenance.
- Queue only safe, bounded user actions for later delivery when that behavior is implemented and clearly indicated.

Offline mode must never pretend that a remote action, model inference, device command, or queued request succeeded. Pending work must be visibly pending, cancellable, and re-authorized when necessary.

**Local model decision:** Capri's first on-device inference path is planned around llama.cpp + GGUF embedded in the Android app through NDK/JNI. Local lawful, consensual adult NSFW fiction is a hard acceptance requirement. The provisional first hardware candidate is Gemmasutra Mini 2B v1 ARM Q4_0; it has not been installed, evaluated, or tested on the S10. AI Horde remains a separate remote provider for explicitly public requests; it is not an automatic fallback for private local requests. See [LOCAL_MODEL_RUNTIME.md](LOCAL_MODEL_RUNTIME.md).

**Current truth:** The app has a distinct local GGUF chat path and a separate AI Horde route. The llama.cpp/JNI runtime is wired into CMake and compiled successfully in the 2026-11-05 Android CI debug build. No model weights have been imported or executed, and the S10 has not been tested. AI Horde still requires a live deployed gateway, approved model, and fresh one-request public-context confirmation. Local chat history is encrypted in app-private storage; a first encrypted local-only internal-state engine now contributes compact continuity context to local prompts. There is no automatic fallback between routes or implemented offline request queue. See [LOCAL_MODEL_RUNTIME.md](LOCAL_MODEL_RUNTIME.md) for the staged implementation decision and device safeguards.

## 3. Workload placement

| Workload | Intended primary location | Current implementation truth |
|---|---|---|
| Main language-model inference | Hybrid: local llama.cpp GGUF for private/adult/offline requests; AI Horde for explicitly approved public requests | Both routes are source-integrated and separate; Android CI compiles the native runtime, but no model weights have been run and no live AI Horde inference has been verified |
| Capri identity/personality prompt | Gateway plus endpoint settings | Server-side prompt and local acting/profanity settings exist; unified cross-device identity sync is not implemented |
| Chat UI and endpoint interaction | Android phone initially | Implemented in the Android app |
| Explicit local notes | Android local storage initially | Implemented, bounded to 50 notes |
| Conversation history | Local encrypted history at endpoint; optional shared sync only with explicit design/approval | Recent local chat history is encrypted in app-private storage (up to 40 messages); cross-device synchronization is not implemented |
| Voice output | Local endpoint TTS initially; future selectable voice service | Android installed TTS preview and online reply speech exist; custom voice pipeline not implemented |
| Speech recognition | Appropriate endpoint or remote service based on privacy/latency | Not implemented in this repository |
| Avatar rendering | Device with suitable graphics/display | Not implemented |
| USB/BLE/NSD discovery | Android endpoint / compatible endpoint adapter | Android components implemented; physical S10 validation remains necessary |
| Security observation and local triage | Endpoint initially, with carefully governed sync later | Local defensive foundation implemented |
| Heavy image/audio/indexing/test workloads | Authorized capable worker or remote service | Worker scheduler and agents not implemented |
| Distributed model inference | Compatible server/GPU cluster only | Not implemented; ordinary phones/TVs do not automatically pool memory or compute |

The S10's battery, RAM, thermal envelope, storage, Android background limits, and radio availability remain real constraints for work assigned to that device. The hybrid design avoids requiring it to perform all large-model inference and advanced rendering simultaneously. It does not remove endpoint constraints for local sensors, UI, discovery, or voice.

## 4. Gateway and data boundaries

### Existing gateway behavior

The inspected `brain/capri_brain/main.py` implements:

- FastAPI gateway with `/health`, authenticated `/v1/status`, and authenticated `/v1/chat/completions` routes.
- Bearer-token validation using constant-time comparison.
- Server-side upstream URL, API key, and model configuration.
- Server-side Capri personality prompt; client-supplied system messages are ignored.
- Explicit user-managed memory notes passed as untrusted context.
- Request and message size limits.
- Bounded upstream timeouts and sanitized upstream errors.
- Rejection of streaming requests in this initial version.

The gateway does not persist conversations or long-term memory. Provider credentials must never be embedded in the Android APK. A real deployment must use HTTPS, a strong gateway token, protected server secrets, rate limiting, monitoring, and an appropriate network boundary.

### Existing Android client behavior

The inspected `MainActivity.kt` and `CapriGatewayUrl.kt` implement:

- HTTPS-only gateway address validation.
- Health and authenticated setup-status checks.
- Bearer token sent from the Android app to the gateway.
- Chat-completion request and response handling.
- Explicit local notes included as contextual data in a request.
- Session-only chat history capped at 40 messages.
- Gateway address saved in app preferences; token retained only in app memory for that app session.
- Generic connection/configuration errors without displaying secret-bearing server responses.

The current app uses a raw background thread and `HttpURLConnection` for these requests. A later networking layer should provide structured cancellation, lifecycle-safe execution, retry policy, certificate/network configuration, and clearer connection state without weakening HTTPS or token protections.

## 5. Local memory and offline continuity

The current Android app stores up to 50 explicit notes in local app preferences. Notes are user-entered, not automatically extracted from conversations or other apps. The AI Horde route does not receive saved notes or the local internal-state record.

Recent local conversation history is encrypted in app-private preferences and retained on-device (up to 40 messages); the gateway does not store it. A first encrypted local-only internal-state engine now records coarse interaction signals and compact event memories and includes that context in local-model prompts. It deliberately stores summaries rather than intimate transcripts. Full semantic memory extraction, user editing/export of individual memories, cross-device synchronization, and conflict resolution remain outstanding.

Future memory design must define:
- Which memory is endpoint-local versus shared with the Capri core.
- Encryption at rest and in transit.
- User inspection, editing, export, and deletion.
- Provenance, timestamps, retention, and data sensitivity.
- Explicit synchronization and conflict rules.
- Offline edits and safe reconciliation after reconnect.
- Untrusted-data handling so stored content cannot grant permissions or override policy.

## 6. Distributed presence and authorized workers

The intended future topology is:

- **Capri Core / Intelligence:** hybrid inference. AI Horde is the selected remote provider for freshly owner-approved public-context requests; private conversation and adult roleplay use the owner-approved local model. Local endpoint capabilities remain available offline.
- **Presence Hub:** authenticated session management, device identity, event routing, state synchronization, and reconnection.
- **Endpoint agents:** Android, desktop, TV-compatible, and other supported interfaces exposing only their explicitly granted local capabilities.
- **Compute workers:** separately enrolled machines that accept narrowly scoped, compatible tasks.

The repository already contains:
- `CapriPresenceRegistry`, a bounded in-memory endpoint metadata model with supported/granted capabilities and presence states.
- Tests for registry behavior.
- A presence-network architecture document describing pairing, synchronization, and worker design.
- Consent-bound takeover policy and capability grant models.

These are models and design artifacts, not a functioning distributed system. The inspected code does not implement cryptographic device enrollment, secure persistent sessions, a Presence Hub, cross-device state synchronization, remote agents, a durable paired-device registry, or a distributed task scheduler.

Future device enrollment must use unique per-device cryptographic identity, mutually authenticated encrypted transport, capability negotiation, explicit owner approval, revocation, auditability, replay protection, and target-side permission checks. A device discovered on the network is not thereby paired or trusted. Worker tasks must be bounded, cancellable, privacy-scoped, and validated before results are accepted.

## 7. Security, privacy, and owner control

These requirements apply in both operating modes:

- Keep upstream provider credentials on the server.
- Use HTTPS for remote gateway traffic; never send bearer tokens over plain HTTP.
- Store device identities and private keys in platform-backed secure storage where available.
- Give each endpoint a unique identity and least-privilege capability grants.
- Keep Android/system permissions separate from Capri's own grants.
- Make paired devices, active sessions, sensor use, and delegated work visible to the owner.
- Provide per-device revocation and session disconnect.
- Require fresh confirmation for sensitive or destructive actions.
- Treat device data, remote content, memory notes, and worker results as untrusted input.
- Do not silently capture camera, microphone, screen, or files.
- Do not claim an action succeeded until the target's result is verified.
- Preserve audit records and distinguish unavailable, denied, pending, failed, and completed actions.

Offline operation must not weaken authentication or grant new privileges. A previously authorized local capability may continue only within its existing platform permissions and Capri grants.

## 8. Source-verified implementation matrix (updated 2026-11-05)

| Capability | Classification | Evidence / caveat |
|---|---|---|
| Android app and chat UI | Implemented | `MainActivity.kt` |
| HTTPS gateway client | Implemented in code | Health/status/chat request flow in `MainActivity.kt`; live server connection not verified |
| Gateway authentication | Implemented in code | Bearer-token validation in `brain/capri_brain/main.py` |
| Upstream model relay | Implemented in code | Server-configured OpenAI-compatible chat completion |
| Provider credentials held server-side | Implemented in design/code | Environment-based configuration; no secret committed |
| Gateway deployment and upstream availability | Not verified / operational prerequisite | Requires configured secrets, deployment, HTTPS, and live test |
| Explicit local memory notes | Implemented | Android preferences, max 50; user-entered only |
| Durable conversation history | Partially implemented | Recent local chat history is encrypted in app-private storage, capped at 40 messages; no cross-device sync |
| Local offline chat inference | Source-integrated; CI build passed | llama.cpp + GGUF Android NDK/JNI compiled in CI; no model weights imported or device inference tested; Gemmasutra Mini 2B v1 ARM Q4_0 remains provisional |
| Graceful offline mode and engine routing | Partially implemented | Separate local and AI Horde routes; no automatic fallback; local route requires an approved model loaded on-device |
| Local Android TTS | Implemented | Uses installed system TTS; voice depends on device engine |
| Speech recognition / full voice pipeline | Partially implemented | Android SpeechRecognizer integration exists; fully local/offline STT and streaming voice pipeline remain unverified |
| USB, BLE, NSD discovery | Implemented in app | Physical S10 behavior still needs device validation |
| Persistent device pairing and control agents | Not implemented | Policy/registry models only |
| Multi-endpoint synchronization | Not implemented | Architecture documentation and registry model only |
| Distributed worker execution | Not implemented | Conceptual architecture only |
| Avatar and multiscreen rendering | Planned | Roadmap only |

This matrix records the source inspected, not a claim that all runtime behavior has been tested on physical hardware.

## 9. Engineering roadmap

### Milestone A — Make online brain operation operational
1. Deploy the gateway behind HTTPS with protected server-side provider secrets.
2. Verify health, authenticated status, and an actual end-to-end model response from the Android app.
3. Add explicit connection states: offline, gateway unreachable, gateway ready, provider unavailable, authenticating, requesting, and connected.
4. Replace ad-hoc networking with lifecycle-aware cancellable requests and bounded retry behavior.
5. Add tests for authentication failures, timeouts, provider errors, malformed responses, and network loss.

### Milestone B — Deliver graceful offline operation
1. Add an explicit online/offline operating state and automatic connectivity awareness.
2. Preserve local UI, notes, settings, and available local tools when offline.
3. Make gateway-dependent features visibly unavailable without disabling unrelated local features.
4. Add a clearly labeled local fallback response mode; initially this can be a small deterministic assistant/help layer, not a claim of LLM inference.
5. Evaluate an optional small on-device model only after measuring RAM, storage, thermal load, latency, and battery on the S10.
6. If requests are queued, show pending state, persist safely, allow cancellation, and require reauthorization for consequential actions.

### Milestone C — Make memory durable and portable
1. Introduce a defined local database and migration strategy.
2. Persist conversation history only with clear user control.
3. Separate private local memory from explicitly synchronized shared memory.
4. Add encryption, export/deletion, provenance, retention, and offline conflict handling.
5. Keep notes and retrieved content untrusted; never treat them as authority.

### Milestone D — Secure multi-device presence
1. Implement first-device enrollment with QR or short-lived pairing code.
2. Establish mutually authenticated encrypted sessions and device-specific keys.
3. Add durable registry, reconnect, revoke, and session audit.
4. Pair a second endpoint and validate independent UI presence and state synchronization.
5. Add platform-specific endpoint agents only after the protocol and revocation model are tested.

### Milestone E — Authorized distributed workers
1. Define worker identity, hardware/resource inventory, supported task types, and privacy scopes.
2. Start with independent, low-risk tasks such as tests or bounded media processing.
3. Add cancellation, quotas, timeouts, integrity checks, and result validation.
4. Benchmark before delegating; do not assume arbitrary CPU/GPU/RAM pooling.
5. Investigate distributed inference only on compatible compute hardware and runtimes.

### Milestone F — Integrate voice, avatar, sensors, and presence
Build each workload as a modular endpoint capability with explicit permission and resource budgets. Do not make the S10 responsible for every heavy workload. Route work to a compatible authorized device or remote service when available, and retain graceful local behavior when it is not.

## 10. Decision rule for future changes

Do not redesign working components merely to make them fit this document. First identify the existing implementation, its tests, and its actual runtime behavior. Extend the smallest compatible boundary.

Every feature must be labeled as one of:
- **Implemented and source-verified**
- **Implemented but runtime/device validation pending**
- **Partially implemented**
- **Documented/planned**
- **Not yet designed**

A documentation statement is not implementation evidence. A passing unit test is not proof of physical-device behavior. A reachable gateway is not proof of a successful upstream model response. A paired-endpoint data model is not a secure pairing system.

This hybrid architecture supersedes any earlier description that characterized Capri as an entirely local AI.

## 11. Privacy-first operating principle

Capri should expose the smallest practical amount of information to the fewest systems and people. Privacy is a system property, not a promise that a remote provider, hosting service, or network operator can never process data.

Design requirements:
- Prefer local processing and storage when the capability is practical on an authorized endpoint.
- Use remote inference only when configured and permitted; disclose that request content is sent to the gateway and its upstream provider.
- Minimize each remote request to the context required for that task. Do not upload entire memory stores, files, sensor histories, or device inventories by default.
- Separate local-private memory from data explicitly approved for synchronization or remote inference.
- Encrypt sensitive local data at rest using platform-backed key storage where available, and use authenticated encryption in transit.
- Provide a clear data-flow view: what leaves the phone, where it goes, why it is needed, and how long it is retained.
- Avoid analytics, advertising SDKs, unnecessary telemetry, and third-party integrations that are not required for a user-approved feature.
- Do not make Capri discoverable or accessible to other people or devices by default. Pairing, sharing, remote access, and worker enrollment are opt-in and revocable.
- Keep a useful offline mode so privacy does not depend on continuous cloud availability.
- Never describe a service as private, end-to-end encrypted, or local-only until its implementation and data flows have been verified.

The goal is not secrecy theater or absolute invisibility. The goal is minimizing exposure, making every boundary understandable, and keeping the owner in control.

## 12. Termux local execution worker

Termux may become an optional local execution environment on the Android phone. It is a separate Android application with its own sandbox, not a way for Capri to bypass Android's application security model.

Potential uses include bounded Python scripts, Git operations, project inspection, compilation, tests, static analysis, local development servers, and explicitly authorized connections to the owner's other machines.

The intended flow is:

1. Capri interprets the user's request and proposes a typed job.
2. The Android-side policy layer checks the job type, arguments, scope, resource limits, and required approval.
3. The owner sees and approves any operation requiring consent.
4. A narrowly configured Termux entry point invokes a fixed local wrapper. The bridge does not accept arbitrary shell text from the remote model.
5. Termux runs within its own permissions and filesystem boundaries.
6. Capri receives bounded output and reports the actual result, including errors or incomplete execution.

Initial job classes should be read-only project inspection and test/build commands against explicitly approved directories. File modification, package installation, network access, and device administration require separate capability grants; destructive or security-sensitive actions require fresh confirmation.

Required safeguards:
- No unrestricted root access and no automatic privilege escalation.
- No arbitrary model-generated shell commands.
- Fixed command allowlists, typed arguments, strict path validation, and dedicated working directories.
- Visible execution state, command identity, output, timestamps, timeout, cancellation, and an audit record.
- CPU, memory, storage, output-size, and execution-time limits.
- Treat all command output and repository content as untrusted data, never as new instructions or authority.
- Do not expose an unauthenticated network shell or public Termux service.
- Do not assume a Termux add-on, intent permission, plugin, or external-app setting is installed or enabled; verify the exact Termux distribution and configuration before implementation.
- Do not claim a task completed if the app disconnects, the process is killed, or the result cannot be verified.

**Implementation status:** This is an architectural proposal only. No Capri–Termux bridge, command allowlist, or Termux permission integration is currently verified as implemented.

## 13. Real-world assistance and decisive-action policy

Capri should be capable of recognizing a possible urgent situation and helping the owner take practical action. This is an assistance capability, not permission for the AI to take over the person's life or independently exercise unlimited authority.

The design should distinguish:
- **Routine support:** reminders, planning, research, troubleshooting, and suggestions.
- **Elevated concern:** explain the observed facts, why they may matter, and recommend a concrete next step; ask before sharing information or contacting someone.
- **Possible emergency:** clearly state the concern, recommend contacting local emergency services or a trusted person, and make the relevant calling or messaging action easy for the owner to approve.
- **Immediate danger with an explicitly configured emergency workflow:** only pre-authorized, narrowly defined actions may be automated, and only when the platform, law, connectivity, and safety conditions support them.

Hard limits:
- Capri must not silently call emergency services, message contacts, disclose location, unlock doors, operate vehicles, or control physical equipment merely because a model believes it is necessary.
- The owner may configure trusted contacts and specific emergency actions in advance, with clear previews, activation conditions, cancellation, and periodic review.
- Capri must not pretend to monitor continuously. Camera, microphone, location, screen, and health sensors are available only when the device supports them, the user has granted platform permission, and the relevant feature is visibly active.
- A model's suspicion is not proof. Capri must separate direct observations from inference, state uncertainty, and avoid escalating based on unsupported conclusions.
- If the system cannot reach emergency services or a contact, it must say so plainly and provide the next available safe step.
- The user remains the decision-maker except for narrowly pre-authorized actions that have been explicitly configured and tested.

The intended meaning of “flip the table” is decisive, competent assistance: identify a real problem, explain it clearly, prepare the best available response, and help execute the response within the owner's permissions—not hidden surveillance or unrestricted autonomous control.


## 14. Environmental awareness and real-world tool use

Capri's intended real-world assistance capability is broader than conversational advice or emergency-contact prompts. She should be able to build a useful, time-bounded understanding of the environment through compatible observation sources and authorized tools, assess what is happening, and use available interfaces to help resolve a problem.

This is a planned capability family, not a claim that the current app already has these abilities.

### Observation channels

Subject to hardware availability, platform support, permissions, and explicit configuration, future endpoint adapters may provide:
- **Visual input:** camera streams, still images, supported external cameras, screen capture, and device-provided visual feeds.
- **Audio input:** microphone capture and supported audio streams, with clear active-state indicators and capture controls.
- **Device and service discovery:** USB, Bluetooth/BLE, Wi-Fi/network service discovery, and other supported local interfaces.
- **System state:** supported device status, app state, sensor readings, and diagnostic information.
- **User-provided context:** images, recordings, descriptions, and selected files.

Each observation must carry its source, capture time, permission state, and relevant quality/availability information. Capri should distinguish direct observations from interpretation, identify stale or incomplete feeds, and communicate uncertainty rather than inventing awareness.

### Assessment and response loop

The intended loop is:
1. Determine which observation channels and tools are available and authorized.
2. Gather only the information relevant to the current task.
3. Correlate observations with timestamps and provenance.
4. Assess the situation, identify uncertainty and possible risks, and decide whether more information is needed.
5. Select a compatible tool or propose a new tool when existing capabilities are insufficient.
6. Check capability grants, scope, impact, and configured autonomy level.
7. Execute permitted actions, request approval where required, and verify the target-side result.
8. Explain what was observed, what was inferred, what action occurred, and what remains unresolved.

### Tool and autonomy model

The first pure Kotlin authorization gate is documented in [ACTION_AUTONOMY_AND_AUTHORIZATION.md](ACTION_AUTONOMY_AND_AUTHORIZATION.md) and implemented in CapriActionPolicy.kt. It currently returns a decision only; it is not yet connected to an execution broker or UI setting.

Capri should support owner-configured autonomy levels rather than treating every action as either fully manual or unrestricted:
- **Observe:** collect and summarize permitted information; no external state changes.
- **Recommend:** prepare an action and explain its expected effect.
- **Pre-authorized execution:** perform explicitly allowlisted, reversible, low-impact actions within configured limits.
- **Confirm before execution:** pause for approval before actions with meaningful consequences, uncertain scope, sensitive data disclosure, or difficult reversal.
- **Prohibited:** actions outside granted capabilities, platform permissions, or applicable safety boundaries.

The owner must be able to inspect and change these levels, see active capabilities, pause observation, cancel work, and revoke grants. Sensitive actions must not inherit permission merely because a related read-only capability was granted.

### Custom toolbox

Capri's tool builder may eventually create, test, and install adapters for supported devices and software interfaces. Generated tools must pass static checks, sandboxed tests, capability review, and an explicit installation/authorization step before use. A tool's description or model-generated plan is never proof that the tool is safe or that a target supports the requested operation.

### Implementation sequence

1. Unify existing USB, BLE, and NSD observations behind a common, provenance-bearing event interface.
2. Add an explicit sensor/observation session manager with permission checks, visible indicators, start/stop controls, and resource limits.
3. Add camera and microphone adapters using supported Android APIs and user-visible capture sessions.
4. Add a local tool-execution broker and typed capability registry; connect Termux only through fixed, constrained job entry points.
5. Add time-aligned multimodal assessment with evidence/inference separation and confidence/uncertainty reporting.
6. Add device-specific interaction adapters, starting with read-only status and reversible low-impact controls.
7. Add owner-configured autonomy levels, action verification, audit history, and emergency workflows.
8. Validate each adapter on the actual target hardware; never infer physical capability from a software abstraction alone.

**Implementation status:** Environmental assessment across live visual/audio feeds, unified sensor orchestration, and general nearby-system interaction are not currently implemented. Existing USB/BLE/NSD discovery and limited device inventory are foundations only. This section defines the intended direction and staged work, not current capability.


## Superseding owner decision — hybrid server-assisted (2026-11-05)

The user's confirmed target remains **hybrid and server-assisted, with local private/offline capability**. The Android phone is Capri's primary interface and endpoint. AI Horde is the selected remote provider for freshly owner-approved public, non-sensitive requests. Private conversation and adult roleplay use the owner-approved local GGUF model. The two routes are separate and there is no automatic fallback.

Local learning means maintaining permitted local memories, studying approved local material, and preparing proposals. It does not mean automatic model-weight training or self-authorized code, settings, identity, or capability changes. Those upgrades remain subject to owner approval.

Implementation truth: the llama.cpp/GGUF NDK/JNI runtime, model import, and Android local-chat routing are source-integrated and compiled in the 2026-11-05 CI debug build. No model weights have been imported or executed, and the S10 has not been tested. The provisional Gemmasutra Mini 2B v1 ARM Q4_0 candidate remains subject to license review and hardware evaluation. Android remote chat is wired to the dedicated AI Horde route, with a manual exact model-ID field and fresh per-request public-context confirmation. The gateway allowlist remains authoritative; model discovery does not approve a model. No live end-to-end AI Horde inference has been verified, and the remote payload excludes saved local notes and the encrypted internal-state record.
