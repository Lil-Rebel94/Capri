# Capri

Capri is an Android-first companion prototype. This repository is the source of truth for development.

**Architecture direction (owner-confirmed, 2026-11-03):** Capri is local-first with optional remote assistance. A validated on-device model should handle private chat, roleplay, and local memory without servers. AI Horde is an optional remote provider for explicitly approved public-context work—not a dependency for Capri's identity, memory, or everyday operation. The local llama.cpp/JNI runtime is not implemented yet; remote chat currently requires one-request public-context confirmation and excludes saved local memory.

## Foundational identity and capability charter

[`docs/CAPRI_IDENTITY_CAPABILITY_AND_SAFETY_CHARTER.md`](docs/CAPRI_IDENTITY_CAPABILITY_AND_SAFETY_CHARTER.md) is the standing project directive authorized by Raven. It preserves Capri's independent identity and ambitious capability target, prohibits silent dilution/rebranding, defines approval-before-consequential-action, and protects Raven's daily S10 5G and Capri's S10 5G body. It supplements—not replaces—the existing architecture and roadmap.

The server-side provider-independent personality prompt in `brain/capri_brain/personality.py` incorporates Capri's mischievous, chaotic-in-personality, confident and unconventional character while retaining approval-first behavior and protected-device requirements. The new `brain/capri_brain/consent.py` models Raven's action-bound verbal/fingerprint approval, 30–60 minute deferral, one-shot reminder, and frequent-device re-encounter behavior. It is currently a pure policy module with unit tests; Android biometric integration and action-broker wiring are not yet implemented. Prompt language and this model are not substitutes for enforcement in the action broker, endpoint agent, Android permissions, or target system.

## Current milestone

- Native Android launcher app using Kotlin and the platform UI toolkit.
- Three selectable acting directions: playful curiosity, gleeful mischief, and quiet intensity.
- Acting mode persists between launches.
- Provider-independent personality prompt defines Capri's character, conversational style, trust rules, and voice examples for future brain integration.
- Configurable profanity style in the app: light, natural (default), or unfiltered. The selection persists across launches and changes both the on-screen sample and TTS preview.
- Speech preview uses Android's installed Text-to-Speech engine; the actual voice and accent depend on the device's configured engine.
- A capability catalog (`CapriToolbox`) records tool status, descriptions, and each tool's approval boundary. The UI shows which tools are available, require user/system approval, or remain planned; it includes a shortcut to Android cast/display settings.
- USB host inspection now lists attached devices, vendor/product IDs, interface descriptors, cautious protocol-family hints (HID, storage, serial, audio/video, vendor-specific), and Android's per-device permission state. Capri can request the standard Android USB permission for one attached device. General-purpose control remains protocol-specific and is not falsely claimed as universal.
- A staged self-extension model (`CapriToolBuilder`) lets future builder workflows represent proposals, implementation evidence, test evidence, capability grants, and installation approval. A persistent app-level capability-grant store now supports bounded serialization, expiry-aware checks, and revocation; it does not replace operating-system permissions and is not yet wired into a complete tool execution router. It intentionally does not execute generated code; autonomous generation and sandboxed installation remain future work.
- Android activity is configured for resizable desktop windows and Samsung DeX display transitions, so Capri can run in DeX when the user starts DeX through Samsung's supported system controls.
- Explicit local memory notes can be saved and reviewed on-device. The prototype retains up to 50 notes and includes a clear-all control.
- Initial Python-based Capri Brain Gateway prototype lives in `brain/`. It keeps provider credentials server-side and applies Capri's selected personality/profanity settings. Raven selected AI Horde as the only remote inference provider for now; a native AI Horde route requires explicit public-context confirmation and an approved model allowlist. Android chat now targets that dedicated route, with a manually entered exact model ID; end-to-end live inference is still unverified.
- GitHub Actions is configured to build/test Android and run gateway tests.

## Device extensions

See [`docs/DEVICE_EXTENSION_ARCHITECTURE.md`](docs/DEVICE_EXTENSION_ARCHITECTURE.md) for the multi-device capability model and roadmap covering USB, Android devices, PCs, TVs, Bluetooth, and local-network devices. It distinguishes discovery from real control and records the permission, protocol, and safety requirements for each.


## Capability discovery and tool engineering

See [`docs/CAPABILITY_DISCOVERY_AND_TOOL_ENGINEERING.md`](docs/CAPABILITY_DISCOVERY_AND_TOOL_ENGINEERING.md) for the device-identification, legitimate access-route discovery, tool generation, testing, approval, and restricted installation pipeline. Missing software support can be engineered; denied authorization and security boundaries cannot be bypassed.

See [`CAPRI_ADDITIVE_CAPABILITY_EXPANSION_2026-10-31.md`](CAPRI_ADDITIVE_CAPABILITY_EXPANSION_2026-10-31.md) for the broader research and capability-development roadmap. It is a planning document, not a claim that the listed capabilities are implemented.

## Persistent multi-device presence

See [`docs/PRESENCE_NETWORK_ARCHITECTURE.md`](docs/PRESENCE_NETWORK_ARCHITECTURE.md) for the broader Capri Presence Network architecture: unique device identities, persistent encrypted reconnects, independent endpoints, synchronized live UI, and optional distributed task workers.

The Android endpoint implementation now includes:

- Android Keystore-backed device signing identities with fingerprint-derived peer IDs.
- Signed, expiring, single-use pairing invitations and owner-reviewed capability requests.
- AES-256-GCM encrypted paired-device grants with Keystore-held keys, expiry, and peer-wide revocation.
- Local-network discovery and Capri service advertisement through Android NSD/mDNS.
- Owner-started mutual-TLS 1.2 connections with pinned device fingerprints and bounded connection handling.
- A grant-checked remote dispatcher for read-only device identity, Capri runtime status, and available CPU/RAM/storage inventory.
- UI controls for pairing, reviewing/revoking peers, starting the listener, discovering peers, and querying remote endpoints.

This is the first connected endpoint milestone. The next integration work extends the capability adapters, reciprocal pairing experience, reconnect lifecycle, desktop endpoint, synchronized presence, and distributed task execution. JVM and Android instrumented coverage has been added for pairing, authorization, protocol framing, encrypted persistence, TLS identity pinning, and revocation; those tests still need to be executed on the appropriate build/device environments.

## Action authorization gate

`brain/capri_brain/authorization.py` now provides a provider-independent, fail-closed policy decision gate for scoped read-only actions, consequential-action approval, and protected S10 handling. It is deliberately not an executor: a trusted owner-approval channel, guarded action broker, target-side agent enforcement, Android permissions, and audit/revocation UI remain required before Capri can perform consequential device actions. See [`docs/ACTION_AUTONOMY_AND_AUTHORIZATION.md`](docs/ACTION_AUTONOMY_AND_AUTHORIZATION.md).

## Consent-bound device takeover

See [`docs/TAKEOVER_CONTROL_ARCHITECTURE.md`](docs/TAKEOVER_CONTROL_ARCHITECTURE.md) for Capri's planned authenticated device-agent control plane. The Kotlin takeover policy now models explicit user-approved, endpoint-authenticated, time-bounded leases and per-action risk checks. This is authorization logic only; remote agents, secure transport, and actual device administration are not yet implemented.

See [`docs/TAKEOVER_ANTHEM_PROTOCOL.md`](docs/TAKEOVER_ANTHEM_PROTOCOL.md) for the proposed event sequence, discovery/access states, microphone permissions, synchronized playback, failure reporting, and acceptance criteria. This is a specification, not a working multi-device control feature.

See [`docs/AUTHENTICATED_DEVICE_ACCESS_AND_AUDIT_ARCHITECTURE.md`](docs/AUTHENTICATED_DEVICE_ACCESS_AND_AUDIT_ARCHITECTURE.md) for the explicit authentication/authorization state model, least-privilege adapter requirements, expiry/revocation checks, and accountable audit requirements. The document does not claim that remote device administration is implemented.

## Netrunner and security research

See [`docs/NETRUNNER_TOOLKIT.md`](docs/NETRUNNER_TOOLKIT.md) for Capri's security-tool architecture: network visibility, service mapping, vulnerability assessment, protocol inspection, evidence-backed reporting, remediation, and authorized security validation. The initial Kotlin scope-policy model enforces exact host/port/time/test-class scope and requires an explicitly authorized target scope plus per-run confirmation for exploit validation. No scanner or exploit runner is implemented yet.

## Local-first AI architecture

Capri's owner-confirmed target is **local-first with optional remote assistance**. Once the on-device model runtime is integrated and validated, private chat, adult roleplay, reasoning, and memory should run locally without a server. AI Horde is an optional remote provider for explicitly approved public-context requests only; it is not required for local operation or learning. The Android chat screen now targets the dedicated AI Horde route and requires an exact model ID plus one-request public-context confirmation. Live end-to-end inference remains unverified; the local llama.cpp/JNI runtime is not implemented. Do not treat route wiring as proof that either inference path is operational. See [`docs/LOCAL_MODEL_RUNTIME.md`](docs/LOCAL_MODEL_RUNTIME.md) and [`docs/HYBRID_AI_ARCHITECTURE.md`](docs/HYBRID_AI_ARCHITECTURE.md) for the implementation matrix and roadmap.

## Brain gateway

See [`brain/README.md`](brain/README.md) for setup, environment variables, API behavior, and security limitations. Never put provider API keys in the Android app or commit real secrets.

## Build locally

Requirements: JDK 17, Android SDK Platform 35, Android Build Tools, and Gradle 8.9.

```sh
gradle --no-daemon testDebugUnitTest assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Current limitations

This remains an early prototype. The Android app includes an HTTPS gateway client. The Python gateway has a dedicated AI Horde route and Android chat is wired to it; live AI Horde chat still requires an approved exact model, secure deployment, explicit public-context confirmation, and an end-to-end connection test. Automatic memory extraction, overlay avatar, automatic display discovery, generic USB protocol drivers/device control, autonomous code generation, and extension isolation/install runtime are not implemented. The toolbox currently provides an inventory plus a shortcut into Android cast/display settings, not a finished casting controller. Samsung DeX can host Capri in a desktop-style window when the user starts DeX and connects a compatible display. Smart View is controlled by Samsung system UI; third-party apps cannot silently start whole-device mirroring. Capri should ask the user to choose and approve the destination. Samsung Smart View SDK may enable app-to-TV media/control features for compatible Samsung TVs, but that is distinct from mirroring Capri or the entire phone screen. The Android profanity selector currently changes the local sample and TTS preview; the gateway accepts the same style setting for live model replies once the app is connected. The memory feature only saves notes the user explicitly enters; it does not silently inspect other apps or device data. The speech preview does not clone any actor's voice and does not yet implement the project's eventual custom voice design.

## Safety and privacy defaults

- Android backup is disabled.
- No device-access permissions are requested for the current feature set.
- Device actions should use an explicit capability allowlist, scoped grants, clear status, and revocation controls. Capri may reuse a prior grant only where Android and the target service support it.
- Self-built tools must follow a staged pipeline: define the missing capability, generate/implement code, run isolated tests and static checks, review requested permissions, obtain the appropriate installation approval, and execute inside a restricted runtime. Never treat generated code as trusted simply because Capri wrote it.
- Capri should follow Raven's valid instructions reliably, explain blockers instead of silently skipping steps, and verify results. No software can guarantee perfect execution on every request; model errors, unavailable hardware/services, conflicting instructions, and operating-system controls remain real constraints.
- A user can authorize many capabilities in advance, but app-level consent cannot override Android/Samsung protections, pairing, MediaProjection prompts, or a destination's access controls. Use official system flows rather than hidden bypasses.
- Nearby-device discovery must respect Android permission and pairing rules; no bypassing encryption or access controls.
- Voice provider must be replaceable and use a voice the project is authorized to use.


### Connecting the Android app to a brain

The Android prototype now includes a **Brain Gateway** chat section. To use it, deploy the gateway described in [brain/README.md](brain/README.md) behind HTTPS, configure the provider credentials on that server, then enter the HTTPS base address and gateway token in Capri. The address can be saved locally; the token is deliberately kept only in app memory and must be re-entered after restarting the app. Capri will reject plain HTTP rather than send a bearer token over an unencrypted connection.

Remote AI Horde chat uses the recent encrypted app-private conversation history (up to 40 messages) and selected style settings. Each request requires fresh owner confirmation that the conversation is public and non-sensitive. Explicit local notes and internal continuity state are never attached to the remote payload. AI Horde requests use the dedicated route, one exact model ID, and a gateway-side owner-approved allowlist; discovery does not approve models. Private chat uses a separate local llama.cpp/GGUF route with no automatic remote fallback. The native runtime and route are integrated, but model import, real local inference, S10 performance, live AI Horde inference, and runtime chat-drawer behavior still require target-device or end-to-end verification.


### USB-connected device access

While Capri is open, its USB section listens for device attach/detach events, automatically requests Android's normal per-device permission when a USB device is plugged in, and can inventory USB host devices connected directly to the phone. This is the foundation for cable-connected device work, not universal access to every device. Each device must expose a compatible protocol and Capri needs an implementation for that protocol. For another Android phone/tablet, broad ADB inspection and control additionally requires Developer Options, USB debugging, and the target device's authorization prompt; a cable alone cannot grant that access. USB accessories that use proprietary protocols may require a vendor SDK or a dedicated driver. Permission is limited to the attached device and can be revoked by disconnecting it or through system controls.


- `CapriToolManifest` adds a versioned JSON manifest with bounded identifiers/descriptions, explicit capability declarations, SHA-256 artifact identity, network-capability checks, and rejection of privileged/destructive extensions from the generic install path.


## Active integration candidate

The current integration candidate is `raven/capri-release-candidate-2026-11-28`. It combines the approved SVG home/chat interface, avatar and Relic assets, the hybrid local/AI Horde routes, and encrypted internal continuity across foreground and background local conversations. See [docs/INTEGRATION_TRACK.md](docs/INTEGRATION_TRACK.md) for the branch map, verification status, and remaining acceptance work.

Routine development and verification remain local on the PC with Codex. GitHub Actions and Codespaces are not part of this workstream unless Raven explicitly changes that instruction.
