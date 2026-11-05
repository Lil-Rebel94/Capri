# Capri Integration Track

**Working branch:** `raven/integration-2026-11-05`  
**Integration baseline:** `raven/persistent-internal-state`  
**Created:** 2026-11-05

## Purpose

This branch is a non-destructive integration workspace. It preserves the existing feature branches and does not merge into `main` or install anything on a phone. Raven has authorized GitHub Actions verification for this integration branch only.

## Confirmed baseline

The persistent-internal-state branch is the safest current base because it descends directly from `raven/owner-consent-workflow` and includes the owner-confirmed hybrid architecture:

- Galaxy S10 as Capri's primary Android interface and endpoint.
- Remote AI Horde inference for explicitly approved public, non-sensitive conversations.
- Separate local GGUF inference for private/offline conversations.
- No silent route switching or automatic fallback.
- llama.cpp/JNI source integration exists, but real model inference on the S10 is unverified.
- Persistent internal-state code and unit tests are present.
- A canonical Kokoro speaker-53 voice identity is present, but device playback is unverified.

## Branch findings

- `raven/persistent-internal-state` is seven commits ahead of `raven/owner-consent-workflow`.
- PR #7 contains the persistent internal-state work and has not been verified on an S10.
- PR #6 contains direct vocal-request routing, cancellation, a private vocal-engine proxy, and a Seed-VC/SoundGen prototype. Its own description explicitly says natural moan synthesis and melodic singing are not complete, and the work is not merged.
- `raven/vocal-performance-work` has a divergent history relative to the persistent-state baseline. Its README describes a local-first architecture and says llama.cpp is not implemented, contradicting the later owner-confirmed hybrid architecture and the actual JNI source on the integration baseline. Do not merge that branch wholesale.
- `raven/capri-identity-capability-charter` is an ancestor of `raven/owner-consent-workflow`, which is an ancestor of the persistent-state baseline. The identity charter and the owner-consent/background-runtime foundation are therefore already included in this baseline.
- `raven/fix-expiring-owner-grants` is a separate divergent line of development. Its task-bound authorization ledger and task scheduler are not present in this baseline; their specific expiry protections remain deferred for architectural reconciliation.
- The default `main` branch currently contains only a minimal README. Do not treat it as the current development baseline.

## Integration order

1. Preserve this branch as the isolated integration workspace.
2. Compare PR #3/#4/#5/#6/#7 and their dependencies against this baseline. Identify exact missing commits/files and overlapping files before porting.
3. Integrate the vocal feature in small slices. Keep voice samples, reference audio, and inference local to the owner's private engine. Keep the canonical speaker identity fixed; fail visibly rather than substitute another voice.
4. Reconcile README and architecture documentation with the hybrid design.
5. Review internal-state persistence, encryption boundaries, prompt injection points, lifecycle, and reset/clear controls.
6. Run the authorized integration-branch GitHub Actions workflow; keep all other branches and `main` outside this authorization.
7. Only after code verification, prepare an installable APK and clearly distinguish CI build success from actual S10 installation, playback, and inference tests.

## Acceptance boundaries

- A parser recognizing "moan" or "sing" is not synthesis.
- A WAV conversion endpoint is not proof of natural moans or melodic singing.
- Kokoro speech playback is not proof that speaker 53 is audible and correct on the S10.
- A compiled JNI library is not proof that a GGUF model runs on the S10.
- A successful APK build is not a device test.
- No feature is marked complete without evidence from its relevant acceptance test.

## Protected operations

GitHub Actions is authorized only for `raven/integration-2026-11-05`. PR merge, production deployment, model download, remote audio upload, phone installation, permission change, and device-control operations are not authorized by this integration branch. Consequential operations remain separate, explicit decisions.

## Work completed on this branch

- Created this isolated branch from the persistent-state baseline; existing feature branches and `main` remain untouched.
- Ported the direct moan/sing/stop parser and added stop-command regression coverage.
- Wired one-shot moan requests into the foreground chat path and persistent background voice-command path.
- Added cancellation for in-flight vocal requests and active audio playback.
- Connected the authenticated brain-gateway proxy routes for moan and WAV singing conversion, including the multipart dependency and focused proxy tests.
- Kept the private GPU engine separate from the brain gateway and Android APK.
- Extracted the approved portrait already embedded in the 2160p HUD sample into a bundled Android asset and connected it to the main avatar viewport and secondary image. The image is local/static with a subtle idle pulse; it is not yet a live 2D/2.5D animated avatar.
- Extended encrypted internal-state continuity into the persistent background runtime. Background local prompts now receive the saved compact state, owner voice-command events update it, and response success/failure is recorded. This context remains local-only.
- The local foreground chat already injects the same continuity context; remote AI Horde requests do not receive it.

## Current voice limitations

- The private SoundGen/Seed-VC moan pipeline is present as experimental source code, but has not been executed or listening-tested.
- Singing currently means conversion of an owner-provided WAV performance into the reference voice. Text/title-to-song generation is not implemented.
- The private service requires an NVIDIA CUDA GPU and a locally generated speaker-53 reference WAV. No reference WAV or model checkpoints are committed.
- The Android path can request a moan when valid HTTPS gateway credentials and a configured private engine are available. Foreground `sing` opens a WAV picker and converts the selected file through the private engine; it does not generate songs from lyrics or titles. Background mode cannot open the file picker. The background service requires explicitly saved encrypted gateway credentials.
- No APK build, Android unit-test run, Python test run, gateway deployment, GPU inference, or S10 device test has been performed on this branch.
- A source-level integration checklist passed 12/12 checks for command routing, cancellation, background continuity, gateway routes, CUDA-preserving bootstrap, and avatar wiring. This is not a Kotlin/Python compilation or test run.

## Deferred branch reconciliation

PR #4's `raven/fix-expiring-owner-grants` branch contains a separate authorization-ledger and task-scheduler implementation that is absent from the current owner-consent baseline. It is not a small patch against the current `CapriOwnerApprovalCoordinator` / execution-broker design. Do not merge it wholesale or duplicate two authorization systems. Review its expiry and task-binding invariants against the current approval architecture before deciding whether to port the specific protections.

- Research identified SoulX-Singer as the preferred next singing prototype: its upstream offers lyrics/score-conditioned singing synthesis and singing voice conversion under Apache-2.0. A spoken speaker-53 reference may not be sufficient; test reference compatibility before adoption. Seed-VC remains a legacy experimental conversion path. See [the singing-generation research note](CAPRI_SINGING_GENERATION_RESEARCH.md).
