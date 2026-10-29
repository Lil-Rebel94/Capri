package dev.capri.companion

/** Risk level used by the consent gate before a paired device action is dispatched. */
enum class CapriActionRisk { READ_ONLY, REVERSIBLE, SENSITIVE, DESTRUCTIVE }

/** A requested operation on one previously paired endpoint. */
data class CapriDeviceAction(
    val actionId: String,
    val endpointId: String,
    val capability: String,
    val risk: CapriActionRisk,
    val description: String
)

/**
 * A persistent takeover authorization for one paired endpoint. Transport sessions may\n * reconnect indefinitely while this grant remains active; the owner can revoke it.
 *
 * This is an authorization model, not a transport or privilege-escalation mechanism.
 * The endpoint agent must independently authenticate the session and enforce its own
 * OS-level permissions. The user approval represented here must originate from Capri's
 * real confirmation UI; callers must not synthesize approval from discovery.
 */
data class CapriTakeoverLease(
    val sessionId: String,
    val endpointId: String,
    val approvedCapabilities: Set<String>,
    val approvedAtEpochMillis: Long,
    val expiresAtEpochMillis: Long? = null,
    val approvedByUser: Boolean,
    val endpointAuthenticated: Boolean,
    val revoked: Boolean = false
) {
    fun isActiveAt(nowEpochMillis: Long): Boolean =
        approvedByUser && endpointAuthenticated && !revoked &&
            nowEpochMillis >= approvedAtEpochMillis &&\n            (expiresAtEpochMillis == null || nowEpochMillis < expiresAtEpochMillis)
}

data class CapriTakeoverDecision(
    val allowed: Boolean,
    val reason: String
)

object CapriTakeoverPolicy {
    const val MAX_LEASE_MILLIS = 30 * 60 * 1000L
    private val capabilityPattern = Regex("[a-z][a-z0-9_.-]{1,63}")

    fun createLease(
        endpoint: CapriPairedEndpoint,
        sessionId: String,
        requestedCapabilities: Set<String>,
        nowEpochMillis: Long,
        leaseMillis: Long? = null,
        userApproved: Boolean,
        endpointAuthenticated: Boolean
    ): CapriTakeoverLease? {
        if (endpoint.validate().isNotEmpty()) return null
        if (!sessionId.matches(Regex("[a-zA-Z0-9_-]{8,80}"))) return null
        if (!userApproved || !endpointAuthenticated) return null
        if (nowEpochMillis < 0 || (leaseMillis != null &&\n                (leaseMillis <= 0 || leaseMillis > Long.MAX_VALUE - nowEpochMillis))) return null
        if (requestedCapabilities.isEmpty() || requestedCapabilities.size > 32) return null
        if (requestedCapabilities.any { !it.matches(capabilityPattern) }) return null
        if (!endpoint.grantedCapabilities.containsAll(requestedCapabilities)) return null
        if (endpoint.presence != CapriPresenceState.ONLINE) return null
        return CapriTakeoverLease(
            sessionId = sessionId,
            endpointId = endpoint.deviceId,
            approvedCapabilities = requestedCapabilities.toSet(),
            approvedAtEpochMillis = nowEpochMillis,
            expiresAtEpochMillis = leaseMillis?.let { nowEpochMillis + it },
            approvedByUser = true,
            endpointAuthenticated = true
        )
    }

    fun authorize(
        lease: CapriTakeoverLease,
        endpoint: CapriPairedEndpoint,
        action: CapriDeviceAction,
        nowEpochMillis: Long,
        perActionConfirmation: Boolean = false
    ): CapriTakeoverDecision {
        if (lease.endpointId != endpoint.deviceId || action.endpointId != endpoint.deviceId) {
            return CapriTakeoverDecision(false, "Session is bound to a different device.")
        }
        if (!lease.isActiveAt(nowEpochMillis)) {
            return CapriTakeoverDecision(false, "Takeover session is expired, revoked, or not authenticated.")
        }
        if (endpoint.presence != CapriPresenceState.ONLINE ||
            endpoint.presence == CapriPresenceState.REVOKED) {
            return CapriTakeoverDecision(false, "Target device is not online and available.")
        }
        if (action.capability !in lease.approvedCapabilities ||
            action.capability !in endpoint.grantedCapabilities) {
            return CapriTakeoverDecision(false, "This capability was not approved for this device session.")
        }
        if (action.risk == CapriActionRisk.SENSITIVE ||
            action.risk == CapriActionRisk.DESTRUCTIVE) {
            if (!perActionConfirmation) {
                return CapriTakeoverDecision(false, "This operation requires a separate confirmation.")
            }
        }
        if (action.actionId.isBlank() || action.actionId.length > 80 ||
            action.description.isBlank() || action.description.length > 240) {
            return CapriTakeoverDecision(false, "Invalid action metadata.")
        }
        return CapriTakeoverDecision(true, "Authorized for dispatch; the device agent must still enforce OS permissions.")
    }

    fun revoke(lease: CapriTakeoverLease): CapriTakeoverLease = lease.copy(
        approvedCapabilities = emptySet(),
        revoked = true
    )
}
