package dev.capri.companion

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo

/** Advertises the active authenticated Capri TLS listener on the local network. */
class CapriNsdAdvertisement(
    context: Context,
    private val onStatus: (String) -> Unit = {}
) {
    private val manager = context.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    @Volatile private var listener: NsdManager.RegistrationListener? = null

    @Synchronized
    fun register(peerId: String, port: Int): Boolean {
        require(peerId.matches(Regex("sha256:[A-F0-9]{64}")))
        require(port in 1..65535)
        if (listener != null) return false

        val serviceName = "Capri-" + peerId.removePrefix("sha256:").take(12)
        val registration = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                onStatus("Capri endpoint advertised as ${serviceInfo.serviceName}.")
            }

            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                synchronized(this@CapriNsdAdvertisement) { listener = null }
                onStatus("Capri endpoint advertisement failed (code $errorCode).")
            }

            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {
                onStatus("Capri endpoint advertisement stopped.")
            }

            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                onStatus("Capri endpoint advertisement could not stop (code $errorCode).")
            }
        }
        listener = registration
        return try {
            val info = NsdServiceInfo().apply {
                this.serviceName = serviceName
                this.serviceType = SERVICE_TYPE
                this.port = port
                setAttribute("peer_id", peerId)
            }
            manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, registration)
            true
        } catch (error: RuntimeException) {
            listener = null
            onStatus("Capri endpoint advertisement unavailable: ${error.javaClass.simpleName}.")
            false
        }
    }

    @Synchronized
    fun stop() {
        val active = listener ?: return
        listener = null
        runCatching { manager.unregisterService(active) }
    }

    companion object {
        const val SERVICE_TYPE = "_capri._tcp."
    }
}
