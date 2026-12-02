package dev.capri.companion

import java.util.UUID

enum class CapriSessionState {
    OPEN,
    CLOSING,
    CLOSED_CLEAN,
    CLEANUP_INCOMPLETE,
    CLOSURE_UNVERIFIED
}

data class CapriResourceReceipt(
    val resourceId: String,
    val released: Boolean,
    val detail: String
)

data class CapriSessionReceipt(
    val sessionId: String,
    val endpointId: String?,
    val state: CapriSessionState,
    val openedAtEpochMillis: Long,
    val closedAtEpochMillis: Long?,
    val resources: List<CapriResourceReceipt>,
    val interruptionObserved: Boolean
)

/**
 * Tracks resources created by one Capri task and releases them in reverse
 * acquisition order. This is a local lifecycle primitive; remote endpoint
 * cleanup requires a separately authenticated endpoint adapter.
 */
class CapriSessionLifecycle(
    private val idFactory: () -> String = { UUID.randomUUID().toString() }
) {
    private data class CleanupEntry(
        val resourceId: String,
        val release: () -> Boolean
    )

    private data class MutableSession(
        val id: String,
        val endpointId: String?,
        val openedAt: Long,
        val cleanups: MutableList<CleanupEntry> = mutableListOf(),
        val receipts: MutableList<CapriResourceReceipt> = mutableListOf(),
        var state: CapriSessionState = CapriSessionState.OPEN,
        var closedAt: Long? = null,
        var interrupted: Boolean = false
    )

    private val sessions = linkedMapOf<String, MutableSession>()

    @Synchronized
    fun open(endpointId: String? = null, nowEpochMillis: Long): CapriSessionReceipt {
        require(nowEpochMillis > 0) { "Session timestamp must be positive." }
        require(endpointId == null || endpointId.matches(Regex("[A-Za-z0-9_-]{8,80}"))) {
            "Endpoint ID is invalid."
        }
        val id = idFactory()
        require(id.isNotBlank() && id !in sessions) { "Session ID must be unique and nonblank." }
        val session = MutableSession(id, endpointId, nowEpochMillis)
        sessions[id] = session
        return session.toReceipt()
    }

    @Synchronized
    fun registerCleanup(
        sessionId: String,
        resourceId: String,
        release: () -> Boolean
    ): Boolean {
        val session = sessions[sessionId] ?: return false
        if (session.state != CapriSessionState.OPEN ||
            resourceId.isBlank() || resourceId.length > 120 ||
            session.cleanups.any { it.resourceId == resourceId } ||
            session.receipts.any { it.resourceId == resourceId }
        ) return false
        session.cleanups += CleanupEntry(resourceId, release)
        return true
    }

    fun close(sessionId: String, nowEpochMillis: Long): CapriSessionReceipt? =
        finish(sessionId, nowEpochMillis, interrupted = false)

    fun markConnectionLost(sessionId: String, nowEpochMillis: Long): CapriSessionReceipt? =
        finish(sessionId, nowEpochMillis, interrupted = true)

    @Synchronized
    fun get(sessionId: String): CapriSessionReceipt? = sessions[sessionId]?.toReceipt()

    private fun finish(
        sessionId: String,
        nowEpochMillis: Long,
        interrupted: Boolean
    ): CapriSessionReceipt? {
        val pending: List<CleanupEntry>
        synchronized(this) {
            val session = sessions[sessionId] ?: return null
            if (session.state != CapriSessionState.OPEN) return session.toReceipt()
            require(nowEpochMillis >= session.openedAt) { "Close time cannot precede session start." }
            session.interrupted = interrupted
            session.state = CapriSessionState.CLOSING
            pending = session.cleanups.asReversed()
            session.cleanups.clear()
        }

        val results = pending.map { entry ->
            val released = runCatching { entry.release() }.getOrDefault(false)
            CapriResourceReceipt(
                entry.resourceId,
                released,
                if (released) "Resource release confirmed." else "Resource release failed or could not be verified."
            )
        }

        synchronized(this) {
            val session = sessions[sessionId] ?: return null
            session.receipts += results
            session.closedAt = nowEpochMillis
            session.state = when {
                results.any { !it.released } -> CapriSessionState.CLEANUP_INCOMPLETE
                interrupted -> CapriSessionState.CLOSURE_UNVERIFIED
                else -> CapriSessionState.CLOSED_CLEAN
            }
            return session.toReceipt()
        }
    }

    private fun MutableSession.toReceipt() = CapriSessionReceipt(
        sessionId = id,
        endpointId = endpointId,
        state = state,
        openedAtEpochMillis = openedAt,
        closedAtEpochMillis = closedAt,
        resources = receipts.toList(),
        interruptionObserved = interrupted
    )
}
