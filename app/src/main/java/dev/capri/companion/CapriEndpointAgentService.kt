package dev.capri.companion

import android.app.ActivityManager
import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.Environment
import android.os.StatFs
import java.util.UUID
import java.util.Base64

/**
 * Android target-side endpoint agent.
 *
 * The local Binder controls the endpoint agent. An owner-started mutual-TLS listener
 * exposes only paired, individually granted read-only capabilities to remote peers.
 */
class CapriEndpointAgentService : Service() {
    inner class EndpointBinder : Binder() {
        fun snapshot(): CapriEndpointSnapshot = buildSnapshot()

        fun auditEvents(limit: Int = 50): List<CapriEndpointAuditEvent> = auditTrail.snapshot(limit)

        fun publicIdentity(): CapriDevicePublicIdentity = deviceIdentity.publicIdentity()

        fun signPairingRequest(
            peerId: String,
            nonce: String,
            requestedCapabilities: Set<String>
        ): ByteArray = deviceIdentity.signPairingRequest(peerId, nonce, requestedCapabilities)

        fun createAuthenticatedPairingChallenge(): CapriAuthenticatedPairingChallenge {
            val challenge = pairingCore.createChallenge()
            val identity = deviceIdentity.publicIdentity()
            val proof = deviceIdentity.signPairingRequest(
                identity.peerId,
                challenge.nonce,
                emptySet()
            )
            return CapriAuthenticatedPairingChallenge(challenge, identity, proof)
        }

        fun completePairing(
            challengeId: String,
            nonce: String,
            peerId: String,
            publicKeyBase64: String,
            requestedCapabilities: Set<String>,
            proof: ByteArray
        ): CapriPairingResult = try {
            val publicKey = runCatching { Base64.getDecoder().decode(publicKeyBase64) }
                .getOrElse { return CapriPairingResult(CapriPairingStatus.INVALID_PEER) }
            pairingCore.completePairing(
                challengeId = challengeId,
                nonce = nonce,
                peerId = peerId,
                requestedCapabilities = requestedCapabilities,
                proof = proof
            ) { verifiedPeerId, verifiedNonce, capabilities, signature ->
                CapriPairingProof.verify(
                    publicKey,
                    verifiedPeerId,
                    verifiedNonce,
                    capabilities,
                    signature
                )
            }
        } catch (_: Exception) {
            CapriPairingResult(CapriPairingStatus.PERSISTENCE_ERROR)
        }

        fun dispatchRemoteRequest(peerId: String, request: CapriEndpointRemoteRequest): CapriEndpointRemoteResult =
            capabilityDispatcher.dispatch(peerId, request)

        fun startRemoteTransport(port: Int = 0): Int = synchronized(this@CapriEndpointAgentService) {
            endpointTransport?.let { return@synchronized remoteTransportPort }
            val transport = CapriEndpointTlsTransport(deviceIdentity, pairingCore, capabilityDispatcher)
            val listeningPort = transport.startServer(port)
            endpointTransport = transport
            remoteTransportPort = listeningPort
            runCatching {
                CapriNsdAdvertisement(applicationContext) { }.also {
                    it.register(deviceIdentity.publicIdentity().peerId, listeningPort)
                }
            }.onSuccess { nsdAdvertisement = it }
            listeningPort
        }

        fun stopRemoteTransport() = synchronized(this@CapriEndpointAgentService) {
            nsdAdvertisement?.stop()
            nsdAdvertisement = null
            endpointTransport?.close()
            endpointTransport = null
            remoteTransportPort = 0
        }

        fun requestRemoteEndpoint(
            host: String,
            port: Int,
            expectedPeerId: String,
            request: CapriEndpointRemoteRequest
        ): CapriEndpointRemoteResult = CapriEndpointTlsTransport(
            deviceIdentity, pairingCore, capabilityDispatcher
        ).use { it.request(host, port, expectedPeerId, request) }

        fun activeGrants(): List<CapriPairedDeviceGrant> = pairingCore.activeGrants()

        fun isPeerAuthorized(grantId: String, peerId: String, capability: String): Boolean =
            pairingCore.isAuthorized(grantId, peerId, capability)

        fun revokeGrant(grantId: String): Boolean = pairingCore.revokeGrant(grantId)

        fun revokePeer(peerId: String): Int = pairingCore.revokePeer(peerId)
    }

    private val pairingCore by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        CapriEndpointPairingCore(
            grantStore = CapriEncryptedGrantStore(applicationContext),
            allowedCapabilities = buildSet {
                add(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO)
                add(CapriEndpointPairingCore.CAPABILITY_RUNTIME_STATUS)
                if (readResourceInventory() != null) {
                    add(CapriEndpointPairingCore.CAPABILITY_RESOURCE_INVENTORY)
                }
            }
        )
    }
    private val auditTrail by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { CapriEndpointAuditTrail() }
    private val capabilityDispatcher by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        CapriEndpointCapabilityDispatcher(pairingCore, auditTrail, ::buildSnapshot)
    }
    private val deviceIdentity by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        CapriAndroidDeviceIdentity()
    }
    @Volatile private var endpointTransport: CapriEndpointTlsTransport? = null
    @Volatile private var remoteTransportPort: Int = 0
    @Volatile private var nsdAdvertisement: CapriNsdAdvertisement? = null
    private val endpointBinder = EndpointBinder()

    override fun onBind(intent: Intent?): IBinder = endpointBinder

    override fun onDestroy() {
        endpointBinder.stopRemoteTransport()
        super.onDestroy()
    }

    private fun readResourceInventory(): CapriEndpointResourceInventory? = runCatching {
        val memoryManager = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo().also(memoryManager::getMemoryInfo)
        val storage = StatFs(Environment.getDataDirectory().absolutePath)
        val blockSize = storage.blockSizeLong
        CapriEndpointResourceInventory(
            cpuCoreCount = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
            totalPhysicalMemoryBytes = memory.totalMem,
            availablePhysicalMemoryBytes = memory.availMem.coerceIn(0L, memory.totalMem),
            totalDataStorageBytes = storage.blockCountLong * blockSize,
            availableDataStorageBytes = storage.availableBlocksLong * blockSize,
            capturedAtEpochMillis = System.currentTimeMillis()
        )
    }.getOrNull()

    private fun buildSnapshot(): CapriEndpointSnapshot {
        val preferences = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val endpointId = preferences.getString(KEY_ENDPOINT_ID, null) ?: UUID.randomUUID()
            .toString()
            .also { preferences.edit().putString(KEY_ENDPOINT_ID, it).apply() }
        val appVersion = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "unknown"
        }.getOrDefault("unknown")

        return CapriEndpointAgentCore.snapshot(
            endpointId = endpointId,
            displayName = listOf(Build.MANUFACTURER, Build.MODEL)
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .take(80),
            platform = "Android",
            platformVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            agentVersion = appVersion,
            runtimeActive = getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE)
                .getBoolean(CapriRuntimeService.KEY_ACTIVE, false),
            capturedAtEpochMillis = System.currentTimeMillis(),
            resourceInventory = readResourceInventory()
        )
    }

    companion object {
        private const val PREFS_NAME = "capri_endpoint_agent"
        private const val KEY_ENDPOINT_ID = "endpoint_id"
    }
}
