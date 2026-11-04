package dev.capri.companion

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.os.Binder
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Visible, user-started runtime process for Capri's non-microphone core.
 *
 * This is the first runtime foundation: it keeps a foreground service alive
 * independently of the Activity and exposes an explicit owner shutdown action.
 * It renews an owner-opted-in cloud-worker lease while the foreground runtime is alive.
 * Inference remains server-side; microphone capture belongs to a separate service.
 */
class CapriRuntimeService : Service() {
    inner class RuntimeBinder : Binder() {
        fun isServiceAlive(): Boolean = this@CapriRuntimeService.isRuntimeAlive
    }

    @Volatile private var isRuntimeAlive = false
    private val runtimeBinder = RuntimeBinder()
    private var speechReceiverRegistered = false
    private val spokenCommandReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != CapriListeningService.ACTION_TRANSCRIPT ||
                !intent.getBooleanExtra(CapriListeningService.EXTRA_WAKE_DETECTED, false)) return
            val command = intent.getStringExtra(CapriListeningService.EXTRA_TRANSCRIPT)?.trim().orEmpty()
            val capturedAt = intent.getLongExtra(CapriListeningService.EXTRA_CAPTURED_AT, 0L)
            if (command.isBlank() || capturedAt <= 0L ||
                System.currentTimeMillis() - capturedAt !in 0L..30_000L) return
            if (!getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_DESIRED_ON, false)) return
            handleBackgroundVoiceCommand(command)
        }
    }

    override fun onBind(intent: Intent?): IBinder = runtimeBinder

    private val gatewayExecutor = Executors.newSingleThreadExecutor()
    private val workerControlExecutor = Executors.newSingleThreadScheduledExecutor()
    @Volatile private var workerControlFuture: ScheduledFuture<*>? = null
    @Volatile private var cloudWorkerStarted = false
    @Volatile private var gatewayStatus = "Gateway check pending"
    @Volatile private var workerStatus = "off (separate owner opt-in required)"
    override fun onCreate() {
        super.onCreate()
        isRuntimeAlive = true
        createNotificationChannel()
        val speechFilter = IntentFilter(CapriListeningService.ACTION_TRANSCRIPT)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(spokenCommandReceiver, speechFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(spokenCommandReceiver, speechFilter)
        }
        speechReceiverRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putBoolean(KEY_DESIRED_ON, false)
                    .putBoolean(KEY_ACTIVE, false)
                    .remove(KEY_LAST_DIRECTED_INTERACTION_AT)
                    .apply()
                stopCloudWorker()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                expireStaleDirectedPresence()
                startForeground(NOTIFICATION_ID, buildNotification())
                getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putBoolean(KEY_DESIRED_ON, true)
                    .putBoolean(KEY_ACTIVE, true)
                    .apply()
                checkSavedGateway()
                syncCloudWorker()
                return START_STICKY
            }
            null -> {
                val state = getSharedPreferences(PREFS, MODE_PRIVATE)
                if (!state.getBoolean(KEY_DESIRED_ON, false)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                expireStaleDirectedPresence()
                startForeground(NOTIFICATION_ID, buildNotification())
                state.edit().putBoolean(KEY_ACTIVE, true).apply()
                checkSavedGateway()
                syncCloudWorker()
                return START_STICKY
            }
            ACTION_STOP_CLOUD_WORKER -> {
                stopCloudWorker()
                val state = getSharedPreferences(PREFS, MODE_PRIVATE)
                if (state.getBoolean(KEY_DESIRED_ON, false)) {
                    // If Android had killed the service, an owner opt-out request
                    // still restores the requested foreground runtime while stopping
                    // only the cloud worker.
                    startForeground(NOTIFICATION_ID, buildNotification())
                    state.edit().putBoolean(KEY_ACTIVE, true).apply()
                    return START_STICKY
                }
                stopSelf()
                return START_NOT_STICKY
            }
            else -> return START_NOT_STICKY
        }
    }

    /** A wake phrase is only a brief presence hint; never carry stale hints across runtime restarts. */
    private fun expireStaleDirectedPresence() {
        val state = getSharedPreferences(PREFS, MODE_PRIVATE)
        val lastDirectedAt = state.getLong(KEY_LAST_DIRECTED_INTERACTION_AT, 0L)
        if (!CapriConversationPresencePolicy.isDirectedPresenceFresh(
                lastDirectedAt, System.currentTimeMillis())) {
            state.edit().remove(KEY_LAST_DIRECTED_INTERACTION_AT).apply()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Capri runtime", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Visible status and owner power-off control for Capri's runtime."
                }
            )
        }
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 6210, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val powerOff = PendingIntent.getService(
            this, 6211, Intent(this, CapriRuntimeService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder.setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Capri runtime is on")
            .setContentText("Capri runtime is active. $gatewayStatus. Cloud worker: $workerStatus. Microphone access is separate.")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Power Off Capri", powerOff).build())
            .build()
    }

    private fun checkSavedGateway() {
        val saved = CapriGatewayCredentials.readSaved(this)
        if (saved == null) {
            gatewayStatus = "No persistent gateway credentials"
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
            return
        }
        gatewayStatus = "Checking brain gateway"
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
        gatewayExecutor.execute {
            val result = CapriGatewayClient.checkStatus(saved.endpoint, saved.token)
            gatewayStatus = result.fold(
                { code ->
                    when (code) {
                        in 200..299 -> "Brain gateway ready"
                        401 -> "Gateway reachable; saved credentials rejected"
                        503 -> "Gateway reachable; brain provider not configured"
                        else -> "Gateway reachable; HTTP $code"
                    }
                },
                { "Brain gateway unavailable" }
            )
            if (getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_DESIRED_ON, false)) {
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
            }
        }
    }

    /**
     * Cloud background work is a separate owner opt-in. The gateway only
     * remains active while this phone runtime renews its 90-second lease.
     */
    private fun syncCloudWorker() {
        val state = getSharedPreferences(PREFS, MODE_PRIVATE)
        if (!state.getBoolean(KEY_DESIRED_ON, false) ||
            !state.getBoolean(KEY_CLOUD_WORKER_OPT_IN, false)) {
            stopCloudWorker()
            return
        }
        val current = workerControlFuture
        if (current != null && !current.isCancelled && !current.isDone) return
        workerControlFuture = workerControlExecutor.scheduleWithFixedDelay({
            val liveState = getSharedPreferences(PREFS, MODE_PRIVATE)
            val runtimeOn = liveState.getBoolean(KEY_DESIRED_ON, false)
            val optedIn = liveState.getBoolean(KEY_CLOUD_WORKER_OPT_IN, false)
            if (!runtimeOn || !optedIn) {
                val saved = CapriGatewayCredentials.readSaved(this)
                if (saved != null) CapriGatewayClient.workerAction(saved.endpoint, saved.token, "stop")
                cloudWorkerStarted = false
                setWorkerStatus("off")
                workerControlFuture?.cancel(false)
                workerControlFuture = null
                return@scheduleWithFixedDelay
            }
            val saved = CapriGatewayCredentials.readSaved(this)
            if (saved == null) {
                cloudWorkerStarted = false
                setWorkerStatus("waiting for an encrypted saved gateway token")
                return@scheduleWithFixedDelay
            }
            val action = if (cloudWorkerStarted) "heartbeat" else "start"
            val result = CapriGatewayClient.workerAction(saved.endpoint, saved.token, action)
            val code = result.getOrNull()
            if (code != null && code in 200..299) {
                cloudWorkerStarted = true
                if (action == "start") setWorkerStatus("active; waiting for supported queued tasks; phone renews its 90-second lease")
            } else {
                cloudWorkerStarted = false
                val message = when (code) {
                    401 -> "gateway rejected saved credentials"
                    409 -> "worker is restarting after a lease response"
                    503 -> "server worker is not enabled or brain provider is unavailable"
                    null -> "gateway unreachable; lease will expire if connection stays lost"
                    else -> "gateway returned HTTP $code"
                }
                setWorkerStatus(message)
            }
        }, 0, 30, TimeUnit.SECONDS)
    }

    /** Explicit Power Off/opt-out requests a remote stop; a killed process relies on lease expiry. */
    private fun stopCloudWorker() {
        workerControlFuture?.cancel(false)
        workerControlFuture = null
        cloudWorkerStarted = false
        setWorkerStatus("off")
        val saved = CapriGatewayCredentials.readSaved(this)
        if (saved != null) {
            workerControlExecutor.execute {
                CapriGatewayClient.workerAction(saved.endpoint, saved.token, "stop")
            }
        }
    }

    private fun setWorkerStatus(value: String) {
        if (workerStatus == value) return
        workerStatus = value
        if (getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_DESIRED_ON, false)) {
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
        }
    }

    override fun onDestroy() {
        isRuntimeAlive = false
        workerControlFuture?.cancel(false)
        workerControlFuture = null
        // Graceful shutdown lets an already-queued explicit remote stop finish.
        workerControlExecutor.shutdown()
        gatewayExecutor.shutdownNow()
        // Preserve the owner's desired-on state so START_STICKY can restore the service.
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ACTIVE, false).apply()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "dev.capri.companion.RUNTIME_START"
        const val ACTION_STOP = "dev.capri.companion.RUNTIME_STOP"
        const val PREFS = "capri_runtime_state"
        const val KEY_ACTIVE = "runtime_active"
        const val KEY_DESIRED_ON = "runtime_desired_on"
        const val KEY_INITIATIVE_OPT_IN = "initiative_opt_in"
        const val KEY_CLOUD_WORKER_OPT_IN = "cloud_worker_opt_in"
        const val KEY_LAST_DIRECTED_INTERACTION_AT = "last_directed_interaction_at"
        const val ACTION_STOP_CLOUD_WORKER = "dev.capri.companion.RUNTIME_STOP_CLOUD_WORKER"
        private const val CHANNEL_ID = "capri_runtime"
        private const val NOTIFICATION_ID = 620
    }
}
