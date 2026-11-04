# Capri Avatar Change Preview — Required Workflow

## Purpose
Every proposed visual customization must be reviewable before it replaces Capri's current appearance. The preview is part of the normal chat customization flow; it is not a separate request composer.

## Required before/after sequence
1. Capture the currently applied avatar configuration and its rendered appearance as the **Before** state.
2. Build the requested change as a separate, temporary **Proposed After** state. Do not overwrite the active configuration or assets while preparing it.
3. Present Before and Proposed After together. Provide a side-by-side comparison and a switch/slider comparison where the renderer supports it.
4. Provide interactive inspection controls:
   - 360-degree orbit/rotation around the avatar when a compatible 3D or layered 2.5D rig supplies real depth/turnaround data.
   - Zoom in/out and pan.
   - Reset view to the default framing.
   - Compare the same angle and zoom between Before and Proposed After.
5. Keep explicit **Approve** and **Reject** actions. Reject discards the temporary proposal and leaves the active avatar unchanged. Approval applies the proposed configuration as one change set.
6. After applying, capture a fresh **After** state and verify that the active configuration matches the approved proposal. Keep a rollback path to the prior configuration.

## Rendering truthfulness
- Do not claim a 360-degree view if only a single 2D frame or a flat sprite is available.
- If the current art is 2D, show the strongest honest preview available: side-by-side, before/after toggle, and zoom/pan. Label rotation unavailable until genuine turntable frames, layered depth, or a 3D rig exists.
- Never synthesize unseen angles and present them as the real avatar.
- If a requested change cannot be previewed accurately, explain the limitation and do not silently apply it.
- Keep Capri's approved anime identity and authorized asset provenance intact across previews.

## Integration with normal chat
- The user describes the change in Capri's ordinary chat.
- Capri interprets the request and asks a focused clarification or for a reference image/link only when necessary.
- Capri creates a temporary proposal and launches the preview from the chat conversation.
- A clear, reversible avatar preference can be proposed without a redundant confirmation dialogue, but visual application waits for the user's explicit approval in the preview.
- Code changes, downloaded/replaced assets, permission changes, network changes, private-data access, and destructive/device-level actions require separate approval.
- Store the original request, proposed configuration, preview status, approval/rejection, and verification result in the customization history. Do not store every ordinary chat message as a customization.

## Suggested implementation boundaries
- `AvatarSnapshot`: immutable current/proposed configuration and asset-manifest revision.
- `AvatarPreviewSession`: before snapshot, proposed snapshot, preview state, and lifecycle status.
- `AvatarPreviewRenderer`: renders either snapshot without mutating the active avatar.
- `AvatarViewportController`: orbit, zoom, pan, and reset; exposes supported capabilities so UI controls can be disabled honestly.
- `AvatarChangeApplier`: applies only an approved proposal, atomically persists it, and reports verified outcome.
- `AvatarRollback`: restores the before snapshot if application or verification fails.

## Current implementation status
This document defines the required behavior. The current Android avatar renderer is a frame-based 2D renderer; it does not yet provide a 360-degree viewport, a separate proposal renderer, or before/after capture. A reusable approval dialog exists, but it is not wired into the app's chat flow or an actual snapshot renderer. Atomic apply and rollback are also not integrated. Do not describe the complete workflow as implemented until it is connected and tested. The existing anime art pack is also still absent, so the current renderer cannot yet show Capri's final character appearance.

## Viewport interaction foundation
The platform-independent viewport model now provides bounded zoom and pan, pitch clamping, yaw wrapping, reset-to-default, and synchronized comparison camera state. Orbit calls fail closed when the active renderer reports no real orbit support. This is camera-state logic only: it is not yet connected to an Android preview surface, gesture handling, a 3D/2.5D rig, or rendered before/after images.


The preparation layer now includes a renderer contract and factory. It requests separate renders for the exact before/proposed snapshots, rejects mismatched or reused render artifacts, and exposes only the intersection of capabilities supported by both renders. This prevents the comparison UI from offering orbit/zoom/pan unless both sides can honor the same control. No concrete Android renderer currently implements this contract.

## Android review UI foundation
An Android dialog now accepts a prepared preview and a renderer-owned bitmap provider. It displays separate Before and Proposed After image panes, provides synchronized zoom controls plus pinch-zoom/drag-pan on each image, reports actual shared renderer capabilities, and disables approval unless both exact artifacts resolve to images and the session is READY. Reject and approve return lifecycle transitions to their caller. The dialog is not yet launched from chat or connected to an actual snapshot renderer; until that integration exists, it is a reusable UI component, not an end-to-end feature.


## Preview viewport correction — 2026-11-04

- The Android comparison panes now fit each loaded image within its viewport before applying zoom and pan, avoiding the previous top-left/natural-pixel display behavior.
- Pinch zoom and drag pan report normalized viewport state. When the prepared renderer reports synchronized comparison support, the other pane receives the same zoom and pan so both previews stay aligned.
- Toolbar zoom is available only when both zoom and synchronized comparison are supported. Each pane may still use its own pinch/drag interaction when synchronization is unavailable.
- The dialog states that orbit control is not wired. Renderer metadata alone is not presented as a working 360-degree user control.
- This remains a reusable dialog foundation. No concrete avatar snapshot renderer, chat launch path, approved-change applier, or rollback integration exists yet.


## Approved-apply transaction foundation — 2026-11-04

- Added a platform-independent snapshot-store contract and apply coordinator.
- The coordinator accepts only the exact prepared session after explicit approval, checks that the active Before snapshot has not changed, applies the proposed snapshot, and verifies the active result.
- If application fails or the resulting snapshot differs, it attempts to restore and verify the Before snapshot. If rollback cannot be verified, it reports that manual recovery is required.
- Added tests for successful apply, stale-before refusal, wrong-result rollback, rollback failure, and refusal to apply an unapproved session.
- The Android dialog button is labeled **APPROVE PROPOSAL**, not "Approve & Apply", because the coordinator is not yet connected to a concrete persistent avatar store or the chat flow.
