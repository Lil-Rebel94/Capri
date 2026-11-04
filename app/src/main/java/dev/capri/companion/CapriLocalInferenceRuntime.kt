package dev.capri.companion

/**
 * In-process llama.cpp runtime boundary.
 *
 * Model loading is permitted only for a catalogue entry whose exact SHA-256
 * was explicitly approved by the owner. The first native milestone supports
 * CPU model load/unload, synchronous local generation, and cancellation.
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

    fun generate(messages: List<Pair<String, String>>, maxTokens: Int = 160): String {
        check(libraryLoaded) { "Native llama.cpp library is not packaged." }
        check(status().modelLoaded) { "No local model is loaded." }
        require(messages.isNotEmpty() && messages.size <= 32) { "Local chat must contain 1 to 32 messages." }
        var totalChars = 0
        messages.forEach { (role, content) ->
            require(role == "system" || role == "user" || role == "assistant") { "Unsupported local chat role." }
            require(content.length <= 16000) { "A local chat message is too long." }
            totalChars += content.length
        }
        require(totalChars <= 48000) { "Local conversation exceeds the safe input limit." }
        return nativeGenerate(
            messages.map { it.first }.toTypedArray(),
            messages.map { it.second }.toTypedArray(),
            maxTokens.coerceIn(1, 256)
        )
    }

    fun cancelGeneration() {
        if (libraryLoaded) runCatching { nativeCancelGeneration() }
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
    private external fun nativeGenerate(roles: Array<String>, contents: Array<String>, maxTokens: Int): String
    private external fun nativeCancelGeneration()
}
