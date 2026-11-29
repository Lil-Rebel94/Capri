# Capri integration track

**Status:** Integrated development candidate; not a release build  
**Working branch:** `raven/capri-integrated-continuity-2026-11-28`  
**UI baseline:** `raven/svg-native-home-replacement` at `100ad7c68e422b4175714bcd46d9f0aabcb9b1bd`  
**Prior continuity baseline:** `raven/integration-2026-11-05` / `raven/persistent-internal-state`

## Objective

Keep one coherent Android-first Capri candidate while preserving the earlier feature branches. Do not merge into `main`, deploy a server, download model weights, install on a phone, or run hosted builds as part of this integration pass.

## Architecture that must remain intact

- Capri is an Android-first companion; the Galaxy S10 5G is the primary target endpoint.
- The AI architecture is hybrid: local GGUF inference for private/offline conversation, AI Horde only for a freshly owner-confirmed public/non-sensitive request.
- Local and remote routes remain separate. There is no silent fallback between them.
- Explicit memory notes and encrypted internal continuity are local-only. Neither is attached to AI Horde requests.
- Voice identity remains the owner-selected Kokoro speaker 53. Missing voice assets must fail visibly rather than substitute another speaker.
- Consequential device actions remain owner-authorized, scoped, time-bounded, and subject to Android/target-device permissions.
- Capri retains her own name, identity, and character. Capability ambition does not justify pretending an unimplemented or unverified feature works.

## Integration work now present on this branch

- The approved SVG home shell, native chat drawer, profile controls, avatar/Relic assets, and local/remote route selection from the SVG UI branch.
- Encrypted app-private internal continuity state and bounded compact memories, restored from the persistent-state line.
- Foreground local chat records compact owner feedback and response outcomes, then includes the continuity context in local prompts.
- Background local voice chat shares the same encrypted state store and prompt context.
- Remote chat may update compact local interaction/outcome signals, but continuity state and explicit memory are not sent in its payload.
- The profile drawer now exposes a CONTINUITY panel with review, clear-memories, and reset controls.
- AI Horde model discovery is available from the connection setup UI; it only lists candidates and never approves them in the gateway allowlist.
- README and integration notes distinguish implemented source from capabilities that still need device or service verification.
- The singing-generation research and owner Netrunner vision notes are retained in the repository.
- The Takeover/Anthem protocol and authenticated device-access/audit specifications are retained and linked from README.

## Branch and pull-request map

- `main` is still the minimal original scaffold. It is not the current development baseline.
- PR #8 contains the later approved SVG home/chat interface and related assets.
- PR #7 contains the encrypted internal-state foundation. Its continuity logic is now ported into this candidate rather than merging its older UI wholesale.
- PR #6 contains experimental vocal routing and a private GPU voice-engine prototype. The source is present, but output quality is not listening-tested.
- PR #2's Takeover/Anthem protocol is retained as a specification. It does not implement remote agents, microphone control, or synchronized multi-device playback.
- PR #4's authenticated device-access/audit architecture is retained as a specification. Its separate task scheduler and grant ledger are not merged: reconcile expiry and task-binding invariants with Capri's current approval coordinator/execution broker before porting code. Do not create a second authorization system.
- PR #9 was an exploratory draft attempting to merge the older integration branch into the SVG branch. It is not the final integration path because the branches overlap and GitHub reports it as non-mergeable.

## Verification status

**Not yet verified on this candidate:**
- Android/Kotlin compilation and unit tests after the continuity/UI integration.
- Python gateway tests on the current branch.
- Android instrumented tests.
- Installation, layout, keyboard, microphone, and chat-drawer behavior on the Galaxy S10 5G.
- Real GGUF import, model loading, inference speed, memory pressure, and thermal behavior on the S10.
- Kokoro speaker-53 playback on the S10.
- Live authenticated AI Horde inference through a deployed HTTPS gateway.
- Private GPU vocal-engine setup and listening tests.
- Legacy encrypted-data migration and reset behavior on a real device.

Earlier PR #8 reported Android unit tests and debug APK assembly passing for its cited commit. That result does not verify this newer merged candidate.

## Local verification workflow

Run from the repository root on the development PC with JDK 17, Android SDK Platform 35, Build Tools 35.0.0, Gradle 8.9, Python 3.12, and the dependencies in `brain/requirements.txt`:

- Windows PowerShell: `./scripts/verify-local.ps1`
- macOS/Linux/Git Bash: `bash scripts/verify-local.sh`

This runs Android unit tests, assembles the debug APK, then runs the Brain gateway tests. Preserve the local Gradle/Python caches and run one build at a time on older hardware.

GitHub Actions, Codespaces, hosted builds, and remote artifacts are intentionally not used for routine development. Do not dispatch or trigger them without Raven explicitly changing that instruction.

## Remaining acceptance work

1. Run the local verification script on the development PC and fix every compiler/test failure before calling this candidate buildable.
2. Install the resulting APK on the S10 and verify the home screen, Relic/avatar mapping, chat drawer, keyboard, microphone permissions, power controls, and persistence across restarts.
3. Verify local GGUF import/approval/load/inference using the intended model and measure RAM, latency, and thermals.
4. Verify Kokoro speaker 53 playback and stop/cancel behavior on the phone.
5. Verify the HTTPS Brain gateway and AI Horde route end-to-end using a model ID Raven explicitly approves; confirm local notes and continuity never appear in remote payloads.
6. Evaluate the private GPU vocal engine by listening to real output. The current SoundGen/Seed-VC path is experimental; a WAV conversion endpoint is not proof of natural vocal performance or lyrics-to-song generation.
7. Reconcile PR #4's task-bound expiry protections with the existing owner-approval design without duplicating brokers or stores.
8. Keep device takeover, Netrunner scanning/exploitation, autonomous code generation, extension sandboxing, multi-device pairing, live avatar animation, and Xbox compute integration labeled by their actual implementation/verification level.

## Release rule

A source file, UI control, endpoint, test, or design document is not proof of a working capability. Record each feature as documented, implemented, built, unit-tested, integration-tested, device-tested, or production-observed. Do not promote a capability to AVAILABLE without the appropriate real verification evidence.
