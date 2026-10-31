package dev.capri.companion

/**
 * Retry policy shared by the scheduler and diagnostic handlers.
 *
 * A refusal or authorization failure is a hard stop: retrying cannot create
 * permission and may turn a safe failure into unwanted repeated access attempts.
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
