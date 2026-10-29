package dev.capri.companion

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Discovers advertised services on the current local network using Android NSD/mDNS.
 * Lists advertisements only; it does not authenticate to or control discovered targets.
 */
class CapriNsdDiscovery(
    context: Context,
    private val onServiceFound: (CapriDiscoveredService) -> Unit,
    private val onServiceLost: (CapriDiscoveredService) -> Unit = {},
    private val onStatus: (String) -> Unit = {}
) {
    private val manager = context.applicationContext
        .getSystemService(Context.NSD_SERVICE) as NsdManager
    private val stopped = AtomicBoolean(false)
    private val discovered = LinkedHashMap<String, CapriDiscoveredService>()
    private val listeners = LinkedHashMap<String, NsdManager.DiscoveryListener>()
    private val pendingResolutions = ArrayDeque<NsdServiceInfo>()
    private val pendingKeys = HashSet<String>()
    private var resolutionInFlight = false

    @Synchronized
    fun start(serviceTypes: List<String> = DEFAULT_SERVICE_TYPES) {
        check(!stopped.get()) { "This discovery session has already been stopped." }
        require(serviceTypes.isNotEmpty()) { "At least one service type is required." }
        require(serviceTypes.size <= MAX_SERVICE_TYPES) { "Too many service types requested." }

        serviceTypes.distinct().forEach { type ->
            require(type.matches(SERVICE_TYPE_PATTERN)) { "Invalid DNS-SD service type: " + type }
            if (listeners.containsKey(type)) return@forEach

            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(serviceType: String) {
                    onStatus("Discovering " + serviceType)
                }

                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    if (stopped.get()) return
                    val key = serviceKey(serviceInfo)
                    synchronized(this@CapriNsdDiscovery) {
                        if (discovered.size + pendingResolutions.size >= MAX_RESULTS ||
                            !pendingKeys.add(key)) return
                        pendingResolutions.addLast(serviceInfo)
                    }
                    resolveNext() 
                }

                override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                    val key = serviceKey(serviceInfo)
                    val removed = synchronized(this@CapriNsdDiscovery) {
                        pendingKeys.remove(key)
                        pendingResolutions.removeAll { serviceKey(it) == key }
                        val prefix = key + "|"
                        val entry = discovered.entries.firstOrNull { it.key.startsWith(prefix) }
                        if (entry == null) null else discovered.remove(entry.key)
                    }
                    if (removed != null) onServiceLost(removed)
                }

                override fun onDiscoveryStopped(serviceType: String) {
                    onStatus("Stopped discovery for " + serviceType)
                }

                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    onStatus("Discovery failed for " + serviceType + ": " + errorCode)
                    stopListener(serviceType, this)
                }

                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                    onStatus("Could not stop discovery for " + serviceType + ": " + errorCode)
                    stopListener(serviceType, this)
                }
            }

            listeners[type] = listener
            try {
                manager.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
            } catch (error: RuntimeException) {
                listeners.remove(type)
                onStatus("Could not start " + type + " discovery: " + error.javaClass.simpleName)
            }
        }
    }

    private fun resolveNext() {
        val next = synchronized(this) {
            if (stopped.get() || resolutionInFlight) return
            val item = pendingResolutions.pollFirst() ?: return
            resolutionInFlight = true
            item
        }
        try {
            manager.resolveService(next, object : NsdManager.ResolveListener {
            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                synchronized(this@CapriNsdDiscovery) {
                    pendingKeys.remove(serviceKey(info))
                    resolutionInFlight = false
                }
                onStatus("Could not resolve advertised service: " + errorCode)
                resolveNext()
            }

            override fun onServiceResolved(info: NsdServiceInfo) {
                val item = CapriDiscoveredService(
                    name = info.serviceName.orEmpty(),
                    serviceType = info.serviceType.orEmpty(),
                    host = info.host?.hostAddress.orEmpty(),
                    port = info.port
                )
                synchronized(this@CapriNsdDiscovery) {
                    pendingKeys.remove(serviceKey(info))
                    resolutionInFlight = false
                    if (!stopped.get() && item.host.isNotBlank() && item.port in 1..65535) {
                        val key = item.name + "|" + item.serviceType + "|" + item.host + "|" + item.port
                        if (discovered.size < MAX_RESULTS && !discovered.containsKey(key)) {
                            discovered[key] = item
                            onServiceFound(item)
                        }
                    }
                }
                resolveNext()
            }
        })
        } catch (error: RuntimeException) {
            synchronized(this) {
                pendingKeys.remove(serviceKey(next))
                resolutionInFlight = false
            }
            onStatus("Service resolution unavailable: " + error.javaClass.simpleName)
            resolveNext()
        }
    }

 {
                        onStatus("Service resolution unavailable: " + error.javaClass.simpleName)
                    }
                }

                override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                    val prefix = serviceInfo.serviceName.orEmpty() + "|" + serviceInfo.serviceType.orEmpty() + "|"
                    val removed = synchronized(this@CapriNsdDiscovery) {
                        val entry = discovered.entries.firstOrNull { it.key.startsWith(prefix) }
                        if (entry == null) null else discovered.remove(entry.key)
                    }
                    if (removed != null) onServiceLost(removed)
                }

                override fun onDiscoveryStopped(serviceType: String) {
                    onStatus("Stopped discovery for " + serviceType)
                }

                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    onStatus("Discovery failed for " + serviceType + ": " + errorCode)
                    stopListener(serviceType, this)
                }

                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                    onStatus("Could not stop discovery for " + serviceType + ": " + errorCode)
                    stopListener(serviceType, this)
                }
            }

            listeners[type] = listener
            try {
                manager.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
            } catch (error: RuntimeException) {
                listeners.remove(type)
                onStatus("Could not start " + type + " discovery: " + error.javaClass.simpleName)
            }
        }
    }

    @Synchronized
    fun snapshot(): List<CapriDiscoveredService> = discovered.values.toList()

    @Synchronized
    fun stop() {
        if (!stopped.compareAndSet(false, true)) return
        val active = listeners.toMap()
        listeners.clear()
        active.forEach { (type, listener) ->
            try {
                manager.stopServiceDiscovery(listener)
            } catch (_: RuntimeException) {
                onStatus("Discovery listener already stopped: " + type)
            }
        }
    }

    private fun stopListener(type: String, listener: NsdManager.DiscoveryListener) {
        synchronized(this) {
            if (listeners[type] === listener) listeners.remove(type)
        }
        try {
            manager.stopServiceDiscovery(listener)
        } catch (_: RuntimeException) {
            // Android may already have stopped this listener.
        }
    }

    companion object {
        const val MAX_RESULTS = 100
        const val MAX_SERVICE_TYPES = 12
        private val SERVICE_TYPE_PATTERN =
            Regex("^_[a-zA-Z0-9-]{1,15}\\._tcp\\.$|^_[a-zA-Z0-9-]{1,15}\\._udp\\.$")

        val DEFAULT_SERVICE_TYPES = listOf(
            "_http._tcp.", "_https._tcp.", "_googlecast._tcp.", "_airplay._tcp.",
            "_smb._tcp.", "_ssh._tcp.", "_ipp._tcp.", "_printer._tcp."
        )
    }
}

data class CapriDiscoveredService(
    val name: String,
    val serviceType: String,
    val host: String,
    val port: Int
)
