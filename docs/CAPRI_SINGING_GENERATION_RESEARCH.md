# Capri Singing Generation Research

**Status:** Research recommendation only. No model, voicebank, or checkpoint has been downloaded or installed.

## Goal

Capri must generate actual melodic singing in her one canonical speaker-53 voice. Spoken lyrics, pitch-shifted speech, or a generic singer substituted for Capri do not meet the acceptance requirement.

## Best current candidate: SoulX-Singer

The official SoulX-Singer project now provides both:
- **SVS:** zero-shot singing synthesis with melody/F0 or score/MIDI control, lyrics, and reference-voice conditioning.
- **SVC:** audio-to-audio singing voice conversion that aims to preserve the source melody, rhythm, and lyrics while transferring the reference singer's timbre.

The upstream project states that its code and model weights use Apache-2.0. It supports English, Mandarin, and Cantonese. The current UI exposes a reference-voice prompt of up to 30 seconds and a target melody/lyrics source of up to 60 seconds. This is a better current candidate than the older Seed-VC-only plan because it offers both synthesis and conversion under one maintained project.

### Critical reference-audio question

SoulX-Singer's SVC guidance recommends a clean, clear *singing* prompt. Capri's canonical Kokoro speaker-53 pack is a speech voice, not a trained singing voicebank. Do not assume a spoken Kokoro reference will preserve Capri's identity well in SoulX-Singer. Test it privately before adoption.

The likely prototype is:
1. Render a clean speaker-53 reference locally from Capri's existing Kokoro pack.
2. Test it as the reference-voice prompt for SoulX-Singer on a short original melody.
3. Compare voice similarity and singing quality against the canonical spoken reference.
4. If speech-only reference is inadequate, test a controlled bootstrap: convert a short licensed source singing clip to speaker 53 using the existing private Seed-VC SVC path, then use that converted clip as SoulX-Singer's singing reference. This is an experiment, not an assumed solution.
5. Keep lyrics and audio private and owner-controlled.

SoulX-Singer is a GPU-oriented Python service, not an Android/S10 drop-in. Its inference and preprocessing assets are separate downloads. No hosted demo or third-party inference provider is approved for Capri's private voice.

## Existing Seed-VC path

The current Capri branch contains a private Seed-VC singing-conversion prototype. Upstream documents zero-shot singing voice conversion with a 1–30 second speech reference, which is useful for bootstrapping Capri-voiced singing from a source singer.

Constraints:
- Upstream Seed-VC was archived on 2025-11-21 and is GPL-3.0. Keep it isolated and review obligations before redistributing or packaging it.
- The current Capri service requires an NVIDIA CUDA GPU and has not been run or listening-tested.
- Conversion may alter timbre without perfectly preserving identity; evaluate speaker similarity and musical content separately.
- The current Android UI does not yet provide a complete lyrics/score-to-song workflow or a singing-source import/conversion flow.

## Other candidates

### OpenUtau + DiffSinger

OpenUtau is MIT-licensed and supports DiffSinger. Its documentation says rendering defaults to CPU, with DirectML available for supported Windows GPUs. A compatible English voicebank could create a source singer, then Seed-VC could convert it to Capri. This remains a fallback if SoulX-Singer is too resource-heavy or difficult to condition from a speech reference. Voicebanks are separate assets with individual licenses; check each license before adoption.

### VocalRender

VocalRender is an Apache-2.0 score-native singing synthesizer with lyrics, pitches, note values, tempo, and a short voice reference. The released checkpoint currently works best with Mandarin, and each checkpoint is about 9.5 GB. It is not the first choice for Capri's English singing path because of its current language focus and resource requirements.

## Recommended next step

Prototype SoulX-Singer first on a suitable private GPU host, without downloading weights until a separate owner-approved model-acquisition step:

1. Confirm model and preprocessing asset sizes, dependencies, and license.
2. Test whether a 20–30 second clean speaker-53 Kokoro reference works as a timbre prompt.
3. Generate a short original melody with original lyrics or public-domain material.
4. Listen-test pronunciation, melody retention, timing, artifacts, and whether the result is recognizably Capri.
5. If the speech reference fails, test the Seed-VC singing-reference bootstrap described above.
6. Keep the capability experimental until Raven confirms the output sounds right.

Do not download multi-gigabyte weights or use paid/cloud singing services without separate owner approval.
