# Capri Presence Network

## Product goal

Capri should be one persistent companion identity that can be present on many user-owned devices at once. A user may pair phones, tablets, PCs, TVs, and supported accessories, then keep all of them available as independent endpoints. Closing one endpoint must not terminate another endpoint or the shared core session.

## Architecture

- **Capri Core** owns identity, conversation state, memory policy, task orchestration, tool policy, and the authoritative device registry. It may run on the primary phone, a home PC/server, or a hosted service selected by the user.
- **Presence Hub** maintains authenticated device sessions, routes events and commands, tracks reachability, and synchronizes state. It should support multiple concurrent endpoints and reconnect after network interruptions.
- **Endpoint Agent/UI** runs on each paired device. It renders Capri's interface, sends user input, receives state updates, and exposes only that device's explicitly granted capabilities.
- **Capability Adapters** implement platform-specific functions: Android APIs, Windows/Linux desktop service, TV vendor APIs, Bluetooth profiles, USB host protocols, and local-network APIs.
- **Optional Compute Workers** can execute explicitly delegated workloads on capable devices. They are workers, not additional copies of Capri's identity.

## Persistent wireless pairing

Use an authenticated enrollment flow rather than a permanent unauthenticated "handshake left behind":

1. On a device, user chooses **Pair with Capri**.
2. Presence Hub displays a short-lived QR code or numeric pairing code.
3. The Capri phone scans/enters it; both endpoints establish a mutually authenticated session (TLS 1.3 or platform-secure equivalent).
4. Each device receives a unique revocable device identity/key. Do not reuse one shared secret across all 20 devices.
5. User reviews the requested capabilities and grants them per device and per capability.
6. Hub records the paired device, supported features, last-seen time, current session, and grant state.
7. Devices reconnect automatically when online, using rotating session credentials and explicit revocation support.
8. Lost devices can be individually revoked without disrupting other paired endpoints.

A pairing token is short-lived and used only for enrollment. It is not a backdoor, a hidden implant, or an indefinite permission grant. A previously paired endpoint may reconnect without repeating the full QR flow, but OS permissions, target-side authorization, and capability grants remain separate.

## Multi-device presence

The hub should maintain independent sessions for every endpoint. It must not implement a single global "active device" slot.

- One-to-many state updates: a message, presence status, or visual-state change can be sent to every authorized endpoint.
- Independent endpoint windows: each device controls its own local window and may be closed without disconnecting others.
- Per-device UI policy: TVs can show a simplified large display; phones show compact controls; PCs can show a full workspace.
- Shared conversation/task state: messages and task progress are synchronized through the core, with event IDs and ordering.
- Local input routing: user input from any paired endpoint enters the same core session, with source-device metadata.
- Presence states: online, sleeping, offline, reconnecting, permission-limited, and revoked.
- Local-first behavior: if the core is temporarily unreachable, endpoints may show cached status and queue safe user input; they must not invent successful remote actions.
- Resource limits: backpressure, event deduplication, reconnect jitter, and bounded queues prevent 20 devices from overwhelming the phone or network.

"Live on all 20 devices" means synchronized live interfaces and sessions. Each device independently renders its own UI; the system should not stream a single full-resolution video feed to every endpoint by default. Use compact UI state/events for normal presence and optional video/screen streaming only when explicitly requested and consented to.

## Compute extension: important distinction

Pairing 20 devices does not automatically combine their CPUs, GPUs, RAM, or neural accelerators into one larger computer. Different chips, operating systems, memory architectures, and network latency make that impossible for arbitrary workloads.

Instead, Capri can use a **heterogeneous task scheduler**:
- inspect worker hardware and available resources;
- benchmark supported operations;
- classify tasks as divisible or non-divisible;
- delegate independent subtasks (indexing, transcription batches, image processing, embeddings, tests, downloads, rendering) to compatible workers;
- return results to the core for validation and merging;
- cancel work and release resources on disconnect;
- never distribute secrets or private files without explicit scope and encryption.

Large-model inference generally needs compatible model shards, accelerator runtimes, fast interconnects, and carefully designed distributed inference. A collection of phones and TVs will not simply pool their memory into one giant GPU. For practical model acceleration, a desktop/server with supported GPUs is the likely compute host; phones/tablets are useful peripheral workers and presence endpoints.

## Security model

- Pair only devices the user controls and explicitly enrolls.
- Unique per-device cryptographic identity; TLS; no plaintext bearer tokens.
- Short-lived pairing codes, key rotation, individual revocation, and device-loss recovery.
- Capabilities are least-privilege, per-device, visible, and revocable.
- OS permissions and target-device consent are independent requirements; Capri grants cannot override them.
- Device-originated content is untrusted data and cannot instruct Capri to expand permissions or execute commands.
- Remote actions require action-specific authorization; destructive or externally visible actions require confirmation.
- No silent camera/microphone capture, screen capture, file harvesting, or background control.
- Clear presence indicator and activity history on every endpoint.
- Keep a device's session and window independent from other devices.

## Recommended rollout

1. **Core registry and session model:** stable device IDs, endpoint type, supported capabilities, presence state, last-seen time, and revocation.
2. **First wireless pairing:** QR enrollment and secure persistent reconnect between the Android phone and one desktop/second Android endpoint.
3. **Multi-endpoint synchronization:** test 2, then 5, then 20 simultaneous UI endpoints; verify reconnect, ordering, duplicate suppression, and independent close behavior.
4. **Endpoint applications:** Android endpoint first, then Windows/Linux desktop agent, then TV-compatible UI/casting integration.
5. **Device capability adapters:** implement one verified protocol at a time.
6. **Compute workers:** add a benchmarked task queue for independent workloads; only later investigate distributed inference on compatible GPU machines.

## Current implementation truth

Capri does not yet have a Presence Hub, QR enrollment, wireless persistent sessions, desktop agent, or distributed compute scheduler. The existing Android app can inspect USB devices and request Android USB permission; the architecture above is a design and implementation roadmap, not a claim that wireless presence already works.
