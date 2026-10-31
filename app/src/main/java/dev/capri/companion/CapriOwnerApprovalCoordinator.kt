package dev.capri.companion

/**
 * Pure owner-approval state machine. It does not display biometric UI or execute actions.
 * The Android host must authenticate the owner and invoke these transitions only from
 * the trusted approval flow. Biometric success is single-request and process-local.
 */
enum class CapriOwnerDecision { APPROVE, DECLINE, DEFER }

enum class CapriOwnerApprovalState {
    AWAITING_OWNER_DECISION,
    AWAITING_BIOMETRIC,
    DEFERRED,
    DECLINED,
    AUTHENTICATED_FOR_THIS_ACTION,
    EXECUTION_ATTEMPTED,
    EXECUTED,
    AUTHENTICATION_FAILED
}

enum class CapriOwnerOperation { READ, USE, INSTALL, MODIFY, REMOVE }

data class CapriOwnerApprovalRequest(
    val requestId: String,
    val resource: String,
    val operation: CapriOwnerOperation,
    val rationale: String,
    val scope: String,
    val riskSummary: String,
    val createdAtEpochMillis: Long
)

data class CapriOwnerApprovalRecord(
    val request: CapriOwnerApprovalRequest,
    val state: CapriOwnerApprovalState,
    val deferredAtEpochMillis: Long? = null,
    val remindAtEpochMillis: Long? = null,
    val authenticatedAtEpochMillis: Long? = null
)

object CapriOwnerApprovalCoordinator {
    fun create(request: CapriOwnerApprovalRequest): CapriOwnerApprovalRecord? {
        if (!valid(request)) return null
        return CapriOwnerApprovalRecord(
            request = request,
            state = CapriOwnerApprovalState.AWAITING_OWNER_DECISION
        )
    }

    fun decide(
        record: CapriOwnerApprovalRecord,
        decision: CapriOwnerDecision,
        nowEpochMillis: Long,
        remindAtEpochMillis: Long? = null
    ): CapriOwnerApprovalRecord? {
        if (record.state != CapriOwnerApprovalState.AWAITING_OWNER_DECISION ||
            nowEpochMillis < record.request.createdAtEpochMillis ||
            (remindAtEpochMillis != null && remindAtEpochMillis <= nowEpochMillis)
        ) return null

        return when (decision) {
            CapriOwnerDecision.APPROVE -> record.copy(
                state = CapriOwnerApprovalState.AWAITING_BIOMETRIC,
                deferredAtEpochMillis = null,
                remindAtEpochMillis = null
            )
            CapriOwnerDecision.DECLINE -> record.copy(
                state = CapriOwnerApprovalState.DECLINED,
                deferredAtEpochMillis = null,
                remindAtEpochMillis = null
            )
            CapriOwnerDecision.DEFER -> record.copy(
                state = CapriOwnerApprovalState.DEFERRED,
                deferredAtEpochMillis = nowEpochMillis,
                remindAtEpochMillis = remindAtEpochMillis
            )
        }
    }

    /** Reopening a deferred item only restores the decision screen; it never approves it. */
    fun reopenDeferred(
        record: CapriOwnerApprovalRecord,
        nowEpochMillis: Long
    ): CapriOwnerApprovalRecord? {
        if (record.state != CapriOwnerApprovalState.DEFERRED ||
            nowEpochMillis < record.request.createdAtEpochMillis
        ) return null
        return record.copy(
            state = CapriOwnerApprovalState.AWAITING_OWNER_DECISION,
            deferredAtEpochMillis = null,
            remindAtEpochMillis = null
        )
    }

    fun biometricResult(
        record: CapriOwnerApprovalRecord,
        authenticated: Boolean,
        authenticatedAtEpochMillis: Long? = null
    ): CapriOwnerApprovalRecord? {
        if (record.state != CapriOwnerApprovalState.AWAITING_BIOMETRIC ||
            (authenticated && (authenticatedAtEpochMillis == null ||
                authenticatedAtEpochMillis < record.request.createdAtEpochMillis))
        ) return null
        return record.copy(
            state = if (authenticated) {
                CapriOwnerApprovalState.AUTHENTICATED_FOR_THIS_ACTION
            } else {
                CapriOwnerApprovalState.AUTHENTICATION_FAILED
            },
            authenticatedAtEpochMillis = if (authenticated) authenticatedAtEpochMillis else null
        )
    }

    /** A failed/cancelled biometric attempt returns to a fresh owner decision. */
    fun retryAfterAuthenticationFailure(record: CapriOwnerApprovalRecord): CapriOwnerApprovalRecord? {
        if (record.state != CapriOwnerApprovalState.AUTHENTICATION_FAILED) return null
        return record.copy(
            state = CapriOwnerApprovalState.AWAITING_OWNER_DECISION,
            authenticatedAtEpochMillis = null
        )
    }

    /** Consume the one-time authorization before handing control to an operation handler. */
    fun beginExecution(record: CapriOwnerApprovalRecord): CapriOwnerApprovalRecord? {
        if (record.state != CapriOwnerApprovalState.AUTHENTICATED_FOR_THIS_ACTION) return null
        return record.copy(state = CapriOwnerApprovalState.EXECUTION_ATTEMPTED)
    }

    /** Call only after the operation handler reports successful completion. */
    fun markExecuted(record: CapriOwnerApprovalRecord): CapriOwnerApprovalRecord? {
        if (record.state != CapriOwnerApprovalState.EXECUTION_ATTEMPTED) return null
        return record.copy(state = CapriOwnerApprovalState.EXECUTED)
    }

    private fun valid(request: CapriOwnerApprovalRequest): Boolean =
        request.requestId.matches(Regex("[A-Za-z0-9_-]{8,80}")) &&
            request.resource.isNotBlank() && request.resource.length <= 200 &&
            request.rationale.isNotBlank() && request.rationale.length <= 1000 &&
            request.scope.isNotBlank() && request.scope.length <= 1000 &&
            request.riskSummary.isNotBlank() && request.riskSummary.length <= 1000 &&
            request.createdAtEpochMillis >= 0
}
