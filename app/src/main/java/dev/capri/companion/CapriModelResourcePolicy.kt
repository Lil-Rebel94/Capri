package dev.capri.companion

/**
 * Conservative admission policy for an on-device GGUF model.
 *
 * Storage-backed RAM expansion is telemetry only. It is deliberately excluded
 * from the usable-memory calculation: only live OS-reported physical-memory
 * availability can admit a model load. The native engine remains responsible
 * for reporting a realistic peak footprint, including weights, KV cache,
 * compute buffers, and allocator overhead.
 */
data class CapriMemorySnapshot(
    val totalPhysicalBytes: Long,
    val availablePhysicalBytes: Long,
    val appMemoryClassMb: Int,
    val lowMemory: Boolean,
    val storageBackedExpansionMb: Int = 0
) {
    init {
        require(totalPhysicalBytes > 0L)
        require(availablePhysicalBytes >= 0L)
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
    INVALID_FOOTPRINT,
    OS_LOW_MEMORY,
    INSUFFICIENT_PHYSICAL_MEMORY
}

data class CapriModelLoadAssessment(
    val allowed: Boolean,
    val block: CapriModelLoadBlock,
    val estimatedPeakBytes: Long,
    val availablePhysicalBytes: Long,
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

    fun assess(
        snapshot: CapriMemorySnapshot,
        footprint: CapriModelFootprint
    ): CapriModelLoadAssessment {
        val reserve = maxOf(
            minimumReserveBytes,
            (snapshot.totalPhysicalBytes.toDouble() * reserveFraction).toLong()
        )
        val safeBudget = (snapshot.availablePhysicalBytes - reserve).coerceAtLeast(0L)
        val block = when {
            footprint.estimatedPeakBytes <= 0L -> CapriModelLoadBlock.INVALID_FOOTPRINT
            snapshot.lowMemory -> CapriModelLoadBlock.OS_LOW_MEMORY
            footprint.estimatedPeakBytes > safeBudget ->
                CapriModelLoadBlock.INSUFFICIENT_PHYSICAL_MEMORY
            else -> CapriModelLoadBlock.NONE
        }
        return CapriModelLoadAssessment(
            allowed = block == CapriModelLoadBlock.NONE,
            block = block,
            estimatedPeakBytes = footprint.estimatedPeakBytes,
            availablePhysicalBytes = snapshot.availablePhysicalBytes,
            reserveBytes = reserve,
            safeBudgetBytes = safeBudget,
            storageBackedExpansionMbObserved = snapshot.storageBackedExpansionMb
        )
    }

    companion object {
        const val DEFAULT_RESERVE_FRACTION = 0.15
        const val DEFAULT_MINIMUM_RESERVE_BYTES = 768L * 1024L * 1024L
        private fun unused() = Unit
    }
}

private fun safeAdd(left: Long, right: Long): Long {
    if (right > 0L && left > Long.MAX_VALUE - right) return Long.MAX_VALUE
    return left + right
}
