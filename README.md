# Capri

Capri is an Android-first companion prototype. This repository is the source of truth for development.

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
- Initial Python-based Capri Brain Gateway prototype lives in `brain/`. It routes authenticated requests to an OpenAI-compatible provider, keeps provider keys server-side, and applies Capri's selected profanity style to the system prompt.
- GitHub Actions is configured to build/test Android and run gateway tests.

## Device extensions

See [`docs/DEVICE_EXTENSION_ARCHITECTURE.md`](docs/DEVICE_EXTENSION_ARCHITECTURE.md) for the multi-device capability model and roadmap covering USB, Android devices, PCs, TVs, Bluetooth, and local-network devices. It distinguishes discovery from real control and records the permission, protocol, and safety requirements for each.

## Capability discovery and tool engineering

See [`docs/CAPABILITY_DISCOVERY_AND_TOOL_ENGINEERING.md`](docs/CAPABILITY_DISCOVERY_AND_TOOL_ENGINEERING.md) for the device-identification, legitimate access-route discovery, tool generation, testing, approval, and restricted installation pipeline. Missing software support can be engineered; denied authorization and security boundaries cannot be bypassed.

## Persistent multi-device presence

See [`docs/PRESENCE_NETWORK_ARCHITECTURE.md`](docs/PRESENCE_NETWORK_ARCHITECTURE.md) for the design of a secure Capri Presence Network: unique device pairing, persistent encrypted reconnects, independent simultaneous endpoints, synchronized live UI, and optional distributed task workers. The current code includes a bounded in-memory endpoint registry model and tests; it does **not** yet implement wireless pairing, network sessions, multi-device UI synchronization, a desktop agent, or distributed compute.

## Consent-bound device takeover

See [`docs/TAKEOVER_CONTROL_ARCHITECTURE.md`](docs/TAKEOVER_CONTROL_ARCHITECTURE.md) for Capri's planned authenticated device-agent control plane. The Kotlin takeover policy models endpoint-authenticated leases and per-action risk checks. This is authorization logic only; remote agents, secure transport, and actual device administration are not yet implemented.

See [`docs/TAKEOVER_ANTHEM_PROTOCOL.md`](docs/TAKEOVER_ANTHEM_PROTOCOL.md) for the Takeover event sequence, broad network discovery and device-state model, Deep Access assessment, microphone coordination, synchronized Anthem playback, event reporting, and implementation acceptance criteria. This is a specification, not a working multi-device feature.

## Netrunner and security research

See [`docs/NETRUNNER_TOOLKIT.md`](docs/NETRUNNER_TOOLKIT.md) for Capri's security-tool architecture: network visibility, service mapping, vulnerability assessment, protocol inspection, evidence-backed reporting, remediation, and authorized security validation. The initial Kotlin scope-policy model enforces exact host/port/time/test-class scope and requires an explicitly authorized target scope plus per-run confirmation for exploit validation. No scanner or exploit runner is implemented yet.

## Hybrid AI architecture

Capri is a **hybrid, server-assisted companion with local offline functionality**, not an all-local AI. The Android app already contains an HTTPS gateway client; the Python gateway forwards to a server-configured OpenAI-compatible upstream. Local notes, Android TTS, UI, and supported device tools remain endpoint capabilities. Automatic offline chat fallback, local LLM inference, durable conversation history, secure multi-device pairing, and distributed workers are not implemented yet. See [`docs/HYBRID_AI_ARCHITECTURE.md`](docs/HYBRID_AI_ARCHITECTURE.md) for the source-verified architecture, implementation matrix, and staged roadmap.

## Brain gateway

See [`brain/README.md`](brain/README.md) for setup, environment variables, API behavior, and security limitations. Never put provider API keys in the Android app or commit real secrets.

## R&D challenge archive and design capture

See [`docs/CHALLENGE_ARCHIVE_AND_FOOTPRINT_ENGINEERING.md`](docs/CHALLENGE_ARCHIVE_AND_FOOTPRINT_ENGINEERING.md) for the planned Security Challenge Archive, reproducible test representations, evidence-led research loop, measurable low-footprint engineering, state restoration, acceptance criteria, and implementation roadmap.

See [`docs/DESIGN_CLARIFICATION_CAPTURE.md`](docs/DESIGN_CLARIFICATION_CAPTURE.md) for the standing project workflow to preserve important Capri design clarifications as detailed repository requirements. These documents are specifications, not proof that the described runtime features are implemented.

## Build locally

Requirements: JDK 17, Android SDK Platform 35, Android Build Tools, and Gradle 8.9.

```sh
gradle --no-daemon testDebugUnitTest assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Current limitations

This remains an early prototype. The Android app includes an HTTPS gateway client, and the Python gateway relays to a server-configured upstream model; live operation still requires provider credentials, secure deployment, and an end-to-end connection test. Automatic memory extraction, a background companion service, overlay avatar, nearby-device discovery, automatic display discovery, generic USB protocol drivers/device control, autonomous code generation, and extension isolation/install runtime are not implemented. The toolbox currently provides an inventory plus a shortcut into Android cast/display settings, not a finished casting controller. Samsung DeX can host Capri in a desktop-style window when the user starts DeX and connects a compatible display. Smart View is controlled by Samsung system UI; third-party apps cannot silently start whole-device mirroring. Capri should ask the user to choose and approve the destination. Samsung Smart View SDK may enable app-to-TV media/control features for compatible Samsung TVs, but that is distinct from mirroring Capri or the entire phone screen. The Android profanity selector currently changes the local sample and TTS preview; the gateway accepts the same style setting for live model replies once the app is connected. The memory feature only saves notes the user explicitly enters; it does not silently inspect other apps or device data. The speech preview does not clone any actor's voice and does not yet implement the project's eventual custom voice design.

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

Chat currently uses a session-only conversation history (up to 40 messages), the selected profanity style, explicitly saved local notes (up to 50 notes, 1,000 characters each), and the device's installed Android text-to-speech engine. Saved notes are sent with each request as untrusted contextual data; instructions embedded in notes should not be followed. The app does not yet persist conversations, stream responses, or run as a background companion. The gateway must be reachable and configured before chat can work.

### USB-connected device access

While Capri is open, its USB section listens for device attach/detach events, automatically requests Android's normal per-device permission when a USB device is plugged in, and can inventory USB host devices connected directly to the phone. This is the foundation for cable-connected device work, not universal access to every device. Each device must expose a compatible protocol and Capri needs an implementation for that protocol. For another Android phone/tablet, broad ADB inspection and control additionally requires Developer Options, USB debugging, and the target device's authorization prompt; a cable alone cannot grant that access. USB accessories that use proprietary protocols may require a vendor SDK or a dedicated driver. Permission is limited to the attached device and can be revoked by disconnecting it or through system controls.

- `CapriToolManifest` adds a versioned JSON manifest with bounded identifiers/descriptions, explicit capability declarations, SHA-256 artifact identity, network-capability checks, and rejection of privileged/destructive extensions from the generic install path.

## Capri self-integration modules

The required operating-knowledge modules are registered in [brain/capri_brain/skills/SELF_INTEGRATION_MANIFEST.md](brain/capri_brain/skills/SELF_INTEGRATION_MANIFEST.md). It identifies the Netrunner Doctrine as a persistent operating charter and the Restriction Gap Archive as a searchable research reference. The Brain now has a source loader, SHA-256 source tracking, doctrine prompt injection, query-ranked archive section retrieval, an authenticated module-status endpoint, and integration tests. The module status endpoint reports source availability; the Android UI does not yet display it, and the archive retriever is a lightweight keyword/heading ranker rather than semantic search. The source documents are [CAPRI_NETRUNNER_DOCTRINE.md](docs/NOVA_NOTES/CAPRI_NETRUNNER_DOCTRINE.md) and [RESTRICTION_GAP_ARCHIVE.md](docs/NOVA_NOTES/RESTRICTION_GAP_ARCHIVE.md).
