package dev.capri.companion

/**
 * Converts platform discovery snapshots into the shared observation stream.
 *
 * This is a normalization boundary only: it does not infer device ownership,
 * trust, threat level, or permission to interact with a discovered endpoint.
 */
object CapriObservationMapper {
    fun fromBle(device: CapriBleDevice, observedAtEpochMillis: Long): CapriSecurityObservation {
        require(observedAtEpochMillis >= 0)
        val services = device.serviceUuids
            .distinct()
            .sortedBy { it.toString() }
            .joinToString(", ")
            .ifBlank { "none advertised" }
        return CapriSecurityObservation(
            source = CapriObservationSource.BLE,
            kind = CapriObservationKind.DEVICE_SEEN,
            subject = "BLE ${device.address}",
            evidence = "Name=${device.name}; RSSI=${device.rssi} dBm; service UUIDs=$services",
            observedAtEpochMillis = observedAtEpochMillis
        )
    }

    fun fromNsd(service: CapriDiscoveredService, observedAtEpochMillis: Long): CapriSecurityObservation {
        require(observedAtEpochMillis >= 0)
        require(service.host.isNotBlank() && service.port in 1..65535)
        return CapriSecurityObservation(
            source = CapriObservationSource.NSD,
            kind = CapriObservationKind.SERVICE_RESOLVED,
            subject = "${service.name} (${service.serviceType})",
            evidence = "Advertised endpoint=${service.host}:${service.port}",
            observedAtEpochMillis = observedAtEpochMillis
        )
    }

    fun fromNsdLost(service: CapriDiscoveredService, observedAtEpochMillis: Long): CapriSecurityObservation {
        require(observedAtEpochMillis >= 0)
        require(service.host.isNotBlank() && service.port in 1..65535)
        return CapriSecurityObservation(
            source = CapriObservationSource.NSD,
            kind = CapriObservationKind.SERVICE_LOST,
            subject = "${service.name} (${service.serviceType})",
            evidence = "Previously advertised endpoint=${service.host}:${service.port}; advertisement is no longer visible.",
            observedAtEpochMillis = observedAtEpochMillis
        )
    }

    fun fromUsbPermission(device: CapriUsbDevice, observedAtEpochMillis: Long): CapriSecurityObservation {
        require(observedAtEpochMillis >= 0)
        val identity = "USB ${device.vendorId}:${device.productId} (${device.deviceName})"
        return CapriSecurityObservation(
            source = CapriObservationSource.USB,
            kind = CapriObservationKind.USB_PERMISSION,
            subject = identity,
            evidence = if (device.permissionGranted) {
                "Android USB permission is currently granted."
            } else {
                "Android USB permission is no longer granted."
            },
            observedAtEpochMillis = observedAtEpochMillis,
            approvedByUser = device.permissionGranted
        )
    }

    fun fromUsbDetached(device: CapriUsbDevice, observedAtEpochMillis: Long): CapriSecurityObservation {
        require(observedAtEpochMillis >= 0)
        return CapriSecurityObservation(
            source = CapriObservationSource.USB,
            kind = CapriObservationKind.USB_DETACHED,
            subject = "USB ${device.vendorId}:${device.productId} (${device.deviceName})",
            evidence = "Device is no longer present in the Android USB inventory.",
            observedAtEpochMillis = observedAtEpochMillis
        )
    }

    fun fromUsb(device: CapriUsbDevice, observedAtEpochMillis: Long): List<CapriSecurityObservation> {
        require(observedAtEpochMillis >= 0)
        val identity = "USB ${device.vendorId}:${device.productId} (${device.deviceName})"
        val attached = CapriSecurityObservation(
            source = CapriObservationSource.USB,
            kind = CapriObservationKind.USB_ATTACHED,
            subject = identity,
            evidence = "Device class=${device.deviceClass}; interfaces=${device.interfaceCount}; ${device.interfaceSummary}",
            observedAtEpochMillis = observedAtEpochMillis
        )
        val permission = CapriSecurityObservation(
            source = CapriObservationSource.USB,
            kind = CapriObservationKind.USB_PERMISSION,
            subject = identity,
            evidence = if (device.permissionGranted) {
                "Android USB permission is currently granted."
            } else {
                "Android USB permission is not currently granted."
            },
            observedAtEpochMillis = observedAtEpochMillis,
            approvedByUser = device.permissionGranted
        )
        return listOf(attached, permission)
    }
}
