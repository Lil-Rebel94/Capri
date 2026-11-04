# Capri Local Wake-Word Engine Plan

## Decision

Replace the current always-running Android `SpeechRecognizer` loop with local keyword spotting (KWS). The first implementation candidate is **sherpa-onnx KeywordSpotter**, not a general speech-to-text model.

Why:
- KWS listens for a small approved phrase set instead of transcribing ordinary room audio.
- sherpa-onnx provides an Android/Kotlin KWS sample using `AudioRecord`, 16 kHz mono PCM16, and 100 ms audio chunks.
- The KWS API accepts a custom keyword stream, so Capri can listen specifically for `Capri`.
- The runtime can keep the microphone audio on-device until the wake phrase is detected.

Upstream references:
- KWS documentation: https://k2-fsa.github.io/sherpa/onnx/kws/index.html
- Android documentation: https://k2-fsa.github.io/sherpa/onnx/android/index.html
- Android KWS sample: https://github.com/k2-fsa/sherpa-onnx/tree/master/android/SherpaOnnxKws
- Current upstream release: https://github.com/k2-fsa/sherpa-onnx/releases/tag/v2.0.1

## Candidate model

Start evaluation with:
` sherpa-onnx-kws-zipformer-zh-en-3M-2025-12-20 `

It supports English and Chinese, and the upstream model package contains an int8 encoder option. The published package is about 38 MB with multiple model variants; the int8 encoder is about 4.4 MB, decoder about 743 KB, int8 joiner about 85 KB, and tokens about 1.9 KB. These figures are model-file sizes, not total runtime memory.

Prefer the chunk-16 int8 encoder path initially. Upstream documents chunk-16 at about 320 ms and chunk-8 at about 160 ms, with the lower-latency model potentially trading accuracy. Use one inference thread for the first S10 profile; measure actual CPU, memory, heat, and idle battery before changing that.

The keyword file must be generated from the model's own tokens/lexicon with the upstream `sherpa-onnx-cli text2token` tool. Do not hand-write token pieces. The configured visible wake phrase should be `Capri`; test natural pronunciations, distance, room noise, TV/music, and false activations before choosing a trigger threshold.

**License gate:** sherpa-onnx code is Apache-2.0. The selected model's own license and redistribution terms still need independent verification before Capri bundles or redistributes its weights. Do not assume the code license covers model weights.

## Runtime design

1. Capri Power On starts the existing owner-visible runtime and microphone foreground service.
2. The microphone service opens one `AudioRecord` stream at 16 kHz, mono, PCM16.
3. A dedicated single-thread worker feeds bounded 100 ms chunks into sherpa-onnx KWS. Audio is processed in memory only; do not write ambient audio to files or logs.
4. While waiting for `Capri`, do not start a general ASR engine, upload audio, or send ambient audio to the gateway.
5. On a confirmed wake hit, reset the KWS stream and enter the existing short command-capture phase.
6. Keep a short in-memory pre-roll/ring buffer around the detection boundary so the transition does not unnecessarily clip the first command words. Bound it tightly and clear it after the command is consumed or the session is cancelled.
7. Transcribe the command locally if a supported on-device streaming ASR path is integrated. Do not silently route microphone audio to a cloud recognizer. If local command transcription is not ready, make that limitation visible rather than quietly switching providers.
8. Submit the resulting text through the existing background conversation executor. Reuse the normal encrypted chat history and existing local model selection/approval checks.
9. Keep the TTS echo guard. Pause or gate KWS during Capri's own speech, then reset its stream before resuming.
10. Power Off must stop AudioRecord, release the KWS stream/spotter, clear pre-roll and pending command state, and stop both microphone and runtime services.

## Integration and packaging constraints

- Capri currently filters native packaging to `arm64-v8a`. Keep that restriction unless a supported target requires another ABI.
- Upstream v2.0.1 publishes a large multi-ABI Android AAR and a separate Android native-library archive. Do not add the full AAR blindly: inspect its ABI contents and final APK impact first.
- Pin the sherpa-onnx version and source commit. Do not depend on a floating `master` build.
- Keep the library's Apache-2.0 notices and include the exact third-party license text.
- Do not commit downloaded ONNX model weights or prebuilt native binaries without an explicit size, license, provenance, and integrity decision. Prefer a verified, owner-initiated model download into Capri's private files directory if the app can validate hashes and safely recover from partial downloads.
- The existing llama.cpp CMake target and JNI runtime must remain isolated; do not combine sherpa-onnx native libraries into the llama.cpp target or change local LLM inference as part of the wake-word migration.

## Acceptance checks before replacing the current recognizer

- KWS detects `Capri` with an acceptable false-accept and false-reject rate across normal room conditions.
- It does not repeatedly trigger on Capri's TTS, TV dialogue, or common similar-sounding words.
- No audio is written to disk, logged, or transmitted while waiting for the wake phrase.
- The command-capture transition preserves the first words after the wake phrase and honors the owner's 2–5 second silence expectation.
- The foreground notification accurately reports KWS readiness, not merely that a microphone permission/service exists.
- Power Off and Android service teardown always release the microphone and native model.
- Long-duration S10 tests measure battery drain, thermal behavior, memory pressure, CPU load, false activations, and recovery after interruption.
- The current `SpeechRecognizer` path is not removed until the KWS + command pipeline has passed those checks.

## Current status

Research and architecture only. No sherpa-onnx dependency, native library, model weights, or microphone pipeline has been added to Capri yet. No APK build, automated test, GitHub Actions run, or device test was performed.
