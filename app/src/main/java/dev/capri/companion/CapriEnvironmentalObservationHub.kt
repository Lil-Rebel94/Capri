package dev.capri.companion

/**
 * Session-level bridge from discovery adapters into one bounded observation timeline.
 * It records discovery facts only; it never establishes identity, trust, ownership,
 * threat status, or permission to interact with a discovered endpoint.
 */
class CapriEnvironmentalObservationHub(
    private val store: CapriSecurityObservationStore = CapriSecurityObservationStore(),
    private val now: () -> Long = System::currentTimeMillis
) {
    private val usbDevices = LinkedHashMap<String, CapriUsbDevice>()

    @Synchronized
    fun recordBle(device: CapriBleDevice) {
        store.record(CapriObservationMapper.fromBle(device, timestamp()))
    }

    @Synchronized
    fun recordNsd(service: CapriDiscoveredService) {
        store.record(CapriObservationMapper.fromNsd(service, timestamp()))
    }

    @Synchronized
    fun recordNsdLost(service: CapriDiscoveredService) {
        store.record(CapriObservationMapper.fromNsdLost(service, timestamp()))
    }

    /**
     * Reconcile a point-in-time USB inventory. Call after attach/detach broadcasts
     * or when refreshing the USB screen. Only changes are emitted.
     */
    @Synchronized
    fun syncUsbInventory(devices: List<CapriUsbDevice>) {
        val current = devices.associateBy(::usbKey)
        val time = timestamp()

        current.forEach { (key, device) ->
            val previous = usbDevices[key]
            if (previous == null) {
                CapriObservationMapper.fromUsb(device, time).forEach(store::record)
            } else if (previous.permissionGranted != device.permissionGranted) {
                store.record(CapriObservationMapper.fromUsbPermission(device, time))
            }
        }

        usbDevices.keys.filterNot(current::containsKey).forEach { key ->
            val removed = usbDevices.getValue(key)
            store.record(CapriObservationMapper.fromUsbDetached(removed, time))
        }

        usbDevices.clear()
        usbDevices.putAll(current)
    }

    fun snapshot(): List<CapriSecurityObservation> = store.snapshot()

    fun clearSession() {
        synchronized(this) { usbDevices.clear() }
        store.clear()
    }

    private fun timestamp(): Long = now().also { require(it >= 0) }

    private fun usbKey(device: CapriUsbDevice): String =
        "${device.deviceName}|${device.vendorId}|${device.productId}"
}
