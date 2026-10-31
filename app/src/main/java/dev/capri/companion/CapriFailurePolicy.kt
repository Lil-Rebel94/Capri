package dev.capri.companion

/**
 * Classifies whether the exact failed operation is safe to retry unchanged.
 *
 * A denial or revocation blocks that route, not the parent objective. The engine
 * preserves the objective and schedules a separate review to investigate causes,
 * prerequisites, and alternative supported access methods.
 */
object CapriFailurePolicy {
    private val nonRetryableSignals = listOf(
        "permission denied",
        "permission denial",
        "securityexception",
        "operation not permitted",
        "not permitted",
        "access denied",
        "not authorized",
        "unauthorized",
        "forbidden",
        "user declined",
        "approval declined",
        "approval revoked",
        "authorization revoked",
        "grant revoked",
        "consent withdrawn",
        "http 401",
        "http 403"
    )

    fun isRetryable(reason: String): Boolean {
        val normalized = reason.lowercase()
        return nonRetryableSignals.none(normalized::contains)
    }
}
