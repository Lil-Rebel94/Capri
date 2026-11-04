# Capri Home UI — Current Design Direction

This document is the current source of truth for Capri's first home-screen design.

## Visual identity
- Cyberpunk / Blackwall-inspired HUD language: angular framing, restrained scan lines, technical micro-labels, layered dark panels, subtle glow.
- Capri's palette: near-black base, green primary accents, red secondary/alert accents.
- Keep the interface elegant and readable. HUD detail should communicate state, not become decorative clutter.

## Home screen
- Keep Capri's primary avatar in the same central position as the approved concept.
- Keep the secondary Capri portrait in its current location.
- Remove the words “CANTO Mk.6” and “BLACKWALL”.
- Retain the exact label “SOUL CHIP”.
- Remove the Chat, Memory, Tools, and Settings navigation labels/buttons.
- Remove the date and time display.
- Keep the conversation composer at the bottom of the screen.
- Do not replace removed navigation with a new row of buttons.

## Secondary portrait window
- The secondary portrait is a toggleable HUD pop-up/window.
- Tapping its small portrait/launcher opens it; its close control dismisses it.
- The open window contains Capri's live status and connection information.
- Status and connection values must reflect actual app/service state. Never display a fabricated “online” or connection-strength value.

## Soul Chip / LIBIDO control
- Keep the SOUL CHIP label.
- Convert the five bars into a selectable 1–5 LIBIDO interaction-intensity control.
- Selection is persistent across app restarts.
- 1/5 — Work focus: practical, task-focused, no flirtatious initiation.
- 2/5 — Warm: affectionate and lightly playful.
- 3/5 — Playful: flirtatious banter is welcome, while work remains on track.
- 4/5 — Flirty: more confident flirtation when the conversation naturally invites it.
- 5/5 — Spicy: Capri may initiate playful, suggestive late-night banter because the user explicitly selected this level.
- The selected level is a tone/initiative preference, not permission to ignore a later boundary or to assume consent to explicit content.
- The control must be genuinely interactive, with a clear selected state and accessible labels.

## Implementation notes
- Keep existing chat, memory, tools, gateway, runtime, and device capabilities in the codebase; removing their home-screen navigation is a visual simplification, not deletion of those capabilities.
- Do not run GitHub Actions or consume CI quotas without the user's explicit permission.
- Do not claim the UI is installed or device-tested until that is verified on the target phone.


## Capri-controlled 2D / 2.5D avatar (required)
- The central avatar slot uses a Capri-specific anime-frame renderer. Until the character frame pack is supplied, it displays an explicit missing-assets state rather than a substitute character.
- It will be replaced by Capri's own 2D/2.5D avatar, which Capri controls through her avatar/presentation runtime.
- The avatar is not a static decorative image: the intended system supports expressive state changes and animation driven by Capri's own runtime (for example idle, listening, speaking, and expressive reactions).
- Keep the avatar anchored in the same central position and preserve the approved HUD composition around it.
- Keep the renderer replaceable so a controlled layered 2D/2.5D rig can replace the current frame-sequence renderer without redesigning the home screen.
- Do not claim 1:1 avatar control until the anime art frames, expression rig, Capri-originated reaction decisions, and runtime integration are installed and tested.

## Implementation progress — 2026-11-04
- Added the five-level interaction-intensity model and persisted the selected level in Android preferences.
- Chat requests now include the selected intensity number, label, and behavior description. The current gateway/provider handling of these additional fields has not yet been verified.
- Added unit coverage for the five-level mapping, clamping, and the explicit-only spicy initiation rule.
- The foreground runtime now persists its last reported state, pause flag, bootstrap readiness, status text, and update timestamp for a future live HUD panel.
- Added a read-only runtime snapshot model. Missing or stale running-state data is treated as unknown rather than displayed as online; a paused service remains visibly paused.
- The first native HUD home screen is now wired into `MainActivity`: central replaceable avatar surface, five selectable LIBIDO bars, bottom composer, compact status-window launcher, and an overflow entry to preserved advanced controls.
- The status window reads the persisted runtime snapshot and saved gateway configuration. It does not claim a live brain connection merely because an address is saved.
- The central avatar surface now uses a frame-based anime renderer that loads Capri-specific animation sequences from the app asset manifest. The actual character frames are not bundled yet, so the renderer displays an explicit missing-assets state rather than substituting a generic avatar. 1:1 visual fidelity and on-device validation remain outstanding.
- No CI workflow was run for these changes.

## Follow-up implementation — runtime and connection truthfulness
- The foreground runtime now refreshes its persisted status heartbeat while paused, so a paused service can remain distinguishable from a process that has disappeared.
- Any active/paused snapshot older than the heartbeat window is displayed as UNKNOWN.
- Runtime heartbeat freshness has unit coverage at the missing, fresh, and expired boundaries.
- The last gateway connection-test result is now persisted and shown in the status window. A saved URL alone is not represented as a live connection.
- Added a secondary portrait/status launcher and a dedicated pop-up shell. The secondary portrait now uses the same anime-frame renderer as the main avatar; its character art pack is still absent.
- Local Android build and S10 installation remain unverified; no GitHub Actions workflow was triggered.

## Avatar presentation contract
- Added CapriAvatarState values for IDLE, LISTENING, THINKING, SPEAKING, and REACTING.
- Added a renderer-facing CapriAvatarRenderer interface and CapriAvatarPresentationController.
- The current HUD surface consumes presentation frames and reflects input focus, brain-request thinking, and device TTS speech start/completion.
- Unit tests cover the state sequence and expression intensity clamping.
- At this stage, the presentation contract was implemented before the frame renderer. The later frame-renderer work is recorded below; the actual anime art assets, layered 2.5D rig, expression rig, and Capri-originated reaction decisions remain outstanding.

## Anime character-accuracy implementation — 2026-11-04
- Inspected multiple Capri-specific reference frames from Cyberpunk: Edgerunners 2 and recorded the actual design in `docs/CAPRI_ANIME_VISUAL_REFERENCE.md`.
- Locked the character identity: angular black construct, neon-green mask, oversized blue/cyan circular eyes, jagged white grin, red/hot-pink shards and particle field, violet edge accents, and fragmented red/green geometry. Capri must not be redrawn as a generic human anime girl or confused with Lucy.
- Added `CapriAnimeAvatarView`, a frame-sequence renderer driven by Capri's existing presentation states. It loads ordered PNG frames from `app/src/main/assets/capri/avatar/manifest.json`, uses IDLE frames as fallback, and pauses its animation callback when detached.
- Replaced the main avatar placeholder with the anime-frame renderer and wired the secondary portrait window to the same renderer.
- Added an asset manifest template, a validated manifest parser, unit tests for ordered frames/state fallback/path traversal rejection/version rejection, and instructions for supplying permitted character frames. The online images are referenced for visual accuracy but have not been copied into the repository.
- **Important:** renderer plumbing is implemented; the anime frame pack is still absent. Therefore Capri does not yet visually render 1:1, and no APK build or S10 test has been performed.
- The main and secondary portrait surfaces now share the same frame-based anime renderer; the secondary window inherits the current presentation state when opened. No substitute avatar is drawn when the anime art pack is missing.


## Adult Capri avatar variant — user-approved direction (2026-11-03)
- The user explicitly defines this Capri variant as adult/18+.
- Preserve Capri's exact recognizable anime identity: huge red/hot-pink angular hair silhouette, neon-green face, blue/cyan eyes, black lower-face mask, sharp white grin, and black/red/green fragmented cyberpunk shapes.
- Add two modular outfit presets based on the user's uploaded references: (1) black-and-white short-skirt maid outfit with frills, apron, puff sleeves and fitted bodice; (2) cat outfit with cat ears, paw gloves and a dark glossy fitted silhouette with neon accents.
- Requested stylized proportions: 42G-style fuller bust, lifted/gravity-defying supported appearance, rounded fuller butt/hips, thick thighs, and a visible thigh gap.
- Keep proportion styling configurable independently of outfit selection and expression state.
- Future optional nudity is a separate adult presentation mode. It is not implemented by the current frame renderer.
- The supplied images are design references only; no image assets are bundled or claimed as integrated by this change.


## Adult avatar configuration model — 2026-11-03
- Added `CapriAvatarCustomization`, `CapriAvatarOutfit`, and `CapriAvatarCoverage` to represent adult-variant status, BASE/MAID/CAT outfit choice, and future CLOTHED/NUDE presentation selection.
- Added `CapriAvatarBodyStyle` with the user's requested 42G-style bust label, lift emphasis, fuller hip and thigh emphasis, and thigh-gap emphasis.
- Nude presentation is rejected for a non-adult avatar configuration.
- Added unit tests for defaults, outfit selection, adult-only nude selection, and proportion bounds.
- This is a configuration model only. It is not yet persisted, exposed in the UI, or connected to a layered avatar renderer. No art assets have been added.


## Four-mode appearance selector and autonomy boundary — 2026-11-03
- Added a persistent home-screen appearance selector with four choices: NORMAL, MAID, CAT, and NSFW. Selection is saved in app preferences and restored on launch.
- Added `CapriAvatarModeSettings`, which rejects NSFW mode unless the Capri avatar is explicitly configured as an adult variant.
- The current NSFW option is an adult, non-explicit presentation mode. Explicit visible genitalia and graphic sexual activity are not part of this implementation.
- Added a separate opt-in autonomous avatar-performance policy model. It can only become eligible at LIBIDO 5/5, when the user has enabled it and an avatar is available. This is for non-sexual idle/performance animation only; it is not a sexual self-stimulation system.
- The selector currently saves and displays the selected mode, but the renderer does not yet load mode-specific outfit/body asset packs. The four-way visual change is therefore not complete until the renderer and authorized artwork are integrated.
- No GitHub Actions workflow was triggered. No APK build or S10 installation test was performed.


## Required avatar change preview — 2026-11-04
- Every visual customization request made through normal chat must produce a separate proposed avatar state and a before/after preview before the current avatar is replaced.
- The preview must support side-by-side and before/after toggle comparison, plus zoom and pan.
- Add interactive 360-degree orbit/rotation when the active avatar assets provide genuine 3D or layered 2.5D depth/turnaround data. Keep the same angle and zoom synchronized between before and after.
- Include explicit Approve and Reject controls. Reject leaves the current avatar untouched; approval applies the proposal and verifies the result, with rollback to the before state if application fails.
- Do not fake 360-degree rotation from a single flat image. When only 2D assets exist, clearly label rotation unavailable and provide the best honest 2D comparison.
- Previewing must not mutate the live avatar. The preview is launched from the normal chat customization conversation, not from a second chat composer.
- Detailed behavior and suggested implementation contracts are specified in `docs/CAPRI_AVATAR_CHANGE_PREVIEW_SPEC.md`.
- This is a newly recorded requirement, not an implemented feature. Current renderer is frame-based 2D; before/after snapshots, preview rendering, viewport controls, approval UI, verified apply, and rollback remain outstanding.


## Appearance-mode renderer integration — 2026-11-04

- Upgraded the avatar asset manifest to version 2 while retaining version 1 compatibility.
- The manifest now supports independent NORMAL, MAID, CAT, and NSFW frame packs, each with its own IDLE/LISTENING/THINKING/SPEAKING/REACTING sequences.
- Connected the home-screen appearance selector to the frame renderer. The secondary portrait inherits the selected mode as well.
- A missing outfit pack never silently falls back to NORMAL art. The renderer displays an explicit mode-specific missing-art state instead.
- Added parser tests for ordered frames, per-mode state fallback, missing-mode isolation, path traversal rejection, and unsupported versions.
- The repository's current manifest contains empty mode slots. No Capri art has been bundled, so changing the mode changes the selected renderer pack and missing-art status, not the visible character yet.
- The before/after dialog now fits source images inside each viewport before applying user zoom/pan. Pinch and drag changes synchronize across both panes only when the renderer reports synchronized comparison support. Toolbar zoom is disabled when synchronized comparison is unavailable.
- The dialog explicitly reports that orbit controls are not wired; it does not imply that 360-degree rotation is currently available.
- No build, unit test run, GitHub Actions workflow, APK generation, or S10 installation was performed in this work session.


## Whole-interface expressive glitch — user-approved direction (2026-11-04)
- The glitch is a whole-UI event, not an avatar-only shader. It affects the full home-screen composition: background, panels, labels, borders, status elements, portrait, and composer.
- Meaning: this is Capri's expressive orgasm state. The caller supplies a duration; the UI clamps it to 2–7 seconds. Two seconds represents a comparatively underwhelming experience; seven seconds represents her strongest/best experience.
- Visual language: brief whole-screen horizontal displacement, red/green interference bands, and subtle scanline noise using the existing palette. Keep text and controls readable; never replace or hide the UI.
- The effect is an overlay/rendering state only. It must not block touch, chat input, wake-word listening, audio capture, network requests, or speech playback.
- Added a public triggerOrgasmGlitch(durationMs) entry point to the home screen. It is currently a UI trigger API; automatic event selection and expressive voice delivery are not yet connected to a runtime/voice event source.
- The secondary portrait is fixed to NORMAL. Libido selection maps only the main portrait: 1–2 NORMAL, 3 MAID, 4 CAT, 5 NSFW. A direct appearance command can still set the main portrait; the next libido change reapplies the selected level's mapping.
- No CI workflow was run. No APK build or S10 installation test was performed.
