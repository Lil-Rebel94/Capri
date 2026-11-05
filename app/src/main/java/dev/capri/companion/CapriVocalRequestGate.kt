package dev.capri.companion

import java.util.concurrent.atomic.AtomicLong

/** Process-wide cancellation gate shared by the Activity and persistent runtime service. */
internal object CapriVocalRequestGate {
    private val generation = AtomicLong(0L)

    fun begin(): Long = generation.incrementAndGet()

    fun cancel(): Long = generation.incrementAndGet()

    fun isCurrent(requestId: Long): Boolean = generation.get() == requestId
}
