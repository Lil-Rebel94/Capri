# Capri Voice Design and Android Integration

## Owner-selected voice

Raven selected the voice heard in the Capri Desktop greeting samples. Preserve that exact voice identity; do not substitute a generic Android voice.

The desktop repository's source distinguishes two paths:
- **Optional cloud path:** ElevenLabs (and other selectable providers) can be configured with a user-provided key and remote audio generation. Capri Android will not use this path by default because Capri is intended to remain local-first and must not introduce a paid service or send private dialogue to a hosted voice provider.
- **Project-provided free local voice:** the bundled `capri-voice-1` pack, using sherpa-onnx Kokoro. The desktop README describes this as Capri's own free voice and says Kokoro stays the default; cloud providers are optional. Its `Her own` preset uses speaker ID **53**, speed **1.1**, US English. Other desktop presets are Bright (2), Sly (6), and Sharp (21, British English).

The local pack manifest in the desktop source identifies:
- Pack name: `capri-voice-1`
- Archive: `https://github.com/lachydotmcg/capri-desktop/releases/download/voice-pack-1/capri-voice-1.zip`
- Archive size: 316,041,808 bytes
- SHA-256: `9fae085696d68a580d6b1a953d7b253129bfe506a2c016421b306b7237d3214c`
- Required model assets: `model.onnx`, `voices.bin`, `tokens.txt`, `lexicon-us-en.txt`, `lexicon-gb-en.txt`, and `espeak-ng-data/phontab` (plus the rest of the espeak-ng data directory required by the runtime).
- Windows-only DLLs in that desktop pack are not Android libraries and must not be copied into the Android app.

Source inspected: `lachydotmcg/capri-desktop/app/Voice.cs` and `app/VoicePack.cs`. The desktop implementation constructs a sherpa-onnx Kokoro TTS config and calls the native offline TTS generator with the selected speaker ID and speed.

## Android implementation target

Use the same offline Kokoro model and speaker embedding, not a newly selected voice from Android's installed TTS catalogue:
- Runtime: sherpa-onnx Android/Kotlin API, pinned to a reviewed release that includes Kokoro support.
- Model: the exact `capri-voice-1` model assets, after archive checksum verification and Android-compatible packaging review.
- Voice: speaker ID 53, speed 1.1, US English lexicon/language.
- Output: generated PCM played locally through Android audio output.
- Keep Android system TTS only as an explicit fallback if the owner chooses it or the Kokoro pack is unavailable.

Official sherpa-onnx Kotlin API exposes `OfflineTts`, `OfflineTtsKokoroModelConfig`, `GenerationConfig`, and `generate(text, sid, speed)`. The official Android distribution is provided as a release AAR/native libraries; it is not currently present in Capri. The exact AAR version, ABI contents, size, checksum, and license must be pinned before adding it. Capri currently targets arm64-v8a, so do not add unnecessary ABIs.

## Required Android work

1. Pin and review a sherpa-onnx Android release that includes the Kokoro Kotlin API. Record upstream version, source commit, Apache-2.0 license, AAR/native library checksum, and arm64-v8a packaging impact.
2. Add the Android TTS runtime without replacing or modifying the existing llama.cpp JNI runtime.
3. Add an owner-controlled import/install flow for the desktop voice pack. Verify the full archive SHA-256, reject path traversal, extract only required model assets into app-private storage, validate every required file, and never install desktop DLLs.
4. Add a single shared `CapriSpeechOutput` abstraction used by both foreground chat and `CapriRuntimeService`. The same engine instance/lifecycle policy must preserve background speech, utterance completion, cancellation, wake-echo suppression, and avatar speaking state.
5. Initialize Kokoro off the main thread, serialize generation, bound input length, cancel queued work on Power Off, and release native memory on shutdown/critical memory pressure.
6. Keep Android system TTS as a clearly reported fallback; never silently claim that fallback is the selected Capri voice.
7. Add a preview button for the selected Kokoro voice and show model installation/initialization status. Do not download the 316 MB pack or native runtime silently; the owner must initiate installation.
8. Test on a spare/representative Android device before enabling it by default. Do not test or install on Raven's damaged daily S10 without fresh explicit permission.

## Privacy and cost

- The Kokoro path is on-device and does not require an API key, subscription, or cloud request.
- Do not wire ElevenLabs into Capri Android by default. The desktop source's ElevenLabs path is a separate optional remote service and may incur charges or transmit dialogue.
- No voice audio, model files, or private conversation content should be uploaded automatically.
- Do not add large binaries or run builds/tests/Actions without Raven's explicit approval.

## Current implementation status

- Voice identity and local preset are identified from the desktop source.
- The current Android app still uses Android `TextToSpeech` in foreground and background; it does **not** yet run Kokoro speaker 53.
- No sherpa-onnx Android AAR, Kokoro model assets, importer, or shared speech-output adapter has been added.
- No model has been downloaded, no build/test has been run, and no Android device has been tested.
