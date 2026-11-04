package dev.capri.companion

/**
 * Narrow JNI boundary for the future llama.cpp runtime.
 *
 * This API reports unavailable until the native library is packaged. The
 * current native bridge is a truthful placeholder and cannot load GGUF files,
 * generate tokens, access tools, or route requests remotely.
 */
class CapriLocalInferenceRuntime {
    data class Status(
        val available: Boolean,
        val abiVersion: Int?,
        val message: String
    )

    companion object {
        private const val EXPECTED_ABI_VERSION = 1
        private val libraryLoaded: Boolean = runCatching {
            System.loadLibrary("capri_local_runtime")
        }.isSuccess
    }

    fun status(): Status {
        if (!libraryLoaded) {
            return Status(false, null, "Native local runtime library is not packaged.")
        }
        return runCatching {
            val version = nativeAbiVersion()
            val state = nativeRuntimeState()
            val message = nativeStatusMessage()
            Status(
                available = version == EXPECTED_ABI_VERSION && state == 1,
                abiVersion = version,
                message = message
            )
        }.getOrElse {
            Status(false, null, "Native runtime status check failed: " +
                (it.message ?: it.javaClass.simpleName))
        }
    }

    private external fun nativeAbiVersion(): Int
    private external fun nativeRuntimeState(): Int
    private external fun nativeStatusMessage(): String
}
