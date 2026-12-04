package dev.capri.companion

import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import java.util.LinkedHashMap
import java.util.UUID

/** Bounded nearby BLE advertisement discovery. It does not pair with or control devices. */
class CapriBleDiscovery(
    context: Context,
    private val onDeviceFound: (CapriBleDevice) -> Unit,
    private val onStatus: (String) -> Unit = {},
    private val observationHub: CapriEnvironmentalObservationHub? = null
) {
    private val manager = context.applicationContext
        .getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var scanner: BluetoothLeScanner? = null
    private var callback: ScanCallback? = null
    private val seen = LinkedHashMap<String, CapriBleDevice>()
    private var sessionId = 0L

    private val timeout = Runnable {
        stopWithStatus("Bluetooth scan automatically stopped after 75 seconds.")
    }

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

        val thisSession = ++sessionId
        val scanCallback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                if (!isCurrent(thisSession)) return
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
                    if (callback !== this) return
                    val previous = seen[address]
                    seen[address] = item
                    while (seen.size > MAX_OBSERVED_DEVICES) {
                        val oldest = seen.entries.iterator()
                        if (oldest.hasNext()) {
                            oldest.next()
                            oldest.remove()
                        } else break
                    }
                    previous != item
                }
                if (changed && isCurrent(thisSession)) {
                    observationHub?.recordBle(item)
                    onDeviceFound(item)
                }
            }

            override fun onScanFailed(errorCode: Int) {
                val wasCurrent = synchronized(this@CapriBleDiscovery) {
                    if (callback !== this) false else {
                        callback = null
                        scanner = null
                        sessionId++
                        true
                    }
                }
                if (wasCurrent) {
                    mainHandler.removeCallbacks(timeout)
                    onStatus("Bluetooth scan failed (code $errorCode).")
                }
            }
        }

        try {
            bleScanner.startScan(scanCallback)
            scanner = bleScanner
            callback = scanCallback
            mainHandler.removeCallbacks(timeout)
            mainHandler.postDelayed(timeout, SCAN_LIMIT_MS)
            onStatus("Scanning for nearby Bluetooth LE advertisements (75-second limit).")
        } catch (_: SecurityException) {
            onStatus("Bluetooth scan permission is missing.")
        } catch (error: RuntimeException) {
            onStatus("Could not start Bluetooth scan: ${error.javaClass.simpleName}")
        }
    }

    private fun isCurrent(expectedSession: Long): Boolean =
        synchronized(this) { callback != null && sessionId == expectedSession }

    @Synchronized
    fun stop() {
        stopInternal("Bluetooth LE discovery stopped.")
    }

    private fun stopWithStatus(message: String) {
        synchronized(this) { stopInternal(message) }
    }

    private fun stopInternal(message: String) {
        val activeScanner = scanner
        val activeCallback = callback
        scanner = null
        callback = null
        sessionId++
        mainHandler.removeCallbacks(timeout)
        if (activeScanner != null && activeCallback != null) {
            try {
                activeScanner.stopScan(activeCallback)
            } catch (_: SecurityException) {
                onStatus("Bluetooth permission was revoked before the scan stopped.")
            } catch (_: RuntimeException) {
                onStatus("Bluetooth scan was already stopped.")
            }
        }
        onStatus(message)
    }

    @Synchronized
    fun snapshot(): List<CapriBleDevice> = seen.values.toList()

    @Synchronized
    fun clear() {
        seen.clear()
    }

    companion object {
        private const val SCAN_LIMIT_MS = 75_000L
        private const val MAX_OBSERVED_DEVICES = 200
    }
}

data class CapriBleDevice(
    val address: String,
    val name: String,
    val rssi: Int,
    val serviceUuids: List<UUID>
)
