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
- Android system TTS may remain an explicitly identified fallback, never a silent substitute.

The Kotlin API exposes `OfflineTts`, `OfflineTtsKokoroModelConfig`, `GenerationConfig`, `generate(text, sid, speed)`, `numSpeakers()`, and `release()`.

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
- The Android app still uses Android `TextToSpeech` in foreground and background; it does not yet run Kokoro.
- No sherpa-onnx Android AAR, Kokoro model assets, or shared speech-output adapter has been added. The current foreground and background speech paths still use Android system TTS.
- No model has been downloaded, and no build, test, or Android device verification has been performed.
