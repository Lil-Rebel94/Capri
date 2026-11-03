package dev.capri.companion

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Restores only a runtime that the owner previously left powered on.
 * Android may deny background foreground-service startup; that limitation
 * is deliberately respected and the owner can start Capri from the UI.
 */
class CapriRuntimeBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val state = context.getSharedPreferences(CapriRuntimeService.PREFS, Context.MODE_PRIVATE)
        if (!state.getBoolean(CapriRuntimeService.KEY_DESIRED_ON, false)) return

        val start = Intent(context, CapriRuntimeService::class.java)
            .setAction(CapriRuntimeService.ACTION_START)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(start)
            } else {
                context.startService(start)
            }
        } catch (_: IllegalStateException) {
            // Background-start restrictions are enforced by Android; no retry loop.
        } catch (_: SecurityException) {
            // Missing/revoked platform permission is not bypassed.
        }
    }
}
