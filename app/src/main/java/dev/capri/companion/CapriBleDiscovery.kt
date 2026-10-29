package dev.capri.companion

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import java.util.UUID

/** Nearby BLE advertisement discovery. It does not pair with or control devices. */
class CapriBleDiscovery(
    context: Context,
    private val onDeviceFound: (CapriBleDevice) -> Unit,
    private val onStatus: (String) -> Unit = {}
) {
    private val manager = context.applicationContext
        .getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private var scanner: BluetoothLeScanner? = null
    private var callback: ScanCallback? = null
    private val seen = LinkedHashMap<String, CapriBleDevice>()

    @Synchronized
    fun start() {
        check(callback == null) { "BLE discovery is already running." }
        val adapter = manager.adapter
        if (adapter == null) {
            onStatus("This device has no Bluetooth adapter.")
            return
        }
        if (!adapter.isEnabled) {
            onStatus("Bluetooth is turned off. Enable it in Android settings.")
            return
        }
        val bleScanner = adapter.bluetoothLeScanner
        if (bleScanner == null) {
            onStatus("The Bluetooth LE scanner is unavailable.")
            return
        }
        val scanCallback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device ?: return
                val record = result.scanRecord
                val address = runCatching { device.address }.getOrDefault("unknown")
                val name = record?.deviceName ?: runCatching { device.name }.getOrNull()
                val services = record?.serviceUuids.orEmpty().map(ParcelUuid::getUuid)
                val item = CapriBleDevice(
                    address = address,
                    name = name?.takeIf { it.isNotBlank() } ?: "Unnamed BLE device",
                    rssi = result.rssi,
                    serviceUuids = services
                )
                val changed = synchronized(this@CapriBleDiscovery) {
                    val previous = seen[address]
                    seen[address] = item
                    previous != item
                }
                if (changed) onDeviceFound(item)
            }

            override fun onScanFailed(errorCode: Int) {
                synchronized(this@CapriBleDiscovery) {
                    callback = null
                    scanner = null
                }
                onStatus("Bluetooth scan failed (code $errorCode).")
            }
        }
        try {
            bleScanner.startScan(scanCallback)
            scanner = bleScanner
            callback = scanCallback
            onStatus("Scanning for nearby Bluetooth LE advertisements.")
        } catch (error: SecurityException) {
            onStatus("Bluetooth scan permission is missing.")
        } catch (error: RuntimeException) {
            onStatus("Could not start Bluetooth scan: ${error.javaClass.simpleName}")
        }
    }

    @Synchronized
    fun stop() {
        val activeScanner = scanner
        val activeCallback = callback
        scanner = null
        callback = null
        if (activeScanner != null && activeCallback != null) {
            try {
                activeScanner.stopScan(activeCallback)
            } catch (_: SecurityException) {
                onStatus("Bluetooth permission was revoked before the scan stopped.")
            } catch (_: RuntimeException) {
                onStatus("Bluetooth scan was already stopped.")
            }
        }
        onStatus("Bluetooth LE discovery stopped.")
    }

    @Synchronized
    fun snapshot(): List<CapriBleDevice> = seen.values.toList()

    @Synchronized
    fun clear() {
        seen.clear()
    }
}

data class CapriBleDevice(
    val address: String,
    val name: String,
    val rssi: Int,
    val serviceUuids: List<UUID>
)
