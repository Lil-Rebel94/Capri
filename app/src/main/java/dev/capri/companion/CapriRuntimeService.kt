package dev.capri.companion

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder

/**
 * User-started foreground runtime. Durable tasks execute only through registered handlers.
 * Android/Samsung may still stop or throttle background execution.
 */
class CapriRuntimeService : Service() {
    private lateinit var workerThread: HandlerThread
    private lateinit var worker: Handler
    @Volatile private var paused = false
    @Volatile private var stopped = false
    @Volatile private var bootstrapped = false
    private var bootstrapAttempts = 0

    private val bootstrapLoop = object : Runnable {
        override fun run() {
            if (stopped) return
            try {
                val repository = CapriSqliteTaskRepository(applicationContext)
                try {
                    val ledger = CapriAuthorizationLedger(repository) { System.currentTimeMillis() }
                    val scheduler = CapriTaskScheduler(repository, { System.currentTimeMillis() }, ledger)
                    scheduler.recoverInterrupted()
                    if (repository.get(BOOTSTRAP_TASK_ID) == null) {
                        scheduler.enqueue(CapriEngineeringTask(
                            id = BOOTSTRAP_TASK_ID,
                            title = "Runtime self-check",
                            objective = "Verify the task repository and registered handler execution path.",
                            handlerId = "capri.self_check",
                            priority = 1,
                            risk = CapriTaskRisk.SAFE_LOCAL,
                            createdAtMillis = System.currentTimeMillis()
                        ))
                    }
                } finally {
                    repository.close()
                }
                bootstrapped = true
                bootstrapAttempts = 0
                updateNotification(if (paused) "Runtime paused · storage ready" else "Runtime ready")
                if (!paused && !stopped) {
                    worker.removeCallbacks(engineLoop)
                    worker.post(engineLoop)
                }
            } catch (_: Exception) {
                bootstrapAttempts = (bootstrapAttempts + 1).coerceAtMost(MAX_BOOTSTRAP_ATTEMPTS)
                val delay = minOf(MAX_BOOTSTRAP_DELAY_MS, 1_000L shl (bootstrapAttempts - 1))
                updateNotification("Runtime startup retry " + bootstrapAttempts + " · storage unavailable")
                if (!stopped) worker.postDelayed(this, delay)
            }
        }
    }

    private val pausedHeartbeat = object : Runnable {
        override fun run() {
            if (stopped) return
            if (paused) updateNotification("Runtime paused")
            worker.postDelayed(this, HEARTBEAT_INTERVAL_MS)
        }
    }

    private val engineLoop = object : Runnable {
        override fun run() {
            if (paused || stopped || !bootstrapped) return
            var repository: CapriSqliteTaskRepository? = null
            try {
                advanceEmbodiedExperience()
                repository = CapriSqliteTaskRepository(applicationContext)
                val ledger = CapriAuthorizationLedger(repository) { System.currentTimeMillis() }
                val scheduler = CapriTaskScheduler(repository, { System.currentTimeMillis() }, ledger)
                val handlers = CapriTaskHandlerRegistry.builtIns()
                val engine = CapriTaskEngine(repository, scheduler, handlers)
                val result = engine.runOne()
                val status = when (result.first) {
                    CapriEngineOutcome.EXECUTED -> "Task completed"
                    CapriEngineOutcome.IDLE -> "Runtime active · no eligible tasks"
                    CapriEngineOutcome.BLOCKED -> "Task blocked · handler unavailable"
                    CapriEngineOutcome.RETRY_SCHEDULED -> "Task failed · retry queued"
                    CapriEngineOutcome.FAILED -> "Task reached retry limit"
                }
                updateNotification(status)
            } catch (_: Exception) {
                updateNotification("Runtime active · task engine needs attention")
            } finally {
                repository?.close()
            }
            if (!paused && !stopped) worker.postDelayed(this, ENGINE_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val settings = getSharedPreferences(RUNTIME_PREFS, MODE_PRIVATE)
        paused = settings.getBoolean(KEY_PAUSED, false)
        stopped = false
        startForeground(NOTIFICATION_ID, notification(if (paused) "Runtime paused" else "Starting task engine"))
        workerThread = HandlerThread("CapriTaskEngine").apply { start() }
        worker = Handler(workerThread.looper)
        worker.post(bootstrapLoop)
        worker.postDelayed(pausedHeartbeat, HEARTBEAT_INTERVAL_MS)
        updateNotification(if (paused) "Runtime paused" else "Runtime starting")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> {
                paused = true
                getSharedPreferences(RUNTIME_PREFS, MODE_PRIVATE).edit().putBoolean(KEY_PAUSED, true).apply()
                worker.removeCallbacks(engineLoop)
                updateNotification("Runtime paused")
            }
            ACTION_RESUME -> {
                paused = false
                stopped = false
                getSharedPreferences(RUNTIME_PREFS, MODE_PRIVATE).edit().putBoolean(KEY_PAUSED, false).apply()
                worker.removeCallbacks(engineLoop)
                worker.removeCallbacks(bootstrapLoop)
                if (bootstrapped) worker.post(engineLoop) else worker.post(bootstrapLoop)
                updateNotification(if (bootstrapped) "Runtime active" else "Runtime starting")
            }
            ACTION_STOP -> {
                stopped = true
                paused = true
                getSharedPreferences(RUNTIME_PREFS, MODE_PRIVATE).edit().putBoolean(KEY_PAUSED, true).apply()
                worker.removeCallbacksAndMessages(null)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        stopped = true
        persistRuntimeSnapshot("Runtime stopped")
        if (::worker.isInitialized) worker.removeCallbacksAndMessages(null)
        if (::workerThread.isInitialized) workerThread.quitSafely()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * Advances Capri's persisted synthetic body state on the runtime worker.
     * This runs only while the user-started runtime is active; pausing/stopping
     * the runtime also pauses this clock. Chat can still advance the same state.
     */
    private fun advanceEmbodiedExperience() {
        val preferences = getSharedPreferences(EMBODIED_PREFS, MODE_PRIVATE)
        val saved = preferences.getString(KEY_EMBODIED_STATE, null)
        val restored = saved?.let(CapriEmbodiedExperienceCodec::decode)
            ?: CapriEmbodiedExperienceState()
        val engine = CapriEmbodiedExperience(restored)
        val advanced = engine.advance(System.currentTimeMillis())
        preferences.edit()
            .putString(KEY_EMBODIED_STATE, CapriEmbodiedExperienceCodec.encode(advanced))
            .apply()
    }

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
        persistRuntimeSnapshot(status)
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(status))
    }

    private fun persistRuntimeSnapshot(status: String) {
        getSharedPreferences(RUNTIME_PREFS, MODE_PRIVATE).edit()
            .putBoolean(KEY_ACTIVE, !stopped)
            .putBoolean(KEY_PAUSED, paused)
            .putBoolean(KEY_BOOTSTRAPPED, bootstrapped)
            .putString(KEY_STATUS, status)
            .putLong(KEY_UPDATED_AT, System.currentTimeMillis())
            .apply()
    }

    companion object {
        const val ACTION_PAUSE = "dev.capri.companion.runtime.PAUSE"
        const val ACTION_RESUME = "dev.capri.companion.runtime.RESUME"
        const val ACTION_STOP = "dev.capri.companion.runtime.STOP"
        private const val RUNTIME_PREFS = "capri_runtime_state"
        private const val EMBODIED_PREFS = "capri_local_memory"
        private const val KEY_EMBODIED_STATE = "capri_embodied_experience_state_v1"
        private const val KEY_PAUSED = "runtime_paused"
        const val KEY_ACTIVE = "runtime_active"
        const val KEY_BOOTSTRAPPED = "runtime_bootstrapped"
        const val KEY_STATUS = "runtime_status"
        const val KEY_UPDATED_AT = "runtime_updated_at"
        private const val CHANNEL_ID = "capri_runtime"
        private const val NOTIFICATION_ID = 6201
        private const val ENGINE_INTERVAL_MS = 5_000L
        private const val HEARTBEAT_INTERVAL_MS = 10_000L
        private const val MAX_BOOTSTRAP_ATTEMPTS = 6
        private const val MAX_BOOTSTRAP_DELAY_MS = 60_000L
        private const val BOOTSTRAP_TASK_ID = "runtime-self-check-v1"
    }
}