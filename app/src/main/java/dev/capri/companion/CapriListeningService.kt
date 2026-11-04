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
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ACTIVE, false).apply()
            mainHandler.removeCallbacksAndMessages(null)
            stopListening()
            stopForeground(STOP_FOREGROUND_REMOVE)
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
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ACTIVE, true).apply()
        startRecognition()
        return START_NOT_STICKY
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
                override fun onReadyForSpeech(params: android.os.Bundle?) { listening = true; retryDelayMs = 1000L }
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() { listening = false }
                override fun onError(error: Int) {
                    listening = false
                    if (recognizer === engine) {
                        engine.destroy()
                        recognizer = null
                        if (error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                            val delay = retryDelayMs
                            retryDelayMs = (retryDelayMs * 2).coerceAtMost(30000L)
                            scheduleRecognitionRestart(delay)
                        } else {
                            stopping = true
                            mainHandler.removeCallbacksAndMessages(null)
                            stopSelf()
                        }
                    }
                }
                override fun onResults(results: android.os.Bundle?) {
                    listening = false
                    retryDelayMs = 1000L
                    val phrase = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.trim().orEmpty()
                    // Treat the spoken name as an explicit conversational trigger.
                    // Android's speech provider still performs recognition; this is not
                    // a private/offline acoustic wake-word engine.
                    val wakePattern = Regex("""^\s*capri[,.!?;:]?\s*(.*)$""", RegexOption.IGNORE_CASE)
                    val wakeMatch = wakePattern.matchEntire(phrase)
                    val command = wakeMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
                    if (wakeMatch != null) {
                        // Persist a short-lived, app-private handoff so a phrase is
                        // not lost when MainActivity is paused or recreated.
                        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                            .putString(KEY_PENDING_TRANSCRIPT, command)
                            .putLong(KEY_PENDING_TRANSCRIPT_AT, System.currentTimeMillis())
                            .apply()
                        sendBroadcast(
                            Intent(ACTION_TRANSCRIPT).setPackage(packageName)
                                .putExtra(EXTRA_TRANSCRIPT, command)
                                .putExtra(EXTRA_WAKE_DETECTED, true)
                        )
                    }
                    if (recognizer === engine) {
                        engine.destroy()
                        recognizer = null
                        scheduleRecognitionRestart(300L)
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
            }
            try {
                engine.startListening(request)
            } catch (_: SecurityException) {
                stopping = true
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ACTIVE, false).apply()
                engine.destroy()
                recognizer = null
                stopSelf()
            } catch (_: RuntimeException) {
                engine.destroy()
                recognizer = null
                val delay = retryDelayMs
                retryDelayMs = (retryDelayMs * 2).coerceAtMost(30000L)
                scheduleRecognitionRestart(delay)
            }
        }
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
                    description = "Visible status and stop control for Capri's microphone session."
                }
            )
        }
    }

    private fun notification(): Notification {
        val stopIntent = PendingIntent.getService(
            this, 1, Intent(this, CapriListeningService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openIntent = PendingIntent.getActivity(
            this, 2, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder.setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Capri is listening")
            .setContentText("Tap to review a wake-phrase request. Stop ends microphone access.")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Stop listening", stopIntent).build())
            .build()
    }

    override fun onDestroy() {
        stopping = true
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ACTIVE, false).apply()
        mainHandler.removeCallbacksAndMessages(null)
        stopListening()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "dev.capri.companion.STOP_LISTENING"
        const val ACTION_TRANSCRIPT = "dev.capri.companion.LISTENING_TRANSCRIPT"
        const val EXTRA_TRANSCRIPT = "transcript"
        const val EXTRA_WAKE_DETECTED = "wake_detected"
        const val PREFS = "capri_listening_state"
        const val KEY_ACTIVE = "ambient_listening_active"
        const val KEY_PENDING_TRANSCRIPT = "pending_wake_transcript"
        const val KEY_PENDING_TRANSCRIPT_AT = "pending_wake_transcript_at"
        private const val CHANNEL_ID = "capri_listening"
        private const val NOTIFICATION_ID = 621
    }
}
