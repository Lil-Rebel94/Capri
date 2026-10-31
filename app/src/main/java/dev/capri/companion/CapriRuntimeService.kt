package dev.capri.companion

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper

/**
 * User-started foreground host for Capri's independent runtime lifecycle.
 * Task handlers are intentionally separate; this host never executes arbitrary task text.
 */
class CapriRuntimeService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var paused = false
    private val heartbeat = object : Runnable {
        override fun run() {
            if (!paused) handler.postDelayed(this, HEARTBEAT_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(NOTIFICATION_ID, notification("Restoring durable task state"))
        val repository = CapriSqliteTaskRepository(applicationContext)
        try {
            CapriTaskScheduler(repository) { System.currentTimeMillis() }.recoverInterrupted()
        } finally {
            repository.close()
        }
        updateNotification("Runtime active · task state recovered")
        handler.post(heartbeat)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> {
                paused = true
                handler.removeCallbacks(heartbeat)
                updateNotification("Runtime paused")
            }
            ACTION_RESUME -> {
                paused = false
                handler.removeCallbacks(heartbeat)
                handler.post(heartbeat)
                updateNotification("Runtime active")
            }
            ACTION_STOP -> {
                handler.removeCallbacksAndMessages(null)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Capri runtime", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notification(status: String): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val pause = PendingIntent.getService(this, 1,
            Intent(this, CapriRuntimeService::class.java).setAction(ACTION_PAUSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 2,
            Intent(this, CapriRuntimeService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder.setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Capri").setContentText(status).setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Pause", pause).build())
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
            .build()
    }

    private fun updateNotification(status: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(status))
    }

    companion object {
        const val ACTION_PAUSE = "dev.capri.companion.runtime.PAUSE"
        const val ACTION_RESUME = "dev.capri.companion.runtime.RESUME"
        const val ACTION_STOP = "dev.capri.companion.runtime.STOP"
        private const val CHANNEL_ID = "capri_runtime"
        private const val NOTIFICATION_ID = 6201
        private const val HEARTBEAT_INTERVAL_MS = 15_000L
    }
}