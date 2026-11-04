# Capri Voice Research

## Finding

The supplied `lachydotmcg/capri-desktop` project includes a free, offline synthetic voice built around **Kokoro-82M**, executed through **sherpa-onnx**. Its own preset is configured as speaker ID `53` at speed `1.1`; the other listed presets are Bright (`2`), Sly (`6`), and Sharp (`21`). The Sharp preset adds a stronger robotic treatment. These are implementation settings from the desktop project, not a verified description of what the samples sound like on Android.

Sources:
- Desktop project: https://github.com/lachydotmcg/capri-desktop
- Voice preset and model setup: https://github.com/lachydotmcg/capri-desktop/blob/main/app/Voice.cs
- Voice pack metadata: https://github.com/lachydotmcg/capri-desktop/blob/main/app/VoicePack.cs
- Desktop README and voice options: https://github.com/lachydotmcg/capri-desktop#her-voice
- sherpa-onnx Android examples: https://github.com/k2-fsa/sherpa-onnx/tree/master/android/SherpaOnnxTts
- sherpa-onnx Android TTS API: https://github.com/k2-fsa/sherpa-onnx/blob/master/android/SherpaOnnxTts/app/src/main/java/com/k2fsa/sherpa/onnx/Tts.kt

## What transfers, and what does not

- The desktop project's downloadable voice pack is about **316 MB** and includes Windows-specific native libraries (`sherpa-onnx-c-api.dll` and `onnxruntime.dll`). Its own implementation explicitly requires 64-bit Windows. That complete pack cannot be dropped into Capri Android.
- The underlying Kokoro ONNX model assets and speaker data are a plausible route to a shared voice identity, provided the model files, phoneme resources, and license are compatible with the Android build.
- The official sherpa-onnx project provides Android JNI/AAR support and a Kotlin `OfflineTts` API with a Kokoro configuration. This makes an on-device Android implementation technically plausible; it does **not** establish acceptable speed, memory use, or sound quality on Raven's S10 5G.
- The desktop project's voice pack is not yet verified as directly compatible with the current official Android sherpa-onnx release. Prefer a matching Android-supported model package rather than copying Windows binaries or assuming ABI compatibility.

## Capri Android's current position

- The app currently uses Android's `TextToSpeech` service from `MainActivity`.
- No dedicated Kokoro/sherpa-onnx Android dependency or local voice-model manager is currently wired into the app.
- The existing speech path should remain as a fallback until the local model is installed, loaded, and tested successfully.
- No audio sample has been auditioned in this environment. No claim is made that we have heard or reproduced the desktop voice.

## Recommended integration

1. Add a provider-neutral `CapriSpeechEngine` interface so chat and voice behavior do not depend directly on Android's system TTS.
2. Keep Android `TextToSpeech` as the always-available fallback.
3. Add sherpa-onnx Android native libraries for `arm64-v8a` and a Kokoro model package from an authoritative, license-checked source.
4. Download the model on first opt-in, verify its SHA-256, store it in app-private storage, and allow the user to remove it. Do not bundle a 300+ MB model inside the initial APK.
5. Start with the desktop project's documented Kokoro preset (speaker 53, speed 1.1) only if the exact model/speaker mapping is confirmed for the Android model pack. Otherwise expose a small voice picker and audition each available voice.
6. Run synthesis off the UI thread, stream or queue audio through Android audio output, and keep the TTS engine alive between short utterances where memory permits.
7. Test latency, memory pressure, heat, battery use, pronunciation, and interruption behavior on the actual S10 before making it the default voice.

## Licensing and attribution

The desktop README identifies Kokoro-82M as Apache-2.0 and the sherpa-onnx runtime as Apache-2.0. Re-check the license files for the exact model package, runtime version, and every bundled phoneme/resource file before redistributing them. The desktop project itself is a separate non-commercial fan project; this research does not copy its application code, art, or Windows binaries into Capri.

## Status

- [x] Identify the desktop project's local voice engine and preset settings.
- [x] Confirm that sherpa-onnx has an official Android TTS API and Kokoro configuration.
- [x] Identify why the desktop's complete Windows voice pack is not directly portable.
- [ ] Obtain and license-check an Android-compatible Kokoro model package.
- [ ] Add a pluggable Android speech-engine interface.
- [ ] Add model download, checksum verification, storage management, and fallback.
- [ ] Produce a sample and audition it with Raven.
- [ ] Measure performance and validate on the S10 5G.

No Android build, APK, audio sample, or S10 test is claimed.
