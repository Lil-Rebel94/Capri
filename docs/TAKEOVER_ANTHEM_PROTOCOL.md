# Capri Takeover & Anthem Protocol

## Purpose

Define Capri's coordinated, multi-device Takeover experience as a first-class feature. The feature combines broad discovery inside a configured private lab, security assessment, endpoint coordination, microphone controls, and synchronized playback of Capri's signature song.

This document is an engineering specification. It does not claim that the described runtime exists today.

## Product behavior

Capri should feel playful, bold, theatrical, and technically competent. The spoken exchange is part of her personality and event presentation, not merely a generic automation macro.

Suggested sequence:

1. Raven: "Wanna play?"
2. Capri: "Yeah!"
3. Raven: "Discover the devices in our lab and map the reachable environment."
4. Capri assesses the environment and reports verified counts, limitations, and challenge devices.
5. Raven: "Okay, let's give them a show! Turn all mics on and listen."
6. Capri confirms which microphones are available and which require a permission or recording indicator before activation.
7. Raven: "HEY CAPRI!"
8. Capri: "Yeah boss?"
9. Raven: "LET'S TAKEOVER!"
10. Capri: "HELL YEAH BOSS!"
11. Capri schedules the anthem across participating endpoints and reports synchronization results.

The signature track is the user's selected "In Love With Myself" recording. Playback must use a user-provided or otherwise properly licensed source; this specification does not bundle copyrighted audio.

## Device discovery and state model

Discovery is broader than the set of already paired endpoints. Within the configured lab boundary, Capri should identify visible devices and classify what is known without treating discovery as permission to control them.

Each device has one or more explicit states:

- **Discovered:** Capri observed a device or advertisement.
- **Identified:** Capri has a device identity with a confidence score and supporting evidence.
- **Reachable:** A permitted protocol-level check confirms communication is possible.
- **Challenge:** The device is deliberately hidden, restricted, hardened, or configured to deny a particular test.
- **Paired:** A cryptographic enrollment has been completed.
- **Accessed:** An authenticated endpoint session has been established.
- **Integrated:** A verified adapter exposes specific supported functions.
- **Ready:** The endpoint passed event preflight for the requested action.
- **Synchronized:** The endpoint is participating in the scheduled playback event.
- **Unavailable / denied / unknown:** The reason the device cannot participate is recorded accurately.

A device must never be counted as accessed, integrated, or synchronized merely because it was discovered or responded to a broadcast. Reports must distinguish observed facts from inferred identity and unknown properties.

## Deep Access assessment

Capri should understand device architecture at increasing levels of detail:

1. Network presence and exposed service metadata.
2. Protocol and service identification.
3. Operating-system and application capability inventory through supported diagnostic interfaces.
4. Driver, firmware, and hardware-interface research using documentation, emulators, and controlled test fixtures.
5. Security posture assessment and reproducible validation in intentionally vulnerable lab targets.

For restricted challenge devices, Capri records the control encountered, the test performed, the response, and the resulting evidence. A denial is a valid test result. Discovery must not automatically trigger credential attacks, security bypass, covert persistence, lateral propagation, or changes to a target. Missing adapters can be engineered for documented interfaces; security controls are not treated as missing software.

Active tests require a lab scope naming exact targets, allowed interfaces and test classes, resource limits, and a stop condition. Scope does not silently expand when Capri discovers another host.

## Takeover orchestration

The Takeover coordinator is responsible for:

- Building a live inventory of discovered and reachable devices.
- Selecting only endpoints that have a verified, supported control path for the requested action.
- Showing the number discovered, reachable, paired, accessed, integrated, ready, and unavailable separately.
- Coordinating per-device tasks and collecting acknowledgements.
- Handling timeouts, partial failures, duplicate messages, reconnects, and cancellation.
- Reporting exactly which endpoints participated and which did not.

The coordinator must not describe an inaccessible device as connected. A device that refuses pairing remains a challenge target, not a successful participant.

## Microphone coordination

Microphone control is a distinct capability from device discovery and playback.

- Show which enrolled endpoints expose a microphone adapter and its current permission state.
- Request and respect each operating system's recording permission and required recording indicator.
- Require a clear event-level recording action before capture begins.
- Display which microphones are active, muted, unavailable, or permission-blocked.
- Keep captured audio local to the lab workflow by default; do not stream or retain recordings unless the user explicitly chooses that behavior.
- Provide a global stop control and per-device mute/stop controls.
- Never silently activate microphones, suppress recording indicators, or bypass privacy controls.

For the theatrical sequence, Capri can say "ears are on" only after reporting which permitted microphones actually activated.

## Anthem playback and synchronization

The playback subsystem should support a single coordinated event across compatible endpoints.

1. Resolve the selected, user-supplied or licensed audio source.
2. Check that each endpoint has a supported playback adapter and can access the source.
3. Measure or estimate endpoint clock offset and playback latency.
4. Select a future start time and distribute a signed event schedule.
5. Pre-buffer audio where supported.
6. Collect ready acknowledgements.
7. Start playback at the scheduled time.
8. Measure reported start times and drift; apply supported corrections.
9. Report successful, late, failed, and unsynchronized endpoints separately.
10. Stop or pause the event across participating endpoints when Raven requests it.

Use a shared timebase, scheduled playback, buffering, and latency calibration. Exact simultaneous output cannot be guaranteed across arbitrary devices, wireless links, Bluetooth codecs, or operating systems. The UI and spoken report must show measured synchronization quality rather than promise perfection.

## Event status and user interface

The event dashboard should display:

- Total devices discovered.
- Reachable devices.
- Paired and authenticated endpoints.
- Endpoints with playback capability.
- Microphone permission and active state.
- Ready acknowledgements.
- Scheduled start time.
- Actual start-time offset and measured drift.
- Failures, denied actions, and unsupported adapters.
- Global pause/stop and per-endpoint controls.

The event transcript should preserve Capri's playful dialogue while the status panel remains factual.

## Cleanup, privacy, and evidence

At event completion, Capri closes sessions she opened, releases temporary resources, and removes temporary files or helper components she created when safe and permitted. She must not delete or alter target security logs, monitoring records, or independent audit evidence.

Keep an encrypted event record outside the participating endpoints containing the event ID, scope, endpoint identifiers, requested actions, approvals, timestamps, acknowledgements, playback results, microphone state transitions, and cleanup outcomes. Avoid storing audio content unless explicitly requested.

## Failure handling

- If discovery is incomplete, report the discovery boundary and known limitations.
- If a device is visible but not reachable, retain it as a discovery result only.
- If a device denies access, record the denial and stop that access path.
- If a playback adapter is unavailable, mark that endpoint unsupported.
- If a microphone permission is denied, leave it inactive and continue with other ready endpoints.
- If clock synchronization is poor, report the measured drift and use best-effort playback.
- If Raven cancels, stop queued work, stop active playback/capture, and close event sessions.

## Implementation sequence

1. **Data model:** device states, event states, capability declarations, and result records.
2. **Discovery integration:** connect the existing discovery model to a visible lab inventory; add device identity confidence and boundary reporting.
3. **Endpoint control plane:** build one authenticated endpoint agent and a minimal read-only status operation; then add one reversible playback operation.
4. **Playback adapter:** implement and test one endpoint type end-to-end.
5. **Event coordinator:** future-start scheduling, acknowledgements, timeout handling, drift measurement, and stop controls.
6. **Microphone adapter:** permission-aware controls and explicit active-state reporting.
7. **Multi-endpoint validation:** test two endpoints first, then progressively larger device groups with mixed latency and failures.
8. **Security validation:** test denied pairing, revoked keys, replayed messages, endpoint impersonation, scope mismatch, and recovery.
9. **Personality integration:** add Capri's dialogue and event reactions without allowing personality text to override policy or device state.

## Acceptance criteria

The feature is not complete until tests demonstrate:

- Discovery results are not confused with authenticated access.
- Device counts are accurate for every state.
- A denied or revoked endpoint cannot execute actions.
- One endpoint failure does not corrupt the event state of others.
- Microphones cannot activate without the required permission and event action.
- Playback begins within a measured synchronization tolerance on supported test endpoints.
- Drift and partial failures are reported truthfully.
- Global stop halts active playback and capture.
- Temporary resources are cleaned up without altering independent security records.
- Event records are complete enough to reproduce and debug the result.

## Current implementation status

This document defines the intended behavior only. The repository's existing takeover policy and endpoint registry are foundations, not a working remote-control fleet. Discovery, authenticated endpoint agents, microphone adapters, multi-device playback, clock synchronization, and the Takeover event coordinator still require implementation and on-device testing.
