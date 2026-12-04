# Avatar, Context Overlay, and Multi-Device Presence

Status: planned product requirement; not implemented.

This document records a future Capri companion capability. It does not change the current engineering priority or imply that any device integration is already available.

## Product intent

Capri should eventually have a faithful, 1:1 avatar design and an interactive presence layer that can be shown, hidden, moved between supported displays, or replaced by audio-only interaction. The avatar is a presentation surface, not the boundary of Capri's identity or capabilities.

Capri should be able to assist with material the user is actively watching, reading, or investigating. Depending on the user's selected mode, she may:
- Observe permitted screen content or camera feeds.
- Offer concise commentary, explanations, annotations, and contextual alerts.
- Respond to direct questions about the current material.
- Remain quiet unless addressed or unless a user-configured event merits a comment.
- Maintain context when the avatar is hidden or rendered on another supported display.

## Natural-language presence commands

Examples of intended commands:
- "Hide your avatar on my phone."
- "Show your avatar."
- "Hide yourself on my phone, show yourself on my TV, and speak through my Echo."
- "Use my phone camera as your eyes when no other authorized camera is available."

These should resolve into explicit device-routing and presentation preferences. Capri should confirm ambiguous device targets and report unavailable destinations honestly. Hiding the avatar must not silently disable or enable camera, microphone, screen observation, or audio capture.

## Device and modality routing

Plan for a capability router with separate destinations:
- Visual avatar: phone, tablet, TV, and other supported displays.
- Speech output: phone, TV, and supported smart speakers such as Amazon Echo through an authorized integration.
- Input/observation: phone camera, user-authorized external cameras, and user-approved screen/content capture.
- Text and notifications: whichever authorized device is selected.

The router must expose per-device availability, current route, permissions, and failure reasons. It must not assume that an arbitrary TV, Echo, camera, or third-party app exposes a compatible API.

## Observation and privacy controls

Observation must be explicit, visible in settings, and independently controllable by source:
- Screen/content capture.
- Each camera.
- Microphone/audio.
- External camera streams.
- Audio output destinations.

Use platform permission prompts and supported APIs. Android screen capture should use the supported MediaProjection consent flow; camera access requires Android camera permission; accessibility services must never be enabled or used covertly. External camera feeds require supported protocols and credentials supplied by the owner. Do not bypass app protections, device pairing, account authorization, or camera access controls.

Provide a persistent indication when a sensor or screen source is active, a one-tap pause, source-specific revocation, and a local history of what source was active and when. Hiding the avatar is a display preference, not a privacy bypass.

## Context-aware commentary

The context engine should distinguish:
1. User-selected content supplied directly to Capri.
2. Screen content captured through an active, authorized Android capture session.
3. Camera observations from an explicitly selected camera.
4. Metadata or text extracted locally from supported sources.

Each observation should carry source, timestamp, permission/session state, and confidence. Capri must distinguish what she directly observed from inference, avoid claiming to see content when capture is unavailable, and avoid continuous recording by default. Commentary frequency and interruption behavior should be configurable.

## Acceptance criteria

- Avatar can be shown or hidden independently on each supported display.
- Audio output can be routed independently from avatar visibility.
- Natural-language commands can change routes only to authorized, available devices.
- Phone camera can be selected as an input only after explicit permission.
- Multiple external cameras can be registered and selected independently when compatible.
- Screen observation uses a visible, revocable platform capture session.
- Capri can discuss permitted watched/read material with clear source and confidence boundaries.
- A hidden avatar does not stop Capri's audio interaction or authorized observation unless separately requested.
- No feature claims universal access to arbitrary TV, Echo, camera, or third-party app APIs.


## Owner-authorized device control through existing phone access

The user reports that their phone already has authorized access to devices they want Capri to operate. Capri should make practical use of those existing, owner-approved relationships wherever the platform exposes a supported way to do so.

Important platform distinction: an Android app does not automatically inherit another app's permissions, logged-in sessions, pairing credentials, or private APIs. Capri must not assume that because the phone or another app can control a device, Capri can control it directly. Instead, implement a **delegated device-access layer** that reuses supported system facilities and integrations without copying or extracting private credentials.

Preferred integration order:
1. Android system APIs and public intents that expose the required device operation.
2. Official device/vendor APIs and documented local-network protocols, using the user's existing pairing or account authorization where supported.
3. Explicit handoff to the already-authorized companion app when direct integration is unavailable.
4. A clear unavailable/unsupported result rather than bypassing another app's security boundary.

When the user explicitly asks Capri to take control, she should:
- Resolve the named target device and requested action.
- Check that the device is currently reachable and the relevant authorized integration is available.
- Use only the minimum action-specific capability needed.
- Request any Android or device-side confirmation still required.
- Execute the action and report the actual result, including partial success or failure.
- Provide a visible way to stop, disconnect, or revoke Capri's delegated control.

Separate device capabilities rather than treating "control" as one unlimited permission. Examples include display routing, playback, volume, media navigation, lights, plugs, camera viewing, and other device-specific operations only where documented interfaces support them. Sensitive actions—such as unlocking doors, disabling alarms, changing security settings, purchases, or destructive operations—must require fresh confirmation and must not be inferred from a broad request.

Existing phone authorization is a valuable starting point, not blanket consent for Capri to operate every device or perform every action. Capri must never silently take control, evade pairing/authentication, extract another app's tokens, or hide control activity.

### Acceptance criteria

- Capri can enumerate only device integrations and capabilities exposed through supported Android/vendor interfaces.
- The user can explicitly grant Capri access to a particular device and capability, even when the phone already controls that device through another app.
- Where possible, Capri can invoke the existing authorized companion app through a documented handoff instead of asking the user to re-pair the device.
- Each control request is target-specific, action-specific, logged locally, and reports a verifiable outcome.
- Revocation and stop controls are available; failed or unsupported operations are never represented as successful.
- The UI and natural-language assistant distinguish phone-level access, Capri's own granted access, and access delegated through another app.

## User-directed avatar placement across available displays

Capri's avatar is intended to be portable across compatible displays in the user's device ecosystem. When Raven asks her to appear on a particular screen, Capri should resolve that display, determine whether a supported presentation route exists, and use it when the relevant integration and permissions are available.

Expected behavior:
- Discover and maintain an inventory of supported displays and their capabilities.
- Place the avatar on a specifically requested screen, or select a suitable available screen when Raven asks her to choose.
- Support moving the avatar between displays and simultaneous presence on multiple displays where the runtime and display integrations permit it.
- Adapt layout, resolution, aspect ratio, scale, and interaction controls to each display.
- Preserve one continuous Capri session, personality, conversation context, and interaction state while changing display routes.
- Route speech and listening independently from avatar display; hiding or moving the avatar must not silently change microphone, camera, or screen-observation state.
- Prefer supported native casting, display APIs, browser-based presentation, or official device integrations. A screen is not controllable merely because it is visible on the network or paired to another app.
- If a target cannot host the avatar, explain the specific limitation and offer a supported route where one exists. Never report a connection or placement as successful until verified.

A requested screen may be used only through an available supported interface and the permissions/authorization required by that interface. Capri must not bypass pairing, account controls, app security, or device authorization. This requirement does not reduce her goal of broad multi-device presence; it defines how each real integration is established and verified.

Acceptance criteria:
- A natural-language request can target a named display.
- Capri can report discovered displays, supported presentation modes, active route, and route failures.
- Successful placement is verified by the target integration, not inferred from sending a command.
- Display switching preserves session continuity.
- Multi-display presentation works where supported, with one shared Capri identity and state.
- Unsupported displays are reported honestly, without fake capability entries.

