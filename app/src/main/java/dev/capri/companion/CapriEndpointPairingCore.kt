package dev.capri.companion

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

/**
 * Target-side pairing and capability-grant authority.
 *
 * A challenge is single-use. Proof verification is injected so the Android integration
 * can use a Keystore-backed signing identity without coupling this policy core to Android.
 * A transport must authenticate the proof over the challenge nonce and peer identity.
 */
data class CapriPairingChallenge(
    val challengeId: String,
    val nonce: String,
    val expiresAtEpochMillis: Long
)

data class CapriAuthenticatedPairingChallenge(
    val challenge: CapriPairingChallenge,
    val targetIdentity: CapriDevicePublicIdentity,
    val targetProof: ByteArray
)

interface CapriEndpointGrantPersistence {
    fun load(): List<CapriPairedDeviceGrant>
    fun save(grants: List<CapriPairedDeviceGrant>)
}

data class CapriPairedDeviceGrant(
    val grantId: String,
    val peerId: String,
    val capabilities: Set<String>,
    val createdAtEpochMillis: Long,
    val expiresAtEpochMillis: Long
)

enum class CapriPairingStatus {
    PAIRED,
    INVALID_CHALLENGE,
    EXPIRED,
    INVALID_PEER,
    INVALID_PROOF,
    NO_VALID_CAPABILITIES,
    INVALID_REQUEST,
    PERSISTENCE_ERROR
}

data class CapriPairingResult(
    val status: CapriPairingStatus,
    val grant: CapriPairedDeviceGrant? = null
)

class CapriEndpointPairingCore(
    private val clock: () -> Long = System::currentTimeMillis,
    private val random: SecureRandom = SecureRandom(),
    private val challengeLifetimeMillis: Long = DEFAULT_CHALLENGE_LIFETIME_MILLIS,
    private val grantLifetimeMillis: Long = DEFAULT_GRANT_LIFETIME_MILLIS,
    private val grantStore: CapriEndpointGrantPersistence? = null,
    private val allowedCapabilities: Set<String> = ALLOWED_CAPABILITIES
) {
    private data class PendingChallenge(
        val nonce: String,
        val expiresAtEpochMillis: Long
    )

    private val pending = mutableMapOf<String, PendingChallenge>()
    private val grants = mutableMapOf<String, CapriPairedDeviceGrant>()

    init {
        require(challengeLifetimeMillis in 1_000L..MAX_LIFETIME_MILLIS)
        require(grantLifetimeMillis in 1_000L..MAX_LIFETIME_MILLIS)
        require(allowedCapabilities.all { it in ALLOWED_CAPABILITIES })
        val now = clock()
        val storedGrants = grantStore?.load().orEmpty()
        require(storedGrants.size <= MAX_ACTIVE_GRANTS)
        storedGrants.forEach { grant ->
            require(grant.grantId.isNotBlank() && grant.peerId.isNotBlank())
            require(grant.capabilities.isNotEmpty() && grant.capabilities.all { it in ALLOWED_CAPABILITIES })
            require(grant.expiresAtEpochMillis > grant.createdAtEpochMillis)
            if (grant.expiresAtEpochMillis > now) {
                require(grants.put(grant.grantId, grant) == null) { "Duplicate grant identifier." }
            }
        }
        if (grants.size != storedGrants.size) persistGrants(grants.values.toList())
    }

    @Synchronized
    fun createChallenge(): CapriPairingChallenge {
        val now = clock()
        purgeExpired(now)
        val id = randomToken()
        val nonce = randomToken()
        val expiry = now + challengeLifetimeMillis
        if (pending.size >= MAX_PENDING_CHALLENGES) {
            pending.keys.firstOrNull()?.let(pending::remove)
        }
        pending[id] = PendingChallenge(nonce, expiry)
        return CapriPairingChallenge(id, nonce, expiry)
    }

    /**
     * The challenge is consumed before proof validation, so failed attempts cannot replay it.
     * The verifier must validate a cryptographic signature/MAC over pairingTranscript(peerId, nonce, requestedCapabilities).
     */
    @Synchronized
    fun completePairing(
        challengeId: String,
        nonce: String,
        peerId: String,
        requestedCapabilities: Set<String>,
        proof: ByteArray,
        verifyProof: (peerId: String, nonce: String, requestedCapabilities: Set<String>, proof: ByteArray) -> Boolean
    ): CapriPairingResult {
        val challenge = pending.remove(challengeId)
            ?: return CapriPairingResult(CapriPairingStatus.INVALID_CHALLENGE)

        val now = clock()
        if (now >= challenge.expiresAtEpochMillis) {
            return CapriPairingResult(CapriPairingStatus.EXPIRED)
        }
        if (!MessageDigest.isEqual(
                challenge.nonce.toByteArray(Charsets.UTF_8),
                nonce.toByteArray(Charsets.UTF_8)
            )
        ) {
            return CapriPairingResult(CapriPairingStatus.INVALID_CHALLENGE)
        }
        if (requestedCapabilities.size > MAX_REQUESTED_CAPABILITIES ||
            requestedCapabilities.any { it.isBlank() || it.length > MAX_CAPABILITY_ID_LENGTH }) {
            return CapriPairingResult(CapriPairingStatus.INVALID_REQUEST)
        }
        if (!peerId.matches(Regex("[A-Za-z0-9._:-]{8,160}"))) {
            return CapriPairingResult(CapriPairingStatus.INVALID_PEER)
        }
        if (proof.isEmpty() || !runCatching { verifyProof(peerId, nonce, requestedCapabilities.toSet(), proof.copyOf()) }.getOrDefault(false)) {
            return CapriPairingResult(CapriPairingStatus.INVALID_PROOF)
        }

        val approved = requestedCapabilities
            .filter { it in allowedCapabilities }
            .toSet()
        if (approved.isEmpty()) {
            return CapriPairingResult(CapriPairingStatus.NO_VALID_CAPABILITIES)
        }

        val grant = CapriPairedDeviceGrant(
            grantId = randomToken(),
            peerId = peerId,
            capabilities = approved,
            createdAtEpochMillis = now,
            expiresAtEpochMillis = now + grantLifetimeMillis
        )
        if (grants.size >= MAX_ACTIVE_GRANTS) {
            return CapriPairingResult(CapriPairingStatus.INVALID_REQUEST)
        }
        persistGrants(grants.values.toList() + grant)
        grants[grant.grantId] = grant
        return CapriPairingResult(CapriPairingStatus.PAIRED, grant)
    }

    @Synchronized
    fun isAuthorized(grantId: String, peerId: String, capability: String): Boolean {
        val now = clock()
        purgeExpired(now)
        val grant = grants[grantId] ?: return false
        return grant.peerId == peerId && capability in grant.capabilities &&
            capability in allowedCapabilities && now < grant.expiresAtEpochMillis
    }

    @Synchronized
    fun hasActivePeerGrant(peerId: String): Boolean {
        val now = clock()
        purgeExpired(now)
        return grants.values.any { it.peerId == peerId && now < it.expiresAtEpochMillis }
    }

    @Synchronized
    fun isPeerAuthorized(peerId: String, capability: String): Boolean {
        val now = clock()
        purgeExpired(now)
        return capability in allowedCapabilities && grants.values.any { grant ->
            grant.peerId == peerId && capability in grant.capabilities &&
                now < grant.expiresAtEpochMillis
        }
    }

    @Synchronized
    fun revokeGrant(grantId: String): Boolean {
        val existing = grants[grantId] ?: return false
        persistGrants(grants.values.filterNot { it.grantId == grantId })
        grants.remove(existing.grantId)
        return true
    }

    @Synchronized
    fun revokePeer(peerId: String): Int {
        val matching = grants.values.filter { it.peerId == peerId }.map { it.grantId }
        if (matching.isNotEmpty()) {
            persistGrants(grants.values.filterNot { it.peerId == peerId })
            matching.forEach(grants::remove)
        }
        return matching.size
    }

    @Synchronized
    fun activeGrants(): List<CapriPairedDeviceGrant> {
        purgeExpired(clock())
        return grants.values.sortedBy { it.peerId }.toList()
    }

    @Synchronized
    fun activeGrantCount(): Int {
        purgeExpired(clock())
        return grants.size
    }

    private fun purgeExpired(now: Long) {
        pending.entries.removeAll { now >= it.value.expiresAtEpochMillis }
        val expiredIds = grants.values.filter { now >= it.expiresAtEpochMillis }.map { it.grantId }
        if (expiredIds.isNotEmpty()) {
            persistGrants(grants.values.filterNot { it.grantId in expiredIds })
            expiredIds.forEach(grants::remove)
        }
    }

    private fun persistGrants(snapshot: List<CapriPairedDeviceGrant>) {
        grantStore?.save(snapshot)
    }

    private fun randomToken(): String {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    companion object {
        const val CAPABILITY_DEVICE_INFO = "device.info.read"
        const val CAPABILITY_RUNTIME_STATUS = "runtime.status.read"
        const val CAPABILITY_RESOURCE_INVENTORY = "resource.inventory.read"
        val ALLOWED_CAPABILITIES = setOf(
            CAPABILITY_DEVICE_INFO,
            CAPABILITY_RUNTIME_STATUS,
            CAPABILITY_RESOURCE_INVENTORY
        )

        /**
         * Canonical, length-prefixed transcript shared by both devices.
         * Sorting capability IDs makes signatures independent of collection order.
         */
        fun pairingTranscript(
            peerId: String,
            nonce: String,
            requestedCapabilities: Set<String>
        ): ByteArray {
            require(peerId.isNotBlank() && peerId.length <= 160)
            require(nonce.isNotBlank() && nonce.length <= 128)
            require(requestedCapabilities.size <= MAX_REQUESTED_CAPABILITIES)
            require(requestedCapabilities.all { it.isNotBlank() && it.length <= MAX_CAPABILITY_ID_LENGTH })
            val bytes = ByteArrayOutputStream()
            DataOutputStream(bytes).use { output ->
                output.writeUTF("CAPRI-PAIRING-V1")
                output.writeUTF(peerId)
                output.writeUTF(nonce)
                val capabilities = requestedCapabilities.sorted()
                output.writeInt(capabilities.size)
                capabilities.forEach(output::writeUTF)
            }
            return bytes.toByteArray()
        }
        const val DEFAULT_CHALLENGE_LIFETIME_MILLIS = 120_000L
        const val DEFAULT_GRANT_LIFETIME_MILLIS = 86_400_000L
        private const val MAX_LIFETIME_MILLIS = 31_536_000_000L
        private const val MAX_PENDING_CHALLENGES = 64
        private const val MAX_ACTIVE_GRANTS = 256
        private const val MAX_REQUESTED_CAPABILITIES = 32
        private const val MAX_CAPABILITY_ID_LENGTH = 96
    }
}
