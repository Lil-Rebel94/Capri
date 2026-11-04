#include <jni.h>
#include <llama.h>

#include <algorithm>
#include <atomic>
#include <cstdint>
#include <mutex>
#include <string>
#include <vector>

namespace {
constexpr jint kAbiVersion = 1;
constexpr jint kStateUnavailable = 0;
constexpr jint kStateReady = 1;
constexpr jint kStateModelLoaded = 2;

std::mutex g_runtime_mutex;
llama_model * g_model = nullptr;
llama_context * g_context = nullptr;
bool g_backend_ready = false;
std::atomic_bool g_cancel_requested{false};

bool abort_if_cancelled(void *) {
    return g_cancel_requested.load();
}

std::string from_java_string(JNIEnv * env, jstring value) {
    const jsize length = env->GetStringLength(value);
    const jchar * chars = env->GetStringChars(value, nullptr);
    if (chars == nullptr) return {};
    std::string output;
    output.reserve(static_cast<size_t>(length) * 3);
    for (jsize i = 0; i < length; ++i) {
        uint32_t codepoint = chars[i];
        if (codepoint >= 0xd800 && codepoint <= 0xdbff && i + 1 < length) {
            const uint32_t low = chars[i + 1];
            if (low >= 0xdc00 && low <= 0xdfff) {
                codepoint = 0x10000 + ((codepoint - 0xd800) << 10) + (low - 0xdc00);
                ++i;
            } else {
                codepoint = 0xfffd;
            }
        } else if (codepoint >= 0xdc00 && codepoint <= 0xdfff) {
            codepoint = 0xfffd;
        }
        if (codepoint <= 0x7f) {
            output.push_back(static_cast<char>(codepoint));
        } else if (codepoint <= 0x7ff) {
            output.push_back(static_cast<char>(0xc0 | (codepoint >> 6)));
            output.push_back(static_cast<char>(0x80 | (codepoint & 0x3f)));
        } else if (codepoint <= 0xffff) {
            output.push_back(static_cast<char>(0xe0 | (codepoint >> 12)));
            output.push_back(static_cast<char>(0x80 | ((codepoint >> 6) & 0x3f)));
            output.push_back(static_cast<char>(0x80 | (codepoint & 0x3f)));
        } else {
            output.push_back(static_cast<char>(0xf0 | (codepoint >> 18)));
            output.push_back(static_cast<char>(0x80 | ((codepoint >> 12) & 0x3f)));
            output.push_back(static_cast<char>(0x80 | ((codepoint >> 6) & 0x3f)));
            output.push_back(static_cast<char>(0x80 | (codepoint & 0x3f)));
        }
    }
    env->ReleaseStringChars(value, chars);
    return output;
}

void throw_state(JNIEnv * env, const char * message) {
    jclass type = env->FindClass("java/lang/IllegalStateException");
    if (type != nullptr) env->ThrowNew(type, message);
}

jstring to_java_string(JNIEnv * env, const std::string & input) {
    std::vector<jchar> utf16;
    utf16.reserve(input.size());
    size_t i = 0;
    while (i < input.size()) {
        const auto c0 = static_cast<uint8_t>(input[i]);
        uint32_t codepoint = 0xfffd;
        size_t count = 1;
        if (c0 < 0x80) {
            codepoint = c0;
        } else if ((c0 & 0xe0) == 0xc0 && i + 1 < input.size()) {
            const auto c1 = static_cast<uint8_t>(input[i + 1]);
            if ((c1 & 0xc0) == 0x80) { codepoint = ((c0 & 0x1f) << 6) | (c1 & 0x3f); count = 2; }
        } else if ((c0 & 0xf0) == 0xe0 && i + 2 < input.size()) {
            const auto c1 = static_cast<uint8_t>(input[i + 1]);
            const auto c2 = static_cast<uint8_t>(input[i + 2]);
            if ((c1 & 0xc0) == 0x80 && (c2 & 0xc0) == 0x80) {
                codepoint = ((c0 & 0x0f) << 12) | ((c1 & 0x3f) << 6) | (c2 & 0x3f); count = 3;
            }
        } else if ((c0 & 0xf8) == 0xf0 && i + 3 < input.size()) {
            const auto c1 = static_cast<uint8_t>(input[i + 1]);
            const auto c2 = static_cast<uint8_t>(input[i + 2]);
            const auto c3 = static_cast<uint8_t>(input[i + 3]);
            if ((c1 & 0xc0) == 0x80 && (c2 & 0xc0) == 0x80 && (c3 & 0xc0) == 0x80) {
                codepoint = ((c0 & 0x07) << 18) | ((c1 & 0x3f) << 12) | ((c2 & 0x3f) << 6) | (c3 & 0x3f); count = 4;
            }
        }
        if (codepoint > 0x10ffff || (codepoint >= 0xd800 && codepoint <= 0xdfff) ||
            (count == 2 && codepoint < 0x80) || (count == 3 && codepoint < 0x800) ||
            (count == 4 && codepoint < 0x10000)) {
            codepoint = 0xfffd;
            count = 1;
        }
        if (codepoint <= 0xffff) {
            utf16.push_back(static_cast<jchar>(codepoint));
        } else {
            codepoint -= 0x10000;
            utf16.push_back(static_cast<jchar>(0xd800 + (codepoint >> 10)));
            utf16.push_back(static_cast<jchar>(0xdc00 + (codepoint & 0x3ff)));
        }
        i += count;
    }
    if (utf16.empty()) return env->NewStringUTF("");
    return env->NewString(utf16.data(), static_cast<jsize>(utf16.size()));
}

void release_model_locked() {
    if (g_context != nullptr) {
        llama_free(g_context);
        g_context = nullptr;
    }
    if (g_model != nullptr) {
        llama_model_free(g_model);
        g_model = nullptr;
    }
}
}

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *, void *) {
    llama_backend_init();
    g_backend_ready = true;
    return JNI_VERSION_1_6;
}

extern "C" JNIEXPORT void JNICALL JNI_OnUnload(JavaVM *, void *) {
    std::lock_guard<std::mutex> lock(g_runtime_mutex);
    release_model_locked();
    if (g_backend_ready) {
        llama_backend_free();
        g_backend_ready = false;
    }
}

extern "C" JNIEXPORT jint JNICALL
Java_dev_capri_companion_CapriLocalInferenceRuntime_nativeAbiVersion(
    JNIEnv *, jobject) {
    return kAbiVersion;
}

extern "C" JNIEXPORT jint JNICALL
Java_dev_capri_companion_CapriLocalInferenceRuntime_nativeRuntimeState(
    JNIEnv *, jobject) {
    std::lock_guard<std::mutex> lock(g_runtime_mutex);
    if (!g_backend_ready) return kStateUnavailable;
    return g_model != nullptr && g_context != nullptr ? kStateModelLoaded : kStateReady;
}

extern "C" JNIEXPORT jstring JNICALL
Java_dev_capri_companion_CapriLocalInferenceRuntime_nativeStatusMessage(
    JNIEnv * env, jobject) {
    std::lock_guard<std::mutex> lock(g_runtime_mutex);
    std::string message = "llama.cpp ";
    message += llama_version();
    message += g_model != nullptr && g_context != nullptr
        ? " ready; a local model is loaded and can generate offline."
        : " ready; no local model is loaded.";
    return env->NewStringUTF(message.c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_dev_capri_companion_CapriLocalInferenceRuntime_nativeEngineVersion(
    JNIEnv * env, jobject) {
    return env->NewStringUTF(llama_version());
}

extern "C" JNIEXPORT jboolean JNICALL
Java_dev_capri_companion_CapriLocalInferenceRuntime_nativeLoadModel(
    JNIEnv * env, jobject, jstring jmodel_path, jint requested_context, jint requested_threads) {
    if (jmodel_path == nullptr) return JNI_FALSE;
    const std::string model_path = from_java_string(env, jmodel_path);
    if (model_path.empty()) return JNI_FALSE;

    std::lock_guard<std::mutex> lock(g_runtime_mutex);
    if (!g_backend_ready || g_model != nullptr || g_context != nullptr) return JNI_FALSE;

    g_cancel_requested.store(false);
    llama_model_params model_params = llama_model_default_params();
    model_params.n_gpu_layers = 0; // CPU-only first pass; no hidden accelerator/offload.
    llama_model * model = llama_model_load_from_file(model_path.c_str(), model_params);
    if (model == nullptr) return JNI_FALSE;

    const int32_t trained_context = llama_model_n_ctx_train(model);
    const uint32_t requested = static_cast<uint32_t>(std::clamp(requested_context, 256, 2048));
    const uint32_t context_size = trained_context > 0
        ? std::min(requested, static_cast<uint32_t>(trained_context))
        : requested;

    llama_context_params context_params = llama_context_default_params();
    context_params.n_ctx = context_size;
    context_params.n_batch = std::min<uint32_t>(128, context_size);
    context_params.n_ubatch = std::min<uint32_t>(128, context_size);
    context_params.n_seq_max = 1;
    context_params.n_threads = std::clamp(requested_threads, 1, 2);
    context_params.n_threads_batch = std::clamp(requested_threads, 1, 2);
    context_params.offload_kqv = false;
    context_params.abort_callback = abort_if_cancelled;

    llama_context * context = llama_init_from_model(model, context_params);
    if (context == nullptr) {
        llama_model_free(model);
        return JNI_FALSE;
    }

    g_model = model;
    g_context = context;
    return JNI_TRUE;
}

extern "C" JNIEXPORT void JNICALL
Java_dev_capri_companion_CapriLocalInferenceRuntime_nativeUnloadModel(
    JNIEnv *, jobject) {
    g_cancel_requested.store(true);
    std::lock_guard<std::mutex> lock(g_runtime_mutex);
    release_model_locked();
}

extern "C" JNIEXPORT jstring JNICALL
Java_dev_capri_companion_CapriLocalInferenceRuntime_nativeGenerate(
    JNIEnv * env, jobject, jobjectArray jroles, jobjectArray jcontents, jint requested_tokens) {
    std::lock_guard<std::mutex> lock(g_runtime_mutex);
    if (g_model == nullptr || g_context == nullptr) {
        throw_state(env, "No approved local model is loaded.");
        return nullptr;
    }
    if (g_cancel_requested.exchange(false)) {
        throw_state(env, "Local generation was cancelled before it started.");
        return nullptr;
    }
    struct CancelReset {
        ~CancelReset() { g_cancel_requested.store(false); }
    } cancel_reset;
    if (jroles == nullptr || jcontents == nullptr) {
        throw_state(env, "Local chat messages are missing.");
        return nullptr;
    }
    const jsize count = env->GetArrayLength(jroles);
    if (count < 1 || count > 32 || env->GetArrayLength(jcontents) != count) {
        throw_state(env, "Local chat must contain 1 to 32 matching role/content messages.");
        return nullptr;
    }

    std::vector<std::string> roles;
    std::vector<std::string> contents;
    roles.reserve(static_cast<size_t>(count));
    contents.reserve(static_cast<size_t>(count));
    size_t total_chars = 0;
    for (jsize i = 0; i < count; ++i) {
        auto role_value = static_cast<jstring>(env->GetObjectArrayElement(jroles, i));
        auto content_value = static_cast<jstring>(env->GetObjectArrayElement(jcontents, i));
        if (role_value == nullptr || content_value == nullptr) {
            throw_state(env, "Local chat contains a null message.");
            return nullptr;
        }
        std::string role = from_java_string(env, role_value);
        std::string content = from_java_string(env, content_value);
        if (env->ExceptionCheck()) return nullptr;
        env->DeleteLocalRef(role_value);
        env->DeleteLocalRef(content_value);
        if (content.find('\0') != std::string::npos) {
            throw_state(env, "Local chat message contains an unsupported null character.");
            return nullptr;
        }
        if (role != "system" && role != "user" && role != "assistant") {
            throw_state(env, "Unsupported local chat role.");
            return nullptr;
        }
        if (content.size() > 16000 || total_chars > 48000 - content.size()) {
            throw_state(env, "Local conversation exceeds the safe input limit.");
            return nullptr;
        }
        total_chars += content.size();
        roles.push_back(std::move(role));
        contents.push_back(std::move(content));
    }

    const char * chat_template = llama_model_chat_template(g_model, nullptr);
    if (chat_template == nullptr || chat_template[0] == '\\0') {
        throw_state(env, "This GGUF has no embedded chat template. Review its model card and template before use.");
        return nullptr;
    }

    std::vector<llama_chat_message> messages;
    messages.reserve(roles.size());
    for (size_t i = 0; i < roles.size(); ++i) {
        messages.push_back({roles[i].c_str(), contents[i].c_str()});
    }
    size_t prompt_capacity = std::max<size_t>(1024, total_chars * 4 + 1024);
    if (prompt_capacity > static_cast<size_t>(INT32_MAX)) {
        throw_state(env, "Local prompt is too large.");
        return nullptr;
    }
    std::vector<char> prompt_buffer(prompt_capacity);
    int32_t prompt_size = llama_chat_apply_template(
        chat_template, messages.data(), messages.size(), true,
        prompt_buffer.data(), static_cast<int32_t>(prompt_buffer.size()));
    if (prompt_size < 0) {
        throw_state(env, "llama.cpp could not apply this model's chat template.");
        return nullptr;
    }
    if (static_cast<size_t>(prompt_size) >= prompt_buffer.size()) {
        prompt_buffer.resize(static_cast<size_t>(prompt_size) + 1);
        prompt_size = llama_chat_apply_template(
            chat_template, messages.data(), messages.size(), true,
            prompt_buffer.data(), static_cast<int32_t>(prompt_buffer.size()));
        if (prompt_size < 0 || static_cast<size_t>(prompt_size) >= prompt_buffer.size()) {
            throw_state(env, "Formatted local prompt exceeded the supported size.");
            return nullptr;
        }
    }
    const std::string prompt(prompt_buffer.data(), static_cast<size_t>(prompt_size));
    const llama_vocab * vocab = llama_model_get_vocab(g_model);
    int32_t token_count = llama_tokenize(vocab, prompt.c_str(), static_cast<int32_t>(prompt.size()), nullptr, 0, true, true);
    if (token_count == INT32_MIN) {
        throw_state(env, "Local prompt tokenization overflowed.");
        return nullptr;
    }
    if (token_count < 0) token_count = -token_count;
    if (token_count <= 0 || token_count > 8192) {
        throw_state(env, "Local prompt token count is invalid or exceeds the safety limit.");
        return nullptr;
    }
    std::vector<llama_token> prompt_tokens(static_cast<size_t>(token_count));
    token_count = llama_tokenize(
        vocab, prompt.c_str(), static_cast<int32_t>(prompt.size()),
        prompt_tokens.data(), static_cast<int32_t>(prompt_tokens.size()), true, true);
    if (token_count <= 0) {
        throw_state(env, "Local prompt tokenization failed.");
        return nullptr;
    }
    prompt_tokens.resize(static_cast<size_t>(token_count));

    const uint32_t context_capacity = llama_n_ctx(g_context);
    const int32_t max_output = std::clamp(requested_tokens, 1, 256);
    if (prompt_tokens.size() + static_cast<size_t>(max_output) >= context_capacity) {
        throw_state(env, "Conversation is too long for the loaded context. Shorten the local history.");
        return nullptr;
    }

    llama_memory_clear(llama_get_memory(g_context), false);
    llama_batch batch = llama_batch_init(128, 0, 1);
    if (batch.token == nullptr || batch.pos == nullptr || batch.n_seq_id == nullptr ||
        batch.seq_id == nullptr || batch.logits == nullptr) {
        llama_batch_free(batch);
        throw_state(env, "Could not allocate the local inference batch.");
        return nullptr;
    }

    bool decode_failed = false;
    for (size_t offset = 0; offset < prompt_tokens.size(); offset += 128) {
        const size_t batch_count = std::min<size_t>(128, prompt_tokens.size() - offset);
        batch.n_tokens = static_cast<int32_t>(batch_count);
        for (size_t j = 0; j < batch_count; ++j) {
            const size_t position = offset + j;
            batch.token[j] = prompt_tokens[position];
            batch.pos[j] = static_cast<llama_pos>(position);
            batch.n_seq_id[j] = 1;
            batch.seq_id[j][0] = 0;
            batch.logits[j] = position + 1 == prompt_tokens.size() ? 1 : 0;
        }
        if (g_cancel_requested.load() || llama_decode(g_context, batch) != 0) {
            decode_failed = true;
            break;
        }
    }

    std::string generated;
    llama_sampler_chain_params sampler_params = llama_sampler_chain_default_params();
    llama_sampler * sampler = llama_sampler_chain_init(sampler_params);
    llama_sampler * top_k = llama_sampler_init_top_k(40);
    llama_sampler * top_p = llama_sampler_init_top_p(0.9f, 1);
    llama_sampler * temperature = llama_sampler_init_temp(0.75f);
    llama_sampler * distribution = llama_sampler_init_dist(static_cast<uint32_t>(llama_time_us()));
    if (sampler == nullptr || top_k == nullptr || top_p == nullptr ||
        temperature == nullptr || distribution == nullptr) {
        if (top_k != nullptr) llama_sampler_free(top_k);
        if (top_p != nullptr) llama_sampler_free(top_p);
        if (temperature != nullptr) llama_sampler_free(temperature);
        if (distribution != nullptr) llama_sampler_free(distribution);
        if (sampler != nullptr) llama_sampler_free(sampler);
        llama_batch_free(batch);
        throw_state(env, "Could not initialize local sampling.");
        return nullptr;
    }
    llama_sampler_chain_add(sampler, top_k);
    llama_sampler_chain_add(sampler, top_p);
    llama_sampler_chain_add(sampler, temperature);
    llama_sampler_chain_add(sampler, distribution);

    int32_t generated_tokens = 0;
    while (!decode_failed && generated_tokens < max_output && !g_cancel_requested.load()) {
        const llama_token token = llama_sampler_sample(sampler, g_context, -1);
        if (llama_vocab_is_eog(vocab, token)) break;
        llama_sampler_accept(sampler, token);

        std::vector<char> piece(256);
        int32_t piece_size = llama_token_to_piece(vocab, token, piece.data(), static_cast<int32_t>(piece.size()), 0, false);
        if (piece_size < 0) {
            piece.resize(static_cast<size_t>(-piece_size));
            piece_size = llama_token_to_piece(vocab, token, piece.data(), static_cast<int32_t>(piece.size()), 0, false);
        }
        if (piece_size > 0) generated.append(piece.data(), static_cast<size_t>(piece_size));

        batch.n_tokens = 1;
        batch.token[0] = token;
        batch.pos[0] = static_cast<llama_pos>(prompt_tokens.size() + static_cast<size_t>(generated_tokens));
        batch.n_seq_id[0] = 1;
        batch.seq_id[0][0] = 0;
        batch.logits[0] = 1;
        if (g_cancel_requested.load() || llama_decode(g_context, batch) != 0) {
            decode_failed = true;
            break;
        }
        ++generated_tokens;
    }

    llama_sampler_free(sampler);
    llama_batch_free(batch);
    if (decode_failed && generated.empty()) {
        throw_state(env, g_cancel_requested.load() ? "Local generation was cancelled." : "llama.cpp failed while decoding.");
        return nullptr;
    }
    return to_java_string(env, generated);
}

extern "C" JNIEXPORT void JNICALL
Java_dev_capri_companion_CapriLocalInferenceRuntime_nativeCancelGeneration(
    JNIEnv *, jobject) {
    g_cancel_requested.store(true);
}
