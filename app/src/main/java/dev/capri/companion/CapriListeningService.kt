package dev.capri.companion

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * User-started, visible microphone session. No audio is written to disk by Capri.
 * Android's selected speech-recognition provider may process audio according to its
 * own privacy policy; this service does not claim offline recognition.
 */
class CapriListeningService : Service() {
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    @Volatile private var stopping = false
    private var retryDelayMs = 1000L
    @Volatile private var awaitingWakeCommand = false
    private var wakeWindowTimeout: Runnable? = null
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    private fun scheduleRecognitionRestart(delayMs: Long) {
        if (stopping) return
        mainHandler.postDelayed({
            if (!stopping && recognizer == null) startRecognition()
        }, delayMs)
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopping = true
            setListeningActive(false)
            mainHandler.removeCallbacksAndMessages(null)
            stopListening()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val runtimeOn = getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE)
            .getBoolean(CapriRuntimeService.KEY_DESIRED_ON, false)
        if (!runtimeOn) {
            stopping = true
            stopSelf()
            return START_NOT_STICKY
        }
        stopping = false
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            stopping = true
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID, notification())
        startRecognition()
        return START_STICKY
    }

    private fun startRecognition() {
        // onReadyForSpeech may arrive asynchronously. Guard the recognizer object
        // too, otherwise a repeated start command can create a second engine while
        // the first engine is still initializing.
        if (listening || recognizer != null) return
        if (stopping) return
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            stopping = true
            stopSelf()
            return
        }
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).also { engine ->
            engine.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: android.os.Bundle?) {
                    listening = true
                    retryDelayMs = 1000L
                    setListeningActive(true)
                }
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() { listening = false }
                override fun onError(error: Int) {
                    listening = false
                    if (recognizer === engine) {
                        engine.destroy()
                        recognizer = null
                        when (error) {
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                            SpeechRecognizer.ERROR_NO_MATCH -> {
                                // Silence/no-match is normal during wake-word standby. Keep
                                // the listening state and restart promptly instead of backing
                                // off to 30 seconds and leaving long wake-word blind spots.
                                retryDelayMs = 1000L
                                scheduleRecognitionRestart(250L)
                            }
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                                setListeningActive(false)
                                stopping = true
                                mainHandler.removeCallbacksAndMessages(null)
                                stopSelf()
                            }
                            else -> {
                                setListeningActive(false)
                                val delay = retryDelayMs
                                retryDelayMs = (retryDelayMs * 2).coerceAtMost(30000L)
                                scheduleRecognitionRestart(delay)
                            }
                        }
                    }
                }
                override fun onResults(results: android.os.Bundle?) {
                    listening = false
                    retryDelayMs = 1000L
                    val phrase = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.trim().orEmpty()
                    val ignoreWakeUntil = getSharedPreferences(PREFS, MODE_PRIVATE)
                        .getLong(KEY_IGNORE_WAKE_UNTIL, 0L)
                    if (System.currentTimeMillis() < ignoreWakeUntil) {
                        if (recognizer === engine) {
                            engine.destroy()
                            recognizer = null
                            scheduleRecognitionRestart(250L)
                        }
                        return
                    }
                    val wakePattern = Regex("""^capri[,.!?;:]?\s*(.*)$""", RegexOption.IGNORE_CASE)
                    val wakeMatch = wakePattern.matchEntire(phrase)
                    val command = when {
                        awaitingWakeCommand && phrase.isNotBlank() -> phrase
                        wakeMatch != null && wakeMatch.groupValues.getOrNull(1).orEmpty().isNotBlank() -> wakeMatch.groupValues[1].trim()
                        else -> ""
                    }
                    if (command.isNotBlank()) {
                        awaitingWakeCommand = false
                        wakeWindowTimeout?.let(mainHandler::removeCallbacks)
                        wakeWindowTimeout = null
                        val capturedAt = System.currentTimeMillis()
                        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                            .putString(KEY_PENDING_TRANSCRIPT, command)
                            .putLong(KEY_PENDING_TRANSCRIPT_AT, capturedAt)
                            .apply()
                        sendBroadcast(Intent(ACTION_TRANSCRIPT).setPackage(packageName)
                            .putExtra(EXTRA_TRANSCRIPT, command)
                            .putExtra(EXTRA_WAKE_DETECTED, true)
                            .putExtra(EXTRA_CAPTURED_AT, capturedAt))
                    } else if (wakeMatch != null && !awaitingWakeCommand) {
                        // The wake word alone starts a five-second command window.
                        awaitingWakeCommand = true
                        wakeWindowTimeout?.let(mainHandler::removeCallbacks)
                        wakeWindowTimeout = Runnable { awaitingWakeCommand = false; wakeWindowTimeout = null }
                        mainHandler.postDelayed(wakeWindowTimeout!!, 5000L)
                    }
                    if (recognizer === engine) {
                        engine.destroy()
                        recognizer = null
                        scheduleRecognitionRestart(250L)
                    }
                }
                override fun onPartialResults(partialResults: android.os.Bundle?) = Unit
                override fun onEvent(eventType: Int, params: android.os.Bundle?) = Unit
            })
            val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1000L)
            }
            try {
                engine.startListening(request)
            } catch (_: SecurityException) {
                stopping = true
                setListeningActive(false)
                engine.destroy()
                recognizer = null
                stopSelf()
            } catch (_: RuntimeException) {
                setListeningActive(false)
                engine.destroy()
                recognizer = null
                val delay = retryDelayMs
                retryDelayMs = (retryDelayMs * 2).coerceAtMost(30000L)
                scheduleRecognitionRestart(delay)
            }
        }
    }

    private fun setListeningActive(active: Boolean) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ACTIVE, active).apply()
        sendBroadcast(Intent(CapriRuntimeService.ACTION_LISTENING_STATE_CHANGED).setPackage(packageName))
    }

    private fun stopListening() {
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
        listening = false
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Capri listening", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Visible status for Capri microphone; use master power control to stop."
                }
            )
        }
    }

    private fun notification(): Notification {
        val powerOff = PendingIntent.getService(
            this, 6213, Intent(this, CapriRuntimeService::class.java)
                .setAction(CapriRuntimeService.ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder.setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Capri microphone active")
            .setContentText("Using Android speech recognition; its provider may process audio. Power Off Capri to stop.")
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Power Off Capri", powerOff).build())
            .build()
    }

    override fun onDestroy() {
        stopping = true
        setListeningActive(false)
        mainHandler.removeCallbacksAndMessages(null)
        awaitingWakeCommand = false
        wakeWindowTimeout = null
        stopListening()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "dev.capri.companion.START_LISTENING"
        const val ACTION_STOP = "dev.capri.companion.STOP_LISTENING"
        const val ACTION_TRANSCRIPT = "dev.capri.companion.LISTENING_TRANSCRIPT"
        const val EXTRA_TRANSCRIPT = "transcript"
        const val EXTRA_WAKE_DETECTED = "wake_detected"
        const val EXTRA_CAPTURED_AT = "captured_at"
        const val PREFS = "capri_listening_state"
        const val KEY_ACTIVE = "ambient_listening_active"
        const val KEY_PENDING_TRANSCRIPT = "pending_wake_transcript"
        const val KEY_PENDING_TRANSCRIPT_AT = "pending_wake_transcript_at"
        const val KEY_IGNORE_WAKE_UNTIL = "ignore_wake_until"
        private const val CHANNEL_ID = "capri_listening"
        private const val NOTIFICATION_ID = 621
    }
}
