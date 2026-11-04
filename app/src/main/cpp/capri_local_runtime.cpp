#include <jni.h>
#include <llama.h>

#include <algorithm>
#include <mutex>
#include <string>

namespace {
constexpr jint kAbiVersion = 1;
constexpr jint kStateUnavailable = 0;
constexpr jint kStateReady = 1;
constexpr jint kStateModelLoaded = 2;

std::mutex g_runtime_mutex;
llama_model * g_model = nullptr;
llama_context * g_context = nullptr;
bool g_backend_ready = false;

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
        ? " ready; a local model is loaded, but generation is not wired yet."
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
    const char * model_path = env->GetStringUTFChars(jmodel_path, nullptr);
    if (model_path == nullptr) return JNI_FALSE;

    std::lock_guard<std::mutex> lock(g_runtime_mutex);
    if (!g_backend_ready || g_model != nullptr || g_context != nullptr) {
        env->ReleaseStringUTFChars(jmodel_path, model_path);
        return JNI_FALSE;
    }

    llama_model_params model_params = llama_model_default_params();
    model_params.n_gpu_layers = 0; // CPU-only first pass; no hidden accelerator/offload.
    llama_model * model = llama_model_load_from_file(model_path, model_params);
    env->ReleaseStringUTFChars(jmodel_path, model_path);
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
    std::lock_guard<std::mutex> lock(g_runtime_mutex);
    release_model_locked();
}
