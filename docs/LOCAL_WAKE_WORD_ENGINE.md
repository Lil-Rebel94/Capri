# Capri Local Wake-Word Engine Plan

## Decision

Replace the always-running Android `SpeechRecognizer` loop with local keyword spotting (KWS), then local command transcription. The selected KWS implementation candidate is **sherpa-onnx KeywordSpotter**.

The intended privacy boundary is strict:

- Before the wake phrase: microphone samples stay in a short-lived in-memory processing buffer. No ASR, audio files, audio logs, network requests, or gateway traffic.
- After a confirmed wake phrase: capture only the command window, transcribe it locally, erase audio buffers, and pass text to Capri's existing local conversation path.
- No cloud speech recognition fallback. If local command ASR is unavailable, show a clear failure instead of sending audio to a provider.

## Pinned upstream implementation

- Project: https://github.com/k2-fsa/sherpa-onnx
- Release: **v2.0.1**
- Immutable release commit: `af2d8d81dbfa61c4cea4c568da78f3982edca005`
- License: Apache-2.0 (retain the upstream license and notices).
- Kotlin KWS API: `KeywordSpotter`, `KeywordSpotterConfig`, `OnlineStream`.
- Official Android KWS sample: `android/SherpaOnnxKws` at the pinned release.
- Official KWS docs: https://k2-fsa.github.io/sherpa/onnx/kws/index.html

The pinned Android sample confirms the processing contract: `AudioRecord`, 16 kHz mono PCM16, 100 ms chunks (1,600 samples), conversion to float samples in [-1, 1], `acceptWaveform`, then decode while `isReady(stream)`. After a non-empty keyword result, call `reset(stream)` immediately. Release both the stream and spotter on shutdown.

The Kotlin API supports file-backed model configuration as well as AssetManager-backed configuration. Capri should use verified model files in its app-private directory rather than bundling the full multi-ABI demo app or copying its Activity/UI code.

## KWS model candidate

First candidate: `sherpa-onnx-kws-zipformer-zh-en-3M-2025-12-20`.

Why this candidate:
- It supports English and Chinese and uses open-vocabulary keyword decoding.
- The model's ModelScope source repository identifies Apache-2.0; a sherpa-onnx maintainer explicitly confirmed that the zh-en KWS model uses Apache-2.0 in issue #3802.
- The model documentation describes chunk-16 as approximately 320 ms and chunk-8 as approximately 160 ms; lower latency may reduce accuracy.

Model source and documentation:
- ModelScope: https://www.modelscope.cn/models/pkufool/icefall-kws-zipformer-zh-en-3M-2025-12-20
- Upstream model guide: https://k2-fsa.github.io/sherpa/onnx/kws/pretrained_models/index.html
- License clarification: https://github.com/k2-fsa/sherpa-onnx/issues/3802

Start with chunk-16 and the int8 encoder/joiner plus fp32 decoder. Published model-file sizes are approximately:
- int8 encoder: 4.4 MB
- decoder: 743 KB
- int8 joiner: 85 KB
- tokens: 1.9 KB
- English phone lexicon (`en.phone`), needed when compiling the custom keyword: about 3.2 MB

These are individual model/resource file sizes, not total native runtime memory or final APK impact. Do not bundle every model variant or test WAV.

The raw keyword source should contain the human-readable phrase and label, e.g. `CAPRI @CAPRI`. Generate the token sequence with the upstream tool, using the model's own files:
```bash
sherpa-onnx-cli text2token \
  --tokens <model-dir>/tokens.txt \
  --tokens-type phone+ppinyin \
  --lexicon <model-dir>/en.phone \
  keywords_raw.txt keywords.txt
```
Never hand-author the token pieces. Confirm the exact model archive and lexicon provenance, retain the model's Apache-2.0 attribution, and include applicable notices before packaging or redistribution.

## Local command-transcription candidate

Wake-word detection alone cannot replace the current speech provider: Capri also needs local command transcription. The first lightweight streaming-ASR candidate is **sherpa-onnx-streaming-zipformer-en-20M-2023-02-17**.

- Model card: https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-en-20M-2023-02-17
- Model revision: `d42f2d9f7ca24806fb667456a18a9f1b60f70d16`
- Model card license: Apache-2.0.
- English-only, trained on LibriSpeech, described by upstream as a small streaming model suitable for low-resource CPUs; upstream also cautions that it trades some accuracy for speed.
- Int8 model files are approximately 41 MB encoder, 527 KB decoder, 253 KB joiner, and 5 KB tokens.

Use this only as the first evaluation candidate, not as a proven S10 choice. Benchmark command accuracy with real phrases, names, punctuation, background noise, and varied speaking styles. The model is much larger than the KWS model, so load ASR only after wake detection if memory and latency measurements support it. The target is to keep KWS active only while waiting, then run the ASR stream during the command window. A single serialized audio worker must own both engines and the microphone.

The model's license metadata is Apache-2.0, but retain the model card, exact revision, attribution, and source notices in Capri's third-party inventory. Do not redistribute weights until the complete license/notice package has been captured.

## Android packaging decision

The official v2.0.1 Android AAR release asset is 47.2 MB and contains native libraries for multiple ABIs. Capri currently filters native packaging to `arm64-v8a`.

Do not add the AAR blindly and do not vendor binaries yet. Before integration:
1. Inspect the official AAR's contents and native-library ABI list.
2. Confirm the JNI library name and Kotlin API match the pinned release.
3. Check whether Capri's ABI filter excludes unused native libraries from the final APK.
4. Record the final APK size delta from a build performed only with explicit owner permission.
5. Preserve the llama.cpp CMake/JNI target as a separate native dependency; do not merge or overwrite its native libraries.
6. Retain exact Apache-2.0 license and notice files for the framework and model artifacts.

The AAR's 47.2 MB download size is not the same as the final arm64 APK size. No size claim should be made until an actual build is authorized and measured.

## Runtime design

1. Capri Power On starts the owner-visible runtime and requests the microphone foreground service.
2. The service opens exactly one `AudioRecord` stream at 16 kHz, mono, PCM16.
3. A dedicated worker feeds bounded 100 ms chunks into one KWS stream. Convert samples to float and decode until the stream is no longer ready.
4. Ambient audio is never written to disk, logged, uploaded, or sent to the gateway.
5. On a confirmed `Capri` result, immediately reset the KWS stream and transition into a bounded command-capture state.
6. Keep only a small, fixed-duration in-memory pre-roll around the wake boundary. Clear it after the command is consumed, cancelled, or timed out.
7. Use local VAD/endpointing to finish the command after the requested 2–5 seconds of silence. Provider silence extras are not suitable for the offline design.
8. Transcribe the captured command with the separately selected and owner-approved local streaming ASR model. The first candidate is the 20M English Zipformer above; do not silently switch to Android SpeechRecognizer, Google services, or cloud ASR.
9. Erase PCM buffers promptly after transcription; only the resulting text enters the normal conversation path.
10. Reuse the existing encrypted chat history, local model approval checks, and background conversation executor.
11. Gate KWS during Capri TTS, then reset its stream before resuming.
12. Power Off stops AudioRecord, releases the KWS stream and spotter, cancels ASR, clears all audio/pre-roll/command state, and stops both microphone and runtime services.

## Implemented pure-Kotlin command-capture primitives

Two engine-independent building blocks now exist in the Android source tree:

- `CapriCommandEndpointing` consumes 16 kHz mono PCM16 frames and exposes explicit outcomes: continue, complete, no-speech timeout, maximum duration, or cancelled.
- Default endpoint policy: 3 seconds of silence after speech; owner-requested 2–5 second range is enforced; 8 seconds to begin speaking after wake; 30-second hard maximum command window.
- Default voice-activity threshold is normalized PCM RMS 0.015. This is a provisional starting threshold, not calibrated microphone/VAD performance. Real-device noise and speech measurements must tune it.
- `CapriPcm16RingBuffer` has a fixed capacity, copies samples rather than retaining caller arrays, returns ordered snapshots, and zeroes its backing array on clear.

These primitives have JVM unit tests for speech/silence endpointing, no-speech timeout, maximum duration, cancellation, threshold behavior, silence configuration, ring-buffer wraparound, explicit append length, and clearing. The tests are source-only and have not been run. These classes do not yet open AudioRecord, call sherpa-onnx, or connect to the existing voice service.

## Implementation safeguards

- One owner-visible microphone foreground service owns AudioRecord. Never run SpeechRecognizer and AudioRecord concurrently.
- All native KWS calls are serialized on one worker thread. Service shutdown signals cancellation, interrupts/joins the worker safely, then releases stream, spotter, and AudioRecord exactly once.
- Handle AudioRecord initialization errors, `ERROR_DEAD_OBJECT`, zero/negative reads, permission revocation, audio focus/device interruptions, and runtime exceptions without spinning or leaking the microphone.
- Use a bounded ring buffer and fixed maximum command duration. Never accumulate unbounded PCM.
- Treat a KWS hit as a wake signal only. It is not owner approval, a command authorization, or roleplay consent.
- Keep the existing SpeechRecognizer implementation until the local KWS + local ASR path has passed acceptance checks. Do not advertise offline wake recognition before that.

## Acceptance checks before replacing the current recognizer

- Detects `Capri` reliably at different distances, natural pronunciations, room noise, TV/music, and quiet speech.
- False accepts and false rejects are measured; threshold is selected from test data, not guessed.
- Capri TTS does not retrigger itself.
- No ambient audio is stored, logged, or transmitted while waiting.
- First command words are preserved across the wake-to-command transition.
- Local VAD/endpointing respects the 2–5 second silence target without chopping normal pauses.
- Local ASR works with network disabled and never falls back to a provider.
- Notification distinguishes microphone active, KWS model ready, and command capture; microphone permission alone must not be reported as KWS readiness.
- Power Off and service teardown release all audio/native resources.
- Long-duration target-phone tests measure CPU, memory, thermal behavior, idle battery drain, latency, false activations, and recovery after interruption.
- The existing recognizer is removed only after all checks pass.

## Current status

Research and architecture plus testable wake-phrase and command-capture primitives. The existing SpeechRecognizer service delegates leading-phrase parsing to `CapriWakePhraseParser`, with four JVM unit tests. `CapriCommandEndpointing` and `CapriPcm16RingBuffer` add nine JVM test cases for endpointing and bounded audio storage. All these tests were added but not executed. No sherpa-onnx dependency, native library, model weights, keyword file, AudioRecord pipeline, or local ASR pipeline has been added; the existing Android SpeechRecognizer loop remains active in source. No APK build, automated test run, GitHub Actions run, install, or target-phone test was performed.
