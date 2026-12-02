package dev.capri.companion

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder

/**
 * In-process client for Capri's target-side Android endpoint agent.
 * Keeps binding lifecycle explicit so callers can release the service connection.
 */
class CapriEndpointAgentClient(context: Context) {
    interface Listener {
        fun onConnected(snapshot: CapriEndpointSnapshot)
        fun onDisconnected()
        fun onError(message: String)
    }

    private val appContext = context.applicationContext
    @Volatile private var binder: CapriEndpointAgentService.EndpointBinder? = null
    @Volatile private var listener: Listener? = null
    @Volatile private var bound = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val endpointBinder = service as? CapriEndpointAgentService.EndpointBinder
            if (endpointBinder == null) {
                binder = null
                listener?.onError("Capri endpoint agent returned an unexpected Binder.")
                return
            }
            binder = endpointBinder
            runCatching { endpointBinder.snapshot() }
                .onSuccess { listener?.onConnected(it) }
                .onFailure {
                    listener?.onError(it.message ?: "Capri endpoint snapshot could not be read.")
                }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            binder = null
            listener?.onDisconnected()
        }

        override fun onBindingDied(name: ComponentName?) {
            binder = null
            listener?.onDisconnected()
            unbind()
        }

        override fun onNullBinding(name: ComponentName?) {
            binder = null
            listener?.onError("Capri endpoint agent did not provide a Binder.")
            unbind()
        }
    }

    @Synchronized
    fun bind(listener: Listener): Boolean {
        if (bound) return false
        this.listener = listener
        return try {
            val accepted = appContext.bindService(
                Intent(appContext, CapriEndpointAgentService::class.java),
                connection,
                Context.BIND_AUTO_CREATE
            )
            bound = accepted
            if (!accepted) this.listener = null
            accepted
        } catch (error: SecurityException) {
            this.listener = null
            listener.onError("Android denied access to the local endpoint agent.")
            false
        }
    }

    fun snapshot(): CapriEndpointSnapshot? =
        runCatching { binder?.snapshot() }.getOrNull()

    fun auditEvents(limit: Int = 50): List<CapriEndpointAuditEvent>? =
        runCatching { binder?.auditEvents(limit) }.getOrNull()

    fun publicIdentity(): CapriDevicePublicIdentity? =
        runCatching { binder?.publicIdentity() }.getOrNull()

    fun signPairingRequest(
        peerId: String,
        nonce: String,
        requestedCapabilities: Set<String>
    ): ByteArray? = runCatching {
        binder?.signPairingRequest(peerId, nonce, requestedCapabilities)
    }.getOrNull()

    fun createAuthenticatedPairingChallenge(): CapriAuthenticatedPairingChallenge? =
        runCatching { binder?.createAuthenticatedPairingChallenge() }.getOrNull()

    fun completePairing(
        challengeId: String,
        nonce: String,
        peerId: String,
        publicKeyBase64: String,
        requestedCapabilities: Set<String>,
        proof: ByteArray
    ): CapriPairingResult? = runCatching {
        binder?.completePairing(
            challengeId, nonce, peerId, publicKeyBase64,
            requestedCapabilities, proof
        )
    }.getOrNull()

    fun dispatchRemoteRequest(
        peerId: String,
        request: CapriEndpointRemoteRequest
    ): CapriEndpointRemoteResult? = runCatching {
        binder?.dispatchRemoteRequest(peerId, request)
    }.getOrNull()

    fun startRemoteTransport(port: Int = 0): Int? =
        runCatching { binder?.startRemoteTransport(port) }.getOrNull()

    fun stopRemoteTransport(): Boolean = runCatching {
        binder?.stopRemoteTransport()
        binder != null
    }.getOrDefault(false)

    fun requestRemoteEndpoint(
        host: String,
        port: Int,
        expectedPeerId: String,
        request: CapriEndpointRemoteRequest
    ): CapriEndpointRemoteResult? = runCatching {
        binder?.requestRemoteEndpoint(host, port, expectedPeerId, request)
    }.getOrNull()

    fun activeGrants(): List<CapriPairedDeviceGrant>? =
        runCatching { binder?.activeGrants() }.getOrNull()

    fun isPeerAuthorized(grantId: String, peerId: String, capability: String): Boolean =
        runCatching { binder?.isPeerAuthorized(grantId, peerId, capability) == true }
            .getOrDefault(false)

    fun revokeGrant(grantId: String): Boolean =
        runCatching { binder?.revokeGrant(grantId) == true }.getOrDefault(false)

    fun revokePeer(peerId: String): Int? =
        runCatching { binder?.revokePeer(peerId) }.getOrNull()

    @Synchronized
    fun unbind() {
        if (bound) {
            runCatching { appContext.unbindService(connection) }
            bound = false
        }
        binder = null
        listener = null
    }
}
