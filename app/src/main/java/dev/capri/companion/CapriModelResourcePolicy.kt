package dev.capri.companion

/**
 * Conservative admission policy for an on-device GGUF model.
 *
 * Storage-backed RAM expansion is telemetry only. It is deliberately excluded
 * from the usable-memory calculation: only live OS-reported physical-memory
 * available-memory estimates can admit a model load. The native engine remains responsible
 * for reporting a realistic peak footprint, including weights, KV cache,
 * compute buffers, and allocator overhead.
 */
data class CapriMemorySnapshot(
    val totalPhysicalBytes: Long,
    val availableSystemBytes: Long,
    val appMemoryClassMb: Int,
    val lowMemory: Boolean,
    val storageBackedExpansionMb: Int = 0
) {
    init {
        require(totalPhysicalBytes > 0L)
        require(availableSystemBytes >= 0L)
        require(appMemoryClassMb > 0)
        require(storageBackedExpansionMb >= 0)
    }
}

data class CapriModelFootprint(
    val weightsBytes: Long,
    val contextAndKvBytes: Long,
    val nativeRuntimeOverheadBytes: Long
) {
    init {
        require(weightsBytes > 0L)
        require(contextAndKvBytes >= 0L)
        require(nativeRuntimeOverheadBytes >= 0L)
    }

    val estimatedPeakBytes: Long
        get() = safeAdd(safeAdd(weightsBytes, contextAndKvBytes), nativeRuntimeOverheadBytes)
}

enum class CapriModelLoadBlock {
    NONE,
    OS_LOW_MEMORY,
    INSUFFICIENT_AVAILABLE_MEMORY
}

data class CapriModelLoadAssessment(
    val allowed: Boolean,
    val block: CapriModelLoadBlock,
    val estimatedPeakBytes: Long,
    val availableSystemBytes: Long,
    val reserveBytes: Long,
    val safeBudgetBytes: Long,
    val storageBackedExpansionMbObserved: Int
)

/**
 * Uses live OS memory, never the configured RAM Plus/storage expansion number,
 * to decide whether a model may be loaded. This is a preflight guard, not a
 * guarantee against later memory pressure; monitor and unload during inference.
 */
class CapriModelResourcePolicy(
    private val minimumReserveBytes: Long = DEFAULT_MINIMUM_RESERVE_BYTES,
    private val reserveFraction: Double = DEFAULT_RESERVE_FRACTION
) {
    init {
        require(minimumReserveBytes >= 0L)
        require(reserveFraction in 0.0..0.5)
    }

    /** Choose the largest conservative context that fits live physical-memory headroom. */
    fun selectContextTokens(
        snapshot: CapriMemorySnapshot,
        weightsBytes: Long,
        nativeRuntimeOverheadBytes: Long = 512L * 1024L * 1024L
    ): Int {
        require(weightsBytes > 0L)
        require(nativeRuntimeOverheadBytes >= 0L)
        val contextBytesPer2048 = 256L * 1024L * 1024L
        for (tokens in listOf(3072, 2048)) {
            val contextBytes = contextBytesPer2048 * tokens / 2048L
            val assessment = assess(
                snapshot,
                CapriModelFootprint(weightsBytes, contextBytes, nativeRuntimeOverheadBytes)
            )
            if (assessment.allowed) return tokens
        }
        return 0
    }

    fun assess(
        snapshot: CapriMemorySnapshot,
        footprint: CapriModelFootprint
    ): CapriModelLoadAssessment {
        val reserve = maxOf(
            minimumReserveBytes,
            (snapshot.totalPhysicalBytes.toDouble() * reserveFraction).toLong()
        )
        val safeBudget = (snapshot.availableSystemBytes - reserve).coerceAtLeast(0L)
        val block = when {
            snapshot.lowMemory -> CapriModelLoadBlock.OS_LOW_MEMORY
            footprint.estimatedPeakBytes > safeBudget ->
                CapriModelLoadBlock.INSUFFICIENT_AVAILABLE_MEMORY
            else -> CapriModelLoadBlock.NONE
        }
        return CapriModelLoadAssessment(
            allowed = block == CapriModelLoadBlock.NONE,
            block = block,
            estimatedPeakBytes = footprint.estimatedPeakBytes,
            availableSystemBytes = snapshot.availableSystemBytes,
            reserveBytes = reserve,
            safeBudgetBytes = safeBudget,
            storageBackedExpansionMbObserved = snapshot.storageBackedExpansionMb
        )
    }

    companion object {
        const val DEFAULT_RESERVE_FRACTION = 0.15
        const val DEFAULT_MINIMUM_RESERVE_BYTES = 768L * 1024L * 1024L
    }
}

private fun safeAdd(left: Long, right: Long): Long {
    if (right > 0L && left > Long.MAX_VALUE - right) return Long.MAX_VALUE
    return left + right
}
