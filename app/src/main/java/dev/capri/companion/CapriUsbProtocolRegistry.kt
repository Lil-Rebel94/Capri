package dev.capri.companion

/**
 * Heuristic USB interface classification. A match identifies a likely device family,
 * not proof that Capri can operate it; protocol-specific adapters and permissions remain required.
 */
enum class CapriUsbProtocolFamily(val label: String, val accessNotes: String) {
    HID("Human interface device", "Requires safe HID report parsing and an explicit device-specific action policy."),
    MASS_STORAGE("Mass storage", "Requires filesystem support; never execute files from the device."),
    SERIAL("Serial/CDC", "Requires a compatible serial driver and a known command protocol."),
    AUDIO("USB audio", "Requires Android audio routing support; USB host permission alone is insufficient."),
    VIDEO("USB video", "Requires a supported capture/streaming stack; interface detection alone does not provide video."),
    PICTURE_TRANSFER("Picture transfer / MTP-like", "File access depends on the target protocol and Android/vendor support."),
    VENDOR_SPECIFIC("Vendor-specific", "Unknown command set. Do not send writes until a documented protocol adapter exists."),
    OTHER("Other USB interface", "No matching adapter family; read descriptors only.")
}

data class CapriUsbProtocolHint(
    val interfaceClass: Int,
    val interfaceSubclass: Int,
    val interfaceProtocol: Int,
    val family: CapriUsbProtocolFamily
)

object CapriUsbProtocolRegistry {
    fun classify(interfaceClass: Int, interfaceSubclass: Int, interfaceProtocol: Int): CapriUsbProtocolHint {
        val family = when (interfaceClass) {
            0x03 -> CapriUsbProtocolFamily.HID
            0x08 -> CapriUsbProtocolFamily.MASS_STORAGE
            0x02, 0x0A -> CapriUsbProtocolFamily.SERIAL
            0x01 -> CapriUsbProtocolFamily.AUDIO
            0x0E -> CapriUsbProtocolFamily.VIDEO
            0x06 -> CapriUsbProtocolFamily.PICTURE_TRANSFER
            0xFF -> CapriUsbProtocolFamily.VENDOR_SPECIFIC
            else -> CapriUsbProtocolFamily.OTHER
        }
        return CapriUsbProtocolHint(interfaceClass, interfaceSubclass, interfaceProtocol, family)
    }
}
