# Capri Voice Design and Android Integration

## Owner-selected voice

Raven selected the voice heard in the Capri Desktop greeting samples. Preserve that exact voice identity; do not substitute a generic Android voice.

The desktop source defines the free local voice pack `capri-voice-1` using sherpa-onnx Kokoro. The `Her own` preset declares speaker ID 53, speed 1.1, US English. Bright is speaker 2, Sly is 6, and Sharp is 21 (British English). Optional cloud providers are separate and will not be used by Capri Android by default.

The desktop pack manifest identifies:
- Archive: https://github.com/lachydotmcg/capri-desktop/releases/download/voice-pack-1/capri-voice-1.zip
- Size: 316,041,808 bytes
- SHA-256: `9fae085696d68a580d6b1a953d7b253129bfe506a2c016421b306b7237d3214c`
- Assets: `model.onnx`, `voices.bin`, `tokens.txt`, both English lexicons, and the complete `espeak-ng-data` directory.
- The pack also contains Windows DLLs. They are not Android libraries and must not be copied into Capri Android.

Source inspected: `lachydotmcg/capri-desktop/app/Voice.cs` and `app/VoicePack.cs`.

Important speaker validation: desktop code queries the model's speaker count and silently substitutes speaker 0 if a selected ID is out of range. A generic sherpa-onnx Kokoro example describes 53 speakers indexed 0–52. Therefore Android must query `numSpeakers()` and require a count greater than 53 before using speaker 53. If the exact desktop pack reports fewer than 54 speakers, show an explicit compatibility error; never silently substitute another voice.

## Android implementation target

- Runtime: sherpa-onnx v2.0.1 Kotlin API, pinned to source commit `af2d8d81dbfa61c4cea4c568da78f3982edca005`, Apache-2.0.
- Android AAR: 47.2 MiB; SHA-256 `a8d09d1d32f3eb8520482c6d3d43fae674681c5b050385967c70a3c2c9bf0ee7`.
- Capri targets arm64-v8a only. Inspect AAR contents and final APK ABI filtering before adoption.
- Model: exact local desktop Kokoro pack, after owner-initiated import, full archive hash verification, safe ZIP path validation, and required-file validation.
- Voice: speaker ID 53, speed 1.1, US English.
- Output: locally generated PCM through Android audio output.
- Android system TTS is not an acceptable fallback voice. If the canonical Kokoro voice cannot initialize, Capri must report that speech is unavailable rather than speak in a different voice.

The Kotlin API exposes `OfflineTts`, `OfflineTtsKokoroModelConfig`, `GenerationConfig`, `generate(text, sid, speed)`, `numSpeakers()`, and `release()`.

## Voice identity lock and future evolution

Capri has one voice, not a selectable voice library:
- Canonical preset: `Her own`
- Canonical model pack: `capri-voice-1`
- Engine family: local sherpa-onnx Kokoro
- Speaker ID: `53`
- Speed: `1.1`
- Locale: `en-US`

The Android source now contains `CapriVoiceIdentity`, a single immutable profile and speaker-count gate. A runtime must confirm at least 54 speakers before synthesis. If speaker 53 is unavailable, it must fail visibly; it must never fall back to speaker 0, Android system TTS, or another preset. Unit tests cover the identity values and the no-substitution rule (authored, not executed).

### Evolution means refinement, not replacement

Future voice enhancement should improve naturalness while preserving the recognizable identity Raven selected. The baseline is the exact original voice pack and its approved reference samples. Candidate improvements may explore better prosody, breath and pause timing, expressive range, pronunciation, smoother transitions, and a higher-quality compatible synthesis pipeline.

A candidate is not accepted merely because it sounds more realistic. It must:
1. Be compared against the original baseline using the same text and conditions.
2. Preserve the recognizable vocal identity, not just the same speaker number.
3. Be evaluated across ordinary conversation, questions, excitement, tenderness, frustration, and longer speech.
4. Keep voice generation local; do not upload private dialogue or voice samples to hosted TTS services.
5. Be presented to Raven for explicit approval before becoming the active voice.
6. Keep the original voice pack and a rollback path intact.

Capri may research and propose improvements, but must not silently retrain, replace, or activate a new voice. A different speaker, voice pack, or synthetic identity is not an enhancement and is not permitted by this design.

## Human-natural conversation and timing

Capri's target is a socially fluent, humanly natural construct—not a generic assistant that waits silently for a completed request and then emits a monolithic answer. Her character should lead the interaction; AI is the underlying reasoning architecture.

Conversation behavior:
- Use short acknowledgements, reactions, and transitions when they fit the moment (for example, "mhm", "heh", "oh, hang on", or "okay, choom"). Vary them and do not prepend them mechanically.
- For genuine processing delays, one brief spoken acknowledgement may fill the gap. It must reflect a real wait, never invent progress, and must not repeat during the same turn.
- A brief request should receive a brief, playful acknowledgement; a complex request may receive a more thoughtful one.
- Do not use text stage directions such as "*giggles*" as though Kokoro can perform them. Until expressive laugh synthesis exists, use natural vocalizable reactions such as "heh".
- Keep the owner's chosen Kokoro identity and speaker 53. No generic system TTS or substitute voice.

Target conversation pipeline:
1. Local wake-word detection and bounded microphone pre-roll.
2. Streaming speech recognition with partial hypotheses while Raven is speaking.
3. Endpointing after a configurable 2–5 seconds of silence, with protection against mistaking natural pauses for turn completion.
4. Incremental model generation so the first useful response tokens can be prepared before the entire answer is complete.
5. Phrase/chunk-level Kokoro synthesis and playback, allowing speech to begin while later response chunks are still being generated.
6. Echo cancellation and barge-in detection so Capri can hear an intentional interruption without transcribing her own voice.

Current limits: Android `SpeechRecognizer` currently requests no partial results, and its partial callback is empty. `CapriCommandEndpointing` is a tested policy component for a future local PCM pipeline, not a microphone/STT integration. Kokoro currently generates the complete audio buffer for each `speak()` call before playback; `AudioTrack` writes that buffer in chunks, which is playback streaming, not incremental speech synthesis. The new filler path is a limited bridge: during a slow local voice response, it can speak one short acknowledgement after 1.4 seconds if the canonical Kokoro engine is ready, then the final answer cancels or cuts it off. Full streaming recognition, generation, synthesis, and interruption remain future integration work.

## Required Android work

1. Add the pinned sherpa-onnx v2.0.1 Android runtime without modifying the llama.cpp runtime. Include only the arm64-v8a native libraries.
2. Add an owner-controlled import flow for the desktop ZIP. Verify the full archive SHA-256, reject path traversal, extract only model assets to app-private storage, validate files, and skip Windows DLLs.
3. Build one shared `CapriSpeechOutput` used by foreground chat and `CapriRuntimeService`. It owns serialized native TTS, validates speaker count, and preserves background speech, completion, cancellation, wake-echo suppression, and avatar speaking state.
4. Initialize off the main thread, bound text length and memory, cancel queued work on Power Off, and release native memory on shutdown or critical memory pressure.
5. Add an owner-triggered voice preview and visible install/initialization status. Never download the 316 MB model pack or runtime silently.
6. Keep all voice generation local. Do not send dialogue or audio to a hosted TTS provider.
7. Verify on a spare/representative Android device before default activation. Do not test or install on Raven's damaged daily S10 without fresh explicit permission.

## Current implementation status

- Voice identity and desktop preset values are identified from source.
- Speaker 53 still requires validation against the exact model's reported speaker count.
- `CapriVoicePackImporter` verifies the exact desktop archive size and SHA-256, copies the verified archive before extraction to avoid source-stream changes, extracts only model/eSpeak assets into app-private staging, rejects unsafe paths, enforces size limits, and atomically activates the imported pack.
- The home status panel now has a VOICE entry. Its owner-triggered manager opens Android's document picker, imports the selected official ZIP on a worker thread, and displays verification/install status. The app records the verified archive hash and extraction totals locally. Import is never automatic and does not download anything.
- Foreground chat, voice preview, and background runtime replies now route through `CapriSpeechOutput`; Android `TextToSpeech` has been removed from those paths. Kokoro initialization and actual audio playback are source-integrated but remain unbuilt and unverified.
- The pinned sherpa-onnx v2.0.1 AAR dependency is configured through the exact GitHub release asset name and checksum (`a8d09d1d32f3eb8520482c6d3d43fae674681c5b050385967c70a3c2c9bf0ee7`). Gradle will retrieve it when a build resolves dependencies; it is not vendored into the repository.
- The shared speech adapter and both foreground/background integrations are authored. The adapter refuses an unverified/missing pack, requires at least 54 Kokoro speakers, selects speaker 53 at speed 1.1, uses US English, and has no Android TTS or alternate-speaker fallback.
- The voice manager checks all required model/lexicon/eSpeak assets and initializes Kokoro after a verified import. The chat composer no longer exposes a redundant microphone toggle.
- No Kokoro voice model ZIP has been downloaded or imported by this work. Raven must select the original desktop ZIP in Capri's VOICE manager; the app never downloads it automatically.
- A branch-specific GitHub Actions workflow now runs `:app:testDebugUnitTest` and `:app:assembleDebug`, then uploads the debug APK with one-day retention. The workflow has been committed, but this session cannot dispatch or inspect push-triggered run results; no successful APK build is confirmed yet.
- No local build or test has been performed because this environment has no Gradle installation or Android SDK. No Android device verification has been performed. The daily S10 has not been touched. Treat compile/runtime compatibility as unverified until CI succeeds and a safe device test succeeds.
