#include <jni.h>
#include <string>

// Safe placeholder ABI. No model is loaded and no inference is performed.
// Replace this implementation only when a pinned llama.cpp source tree is
// added and the native resource/cancellation contract is implemented.
namespace {
constexpr jint kAbiVersion = 1;
constexpr jint kStateUnavailable = 0;
}

extern "C" JNIEXPORT jint JNICALL
Java_dev_capri_companion_CapriLocalInferenceRuntime_nativeAbiVersion(
    JNIEnv*, jobject) {
    return kAbiVersion;
}

extern "C" JNIEXPORT jint JNICALL
Java_dev_capri_companion_CapriLocalInferenceRuntime_nativeRuntimeState(
    JNIEnv*, jobject) {
    return kStateUnavailable;
}

extern "C" JNIEXPORT jstring JNICALL
Java_dev_capri_companion_CapriLocalInferenceRuntime_nativeStatusMessage(
    JNIEnv* env, jobject) {
    return env->NewStringUTF(
        "Local inference engine unavailable: llama.cpp is not integrated.");
}
