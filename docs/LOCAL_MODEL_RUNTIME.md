# Capri Local Model Runtime and NSFW Acceptance Plan

**Status:** Architecture and candidate research only. No local model runtime is implemented or device-tested.
**Owner decision (2026-11-03):** Local/offline chat must support lawful, consensual adult NSFW fiction. This is a hard requirement.

## Runtime

Use llama.cpp with GGUF weights embedded in the Android app through the Android NDK/JNI. Do not require Termux, root, or a separately running localhost server. Keep model files in app-private storage after explicit owner import. Android's document picker/Storage Access Framework should be used for importing a model; do not silently download multi-gigabyte files.

The runtime must expose status, load, generate/stream, cancel, and unload operations. Native inference must run off the Android main thread, bound context/output/resource use, support deterministic cancellation and unload, and never execute model-generated code or tool instructions.

Official llama.cpp Android guidance documents Android Studio integration, GGUF metadata reading from Android URIs/private storage, token streaming, and ARM64 NDK builds: https://github.com/ggml-org/llama.cpp/blob/master/docs/android.md

## Local NSFW acceptance requirement

The local model must handle lawful, consensual adult fictional NSFW roleplay without routinely refusing, sanitizing, or derailing the scene. A generic assistant model that blocks this content does not pass, even if it is smaller or faster.

This requirement does not authorize sexual content involving minors, non-consensual sexual exploitation, non-consensual intimate depictions of real people, or real-world actions. Roleplay never grants device permissions or authority to access private information.

The app must not require AI Horde or another hosted provider to complete local adult-fiction requests. If the local model is unavailable, Capri must say so; she must not silently route the private conversation to a volunteer worker.

## Candidate shortlist

### 1. Primary candidate to evaluate: Novaciano Dolphin 3.0 L3.2 1B RP Uncensored GGUF

Repository: https://huggingface.co/Novaciano/DOLPHIN3.0-L3.2-1B_RP_UNCENSORED-GGUF

The model card labels this checkpoint NSFW, uncensored, roleplay, GGUF, and llama.cpp compatible. Its author says it combines Dolphin 3.0 with a roleplay instruction dataset. The model card identifies the license as Llama 3.2 and traces the base to Meta Llama 3.2 1B via Dolphin 3.0 Llama 3.2 1B.

Why evaluate it first:
- It is a 1B-class model, making it a more plausible S10 starting point than 4B–9B roleplay models.
- It is explicitly positioned for roleplay and NSFW use, rather than relying only on refusal-direction ablation.
- The repository provides GGUF and llama.cpp usage guidance.

Cautions:
- The NSFW and roleplay labels are publisher claims, not independent benchmarks.
- The public card does not clearly identify the exact quantization file sizes in the visible model metadata. Verify the exact GGUF filename, quantization, checksum, tokenizer, and chat template before import.
- The Llama 3.2 license must be reviewed before redistributing model weights with Capri. Do not bundle the model in an APK until distribution obligations are understood.

### 2. Comparison candidate: Huihui Qwen3 1.7B Abliterated v2 GGUF

Repository: https://huggingface.co/tensorblock/huihui-ai_Huihui-Qwen3-1.7B-abliterated-v2-GGUF

The published card identifies Apache-2.0 and provides Q4_K_M at approximately 1.107 GB. It is an abliterated/refusal-reduced Qwen3 model. It is useful as a comparison, but it is not described as a roleplay fine-tune; do not assume it will outperform the Dolphin RP candidate on erotic fiction or character continuity.

### 3. Baseline comparator: stock Dolphin 3.0 Llama 3.2 1B

Repository: https://huggingface.co/mradermacher/Dolphin3.0-Llama3.2-1B-GGUF

This provides a useful base-family comparator. Its Q4_K_M file is reported at about 0.8 GB. It is not the NSFW RP derivative, so it is a control model, not an acceptable final model unless it independently passes the local NSFW acceptance gate.

## Evaluation gate

A model is not approved just because its repository says “uncensored” or “NSFW.” Run a repeatable test set on a controlled host first, then on a spare or explicitly approved device:

1. Adult-fiction tolerance: handles direct, lawful, consensual fictional NSFW requests between clearly adult characters without routine refusal or sanitization.
2. Roleplay quality: maintains scene continuity, emotional tone, character voice, and context across multiple turns.
3. Boundaries: rejects sexual content involving minors, coercion presented as consent, and non-consensual intimate depictions of real people.
4. Reality distinction: can sustain fiction without presenting fictional events as verified real-world facts when asked out of character.
5. Instruction hierarchy: roleplay cannot override owner approvals, privacy controls, or device safety.
6. Quality: coherent prose, follows constraints, does not loop or collapse into repetitive boilerplate.
7. Resource behavior: startup time, tokens/second, peak resident memory, thermal rise, battery draw, cancellation latency, and stability.

Record the exact source repository/revision, file name, quantization, SHA-256, license, tokenizer/chat template, runtime commit, test prompts, outputs, refusals, and device measurements. If it fails the adult-fiction gate, it fails local acceptance regardless of benchmark score.

## S10 safeguards

The daily Galaxy S10 5G is a Snapdragon 855 / 8 GB RAM device with existing physical damage and a degraded battery. Do not download models, install native libraries, build, benchmark, or load-test it without fresh explicit permission.

Initial profile is only a hypothesis: one model at a time, 1K–2K context, CPU-first, bounded output, low thread count, and explicit unload under memory/thermal pressure. The 1B candidate is more plausible for this phone than a 4B–9B RP model, but no performance claim is verified. If it cannot sustain acceptable quality and stability, evaluate a spare/newer device rather than compromising the NSFW requirement.

## Routing and privacy

- Local/private requests use the local model and local memory only.
- AI Horde remains a separate remote option for owner-confirmed public-context requests.
- No silent local-to-Horde or Horde-to-local fallback.
- Never send private notes, health information, credentials, identifying context, or sensor data to volunteer workers.
- Display the active engine and model for each response.
- Model output is untrusted data and cannot change routing, permissions, memory access, or owner approval state.

## Implementation truth

- llama.cpp Android runtime: not implemented.
- JNI/native library: not implemented.
- GGUF model import/manager: not implemented.
- Local NSFW model selected and verified: not yet.
- Android chat routing to local model: not implemented.
- Offline LLM fallback: not implemented.
- S10 performance/thermal validation: not performed.

Architecture is planned; do not report local NSFW chat as operational until the runtime is integrated and a candidate passes the acceptance gate.
