# Capri Local Model Runtime

**Status:** Architecture decision; implementation not yet started or device-verified  
**Owner decision:** AI Horde remains the selected remote provider. A local model is the private/offline counterpart, not a replacement for Horde's role.

## Decision

Use **llama.cpp with GGUF models, embedded in the Android app through the Android NDK/JNI** as Capri's first on-device inference runtime.

Do not make Termux or a separately running local HTTP server a required dependency. Termux may later be an optional development/diagnostic worker, but the primary local chat path should be part of Capri itself: fewer apps, fewer permissions, no localhost network service, and one owner-controlled Power On/Off lifecycle.

The runtime must support ARM64 Android 12, load models from app-private storage, stream tokens to the chat UI, cancel generation, unload the model, and expose measured memory/latency/temperature status. It must never require root.

## Provisional first model

Start evaluation with **Qwen3-1.7B Instruct in GGUF**, initially a Q4 quantization from a verified, reputable conversion, with a conservative context window (start at 2,048 tokens; test 4,096 only if memory and thermal measurements permit).

Why this candidate:
- It is small enough to be a plausible first experiment on an 8 GB Snapdragon 855 phone, unlike 4B/8B models as a default.
- The upstream Qwen model is published under Apache-2.0, and an official Qwen GGUF repository exists.
- llama.cpp documents a native Android build and Android Studio integration path for GGUF models.

This is a **test candidate, not a final model selection**. A GGUF conversion must be checked against the exact upstream model, tokenizer/chat template, quantization metadata, checksum, and license. Do not use a random re-upload simply because the filename matches.

Fallback candidate: Qwen3-0.6B GGUF for memory-constrained operation. It may be too weak for satisfying character continuity or nuanced reasoning, so use it only if the 1.7B candidate cannot run reliably.

Do not start with Qwen3-4B on the S10. It may be evaluated later on a spare/newer device or a separate authorized compute node. Do not assume the S10 can keep a 4B model, long context, sensors, voice, and background services resident simultaneously.

## S10 resource policy

The Galaxy S10 5G class has a Snapdragon 855 and 8 GB RAM. Actual available memory is lower because Android, One UI, Capri, and other apps are already using it. The user's current S10 is also a daily-use device with a degraded battery and physical damage.

Therefore:
- Do not install, download, build, benchmark, or load a model on the user's daily S10 without fresh explicit permission.
- Develop the native runtime and run host-side tests first; wait for a spare/repair-safe device or explicit owner approval for a controlled phone test.
- Begin with CPU-only ARM64 inference, one active model, one generation at a time, and a 2K context.
- Treat Vulkan/GPU offload as an experiment, not an assumption. Compare CPU-only and GPU modes for latency, memory, heat, stability, and battery drain.
- Set hard limits for model file size, context length, generation tokens, threads, batch size, and concurrent jobs. Fail closed if the requested configuration exceeds the selected device profile.
- Provide an explicit unload action and automatically unload when memory pressure, thermal state, battery policy, or owner settings require it.
- Never run long benchmarks or repeated model reloads in Capri's normal background runtime.
- The local model is not a reason to keep the screen awake or bypass Android power management.

Initial target profile for the S10 evaluation (not yet validated): 1.7B Q4, 2,048-token context, short replies, 2–4 CPU threads, no simultaneous cloud/local inference. Adjust only from measured data.

## Runtime integration

Implement a narrow Kotlin interface such as:
- `LocalModelRuntime.status()`
- `LocalModelRuntime.load(modelUri, profile)`
- `LocalModelRuntime.generate(messages, generationOptions, onToken)`
- `LocalModelRuntime.cancel()`
- `LocalModelRuntime.unload()`

The JNI layer owns native llama.cpp contexts and must:
- Use a pinned llama.cpp release/commit and record the upstream license.
- Build only ARM64 for the first target; do not ship unneeded ABIs.
- Use Android NDK/CMake with a portable ARM64 baseline; never compile globally for the developer machine's CPU.
- Validate GGUF metadata, tokenizer/chat template, model size, and supported architecture before loading.
- Keep native calls off the Android main thread.
- Bound input/output sizes and reject unsupported tool-call formats.
- Support cooperative cancellation and release native memory deterministically.
- Never execute model-generated shell commands or treat model output as permission.

The model manager must use Android's document picker/Storage Access Framework for an owner-selected GGUF file, verify available storage and checksum, then copy it into Capri's app-private model directory. Show the model name, provenance, size, quantization, license, checksum, and active status. Do not silently download multi-gigabyte model files.

## Routing and data separation

Three explicit paths:

1. **Local/private:** Local model receives only the context allowed by Capri's local privacy policy. Private notes and conversation memory remain on-device by default.
2. **Remote/public:** AI Horde receives only a request that the owner explicitly confirms is public/unclassified. Its volunteer workers may see prompts; no private memory, health information, credentials, identifying context, or sensor data.
3. **Unavailable:** If neither engine is ready, Capri reports that inference is unavailable. She must not pretend a response came from a model.

Default behavior:
- Prefer local inference for offline requests and private/local-only conversations.
- Use AI Horde only when connected and the owner explicitly chooses/approves public-context submission.
- Never silently send a failed local request to AI Horde.
- Never silently send a failed AI Horde request to the local model and imply that the same model/quality handled it.
- Display the active engine and model for each response.
- Keep local and remote histories clearly separated by data classification.
- A model's output is untrusted content and cannot change routing, approve itself, expand permissions, or access memory stores.

## Model behavior and content evaluation

Qwen3-1.7B is not promised to be uncensored or equivalent to AI Horde's permissive workers. Apache-2.0 is a software/model license, not a guarantee about alignment, output behavior, or every conversion's provenance.

Before selecting it, evaluate:
- Capri character fidelity and continuity
- lawful consensual adult fictional content tolerance
- refusal behavior and unnecessary sanitization
- instruction-following, truthfulness, and uncertainty
- memory recall using only local notes
- prompt injection resistance and refusal to self-authorize actions
- speed, memory, heat, battery, and stability on the actual device

If it is too restrictive or weak, compare other independently sourced open-weight GGUF models using the same evaluation set. Do not relax safety boundaries or accept unknown provenance just to get fewer refusals.

## Staged implementation

1. Add the Kotlin runtime interface and explicit local/remote/unavailable engine state; no native library yet.
2. Add a pinned llama.cpp ARM64 JNI library with a CPU-only baseline and deterministic unload/cancel.
3. Add safe GGUF import, metadata/provenance display, checksum verification, and bounded model profiles.
4. Add local chat inference with token streaming and explicit engine/model labels.
5. Add local-only memory context and tests proving it is not included in AI Horde payloads.
6. Add offline routing and visible failure behavior; no silent fallback.
7. Run host tests and native build without touching the daily S10.
8. Only after owner permission, test on a spare/repair-safe S10 and measure memory, tokens/sec, peak temperature, battery draw, and Android process stability.
9. Re-evaluate model size and quantization from measurements; do not optimize for a single benchmark at the cost of reliable daily use.

## Current implementation truth

- Android app currently has no embedded local LLM runtime.
- Android chat currently depends on the remote gateway and reports an error when it cannot connect.
- Android local notes, settings, UI, and installed TTS are separate local features; they are not local LLM inference.
- No GGUF model is bundled, downloaded, or loaded by Capri.
- No llama.cpp native library, JNI bridge, model manager, local engine router, or offline LLM fallback has been implemented.
- No local model has been run on the S10. No APK build or phone test is authorized by this architecture note.
