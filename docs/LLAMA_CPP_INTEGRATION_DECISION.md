# llama.cpp Android Integration Decision

**Decision status:** source pin selected for integration work; not yet vendored, built, or device-tested.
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

1. Vendor the exact resolved commit under a clearly named third-party directory (or use a reproducible pinned submodule if repository workflow supports it). Preserve upstream LICENSE and record commit SHA.
2. Configure the Android app's CMake target to build the minimal llama/ggml libraries for `arm64-v8a`; do not build CLI tools, server, examples, or unrelated backends into the APK.
3. Keep the JNI bridge as Capri-owned code. It must own native model/context lifetime and expose only bounded operations to Kotlin.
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
- Third-party source added to Capri: **no**.
- Gradle externalNativeBuild configured: **no**.
- llama.cpp compiled or linked: **no**.
- GGUF load/generation/stream/cancel/unload implemented: **no**.
- S10 compatibility or NSFW acceptance verified: **no**.
