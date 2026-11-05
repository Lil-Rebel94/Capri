# Capri Singing Generation Research

**Status:** Research recommendation only. No model, voicebank, or checkpoint has been downloaded or installed.

## Goal

Capri must sing actual melodies in her one canonical speaker-53 voice. Spoken lyrics, pitch-shifted speech, or a generic singer substituted for Capri do not meet the acceptance requirement.

## Candidate pipeline

### 1. Generate a source singing performance

Use OpenUtau with a compatible DiffSinger voicebank to render lyrics against an explicit MIDI/score. OpenUtau is MIT-licensed and supports DiffSinger. Its documentation says rendering defaults to CPU, with DirectML available for supported Windows GPUs. Voicebanks are separate assets with their own licenses; OpenUtau does not provide a default singer.

The source voicebank does not need to sound like Capri if the next stage can preserve the melody and convert the vocal timbre. However, its license and allowed use must be checked individually before adoption.

### 2. Convert the source singer to Capri

Use the private Seed-VC singing-conversion stage with the locally generated Kokoro speaker-53 reference WAV. The upstream Seed-VC project documents zero-shot singing voice conversion using a 1–30 second reference speech sample. The existing Capri service uses F0-conditioned singing conversion and never sends audio to AI Horde.

Important constraints:
- Upstream Seed-VC was archived on 2025-11-21 and is GPL-3.0. Keep it isolated and review obligations before redistributing or packaging it.
- The current Capri code requires an NVIDIA CUDA GPU and has not been run or listening-tested.
- Conversion may alter timbre without perfectly preserving identity; speaker similarity and musical content must be evaluated separately.
- The current Android UI does not yet provide a complete lyrics/score-to-song workflow or a singing-source import/conversion flow.

## Alternatives considered

### VocalRender

VocalRender is a score-native singing synthesizer with an Apache-2.0 model card. It takes lyrics, score pitches, note values, tempo, and a short singing reference; its released checkpoint currently works best with Mandarin and each checkpoint is about 9.5 GB. It is not the first choice for Capri's English singing path because of its current language focus, large model size, and need for a clean singing reference.

### Direct Capri DiffSinger voicebank

Training a custom DiffSinger voicebank for Capri would require a suitable singing dataset of the target voice, recording/labeling work, and GPU training. The existing Kokoro speech pack is not a singing dataset and cannot simply be relabeled as one. Do not claim the TTS pack itself is a singing voicebank.

## Recommended next step

Prototype the two-stage pipeline on a suitable private GPU host:

1. Select an English-capable DiffSinger voicebank only after confirming its individual license.
2. Render a short original melody with original lyrics or public-domain material in OpenUtau.
3. Convert that WAV through the private Seed-VC singing endpoint using Capri's local speaker-53 reference.
4. Listen-test pronunciation, melody retention, timing, artifacts, and whether the result is recognizably Capri.
5. Keep the capability marked experimental until Raven confirms the output sounds right.

Do not download multi-gigabyte weights or use paid/cloud singing services without separate owner approval.
