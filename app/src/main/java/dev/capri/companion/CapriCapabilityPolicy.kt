package dev.capri.companion

/**
 * Capability grants are scoped to one installed tool and one named capability.
 * Expiring grants require callers to supply a trusted current timestamp.
 */
data class CapriCapabilityGrant(
    val toolId: String,
    val capability: String,
    val grantedAtEpochMillis: Long,
    val expiresAtEpochMillis: Long? = null
) {
    fun isValidAt(nowEpochMillis: Long): Boolean =
        grantedAtEpochMillis <= nowEpochMillis &&
            (expiresAtEpochMillis == null || nowEpochMillis < expiresAtEpochMillis)
}

object CapriCapabilityPolicy {
    fun validateGrant(grant: CapriCapabilityGrant): List<String> = buildList {
        if (!grant.toolId.matches(Regex("[a-z][a-z0-9_]{2,63}"))) add("Invalid tool id.")
        if (!grant.capability.matches(Regex("[a-z][a-z0-9_.-]{1,63}"))) add("Invalid capability id.")
        if (grant.grantedAtEpochMillis < 0) add("Grant timestamp cannot be negative.")
        if (grant.expiresAtEpochMillis != null &&
            grant.expiresAtEpochMillis <= grant.grantedAtEpochMillis) {
            add("Expiry must be later than the grant time.")
        }
    }

    fun isGranted(
        grants: Collection<CapriCapabilityGrant>,
        toolId: String,
        capability: String,
        nowEpochMillis: Long
    ): Boolean = grants.any {
        it.toolId == toolId && it.capability == capability && it.isValidAt(nowEpochMillis) &&
            validateGrant(it).isEmpty()
    }

    fun revoke(
        grants: Collection<CapriCapabilityGrant>,
        toolId: String,
        capability: String
    ): List<CapriCapabilityGrant> =
        grants.filterNot { it.toolId == toolId && it.capability == capability }
}
