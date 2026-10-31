package dev.capri.companion

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.Manifest
import android.os.Build
import java.security.MessageDigest

/**
 * Schedules a reminder to REVIEW a deferred request. It never approves or executes it.
 * Android may deliver inexact alarms later than the requested time.
 */
object CapriDeferredReminderScheduler {
    private const val ACTION_REMIND = "dev.capri.companion.action.REVIEW_DEFERRED_REQUEST"
    private const val EXTRA_REQUEST_ID = "request_id"
    private const val CHANNEL_ID = "capri_deferred_reviews"

    fun schedule(context: Context, requestId: String, remindAtEpochMillis: Long): Boolean {
        if (requestId.isBlank() || remindAtEpochMillis <= System.currentTimeMillis()) return false
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        val pending = reminderPendingIntent(context, requestId) ?: return false
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, remindAtEpochMillis, pending)
        return true
    }

    fun cancel(context: Context, requestId: String) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pending = reminderPendingIntent(context, requestId) ?: return
        alarm.cancel(pending)
        pending.cancel()
    }

    private fun reminderPendingIntent(context: Context, requestId: String): PendingIntent? {
        val intent = Intent(context, CapriDeferredReminderReceiver::class.java)
            .setAction(ACTION_REMIND)
            .putExtra(EXTRA_REQUEST_ID, requestId)
        return PendingIntent.getBroadcast(
            context, stableRequestCode(requestId), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun stableRequestCode(value: String): Int {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return ((digest[0].toInt() and 0xff) shl 24) or
            ((digest[1].toInt() and 0xff) shl 16) or
            ((digest[2].toInt() and 0xff) shl 8) or
            (digest[3].toInt() and 0xff)
    }

    internal fun showReminder(context: Context, requestId: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID, "Deferred Capri requests", NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "Reminders to review requests you chose to defer." }
            )
        }
        val openApp = PendingIntent.getActivity(
            context, stableRequestCode("open:$requestId"),
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_REQUEST_ID, requestId)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(context, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }.setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("Capri request reminder")
            .setContentText("A request you deferred is ready for your review.")
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()
        manager.notify(stableRequestCode("notification:$requestId"), notification)
    }

    internal const val ACTION_FOR_RECEIVER = ACTION_REMIND
    internal const val EXTRA_FOR_RECEIVER = EXTRA_REQUEST_ID
}

class CapriDeferredReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != CapriDeferredReminderScheduler.ACTION_FOR_RECEIVER) return
        val requestId = intent.getStringExtra(CapriDeferredReminderScheduler.EXTRA_FOR_RECEIVER)
            ?.takeIf { it.isNotBlank() } ?: return
        CapriDeferredReminderScheduler.showReminder(context, requestId)
    }
}
