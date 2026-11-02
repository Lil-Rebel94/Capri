package dev.capri.companion

enum class CapriAccessDecision { GRANTED, DECLINED, REVOKED }

data class CapriAccessGrant(
    val id: String,
    val targetId: String,
    val capability: String,
    val scope: String,
    val decision: CapriAccessDecision,
    val grantedAtMillis: Long,
    val expiresAtMillis: Long?,
    val revokedAtMillis: Long? = null,
    val taskId: String? = null
) {
    init {
        require(id.isNotBlank() && targetId.isNotBlank() && capability.isNotBlank() && scope.isNotBlank())
        require(expiresAtMillis == null || expiresAtMillis > grantedAtMillis)
    }
}

interface CapriAuthorizationRepository {
    /** Insert once; grant IDs are immutable and may never be reassigned. */
    fun putIfAbsent(grant: CapriAccessGrant): Boolean
    fun find(id: String): CapriAccessGrant?
    fun findLatest(targetId: String, capability: String, scope: String): CapriAccessGrant?
    fun revoke(id: String, atMillis: Long)
}

/** Exact-match, expiring authorization checks. Silence and partial matches never grant access. */
class CapriAuthorizationLedger(
    private val repository: CapriAuthorizationRepository,
    private val now: () -> Long
) {
    fun recordDecision(grant: CapriAccessGrant) {
        require(grant.decision != CapriAccessDecision.REVOKED)
        require(grant.decision != CapriAccessDecision.GRANTED || grant.expiresAtMillis != null) {
            "Granted authorization must have an explicit expiry"
        }
        require(repository.putIfAbsent(grant)) { "Authorization grant ID has already been used" }
    }

    fun findGrant(grantId: String): CapriAccessGrant? = repository.find(grantId)

    fun mayUse(targetId: String, capability: String, scope: String): Boolean {
        if (targetId.isBlank() || capability.isBlank() || scope.isBlank()) return false
        val grant = repository.findLatest(targetId, capability, scope) ?: return false
        return isCurrentlyUsable(grant, targetId, capability, scope)
    }

    /** Checks the exact grant attached to a task; a newer grant cannot revive an older one. */
    fun mayUse(grantId: String, taskId: String, targetId: String, capability: String, scope: String): Boolean {
        if (grantId.isBlank() || taskId.isBlank() || targetId.isBlank() || capability.isBlank() || scope.isBlank()) return false
        val grant = repository.find(grantId) ?: return false
        return grant.taskId == taskId && isCurrentlyUsable(grant, targetId, capability, scope)
    }

    private fun isCurrentlyUsable(
        grant: CapriAccessGrant,
        targetId: String,
        capability: String,
        scope: String
    ): Boolean {
        val currentTime = now()
        return grant.targetId == targetId && grant.capability == capability && grant.scope == scope &&
            grant.decision == CapriAccessDecision.GRANTED && grant.revokedAtMillis == null &&
            grant.expiresAtMillis != null && currentTime >= grant.grantedAtMillis && currentTime < grant.expiresAtMillis
    }

    fun revoke(grantId: String) {
        requireNotNull(repository.find(grantId)) { "Unknown grant" }
        repository.revoke(grantId, now())
    }
}

class CapriInMemoryAuthorizationRepository : CapriAuthorizationRepository {
    private val grants = linkedMapOf<String, CapriAccessGrant>()
    @Synchronized override fun putIfAbsent(grant: CapriAccessGrant): Boolean {
        if (grants.containsKey(grant.id)) return false
        grants[grant.id] = grant
        return true
    }
    @Synchronized override fun find(id: String) = grants[id]
    @Synchronized override fun findLatest(targetId: String, capability: String, scope: String) =
        grants.values.filter { it.targetId == targetId && it.capability == capability && it.scope == scope }
            .maxWithOrNull(compareBy<CapriAccessGrant> { it.grantedAtMillis }.thenBy { grants.keys.indexOf(it.id) })
    @Synchronized override fun revoke(id: String, atMillis: Long) {
        val grant = requireNotNull(grants[id]) { "Unknown grant" }
        grants[id] = grant.copy(decision = CapriAccessDecision.REVOKED, revokedAtMillis = atMillis)
    }
}