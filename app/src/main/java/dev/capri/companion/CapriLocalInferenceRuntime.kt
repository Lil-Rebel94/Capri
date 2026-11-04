package dev.capri.companion

/**
 * In-process llama.cpp runtime boundary.
 *
 * Model loading is permitted only for a catalogue entry whose exact SHA-256
 * was explicitly approved by the owner. The first native milestone supports
 * CPU model load/unload; token generation is not implemented yet.
 */
class CapriLocalInferenceRuntime {
    data class Status(
        val available: Boolean,
        val abiVersion: Int?,
        val message: String,
        val modelLoaded: Boolean = false,
        val engineVersion: String? = null
    )

    companion object {
        private const val EXPECTED_ABI_VERSION = 1
        private val libraryLoaded: Boolean = runCatching {
            System.loadLibrary("capri_local_runtime")
        }.isSuccess
    }

    fun status(): Status {
        if (!libraryLoaded) {
            return Status(false, null, "Native llama.cpp library is not packaged.")
        }
        return runCatching {
            val version = nativeAbiVersion()
            val state = nativeRuntimeState()
            val message = nativeStatusMessage()
            val engineVersion = nativeEngineVersion()
            Status(
                available = version == EXPECTED_ABI_VERSION && state >= 1,
                abiVersion = version,
                message = message,
                modelLoaded = state == 2,
                engineVersion = engineVersion
            )
        }.getOrElse {
            Status(false, null, "Native runtime status check failed: " +
                (it.message ?: it.javaClass.simpleName))
        }
    }

    /**
     * The registry rechecks the file's private-directory location, size, and
     * SHA-256 immediately before native code receives its path.
     */
    fun loadApprovedModel(
        registry: CapriLocalModelRegistry,
        fileName: String,
        expectedSha256: String,
        contextTokens: Int = 1024,
        threads: Int = 2
    ): Boolean {
        if (!libraryLoaded) return false
        val file = registry.verifiedApprovedFile(fileName, expectedSha256) ?: return false
        return runCatching {
            nativeLoadModel(file.canonicalPath, contextTokens.coerceIn(256, 2048), threads.coerceIn(1, 2))
        }.getOrDefault(false)
    }

    fun unloadModel(): Boolean {
        if (!libraryLoaded) return false
        return runCatching {
            nativeUnloadModel()
            !status().modelLoaded
        }.getOrDefault(false)
    }

    private external fun nativeAbiVersion(): Int
    private external fun nativeRuntimeState(): Int
    private external fun nativeStatusMessage(): String
    private external fun nativeEngineVersion(): String
    private external fun nativeLoadModel(path: String, contextTokens: Int, threads: Int): Boolean
    private external fun nativeUnloadModel()
}
