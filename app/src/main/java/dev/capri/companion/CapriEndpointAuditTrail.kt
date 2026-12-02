package dev.capri.companion

/**
 * Bounded metadata-only record of remote capability requests.
 * Payloads and device resource values are deliberately never retained.
 */
data class CapriEndpointAuditEvent(
    val occurredAtEpochMillis: Long,
    val peerId: String,
    val capabilityId: String,
    val status: CapriEndpointRemoteStatus
)

class CapriEndpointAuditTrail(
    private val capacity: Int = DEFAULT_CAPACITY,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val lock = Any()
    private val events = ArrayDeque<CapriEndpointAuditEvent>()

    init {
        require(capacity in 1..MAX_CAPACITY)
    }

    fun record(peerId: String, capabilityId: String, status: CapriEndpointRemoteStatus) {
        if (!peerId.matches(PEER_ID_PATTERN) ||
            capabilityId.isBlank() || capabilityId.length > MAX_CAPABILITY_ID_LENGTH
        ) return

        synchronized(lock) {
            events.addLast(
                CapriEndpointAuditEvent(
                    occurredAtEpochMillis = clock().coerceAtLeast(0L),
                    peerId = peerId,
                    capabilityId = capabilityId,
                    status = status
                )
            )
            while (events.size > capacity) events.removeFirst()
        }
    }

    /** Returns newest-first immutable results, capped independently of caller input. */
    fun snapshot(limit: Int = capacity): List<CapriEndpointAuditEvent> {
        require(limit >= 0)
        return synchronized(lock) {
            events.toList().asReversed().take(limit.coerceAtMost(capacity))
        }
    }

    companion object {
        const val DEFAULT_CAPACITY = 200
        const val MAX_CAPACITY = 1_000
        private const val MAX_CAPABILITY_ID_LENGTH = 96
        private val PEER_ID_PATTERN = Regex("sha256:[A-F0-9]{64}")
    }
}
