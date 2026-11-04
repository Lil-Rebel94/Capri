# llama.cpp Android Integration Decision

**Decision status:** exact source pin selected and wired through CMake FetchContent; not compiled or device-tested.
**Selected upstream:** https://github.com/ggml-org/llama.cpp
**Release tag:** `v0.8.0`
**Resolved commit:** `8642541b255bfb5dc39cd351a178be09013a55d6`
**Tag object:** `6ebec9ad2a90f270f0db4a8669c18511d2e82995`
**Release date:** 2026-10-28
**Tag signature:** GitHub tag metadata reports the annotated tag as unsigned. The commit must be pinned by full SHA; do not rely on a movable branch or tag name alone.

## Why this target

The upstream v0.8.0 Android guide documents:
- an Android Studio example using GGUF metadata reading from a SAF URI or private file;
- an inference engine facade with model loading and token streaming as Kotlin Flow;
- Android NDK cross-compilation for `arm64-v8a`.

This aligns with Capri's existing SAF importer and the intended in-process JNI runtime. Do not copy the upstream sample wholesale: review its dependencies, license notices, threading, lifecycle, model access, and feature scope first.

## License

The upstream `LICENSE` at the selected release identifies the llama.cpp project license as MIT, copyright ggml authors 2023–2026. If source is vendored or distributed, preserve the required copyright and permission notice in copies or substantial portions. Keep a third-party notices file with the exact pinned revision.

This license applies to llama.cpp source, **not** to imported GGUF model weights. Each model's own base-model and fine-tune terms remain separate. The provisional Gemmasutra candidate still needs its upstream Gemma terms reviewed. Do not bundle or redistribute model weights based on llama.cpp's MIT license.

## Android build constraints

Upstream v0.8.0's NDK instructions use:
- `ANDROID_ABI=arm64-v8a`
- `GGML_NATIVE=OFF` (cross-compilation portability)
- `GGML_OPENMP=OFF`
- `GGML_LLAMAFILE=OFF`
- `LLAMA_OPENSSL=OFF`

The upstream example uses Android API 28. Capri currently declares minSdk 26. Before wiring `externalNativeBuild`, resolve this mismatch explicitly: either prove the native build can target API 26 with the pinned source/dependencies, or make a deliberate minSdk change. Do not silently ship a native library requiring API 28 inside an app claiming API 26 support.

Start CPU-only. Do not add OpenCL, Vulkan, KleidiAI, OpenMP, network fetches, or extra native dependencies in the first integration pass. Add acceleration only after a separate compatibility and thermal evaluation. Keep `GGML_NATIVE=OFF`; never hard-code a global CPU instruction-set flag for the Snapdragon 855.

## Planned repository integration

1. Fetch the exact resolved commit through CMake FetchContent using the full commit SHA. No floating tag or branch is used. Preserve upstream LICENSE/notice obligations in distributed builds and record the full commit SHA.
2. Configure the Android app's CMake target to build the minimal llama/ggml core for `arm64-v8a`; do not build CLI tools, server, examples, common tools, or unrelated backends into the APK.
3. Keep the JNI bridge as Capri-owned code. It owns native model/context lifetime and exposes bounded load, generate, cancel, status, and unload operations to Kotlin.
4. Add an app-private model catalogue. An imported file is untrusted and remains unapproved until the owner reviews model identity, source, exact file hash, chat template, and license.
5. Implement explicit load, generate/stream, cancel, and unload. Use a single serialized inference owner; never touch native context concurrently from UI callbacks.
6. Enforce resource admission before load and monitor pressure during generation. Cancellation must be checked between decode steps; unload must release context, model, and backend resources.
7. Implement Gemma chat-template handling from verified GGUF metadata/model documentation. Never assume all GGUF models share one template.
8. Keep local inference strictly local. No local failure may silently invoke AI Horde. Remote routing remains a separate, explicitly consented path.
9. Add host-side tests for model metadata, lifecycle state transitions, cancellation, malformed files, template selection, and memory-policy decisions before requesting any device validation.

## Native API contract (planned)

- `runtimeAbiVersion()`: compatibility check only.
- `runtimeState()`: unavailable / idle / loading / ready / generating / cancelling / error.
- `loadModel(privatePath, expectedSha256, contextTokens, threadCount)`: reject paths outside Capri's private model directory; verify hash before native load; only one model at a time.
- `generate(messages, samplingConfig, tokenCallback)`: accept structured messages, apply the selected model's validated template, cap input/output tokens, stream plain text tokens, and never execute tool calls.
- `cancelGeneration()`: thread-safe cancellation signal; no unsafe concurrent context destruction.
- `unloadModel()`: cancel and join active generation before freeing native resources.
- `lastError()`: bounded diagnostic text with no prompt or private-memory leakage.

No arbitrary filesystem paths, shell commands, URLs, tool execution, model-directed permission changes, or memory access are exposed through JNI.

## Explicit non-goals

- No llama.cpp server process or localhost HTTP service inside Capri.
- No model download or automatic model selection.
- No background training or automatic weight modification.
- No automatic local-to-AI-Horde fallback.
- No OpenAI services, models, SDKs, APIs, or infrastructure.
- No build, test, APK generation, or S10 operation without the owner's required authorization.

## Current state

- Upstream version and full commit resolved: **yes**.
- Upstream license inspected: **yes** (MIT; tag itself unsigned).
- Android build guidance inspected: **yes**.
- Third-party source vendored in Capri: **no**; CMake fetches the exact pinned commit at developer build time.
- Gradle externalNativeBuild configured: **no**.
- llama.cpp compiled or linked: **not verified**.
- GGUF load/generation/cancel/unload: **implemented in source**, not compiled or tested; streaming is not yet implemented.
- S10 compatibility or NSFW acceptance verified: **no**.


## Actual implementation checkpoint

The Android app now uses minSdk 28 and wires `externalNativeBuild` to the pinned llama.cpp core via CMake 3.22.1. The CMake configuration disables shared sub-libraries (llama/ggml are statically linked into Capri's JNI .so), tests/tools/examples/server/common/MTMD, OpenSSL, OpenMP, LLAMAFILE, dynamic backends, GPU backends, and KleidiAI for the first CPU-only pass. Only `arm64-v8a` is packaged.

Capri's JNI code initializes llama.cpp, loads an owner-approved/hash-verified GGUF, creates a 1K default context (clamped to 2K), uses a 128-token batch and 1–2 CPU threads, applies the embedded model chat template, tokenizes and generates up to 256 tokens, supports CPU decode cancellation, and unloads the context/model. Kotlin exposes the runtime and the Activity has a separate offline chat route. It does not yet stream token callbacks; the response is returned when generation finishes.

The official upstream Android sample is **not** being adopted: its library currently requires API 33, NDK 29.0.13113456, and CMake 3.31.6. The direct-core custom build path is chosen to keep the S10 (Android 12/API 31) eligible. The custom build's API-28 compatibility remains unverified until compiled.

**No build, test, Actions run, APK, or phone validation has been performed.** The source may still contain integration defects. The next authorized engineering milestone is an NDK/CMake build on a controlled host, then fix compile/link errors before any device test.
