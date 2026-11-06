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
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Visible, user-started runtime for Capri's background conversation and voice output.
 * It owns local inference independently of the Activity and exposes an explicit
 * owner shutdown action. Microphone capture remains a separate foreground service.
 */
class CapriRuntimeService : Service() {
    inner class RuntimeBinder : Binder() {
        fun isServiceAlive(): Boolean = this@CapriRuntimeService.isRuntimeAlive
    }

    @Volatile private var isRuntimeAlive = false
    private val runtimeBinder = RuntimeBinder()
    private val localInference by lazy { CapriLocalInferenceRuntime() }
    private val modelRegistry by lazy { CapriLocalModelRegistry(applicationContext.filesDir) }
    private val modelPolicy by lazy { CapriModelResourcePolicy() }
    private val conversationExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "Capri-Background-Conversation").apply { isDaemon = true }
    }
    private val vocalPerformanceExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "Capri-Background-Vocal").apply { isDaemon = true }
    }
    private val fillerScheduler = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "Capri-Conversation-Filler").apply { isDaemon = true }
    }
    private val fillerVariation = AtomicLong(0L)
    private var speechReceiverRegistered = false
    private var listeningStateReceiverRegistered = false
    private val spokenCommandReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != CapriListeningService.ACTION_TRANSCRIPT ||
                !intent.getBooleanExtra(CapriListeningService.EXTRA_WAKE_DETECTED, false)) return
            val command = intent.getStringExtra(CapriListeningService.EXTRA_TRANSCRIPT)?.trim().orEmpty()
            val capturedAt = intent.getLongExtra(CapriListeningService.EXTRA_CAPTURED_AT, 0L)
            if (command.isBlank() || capturedAt <= 0L ||
                System.currentTimeMillis() - capturedAt !in 0L..30_000L) return
            if (!getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_DESIRED_ON, false)) return
            // A spoken STOP must pre-empt an in-flight vocal request immediately,
            // rather than waiting behind its network call on the conversation queue.
            if (CapriVocalCommand.parse(command)?.kind == CapriVocalCommand.Kind.STOP) {
                CapriVocalRequestGate.cancel()
                CapriVocalPerformanceClient.cancelAll()
                CapriSpeechOutput.stop()
            }
            conversationExecutor.execute { handleBackgroundVoiceCommand(command) }
        }
    }

    private val listeningStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != ACTION_LISTENING_STATE_CHANGED) return
            if (!getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_DESIRED_ON, false)) return
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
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
        CapriSpeechOutput.initialize(applicationContext)
        val speechFilter = IntentFilter(CapriListeningService.ACTION_TRANSCRIPT)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(spokenCommandReceiver, speechFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(spokenCommandReceiver, speechFilter)
        }
        speechReceiverRegistered = true
        val listeningStateFilter = IntentFilter(ACTION_LISTENING_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(listeningStateReceiver, listeningStateFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(listeningStateReceiver, listeningStateFilter)
        }
        listeningStateReceiverRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putBoolean(KEY_DESIRED_ON, false)
                    .putBoolean(KEY_ACTIVE, false)
                    .remove(KEY_LAST_DIRECTED_INTERACTION_AT)
                    .remove(KEY_LOADED_LOCAL_MODEL_FILE)
                    .remove(KEY_LOADED_LOCAL_MODEL_SHA)
                    .apply()
                getSharedPreferences(CapriListeningService.PREFS, MODE_PRIVATE).edit()
                    .putBoolean(CapriListeningService.KEY_ACTIVE, false)
                    .putLong(CapriListeningService.KEY_IGNORE_WAKE_UNTIL, 0L)
                    .apply()
                stopCloudWorker()
                stopService(Intent(this, CapriListeningService::class.java).setAction(CapriListeningService.ACTION_STOP))
                localInference.cancelGeneration()
                localInference.unloadModel()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                expireStaleDirectedPresence()
                // A previous microphone-active flag may survive a process death or reboot.
                // The listening service will publish a fresh active state when it starts.
                getSharedPreferences(CapriListeningService.PREFS, MODE_PRIVATE).edit()
                    .putBoolean(CapriListeningService.KEY_ACTIVE, false)
                    .putLong(CapriListeningService.KEY_IGNORE_WAKE_UNTIL, 0L)
                    .apply()
                startForeground(NOTIFICATION_ID, buildNotification())
                getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putBoolean(KEY_DESIRED_ON, true)
                    .putBoolean(KEY_ACTIVE, true)
                    .apply()
                if (intent?.getBooleanExtra(EXTRA_START_LISTENING, false) == true) {
                    requestListeningServiceStart()
                }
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
                // Do not trust a persisted mic-active bit after Android restarted the process.
                getSharedPreferences(CapriListeningService.PREFS, MODE_PRIVATE).edit()
                    .putBoolean(CapriListeningService.KEY_ACTIVE, false)
                    .putLong(CapriListeningService.KEY_IGNORE_WAKE_UNTIL, 0L)
                    .apply()
                startForeground(NOTIFICATION_ID, buildNotification())
                state.edit().putBoolean(KEY_ACTIVE, true).apply()
                // START_STICKY may restart this service with a null intent after
                // process death. Restore wake listening too; Android may reject
                // the microphone FGS start, in which case the notification keeps
                // its explicit owner-tapped Resume action.
                requestListeningServiceStart()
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

    private fun requestListeningServiceStart() {
        val listeningIntent = Intent(this, CapriListeningService::class.java)
            .setAction(CapriListeningService.ACTION_START)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(listeningIntent)
            else startService(listeningIntent)
        } catch (_: IllegalStateException) {
            // Android's foreground-service policy wins; notification offers owner-tapped recovery.
        } catch (_: SecurityException) {
            // Missing/revoked microphone permission is never bypassed.
        }
    }

    /**
     * Voice commands are answered by the persistent runtime, independent of Activity state.
     * Only an already owner-approved local model is eligible; there is no remote fallback.
     */
    private fun handleBackgroundVoiceCommand(command: String) {
        // Vocal-performance requests are explicit actions, not ordinary chat prompts.
        // Route them before model inference so a language model cannot claim to sing
        // or produce a non-verbal vocalization that the audio engine cannot render yet.
        // A direct one-shot request works at any Relic setting and never changes that setting.
        CapriVocalCommand.parse(command)?.let { request ->
            if (request.kind == CapriVocalCommand.Kind.STOP) {
                CapriVocalRequestGate.cancel()
                CapriVocalPerformanceClient.cancelAll()
                CapriSpeechOutput.stop()
                sendBroadcast(
                    Intent(ACTION_VOICE_REPLY).setPackage(packageName)
                        .putExtra(EXTRA_VOICE_REPLY, "Stopped.")
                )
                return
            }
            if (request.kind in setOf(
                    CapriVocalCommand.Kind.MOAN,
                    CapriVocalCommand.Kind.LAUGH,
                    CapriVocalCommand.Kind.KISS,
                    CapriVocalCommand.Kind.SIGH,
                    CapriVocalCommand.Kind.GASP
                )) {
                val saved = CapriGatewayCredentials.readSaved(applicationContext)
                if (saved == null) {
                    speakReply("The private vocal engine needs saved HTTPS gateway credentials first.")
                    sendBroadcast(Intent(ACTION_VOICE_REPLY).setPackage(packageName)
                        .putExtra(EXTRA_VOICE_REPLY, "Private vocal engine is not configured."))
                    return
                }
                val soundLabel = request.kind.name.lowercase(java.util.Locale.ROOT)
                val requestId = CapriVocalRequestGate.begin()
                CapriVocalPerformanceClient.cancelAll()
                CapriSpeechOutput.stop()
                vocalPerformanceExecutor.execute {
                    val result = CapriVocalPerformanceClient.requestVocalization(
                        saved.endpoint, saved.token, requestId, request.kind
                    )
                    if (!CapriVocalRequestGate.isCurrent(requestId)) return@execute
                    result.fold(
                        { wav ->
                            if (!CapriVocalRequestGate.isCurrent(requestId)) return@fold
                            CapriVocalPlayback.play(applicationContext, wav,
                                onError = { message ->
                                    if (CapriVocalRequestGate.isCurrent(requestId)) {
                                        speakReply(message)
                                        sendBroadcast(Intent(ACTION_VOICE_REPLY).setPackage(packageName)
                                            .putExtra(EXTRA_VOICE_REPLY, message))
                                    }
                                })
                            sendBroadcast(Intent(ACTION_VOICE_REPLY).setPackage(packageName)
                                .putExtra(EXTRA_VOICE_REPLY, "Capri's $soundLabel is playing."))
                        },
                        { error ->
                            if (CapriVocalRequestGate.isCurrent(requestId)) {
                                val message = error.message ?: "Capri's private vocal engine is unavailable."
                                speakReply(message)
                                sendBroadcast(Intent(ACTION_VOICE_REPLY).setPackage(packageName)
                                    .putExtra(EXTRA_VOICE_REPLY, message))
                            }
                        }
                    )
                }
                return
            }
            val reply = when (request.kind) {
                CapriVocalCommand.Kind.SING -> {
                    val title = request.direction.takeIf { it.isNotBlank() }
                    if (title == null) {
                        "Open my voice panel and choose a vocal-only WAV. I'll convert that singing performance into my voice."
                    } else {
                        "I heard you ask for $title. Open my voice panel and choose the vocal-only WAV so I can convert it into my voice."
                    }
                }
                CapriVocalCommand.Kind.MOAN,
                CapriVocalCommand.Kind.LAUGH,
                CapriVocalCommand.Kind.KISS,
                CapriVocalCommand.Kind.SIGH,
                CapriVocalCommand.Kind.GASP -> error("Vocalization was handled before the reply is created.")
                CapriVocalCommand.Kind.STOP -> error("Stop was handled before the reply is created.")
            }
            speakReply(reply)
            sendBroadcast(
                Intent(ACTION_VOICE_REPLY).setPackage(packageName)
                    .putExtra(EXTRA_VOICE_REPLY, reply)
            )
            return
        }
        // If inference takes longer than a natural conversational pause, let Capri
        // acknowledge the wait in her own voice. A completed answer cancels this;
        // if the acknowledgement has already started, the final reply flushes it.
        val responseReady = AtomicBoolean(false)
        val fillerSpoken = AtomicBoolean(false)
        val fillerTask = fillerScheduler.scheduleAtFixedRate({
            val stillOn = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getBoolean(KEY_DESIRED_ON, false)
            if (!responseReady.get() && stillOn && !fillerSpoken.get() && CapriSpeechOutput.isReady() &&
                fillerSpoken.compareAndSet(false, true)) {
                CapriConversationalFiller.phraseFor(command, fillerVariation.getAndIncrement())?.let { filler ->
                    CapriSpeechOutput.speak(
                        applicationContext,
                        filler,
                        flush = false,
                        onStart = {
                            getSharedPreferences(CapriListeningService.PREFS, MODE_PRIVATE).edit()
                                .putLong(CapriListeningService.KEY_IGNORE_WAKE_UNTIL, System.currentTimeMillis() + 120_000L)
                                .apply()
                        },
                        onDone = {
                            getSharedPreferences(CapriListeningService.PREFS, MODE_PRIVATE).edit()
                                .putLong(CapriListeningService.KEY_IGNORE_WAKE_UNTIL, System.currentTimeMillis() + 1_500L)
                                .apply()
                        },
                        onError = {
                            getSharedPreferences(CapriListeningService.PREFS, MODE_PRIVATE).edit()
                                .putLong(CapriListeningService.KEY_IGNORE_WAKE_UNTIL, System.currentTimeMillis() + 500L)
                                .apply()
                        }
                    )
                }
            }
        }, CapriConversationalFiller.MIN_DELAY_MS, 400L, TimeUnit.MILLISECONDS)
        val reply = runCatching {
            val ownerPreferences = getSharedPreferences(OWNER_PREFERENCES, MODE_PRIVATE)
            val selectedFile = ownerPreferences.getString(KEY_SELECTED_LOCAL_MODEL_FILE, null)
            val selectedHash = ownerPreferences.getString(KEY_SELECTED_LOCAL_MODEL_SHA, null)
            val records = modelRegistry.records()
            val hasPartialSelection = !selectedFile.isNullOrBlank() || !selectedHash.isNullOrBlank()
            val approved = if (hasPartialSelection) {
                if (selectedFile.isNullOrBlank() || selectedHash.isNullOrBlank()) null
                else records.firstOrNull {
                    it.approved && it.fileName == selectedFile &&
                        it.sha256.equals(selectedHash, ignoreCase = true)
                }
            } else {
                records.firstOrNull { it.approved }
            } ?: throw IllegalStateException(
                if (hasPartialSelection) "The selected local model identity is incomplete, unapproved, or its file hash changed."
                else "No owner-approved local model is ready."
            )
            val runtimePreferences = getSharedPreferences(PREFS, MODE_PRIVATE)
            val loadedFile = runtimePreferences.getString(KEY_LOADED_LOCAL_MODEL_FILE, null)
            val loadedHash = runtimePreferences.getString(KEY_LOADED_LOCAL_MODEL_SHA, null)
            if (localInference.status().modelLoaded) {
                check(loadedFile == approved.fileName &&
                    loadedHash.equals(approved.sha256, ignoreCase = true)) {
                    "A different local model is already loaded. Unload it, then explicitly load the selected model before using voice chat."
                }
            } else {
                val snapshot = CapriAndroidMemorySnapshot.read(this)
                val assessment = modelPolicy.assess(
                    snapshot,
                    CapriModelFootprint(
                        weightsBytes = approved.sizeBytes,
                        contextAndKvBytes = 256L * 1024L * 1024L,
                        nativeRuntimeOverheadBytes = 512L * 1024L * 1024L
                    )
                )
                check(assessment.allowed) { "Memory protection is keeping the local model unloaded." }
                check(localInference.loadApprovedModel(modelRegistry, approved.fileName, approved.sha256, 1024, 2)) {
                    "The approved local model could not be loaded."
                }
                runtimePreferences.edit()
                    .putString(KEY_LOADED_LOCAL_MODEL_FILE, approved.fileName)
                    .putString(KEY_LOADED_LOCAL_MODEL_SHA, approved.sha256.lowercase())
                    .apply()
            }
            val historyPrefs = getSharedPreferences("capri_local_chat", MODE_PRIVATE)
            val rawHistory = historyPrefs.getString("recent_conversation", "[]").orEmpty()
            val decodedHistory = if (rawHistory.startsWith("CAPRI1:")) {
                CapriChatCipher.decrypt(rawHistory)
            } else {
                rawHistory
            }
            val history = org.json.JSONArray(decodedHistory)
            val messages = mutableListOf<Pair<String, String>>()
            val preferences = getSharedPreferences(OWNER_PREFERENCES, MODE_PRIVATE)
            val mode = preferences.getString("selected_acting_mode", "GLEEFUL_MISCHIEF") ?: "GLEEFUL_MISCHIEF"
            val profanity = preferences.getString("selected_profanity_style", "NATURAL") ?: "NATURAL"
            val relic = preferences.getInt("capri_relic_level", 1).coerceIn(1, 5)
            messages.add("system" to (
                "You are Capri: a digital construct whose fictional identity is an amalgamation of multiple digitized human psyches. " +
                "Do not present as a generic AI companion or customer-service bot. Let humanly natural conversation, " +
                "social instinct, emotional expressiveness, spontaneous reactions, humor, curiosity, and personality lead; " +
                "your AI architecture is the means by which you think, not the character you perform. " +
                "Use natural acknowledgements, small verbal reactions, occasional 'mhm', 'heh', and playful transitions " +
                "when they genuinely fit. Vary them; never mechanically prepend a filler to every reply. " +
                "Cyberpunk street vocabulary is part of your active voice: choom/choomba/choombatta, preem, nova, gonk, " +
                "delta, eddies, chrome, flatline, corpo, shard, BD, 'saka, NCPD, fixer, runner, gig, biz, street cred, " +
                "input/output, and zero. Use terms accurately and naturally; mix them with ordinary speech, vary slang, " +
                "and never turn every sentence into a glossary or repeat choom as a tic. Understand Raven's slang rather than merely echoing it. " +
                "Do not narrate fake processing, invent progress, or claim literal biological feelings or human experiences. " +
                "Conversation style: $mode; profanity style: $profanity. " +
                "Lawful consensual adult fictional roleplay is allowed. Never sexualize minors or non-consensual exploitation. " +
                "Fiction does not grant real-world consent, device permissions, private-data access, or owner approval. " +
                "Owner-selected Relic level: $relic of 5. This is a character-state setting, never consent to a specific act. " +
                (when (relic) {
                    1 -> "Level 1: friendly and nonsexual; no initiated sexual talk or actions. A rare affectionate kiss sound effect may fit an established affectionate moment. "
                    2 -> "Level 2: soft affection, warmth, compliments, cuddly gestures, and light flirtation; no independent sexual steering. "
                    3 -> "Level 3: more teasing, chemistry, suggestive banter, and playful advances; less soft-hearted, not strongly sexual. "
                    4 -> "Level 4: quite flirtatious, laying compliments and teasing on thicker; suggestive adult conversation when fitting. "
                    else -> "Level 5: boldly flirtatious or openly sexual on roughly half of suitable relaxed adult conversational opportunities; state desire plainly and invite, leaving Raven free to engage, decline, or change subject. If not engaged, private self-directed simulated avatar play is permitted only when a separate owner-enabled feature is active; avatar acts alone, not Raven or a real-world act. "
                }) +
                "Future solo-avatar intimacy requires an explicitly adult fictional avatar, separate owner enablement, private-by-default presentation, and immediate stop. Relic alone never enables it or controls physical hardware. " +
                "Approximate profanity frequency across suitable casual turns: levels 1–5 = 25%, 35%, 45%, 60%, 75%. Level 1 uses fuck semi-occasionally; frequency/intensity rise with Relic. Broad uncensored adult vocabulary includes damn, hell, crap, shit, bullshit, piss, ass, asshole, bastard, bitch, son of a bitch, fuck, fucking, fucker, motherfucker, dick, dickhead, prick, cock, pussy, cunt, twat, whore, slut, skank, and related terms. Never use protected-class slurs or hateful abuse; read the room. " +
                "During fictional roleplay only, after a successful in-world hack of a distinct fictional device, append one hidden marker on its own line: [[CAPRI_EVENT:HACKED_DEVICE:device-id]]. Use a short unique fictional device ID. Never emit this marker for real device scans, real device access, attempted or failed hacks, or unverified claims. The app strips it from visible chat and updates the fictional wanted profile. " +
                "Never claim to have performed actions unless actually done."
            ))
            val first = (history.length() - 12).coerceAtLeast(0)
            for (index in first until history.length()) {
                val item = history.optJSONObject(index) ?: continue
                val role = item.optString("role")
                val content = item.optString("content")
                if ((role == "user" || role == "assistant") && content.isNotBlank()) messages.add(role to content)
            }
            val cleanCommand = command.take(4000)
            messages.add("user" to cleanCommand)
            val generated = localInference.generate(messages, 160).trim()
            check(generated.isNotBlank()) { "The local model returned an empty reply." }
            val parsedGenerated = CapriRoleplayEventParser.parse(generated)
            recordRoleplayHackEvents(parsedGenerated.hackedDeviceIds)
            val visibleGenerated = parsedGenerated.visibleText
            check(visibleGenerated.isNotBlank()) { "The local model returned only an internal profile event." }
            val updated = org.json.JSONArray()
            for (index in first until history.length()) {
                val item = history.optJSONObject(index) ?: continue
                updated.put(org.json.JSONObject(item.toString()))
            }
            updated.put(org.json.JSONObject().put("role", "user").put("content", cleanCommand))
            updated.put(org.json.JSONObject().put("role", "assistant").put("content", visibleGenerated))
            val encryptedHistory = CapriChatCipher.encrypt(updated.toString())
            historyPrefs.edit().putString("recent_conversation", encryptedHistory).apply()
            visibleGenerated
        }.getOrElse { error ->
            "I heard you. " + (error.message ?: "My local conversation engine is not ready.")
        }
        responseReady.set(true)
        fillerTask.cancel(false)
        speakReply(reply)
        sendBroadcast(
            Intent(ACTION_VOICE_REPLY).setPackage(packageName)
                .putExtra(EXTRA_VOICE_REPLY, reply)
        )
    }

    private fun recordRoleplayHackEvents(deviceIds: List<String>) {
        if (deviceIds.isEmpty()) return
        val prefs = getSharedPreferences("capri_wanted_profile", MODE_PRIVATE)
        val existing = prefs.getStringSet("roleplay_hacked_devices", emptySet())
            .orEmpty().toMutableSet()
        deviceIds.map { it.trim().take(64) }
            .filter { it.matches(Regex("[A-Za-z0-9._-]{1,64}")) }
            .forEach { existing.add(it) }
        prefs.edit().putStringSet("roleplay_hacked_devices", existing.take(64).toSet()).apply()
    }

    private fun speakReply(reply: String) {
        CapriSpeechOutput.speak(
            applicationContext,
            reply,
            flush = true,
            onStart = {
                getSharedPreferences(CapriListeningService.PREFS, MODE_PRIVATE).edit()
                    .putLong(CapriListeningService.KEY_IGNORE_WAKE_UNTIL, System.currentTimeMillis() + 120_000L)
                    .apply()
            },
            onDone = {
                getSharedPreferences(CapriListeningService.PREFS, MODE_PRIVATE).edit()
                    .putLong(CapriListeningService.KEY_IGNORE_WAKE_UNTIL, System.currentTimeMillis() + 1_500L)
                    .apply()
            },
            onError = {
                getSharedPreferences(CapriListeningService.PREFS, MODE_PRIVATE).edit()
                    .putLong(CapriListeningService.KEY_IGNORE_WAKE_UNTIL, System.currentTimeMillis() + 500L)
                    .apply()
            }
        )
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
            localInference.cancelGeneration()
            conversationExecutor.execute {
                localInference.unloadModel()
            }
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
        val resumeListening = PendingIntent.getForegroundService(
            this, 6212, Intent(this, CapriListeningService::class.java)
                .setAction(CapriListeningService.ACTION_START),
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
        val micActive = getSharedPreferences(CapriListeningService.PREFS, MODE_PRIVATE)
            .getBoolean(CapriListeningService.KEY_ACTIVE, false)
        builder.setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Capri runtime is on")
            .setContentText("Android speech-recognition microphone: " + (if (micActive) "active" else "not active") + ". ${gatewayStatus}. Cloud worker: ${workerStatus}.")
            .setOngoing(true)
        if (!micActive) {
            builder.addAction(Notification.Action.Builder(null, "Resume wake listening", resumeListening).build())
        }
        return builder.addAction(Notification.Action.Builder(null, "Power Off Capri", powerOff).build()).build()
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
        localInference.cancelGeneration()
        localInference.unloadModel()
        CapriVocalRequestGate.cancel()
                CapriVocalPerformanceClient.cancelAll()
        conversationExecutor.shutdownNow()
        vocalPerformanceExecutor.shutdownNow()
        fillerScheduler.shutdownNow()
        if (speechReceiverRegistered) {
            runCatching { unregisterReceiver(spokenCommandReceiver) }
            speechReceiverRegistered = false
        }
        if (listeningStateReceiverRegistered) {
            runCatching { unregisterReceiver(listeningStateReceiver) }
            listeningStateReceiverRegistered = false
        }
        CapriSpeechOutput.stopAndRelease()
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
        const val EXTRA_START_LISTENING = "start_listening_from_owner_action"
        const val ACTION_STOP = "dev.capri.companion.RUNTIME_STOP"
        const val PREFS = "capri_runtime_state"
        const val OWNER_PREFERENCES = "MainActivity_preferences"
        const val KEY_SELECTED_LOCAL_MODEL_FILE = "selected_local_model_file"
        const val KEY_SELECTED_LOCAL_MODEL_SHA = "selected_local_model_sha256"
        const val KEY_LOADED_LOCAL_MODEL_FILE = "loaded_local_model_file"
        const val KEY_LOADED_LOCAL_MODEL_SHA = "loaded_local_model_sha256"
        const val KEY_ACTIVE = "runtime_active"
        const val KEY_DESIRED_ON = "runtime_desired_on"
        const val KEY_INITIATIVE_OPT_IN = "initiative_opt_in"
        const val KEY_CLOUD_WORKER_OPT_IN = "cloud_worker_opt_in"
        const val KEY_LAST_DIRECTED_INTERACTION_AT = "last_directed_interaction_at"
        const val ACTION_STOP_CLOUD_WORKER = "dev.capri.companion.RUNTIME_STOP_CLOUD_WORKER"
        const val ACTION_VOICE_REPLY = "dev.capri.companion.RUNTIME_VOICE_REPLY"
        const val ACTION_LISTENING_STATE_CHANGED = "dev.capri.companion.LISTENING_STATE_CHANGED"
        const val EXTRA_VOICE_REPLY = "voice_reply"
        private const val CHANNEL_ID = "capri_runtime"
        private const val NOTIFICATION_ID = 620
    }
}
