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
