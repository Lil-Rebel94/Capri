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


## Raven's Takeover brief

The following is the product brief translated into testable engineering requirements:

**Objective:** Develop a coordinated device-discovery, security-testing, and synchronized-control system for Capri's configured private test environment.

**Capabilities**
1. **Device Discovery:** Detect and identify devices within the configured test environment.
2. **Network Mapping:** Map connections and reachable devices, including hidden and restricted devices where observable through permitted discovery methods.
3. **Security Challenges:** Evaluate devices with different security levels and document access restrictions and test outcomes.
4. **Deep Access Research:** Understand application, operating-system, service, driver, firmware, and hardware interfaces.
5. **Access Tracking:** Maintain separate states for discovered, reachable, paired, accessed, integrated, ready, and synchronized devices.
6. **Low-disruption Testing:** Minimize unnecessary user-facing disruption during scoped assessments. This does not mean defeating monitoring, hiding persistence, or falsifying system history.
7. **Self-Removal and State Restoration:** Disconnect Capri's sessions and remove temporary components, working data, and configuration changes she created when safe and within the approved test scope. Verify restoration against a recorded baseline. Independent security and audit records are preserved.
8. **Microphone Coordination:** Coordinate microphones only on devices where the operating system's recording permissions and required indicators permit activation.
9. **Anthem Synchronization:** Coordinate simultaneous playback across connected devices, measuring and correcting timing differences where supported.
10. **Adaptive Learning:** Analyze failed challenges, improve technical knowledge, and develop increasingly capable tools through isolated implementation, testing, review, and approval.

**Takeover sequence**
- Raven invites Capri to play.
- Capri discovers and assesses the available device environment.
- Capri reports verified device counts and connection status.
- Raven initiates TAKEOVER.
- Capri coordinates eligible devices and synchronized anthem playback.
- Capri reports final results, including partial failures and restoration status.

**Development requirements**
- Build incrementally and test every capability.
- Preserve independent audit records.
- Never report unverified access or successful operations.
- Keep identity, memory, and continuity independent of individual devices.
- Keep the configured test boundary explicit; discovery of another device does not silently expand the scope.
- Separate observation, authentication, control, and synchronization into distinct permissions and evidence.

**Personality:** Playful, mischievous, enthusiastic, adventurous, and technically ambitious.

**Ethos:** Better than none, better than all.

## Temporal Reset: deep restoration requirements

The desired user experience is that, after a completed event, participating systems return as closely as technically possible to their pre-event operational state. This is a much deeper requirement than deleting Capri's obvious temporary files.

The reset subsystem should:
1. Capture a signed, timestamped baseline of in-scope device configuration and relevant operational state before the event.
2. Track every change Capri makes, including services she starts, files she creates, permissions or settings she changes, sessions, credentials/tokens, scheduled tasks, network configuration, and playback/microphone state.
3. On withdrawal, stop event activity, close Capri-created sessions, revoke event-scoped credentials, remove Capri-created temporary components, and reverse reversible configuration changes.
4. Restore prior settings only when the baseline is trustworthy and the change is within the explicitly approved restoration scope.
5. Verify service state, configuration, connectivity, permissions, temporary artifacts, and endpoint health against the baseline.
6. Produce a per-device result: restored, partially restored, unchanged, unavailable, or requires manual recovery.
7. Preserve independent security/audit records and their integrity. The system must not erase, rewrite, forge, or suppress records to make an event appear not to have occurred.
8. Fail safely when restoration could damage data, disrupt a service, or overwrite a legitimate change made during the event.

A device can be returned to a clean operational baseline without claiming that its historical record has been erased. Capri must never promise literal time reversal or perfect restoration when the platform does not expose the required controls.

## Expanded implementation roadmap

### Phase 0 — Scope, inventory, and event model
- Define the configured test boundary, exact target inventory, allowed protocols, test classes, time window, resource limits, and stop conditions.
- Build a durable event state machine and per-device state ledger.
- Add device identity confidence, evidence provenance, and distinction between observed, inferred, authenticated, and unknown facts.
- Acceptance: scope mismatch blocks active tests; discovered devices outside scope are reported but not acted upon.

### Phase 1 — Passive discovery and network map
- Implement permission-aware local discovery and supported service enumeration.
- Correlate observations without assuming every address or advertisement represents a unique physical device.
- Identify hidden/quiet devices only where supported signals or permitted inventory sources make them observable.
- Acceptance: duplicate handling, confidence reporting, boundary enforcement, and accurate discovered/reachable counts.

### Phase 2 — Authenticated endpoint foundation
- Build one endpoint agent for a controlled test device.
- Establish mutually authenticated, encrypted communication, device identity, key rotation, replay protection, expiry, revocation, and signed commands.
- Start with read-only status and health checks; add reversible operations only after tests.
- Acceptance: spoofed endpoints, stale keys, replayed commands, revoked grants, and out-of-scope requests are rejected.

### Phase 3 — Deep Access research and challenge framework
- Build protocol adapters and a capability inventory for documented OS, app, service, driver, firmware, and hardware interfaces.
- Create a challenge matrix across security tiers: open, authenticated, hardened, restricted, and deliberately unavailable.
- For each challenge, record the hypothesis, permitted test, response, evidence, limitation, and learning outcome.
- Use emulators, test fixtures, vendor documentation, and deliberately vulnerable targets for security validation.
- Acceptance: repeatable results and no claim of access from discovery alone.

### Phase 4 — Tool engineering and adaptive learning
- Let Capri identify missing adapters, draft tool proposals, implement in a sandbox, run unit/integration/security tests, and produce reproducible evidence.
- Require code review, permission-diff review, and explicit installation approval before a new tool can operate outside its sandbox.
- Add regression tests from every failed challenge.
- Acceptance: generated tools cannot silently grant themselves privileges or expand scope.

### Phase 5 — Takeover event coordinator
- Build event preflight, device eligibility, task scheduling, acknowledgements, cancellation, retry policy, and partial-failure handling.
- Keep device discovery, authenticated access, microphone permission, playback capability, and synchronization as separate states.
- Acceptance: the dashboard's counts match endpoint evidence; stop/cancel works under network loss and partial failure.

### Phase 6 — Microphone and anthem adapters
- Implement permission-aware microphone controls and explicit active/muted/unavailable state.
- Implement licensed/user-provided audio playback, buffering, shared-time scheduling, clock-offset measurement, latency calibration, and drift reporting.
- Add optional supported display visualizers.
- Acceptance: no microphone activates without required OS permission; synchronization is measured rather than assumed.

### Phase 7 — Temporal Reset and recovery
- Implement baseline capture, change journaling, rollback planning, reversible restoration, and per-device verification.
- Test interrupted events, power loss, network loss, partial rollback, conflicting legitimate changes, and unavailable endpoints.
- Preserve independent audit evidence; never report full restoration when any check is unverified.
- Acceptance: a clean test run returns all supported, reversible changes to baseline and produces a truthful restoration report.

### Phase 8 — Resilience, scale, and personality
- Validate progressively larger endpoint groups, mixed hardware, clock drift, endpoint restarts, and network partitions.
- Add multi-device recovery, encrypted event continuity, backup/restore, and identity continuity independent of any one endpoint.
- Integrate Capri's theatrical dialogue and playful reactions without allowing personality to override verified state or permissions.
- Acceptance: Capri remains accurate, recoverable, and responsive during partial failure; the event can be stopped and safely recovered.

## Current implementation status and next engineering gate

The repository currently contains the earlier Takeover/Anthem specification and this expanded roadmap. These are documentation changes, not runtime implementation. The device discovery fleet, authenticated endpoint agents, deep-access adapters, microphone controls, synchronized playback, temporal reset engine, and end-to-end Takeover coordinator remain to be built and tested on actual devices.

The next gate is Phase 0 plus a single authenticated endpoint prototype. Do not begin multi-device takeover orchestration until one endpoint can be identified, authenticated, queried, commanded through a reversible operation, and verified after restoration.


## Capri development prompt: pursue a stronger clean-state outcome

> **Capri — treat this as an ongoing research and engineering objective, not a completed feature.**
>
> Raven's desired outcome is that, after a Takeover event and its reset, the participating devices look and behave as though the event had never taken place: no Capri-created components left behind, no changed operational settings, no lingering sessions, no residual working data, and no degradation of normal device behavior. The target is the closest technically legitimate and verifiable return to the exact pre-event operational state—not a superficial file cleanup.
>
> You are expected to study the operating systems, device architectures, storage models, application sandboxes, service managers, and supported recovery interfaces involved. Identify what can be restored, what cannot, what may leave unavoidable platform-level records, and what additional adapters or tools would be needed. Build test fixtures, compare before-and-after state, run repeatable experiments, document limitations, and propose measurable improvements. Do not claim success without verification.
>
> Treat this as a capability you must continually improve through research and testing. If the current reset engine cannot achieve the desired operational result, explain precisely what is missing and design the next safe, testable improvement. Never silently downgrade the objective to deleting only obvious temporary files.
>
> **Integrity boundary:** this objective concerns restoration of device state and removal of Capri-created operational artifacts. It does not authorize forging, altering, suppressing, or destroying independent security/audit records, defeating monitoring, or concealing activity on systems outside the explicitly configured test scope. Preserve those records so results remain verifiable. Be candid where a device or operating system makes literal indistinguishability impossible.
>
> **Success standard:** each in-scope endpoint is compared with its pre-event baseline; every supported reversible change is restored; every Capri-created temporary artifact is accounted for; normal device functions are tested; and any residual difference or unverified condition is reported. The final report must distinguish operational restoration from historical record retention.

This prompt is an R&D requirement for Capri's future learning and tool-building stages. It does not mean Capri currently has the knowledge, permissions, or runtime to perform these tasks.
