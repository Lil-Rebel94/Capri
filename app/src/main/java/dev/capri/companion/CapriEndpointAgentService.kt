package dev.capri.companion

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.Build
import android.os.IBinder
import java.util.UUID

/**
 * Android target-side endpoint agent.
 *
 * Binding is private to this application in this first milestone. The service exposes
 * a read-only inventory through a local Binder; authenticated cross-device transport
 * is a separate next layer and is not implied by this local interface.
 */
class CapriEndpointAgentService : Service() {
    inner class EndpointBinder : Binder() {
        fun snapshot(): CapriEndpointSnapshot = buildSnapshot()

        fun publicIdentity(): CapriDevicePublicIdentity = deviceIdentity.publicIdentity()

        fun signPairingRequest(
            peerId: String,
            nonce: String,
            requestedCapabilities: Set<String>
        ): ByteArray = deviceIdentity.signPairingRequest(peerId, nonce, requestedCapabilities)
    }

    private val deviceIdentity by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        CapriAndroidDeviceIdentity()
    }
    private val endpointBinder = EndpointBinder()

    override fun onBind(intent: Intent?): IBinder = endpointBinder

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
            capturedAtEpochMillis = System.currentTimeMillis()
        )
    }

    companion object {
        private const val PREFS_NAME = "capri_endpoint_agent"
        private const val KEY_ENDPOINT_ID = "endpoint_id"
    }
}
