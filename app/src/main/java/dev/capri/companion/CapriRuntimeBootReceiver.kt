package dev.capri.companion

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.os.Build

/**
 * Restores only a runtime that the owner previously left powered on.
 * Android may deny background foreground-service startup; that limitation
 * is respected and a notification offers an owner-tapped recovery without opening the UI.
 */
class CapriRuntimeBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val state = context.getSharedPreferences(CapriRuntimeService.PREFS, Context.MODE_PRIVATE)
        if (!state.getBoolean(CapriRuntimeService.KEY_DESIRED_ON, false)) return

        val start = Intent(context, CapriRuntimeService::class.java)
            .setAction(CapriRuntimeService.ACTION_START)
            .putExtra(CapriRuntimeService.EXTRA_START_LISTENING, true)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(start)
            } else {
                context.startService(start)
            }
        } catch (_: IllegalStateException) {
            // Offer an owner-tapped recovery path without launching the Activity.
            postRecoveryNotification(context)
        } catch (_: SecurityException) {
            // Missing/revoked platform permission is not bypassed.
            postRecoveryNotification(context)
        }
    }

    private fun postRecoveryNotification(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(RECOVERY_CHANNEL, "Capri startup", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Owner-controlled restart when Android blocks automatic startup."
                }
            )
        }
        val start = PendingIntent.getForegroundService(
            context, 6220,
            Intent(context, CapriRuntimeService::class.java)
                .setAction(CapriRuntimeService.ACTION_START)
                .putExtra(CapriRuntimeService.EXTRA_START_LISTENING, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, RECOVERY_CHANNEL)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }.setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Capri needs to restart")
            .setContentText("Tap to restore Capri and request wake-word listening. No app window will open.")
            .setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, "Resume Capri", start).build())
            .build()
        manager.notify(RECOVERY_NOTIFICATION_ID, notification)
    }

    companion object {
        private const val RECOVERY_CHANNEL = "capri_startup_recovery"
        private const val RECOVERY_NOTIFICATION_ID = 622
    }
}
