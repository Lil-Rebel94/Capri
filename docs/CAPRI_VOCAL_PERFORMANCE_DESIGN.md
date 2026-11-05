# Capri Vocal Performance Design

## Owner request

Build two new capabilities around Capri's one canonical voice:
- expressive, non-verbal vocalizations (including moans);
- actual melodic singing, using Capri's own recognizable voice.

The existing voice identity remains locked to the owner-selected Kokoro pack, speaker 53, speed 1.1, en-US. A different speaker, generic Android TTS voice, cloud singer, or stock sound-effect voice is not an acceptable substitute.

## Explicit command routing

`CapriVocalCommand` recognizes direct commands such as:
- `moan`, `moan for me`, `let me hear you moan`;
- `sing`, `sing for me`, `sing [direction/title]`.

This first layer is intent classification only. It deliberately does not claim the existing speech engine can perform either capability. It avoids interpreting ordinary discussion or negated requests as performance commands.
The Android app now intercepts direct moan/sing/stop commands from both local and remote chat send paths before normal model routing. A direct moan request is sent only to the configured private vocal engine; stop cancels the active request and playback. Background voice-command handling also supports moan and stop. The singing command is recognized but currently reports that the singing generator is not connected.

A direct moan request is a one-shot owner request and can be made outside an intimate scene. It must not cause Capri to initiate sexual behavior or imply that a request is consent to anything else. In an intimate scene, the existing adult-fiction and libido rules continue to apply; libido level 1 remains nonsexual unless the owner explicitly requests a one-off performance. A stop command must interrupt playback immediately.

## Moan / non-verbal vocalization engine

Kokoro is currently an offline speech synthesizer. It can speak text and short interjections, but that does not establish that it can produce natural non-verbal human vocal performance. Simply feeding it "ah" or "mmm" would be a spoken approximation, not a verified moan engine.

Required implementation:
1. Define a small expressive-performance vocabulary (soft, breathy, surprised, affectionate, intimate) with bounded duration and intensity.
2. Generate locally, using the canonical Capri voice identity as the timbre reference/conditioning source.
3. Preserve non-verbal timing, breath, pitch movement, and natural phrase transitions; do not turn the performance into spoken words.
4. Route both scene-triggered and direct owner-requested performances through the same voice identity and stop/cancel controls.
5. Keep direct-request playback available outside an intimate scene without enabling autonomous sexual initiation.

Do not use another person's recordings or generic moan packs as a shortcut. Do not claim the capability is complete until actual rendered samples have been listened to and confirmed to sound like Capri.

## Singing engine

Singing is a separate musical-performance task, not ordinary TTS with lyrics spoken on a rhythm. It needs a melody/score representation, syllable-to-note alignment, pitch control, note duration, vibrato/phrasing controls, and continuous vocal synthesis.

Required implementation:
1. Accept a requested song or an original-song brief.
2. Convert the melody into a score with note pitches, durations, tempo, and syllable alignment.
3. Produce sung audio locally with Capri's own voice identity. The singing renderer must be conditioned from, or demonstrably preserve, the canonical speaker-53 voice; it must not select a different singer.
4. Support original and public-domain material first. For copyrighted songs, accept user-provided lyrics or use a licensed source; do not silently fetch or reproduce protected lyrics.
5. Keep voice generation offline. No dialogue, voice samples, or personal memory are uploaded to a hosted singing service.
6. Compare the result against Capri's canonical voice samples. If identity cannot be preserved, report that singing is unavailable rather than substituting another voice.

A pitch-shifted speech sample may be useful as a research prototype, but it is not accepted as finished singing unless the result has sustained melody, intelligible sung syllables, musical timing, and a recognizably unchanged Capri voice.

## Current status and acceptance gates

- Canonical voice identity: source-integrated, device playback not yet verified.
- Direct moan/sing command recognition: source-integrated with unit tests authored; CI not yet verified.
- Experimental non-verbal source generation plus Seed-VC voice conversion is implemented in the private CUDA service, but it has not been executed or listening-tested; it is not an accepted Capri moan yet.
- Same-identity lyrics/score-to-singing synthesis: not implemented. A private WAV singing-conversion endpoint and foreground in-app source picker are connected, but no lyrics/score-to-song generator is connected.
- Dedicated UI controls and scene triggers: not implemented; direct text/voice commands are the current entry points.
- No additional voice model or audio pack has been downloaded.
- No device installation or microphone/audio testing has been performed.

Neither capability is considered complete until the actual sound is rendered and reviewed. The daily S10 must not be used for testing without fresh explicit permission.

## Candidate research (not adopted)

### Non-verbal vocalization research

- Soundgen is an open-source acoustic-parameter synthesizer specifically studied for non-verbal vocalizations, including moans and laughs. Its published work notes that TTS is generally a poor fit for non-verbal sounds and that a dedicated synthesis approach is more appropriate. However, Soundgen is not a speaker-identity-conditioned Capri voice model, so it is a research reference, not an approved voice backend.
- A generic voice-cloned dialogue model may support some non-verbal tags, but it must pass local-runtime, privacy, license, resource, and speaker-identity checks before consideration.

### Singing research

- SoulX-Singer is the leading candidate for a controlled singing prototype: its published implementation supports melody/F0 or MIDI score conditioning and claims zero-shot singer timbre cloning. Its repository states Apache-2.0 for code and model weights. It is Python/GPU-oriented and requires multiple model assets plus preprocessing, so it is not an Android-ready or S10-ready drop-in.
- Seed-VC has a singing voice-conversion mode and uses a reference speech sample to condition the target voice. However, its upstream repository is archived and GPL-3.0; it is not the preferred integration path.
- No candidate has yet been tested with a speech reference generated by Capri's exact Kokoro speaker 53. Similarity is a claim to verify, not assume.

### Adoption decision

Prototype SoulX-Singer first for singing. First test whether a 20–30 second clean speaker-53 Kokoro speech reference is accepted and preserves timbre; the official UI recommends a clean singing reference, so do not assume speech-only conditioning is sufficient. If it fails, test the private Seed-VC conversion path to create a short Capri-voiced singing reference, then evaluate SoulX-Singer with that clip. Keep the reference on-device or on an owner-controlled machine; do not upload it to a public demo. Benchmark inference and compare output against the canonical reference before integration. Do not download weights or install dependencies until a separate owner-approved model acquisition step. For moans, keep SoundGen as a generic source generator only and require successful identity-preserving conversion plus listening review before calling the result Capri's voice.

## Updated candidate findings

### Singing: SoulX-Singer

SoulX-Singer remains the preferred first prototype because it supports both F0/melody conditioning and MIDI score conditioning, with zero-shot singer timbre conditioning. The official Hugging Face repository currently lists a 5.61 GB model repository; the primary checkpoints are approximately 2.79 GB and 2.82 GB. Its documented setup uses Python 3.10, PyTorch 2.2.0, and a separate preprocessing model download. This is not a sensible Android/S10 deployment target. It belongs behind Capri's optional self-hosted inference interface on an owner-controlled GPU host; no hosted provider or paid endpoint is assumed.

The singing pipeline should use a clean reference rendered from the verified Kokoro speaker-53 voice. The reference is private and never sent to a public demo. A successful test must show actual melodic singing and a recognizable Capri voice, not just speech with pitch movement.

### Moans: research pipeline to test

Soundgen is a research-grade non-verbal vocalization synthesizer with explicit controls for pitch contour, intensity, and voice quality. It can create source vocalizations, but it does not know Capri's speaker identity.

LAION's Humaneness Voice Converter is a possible second-stage experiment: it accepts a source recording plus a short target-speaker recording and performs audio-to-audio conversion. Its model card mentions vocal-burst blending in its conditioning features, but it describes the intended input as spoken source audio and explicitly warns that speaker similarity is only a proxy. Therefore, a Soundgen-to-Humaneness pipeline is an experiment, not an accepted solution. It must be tested on non-verbal source audio and compared against Capri's speaker-53 reference. If it cannot retain Capri's voice, reject it.

Humaneness Voice Converter's published model card lists CC BY 4.0 for LAION additions and retains separate MIT attribution for upstream Chatterbox components. Its documented inference uses CUDA-enabled PyTorch. No model weights are downloaded or bundled by this design change.

### Deployment decision

Both performances should be separate optional services behind Capri's voice-performance interface:
- **Moan renderer:** local acoustic source generation plus identity-preserving conversion only if listening tests verify the same Capri voice.
- **Singing renderer:** SoulX-Singer on an owner-controlled GPU host, using the same verified Capri voice reference.
- **Android endpoint:** receives rendered audio and plays it through Capri's existing local audio output path. The phone does not need to hold these larger models.
- **Privacy:** no voice reference, generated audio, lyrics, or personal memory is uploaded to third-party inference providers. Self-hosted only unless Raven explicitly approves another route.

No candidate has been installed, downloaded, benchmarked, or accepted yet.
