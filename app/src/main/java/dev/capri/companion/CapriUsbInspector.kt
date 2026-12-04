package dev.capri.companion

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager

/** USB inventory and permission boundary for devices connected directly to this Android phone. */
data class CapriUsbDevice(
    val deviceName: String,
    val vendorId: Int,
    val productId: Int,
    val deviceClass: Int,
    val interfaceCount: Int,
    val interfaceSummary: String,
    val permissionGranted: Boolean
) {
    fun displayName(): String =
        "USB $vendorId:$productId — class $deviceClass, $interfaceCount interface(s), " +
            if (permissionGranted) "access granted" else "permission required"
}

object CapriUsbInspector {
    fun devices(context: Context): List<CapriUsbDevice> {
        val manager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        return manager.deviceList.values
            .sortedWith(compareBy<UsbDevice> { it.vendorId }.thenBy { it.productId })
            .map { it.toSnapshot(manager.hasPermission(it)) }
    }

    fun device(context: Context, deviceName: String): UsbDevice? {
        val manager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        return manager.deviceList[deviceName]
    }

    fun requestAccess(context: Context, device: UsbDevice, pendingIntent: android.app.PendingIntent) {
        val manager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        if (!manager.hasPermission(device)) manager.requestPermission(device, pendingIntent)
    }

    private fun UsbDevice.toSnapshot(permissionGranted: Boolean): CapriUsbDevice {
        val interfaces = (0 until interfaceCount).map { getInterface(it) }
        val summary = interfaces.map { usbInterface ->
            "class=${usbInterface.interfaceClass}/sub=${usbInterface.interfaceSubclass}/protocol=${usbInterface.interfaceProtocol}" +
                " family=${CapriUsbProtocolRegistry.classify(usbInterface.interfaceClass, usbInterface.interfaceSubclass, usbInterface.interfaceProtocol).family.label}"
        }.distinct().take(8).joinToString(", ").ifBlank { "no interfaces exposed" }
        return CapriUsbDevice(
            deviceName = deviceName,
            vendorId = vendorId,
            productId = productId,
            deviceClass = deviceClass,
            interfaceCount = interfaceCount,
            interfaceSummary = summary,
            permissionGranted = permissionGranted
        )
    }
}
