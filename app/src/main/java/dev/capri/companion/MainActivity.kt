package dev.capri.companion

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ComponentName
import android.content.ServiceConnection
import android.os.IBinder
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.app.PendingIntent
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.provider.Settings
import android.provider.OpenableColumns
import android.os.Bundle
import android.graphics.Color
import android.speech.RecognizerIntent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.net.HttpURLConnection
import java.net.URL
import java.io.ByteArrayOutputStream

class MainActivity : Activity() {
    private lateinit var homeScreen: CapriHomeScreen
    private var currentRelicLevel = 1
    @Volatile private var activityResumed = false
    private var displayProfile: CapriDisplayProfile? = null
    private var voiceReplyReceiverRegistered = false
    private lateinit var sampleText: TextView
    private lateinit var modeText: TextView
    private lateinit var speechStatus: TextView
    private lateinit var memoryInput: EditText
    private lateinit var memoryHistory: TextView
    private var speechReady = false
    private var selectedMode = ActingMode.GLEEFUL_MISCHIEF
    private var selectedProfanityStyle = ProfanityStyle.NATURAL
    private lateinit var profanityStatus: TextView
    private lateinit var gatewayUrlInput: EditText
    private lateinit var gatewayTokenInput: EditText
    private lateinit var aiHordeModelInput: EditText
    private lateinit var localModelImportStatus: TextView
    private lateinit var localModelMetadataStatus: TextView
    private lateinit var localModelNameInput: EditText
    private lateinit var localModelSourceInput: EditText
    private lateinit var localModelLicenseInput: EditText
    private lateinit var localModelLicenseUrlInput: EditText
    private lateinit var localModelReviewConsent: CheckBox
    private lateinit var localModelReviewStatus: TextView
    private var importedLocalModel: CapriGgufModelImporter.ImportResult? = null
    private val localModelRegistry by lazy { CapriLocalModelRegistry(applicationContext.filesDir) }
    private val localModelRuntime by lazy { CapriLocalInferenceRuntime() }
    private val localModelResourcePolicy by lazy { CapriModelResourcePolicy() }
    private val internalStateStore by lazy { CapriInternalStateStore(applicationContext) }
    private val modelImportExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "Capri-GGUF-import").apply { isDaemon = true } }
    private val voicePackImportExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "Capri-voice-pack-import").apply { isDaemon = true } }
    private val vocalPerformanceExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "Capri-vocal-performance").apply { isDaemon = true } }
    private val netrunnerExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "Capri-netrunner").apply { isDaemon = true } }
    @Volatile private var voicePackImportInProgress = false
    @Volatile private var voicePackTemporaryImport = false
    @Volatile private var activeDevelopmentRequestId: String? = null
    private lateinit var rememberGatewayToken: CheckBox
    private lateinit var chatInput: EditText
    private lateinit var chatHistory: TextView
    private lateinit var chatStatus: TextView
    private lateinit var remoteChatPublicConsent: CheckBox
    private lateinit var initiativeOptIn: CheckBox
    private lateinit var initiativeStatus: TextView
    private lateinit var runtimeStatusText: TextView
    private lateinit var cloudWorkerOptIn: CheckBox
    private lateinit var cloudWorkerStatus: TextView
    private var runtimeServiceBound = false
    private var runtimeServiceConfirmedAlive = false
    private val runtimeServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val local = binder as? CapriRuntimeService.RuntimeBinder
            runtimeServiceConfirmedAlive = local?.isServiceAlive() == true
            runtimeServiceBound = true
            refreshRuntimeStatus()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            runtimeServiceConfirmedAlive = false
            refreshRuntimeStatus()
        }

        override fun onBindingDied(name: ComponentName?) {
            runtimeServiceConfirmedAlive = false
            refreshRuntimeStatus()
        }

        override fun onNullBinding(name: ComponentName?) {
            runtimeServiceConfirmedAlive = false
            refreshRuntimeStatus()
        }
    }
    private val initiativeEngine = CapriInitiativeEngine()
    // Persistent initiative scheduling belongs to CapriRuntimeService, not this Activity.
    private val initiativeRequestInProgress = java.util.concurrent.atomic.AtomicBoolean(false)
    private val backgroundGoalRequestInProgress = java.util.concurrent.atomic.AtomicBoolean(false)
    private lateinit var researchInput: EditText
    private lateinit var researchResults: TextView
    private lateinit var backgroundResearchStatus: TextView
    private lateinit var researchAgendaPurpose: EditText
    private lateinit var researchAgendaIncluded: EditText
    private lateinit var researchAgendaExcluded: EditText
    private lateinit var researchAgendaStatus: TextView
    private lateinit var researchCancelTaskInput: EditText
    private val researchPlannerRequestInProgress = java.util.concurrent.atomic.AtomicBoolean(false)
    private lateinit var backgroundGoalInput: EditText
    private lateinit var backgroundGoalStatus: TextView
    private lateinit var usbStatus: TextView
    private var nsdDiscovery: CapriNsdDiscovery? = null
    private lateinit var nsdStatus: TextView
    private lateinit var nsdResults: TextView
    private lateinit var endpointAgentStatus: TextView
    private lateinit var endpointPairedDevicesStatus: TextView
    private lateinit var endpointRevokePeerInput: EditText
    private lateinit var endpointPairingPayloadInput: EditText
    private lateinit var endpointPairingStatus: TextView
    private lateinit var endpointTransportStatus: TextView
    private lateinit var endpointRemoteHostInput: EditText
    private lateinit var endpointRemotePortInput: EditText
    private lateinit var endpointRemotePeerInput: EditText
    private lateinit var endpointRemoteCapabilityInput: EditText
    private lateinit var endpointAuditStatus: TextView
    private val endpointNetworkExecutor = Executors.newSingleThreadExecutor()
    private var endpointAgentClient: CapriEndpointAgentClient? = null
    private var bleDiscovery: CapriBleDiscovery? = null
    private lateinit var bleStatus: TextView
    private lateinit var bleResults: TextView
    private lateinit var securityObservationResults: TextView
    private val securityObservations = CapriSecurityObservationStore()
    private var usbReceiverRegistered = false
    private val usbPermissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val device = if (android.os.Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
            }
            when (intent.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    if (device == null) {
                        usbStatus.text = "A USB device connected. Scan to inspect it."
                    } else {
                        recordSecurityObservation(
                            CapriObservationSource.USB, CapriObservationKind.USB_ATTACHED,
                            "${device.vendorId}:${device.productId}", "USB device attached."
                        )
                        usbStatus.text = "USB device detected (${device.vendorId}:${device.productId}). Requesting Android's permission prompt…"
                        val permissionIntent = PendingIntent.getBroadcast(
                            this@MainActivity, 4107, Intent(ACTION_USB_PERMISSION).setPackage(packageName),
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        CapriUsbInspector.requestAccess(this@MainActivity, device, permissionIntent)
                    }
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    usbStatus.text = "USB device disconnected. Capri will stop using that device; scan to refresh the inventory."
                }
                ACTION_USB_PERMISSION -> {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    if (device != null) recordSecurityObservation(
                        CapriObservationSource.USB, CapriObservationKind.USB_PERMISSION,
                        "${device.vendorId}:${device.productId}",
                        if (granted) "Android granted Capri USB access." else "Android USB access was denied.",
                        approved = granted
                    )
                    usbStatus.text = when {
                        device == null -> "USB permission response had no device details. Scan again."
                        granted -> "USB access granted for ${device.vendorId}:${device.productId}. Capri can inspect exposed interfaces; control still depends on a supported device protocol."
                        else -> "USB access was denied. No device data was opened."
                    }
                }
            }
        }
    }

    @Deprecated("Uses platform Activity results for compatibility with the current AndroidX dependency set.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQUEST_IMPORT_VOICE_PACK -> {
                if (resultCode != RESULT_OK) return
                val uri = data?.data ?: return
                runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                voicePackImportInProgress = true
                showVoicePackManagerDialog("Verifying the official 316 MB archive and importing it into private storage…")
                voicePackImportExecutor.execute {
                    val result = runCatching { CapriVoicePackImporter.import(applicationContext.contentResolver, uri, applicationContext.filesDir, applicationContext.cacheDir, voicePackTemporaryImport) }
                    voicePackImportInProgress = false
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        val message = result.fold(
                            { installed ->
                                getSharedPreferences(VOICE_PACK_PREFS, MODE_PRIVATE).edit()
                                    .putString(KEY_VOICE_PACK_SHA, installed.archiveSha256)
                                    .putBoolean(KEY_VOICE_PACK_TEMPORARY, voicePackTemporaryImport)
                                    .putLong(KEY_VOICE_PACK_BYTES, installed.extractedBytes)
                                    .putInt(KEY_VOICE_PACK_FILES, installed.extractedFiles).apply()
                                CapriSpeechOutput.initialize(applicationContext)
                                "Verified and installed " + CapriVoicePackImporter.PACK_NAME + ".\n" +
                                    "SHA-256: " + installed.archiveSha256 + "\n" +
                                    installed.extractedFiles + " files • " + installed.extractedBytes + " extracted bytes.\n" +
                                    (if (voicePackTemporaryImport) "Stored temporarily in Capri's cache. Android may clear it; import again if needed." else "Stored permanently in Capri's private app storage.") + "\nInitializing Capri's original Kokoro speaker 53…"
                            },
                            { error -> "Voice pack import failed: " + (error.message ?: error.javaClass.simpleName) }
                        )
                        showVoicePackManagerDialog(message)
                    }
                }
            }
            REQUEST_IMPORT_SINGING_SOURCE -> {
                if (resultCode != RESULT_OK) return
                val uri = data?.data ?: return
                runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                convertSingingSource(uri)
            }
            REQUEST_IMPORT_GGUF -> {
                if (resultCode != RESULT_OK) return
                val uri = data?.data ?: return
                runCatching {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                localModelImportStatus.text = "Importing selected GGUF into Capri's private storage…"
                modelImportExecutor.execute {
                    try {
                        val displayName = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                            ?: "selected-model.gguf"
                        val result = CapriGgufModelImporter.import(
                            applicationContext.contentResolver,
                            uri,
                            java.io.File(applicationContext.filesDir, "models"),
                            displayName
                        )
                        val metadata = try {
                            CapriGgufMetadataReader.read(result.file)
                        } catch (error: Exception) {
                            result.file.delete()
                            throw error
                        }
                        localModelRegistry.registerImport(result)
                        runOnUiThread {
                            importedLocalModel = result
                            saveSelectedLocalModel(result.file.name, result.sha256)
                            localModelNameInput.setText(metadata.modelName ?: result.file.name.removeSuffix(".gguf"))
                            localModelSourceInput.text.clear()
                            localModelLicenseInput.text.clear()
                            localModelLicenseUrlInput.text.clear()
                            localModelReviewConsent.isChecked = false
                            localModelImportStatus.text = "Imported " + result.file.name + " (" + result.sizeBytes +
                                " bytes). SHA-256: " + result.sha256 + ". Not loaded or approved yet."
                            localModelMetadataStatus.text = "GGUF v" + metadata.version + " • " +
                                (metadata.architecture ?: "unknown architecture") + " • " +
                                (metadata.contextLength?.let { "context " + it } ?: "context unspecified") + " • " +
                                (metadata.parameterCount?.let { it.toString() + " parameters" } ?: "parameter count unspecified") +
                                " • " + if (metadata.chatTemplatePresent) "embedded chat template present" else "NO embedded chat template — template review required"
                            localModelReviewStatus.text = "Review the exact model source and model-weight license before approving."
                            if (::homeScreen.isInitialized) refreshHomeStatus()
                        }
                    } catch (error: Exception) {
                        runOnUiThread {
                            localModelImportStatus.text = "Model import failed: " + (error.message ?: error.javaClass.simpleName)
                            if (::homeScreen.isInitialized) refreshHomeStatus()
                        }
                    }
                }
            }
            REQUEST_VOICE_INPUT -> {
                if (resultCode != RESULT_OK) return
                val transcript = data
                    ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                    ?.firstOrNull()
                    ?.trim()
                if (transcript.isNullOrBlank()) {
                    chatStatus.text = "No speech was recognized. Try again or type your message."
                    if (::homeScreen.isInitialized) homeScreen.setAvatarPresence(CapriAvatarPresence.IDLE)
                    return
                }
                chatInput.setText(transcript)
                chatInput.setSelection(chatInput.text.length)
                if (::homeScreen.isInitialized) {
                    homeScreen.setDraft(transcript)
                    homeScreen.setChatDraft(transcript)
                    homeScreen.setAvatarPresence(CapriAvatarPresence.IDLE)
                }
                chatStatus.text = "Voice captured. Review the transcript, then send it to Capri."
            }
        }
    }

    private val voiceReplyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != CapriRuntimeService.ACTION_VOICE_REPLY) return
            val reply = intent.getStringExtra(CapriRuntimeService.EXTRA_VOICE_REPLY).orEmpty()
            if (reply.isBlank() || !::homeScreen.isInitialized) return
            restoreChatHistory()
            refreshHomeStatus()
            homeScreen.setConversationText(reply)
            homeScreen.setAvatarPresence(CapriAvatarPresence.SPEAKING)
        }
    }

    private val chatMessages = mutableListOf<JSONObject>()
    @Volatile private var chatRequestInProgress = false
    @Volatile private var localGenerationInProgress = false

    private val memory by lazy { getSharedPreferences(MEMORY_PREFS, MODE_PRIVATE) }
    private val wantedProfilePrefs by lazy { getSharedPreferences("capri_wanted_profile", MODE_PRIVATE) }

    private fun recordRoleplayHackEvents(deviceIds: List<String>) {
        if (deviceIds.isEmpty()) return
        val existing = wantedProfilePrefs.getStringSet(KEY_ROLEPLAY_HACKED_DEVICES, emptySet())
            .orEmpty().toMutableSet()
        deviceIds.map { it.trim().take(64) }
            .filter { it.matches(Regex("[A-Za-z0-9._-]{1,64}")) }
            .forEach { existing.add(it) }
        wantedProfilePrefs.edit().putStringSet(
            KEY_ROLEPLAY_HACKED_DEVICES, existing.take(64).toSet()
        ).apply()
        refreshHomeStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedMode = runCatching {
            ActingMode.valueOf(getPreferences(MODE_PRIVATE).getString(KEY_MODE, null) ?: "")
        }.getOrDefault(ActingMode.GLEEFUL_MISCHIEF)
        selectedProfanityStyle = runCatching {
            ProfanityStyle.valueOf(getPreferences(MODE_PRIVATE).getString(KEY_PROFANITY, null) ?: "")
        }.getOrDefault(ProfanityStyle.NATURAL)

        val padding = (20 * resources.displayMetrics.density).toInt()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padding, padding, padding, padding)
        }
        content.addView(TextView(this).apply {
            text = "CAPRI"; textSize = 32f; letterSpacing = 0.16f
        })
        content.addView(TextView(this).apply {
            text = ""
            textSize = 16f; setPadding(0, 0, 0, 0)
        })
        modeText = TextView(this).apply { textSize = 18f }
        sampleText = TextView(this).apply {
            textSize = 20f; setPadding(0, padding, 0, padding)
        }
        speechStatus = TextView(this).apply {
            text = "Preparing your device's speech engine…"; textSize = 14f
        }
        content.addView(modeText)
        content.addView(sampleText)
        content.addView(speechStatus)
        content.addView(TextView(this).apply {
            text = "LANGUAGE STYLE"; textSize = 20f
            setPadding(0, padding, 0, padding / 2)
        })
        profanityStatus = TextView(this).apply { textSize = 14f; setPadding(0, 0, 0, padding / 2) }
        content.addView(profanityStatus)
        ProfanityStyle.entries.forEach { style ->
            content.addView(Button(this).apply {
                text = "${style.label} — ${style.description}"
                setOnClickListener { showProfanityStyle(style) }
            }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        ActingMode.entries.forEach { mode ->
            content.addView(Button(this).apply {
                text = mode.label
                setOnClickListener { showMode(mode) }
            }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        content.addView(Button(this).apply {
            text = "Speak preview"
            setOnClickListener { speakSelectedMode() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Stop speaking"
            setOnClickListener { CapriSpeechOutput.stop() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        content.addView(TextView(this).apply {
            text = "CAPRI RUNTIME"; textSize = 20f
            setPadding(0, padding, 0, padding / 2)
        })
        runtimeStatusText = TextView(this).apply { textSize = 14f }
        refreshRuntimeStatus()
        content.addView(runtimeStatusText)
        content.addView(Button(this).apply {
            text = "Power On Capri"
            setOnClickListener {
                startCapriRuntime()
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Power Off Capri"
            setOnClickListener {
                startService(Intent(this@MainActivity, CapriRuntimeService::class.java)
                    .setAction(CapriRuntimeService.ACTION_STOP))
                runtimeStatusText.text = "Capri runtime shutdown requested; remote worker stop was requested."
                refreshCloudWorkerStatus()
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        val runtimePrefs = getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE)
        cloudWorkerOptIn = CheckBox(this).apply {
            text = "Allow Capri's cloud task worker while runtime is on"
            isChecked = runtimePrefs.getBoolean(CapriRuntimeService.KEY_CLOUD_WORKER_OPT_IN, false)
            setOnCheckedChangeListener { _, checked ->
                runtimePrefs.edit().putBoolean(CapriRuntimeService.KEY_CLOUD_WORKER_OPT_IN, checked).apply()
                val runtimeOn = runtimePrefs.getBoolean(CapriRuntimeService.KEY_DESIRED_ON, false)
                if (runtimeOn) {
                    val action = if (checked) CapriRuntimeService.ACTION_START
                        else CapriRuntimeService.ACTION_STOP_CLOUD_WORKER
                    val serviceIntent = Intent(this@MainActivity, CapriRuntimeService::class.java).setAction(action)
                    runCatching {
                        if (checked && android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent)
                        else startService(serviceIntent)
                    }.onFailure {
                        cloudWorkerStatus.text = if (checked) {
                            "Android blocked the runtime start; cloud work was not activated."
                        } else {
                            "Android could not deliver the remote worker stop request; its server lease will expire."
                        }
                    }
                }
                refreshCloudWorkerStatus()
            }
        }
        content.addView(cloudWorkerOptIn)
        cloudWorkerStatus = TextView(this).apply {
            textSize = 14f
            setPadding(0, padding / 4, 0, padding / 2)
        }
        content.addView(cloudWorkerStatus)
        refreshCloudWorkerStatus()
        content.addView(Button(this).apply {
            text = "Owner approvals"
            setOnClickListener { startActivity(Intent(this@MainActivity, CapriApprovalActivity::class.java)) }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Improvement proposals"
            setOnClickListener { startActivity(Intent(this@MainActivity, CapriImprovementProposalActivity::class.java)) }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(TextView(this).apply {
            text = "BRAIN GATEWAY"; textSize = 20f
            setPadding(0, padding, 0, padding / 2)
        })
        content.addView(TextView(this).apply {
            text = "Connect to your own hosted Capri brain over HTTPS. Tokens are never stored unless you explicitly enable encrypted device storage."
            textSize = 14f
        })
        val gatewayPrefs = getSharedPreferences(CapriGatewayCredentials.PREFS, MODE_PRIVATE)
        val legacyGatewayPrefs = getPreferences(MODE_PRIVATE)
        if (!gatewayPrefs.contains(CapriGatewayCredentials.KEY_URL)) {
            legacyGatewayPrefs.getString(KEY_GATEWAY_URL, null)?.takeIf { it.isNotBlank() }?.let {
                gatewayPrefs.edit().putString(CapriGatewayCredentials.KEY_URL, it).apply()
            }
        }
        if (!gatewayPrefs.contains(CapriGatewayCredentials.KEY_REMEMBER)) {
            val remembered = legacyGatewayPrefs.getBoolean(KEY_REMEMBER_GATEWAY_TOKEN, false)
            val encrypted = legacyGatewayPrefs.getString(KEY_ENCRYPTED_GATEWAY_TOKEN, null)
            gatewayPrefs.edit().putBoolean(CapriGatewayCredentials.KEY_REMEMBER, remembered).apply()
            if (remembered && !encrypted.isNullOrBlank()) gatewayPrefs.edit().putString(CapriGatewayCredentials.KEY_ENCRYPTED_TOKEN, encrypted).apply()
        }
        gatewayUrlInput = EditText(this).apply {
            hint = "https://your-private-brain.example"
            setSingleLine(true)
            setText(gatewayPrefs.getString(CapriGatewayCredentials.KEY_URL, ""))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
        content.addView(gatewayUrlInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        gatewayTokenInput = EditText(this).apply {
            hint = "Gateway access token"
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        content.addView(gatewayTokenInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        rememberGatewayToken = CheckBox(this).apply {
            text = "Remember gateway token encrypted on this device"
            isChecked = gatewayPrefs.getBoolean(CapriGatewayCredentials.KEY_REMEMBER, false)
            if (isChecked) {
                val encrypted = gatewayPrefs.getString(CapriGatewayCredentials.KEY_ENCRYPTED_TOKEN, null)
                if (!encrypted.isNullOrBlank()) {
                    gatewayTokenInput.setText(runCatching { CapriChatCipher.decrypt(encrypted, "gateway") }.getOrDefault(""))
                }
            }
            setOnCheckedChangeListener { _, checked ->
                gatewayPrefs.edit().putBoolean(CapriGatewayCredentials.KEY_REMEMBER, checked).apply()
                if (!checked) gatewayPrefs.edit().remove(CapriGatewayCredentials.KEY_ENCRYPTED_TOKEN).apply()
                refreshCloudWorkerStatus()
            }
        }
        content.addView(rememberGatewayToken)
        content.addView(Button(this).apply {
            text = "Save encrypted gateway token"
            setOnClickListener {
                val token = gatewayTokenInput.text.toString()
                if (!rememberGatewayToken.isChecked) {
                    chatStatus.text = "Enable encrypted token storage first. Otherwise the token remains session-only."
                } else if (token.isBlank()) {
                    chatStatus.text = "Enter a gateway token before saving."
                } else {
                    runCatching {
                        val encrypted = CapriChatCipher.encrypt(token, "gateway")
                        gatewayPrefs.edit().putString(CapriGatewayCredentials.KEY_ENCRYPTED_TOKEN, encrypted).apply()
                    }.onSuccess {
                        chatStatus.text = "Gateway token saved encrypted with an Android Keystore-backed key."
                    if (runtimePrefs.getBoolean(CapriRuntimeService.KEY_CLOUD_WORKER_OPT_IN, false) &&
                        runtimePrefs.getBoolean(CapriRuntimeService.KEY_DESIRED_ON, false)) {
                        runCatching {
                            startForegroundService(Intent(this@MainActivity, CapriRuntimeService::class.java)
                                .setAction(CapriRuntimeService.ACTION_START))
                        }.onFailure {
                            cloudWorkerStatus.text = "Android blocked the runtime start; cloud work was not activated."
                        }
                    }
                    refreshCloudWorkerStatus()
                    }.onFailure {
                        chatStatus.text = "Could not securely save the token. It remains available for this session only."
                    }
                }
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Forget saved gateway token"
            setOnClickListener {
                gatewayPrefs.edit().remove(CapriGatewayCredentials.KEY_ENCRYPTED_TOKEN).putBoolean(CapriGatewayCredentials.KEY_REMEMBER, false).apply()
                rememberGatewayToken.isChecked = false
                gatewayTokenInput.text.clear()
                chatStatus.text = "Saved gateway token cleared from this device. Any remote worker lease expires if it cannot be stopped."
                refreshCloudWorkerStatus()
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Save brain address"
            setOnClickListener {
                val endpoint = gatewayUrlInput.text.toString().trim().trimEnd('/')
                if (!endpoint.startsWith("https://", ignoreCase = true)) {
                    chatStatus.text = "Use an HTTPS address. Capri will not send the token over plain HTTP."
                } else {
                    gatewayPrefs.edit().putString(CapriGatewayCredentials.KEY_URL, endpoint).apply()
                    chatStatus.text = "Brain address saved on this device. Gateway token storage follows your encrypted-storage choice."
                    if (runtimePrefs.getBoolean(CapriRuntimeService.KEY_CLOUD_WORKER_OPT_IN, false) &&
                        runtimePrefs.getBoolean(CapriRuntimeService.KEY_DESIRED_ON, false)) {
                        runCatching {
                            startForegroundService(Intent(this@MainActivity, CapriRuntimeService::class.java)
                                .setAction(CapriRuntimeService.ACTION_START))
                        }.onFailure {
                            cloudWorkerStatus.text = "Android blocked the runtime start; cloud work was not activated."
                        }
                    }
                    refreshCloudWorkerStatus()
                }
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        chatStatus = TextView(this).apply {
            text = "Local model chat is not installed yet. Remote chat requires a fresh public-context confirmation for every request."
            textSize = 14f
            setPadding(0, padding / 2, 0, padding / 2)
        }
        content.addView(chatStatus)
        content.addView(Button(this).apply {
            text = "Test gateway connection"
            setOnClickListener { testGatewayConnection() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        chatHistory = TextView(this).apply {
            textSize = 16f
            setPadding(0, padding / 2, 0, padding / 2)
        }
        restoreChatHistory()
        content.addView(chatHistory)
        chatInput = EditText(this).apply {
            hint = "Talk to Capri…"
            minLines = 2
            gravity = Gravity.TOP
        }
        content.addView(chatInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Speak to Capri"
            setOnClickListener { startVoiceInput() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        remoteChatPublicConsent = CheckBox(this).apply {
            text = "I confirm this conversation is public/non-sensitive and may be sent to the configured remote provider. Private memory will not be attached."
            isChecked = false
        }
        content.addView(remoteChatPublicConsent)
        aiHordeModelInput = EditText(this).apply {
            hint = "Exact owner-approved AI Horde model ID"
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT
        }
        content.addView(aiHordeModelInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(TextView(this).apply {
            text = "Model discovery lists candidates only. A model must still be explicitly allowlisted by the gateway owner."
            textSize = 12f
        })
        content.addView(Button(this).apply {
            text = "Browse available AI Horde models"
            setOnClickListener { refreshAiHordeModels() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        localModelImportStatus = TextView(this).apply {
            text = "Local GGUF model: no import started."
            textSize = 12f
        }
        content.addView(localModelImportStatus)
        localModelMetadataStatus = TextView(this).apply {
            text = "GGUF metadata has not been inspected."
            textSize = 12f
        }
        content.addView(localModelMetadataStatus)
        content.addView(Button(this).apply {
            text = "Import local GGUF model"
            setOnClickListener {
                val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                }
                startActivityForResult(picker, REQUEST_IMPORT_GGUF)
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Choose from imported models"
            setOnClickListener { chooseRegisteredLocalModel() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        localModelNameInput = EditText(this).apply {
            hint = "Model name (as published)"
            setText("Dolphin 3.0 L3.2 1B RP Uncensored")
            setSingleLine(true)
        }
        content.addView(localModelNameInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        localModelSourceInput = EditText(this).apply {
            hint = "HTTPS model source / repository URL"
            setText("https://huggingface.co/Novaciano/DOLPHIN3.0-L3.2-1B_RP_UNCENSORED-GGUF")
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
        content.addView(localModelSourceInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        localModelLicenseInput = EditText(this).apply {
            hint = "Model license (exact name / terms)"
            setText("Llama 3.2 Community License Agreement")
            setSingleLine(true)
        }
        content.addView(localModelLicenseInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        localModelLicenseUrlInput = EditText(this).apply {
            hint = "HTTPS license terms URL"
            setText("https://dev.meta.ai/llama/llama3_2/license")
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
        content.addView(localModelLicenseUrlInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        localModelReviewConsent = CheckBox(this).apply {
            text = "I reviewed this exact model, its source, and its license. Approve this file hash for future local loading."
            isChecked = false
        }
        content.addView(localModelReviewConsent)
        localModelReviewStatus = TextView(this).apply {
            text = "Imported models remain unapproved until their identity and license are reviewed."
            textSize = 12f
        }
        content.addView(localModelReviewStatus)
        content.addView(Button(this).apply {
            text = "Record model review and approve"
            setOnClickListener { approveImportedLocalModel() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Revoke local model approval"
            setOnClickListener { revokeImportedLocalModel() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Load approved local model (2K context)"
            setOnClickListener { loadApprovedLocalModel() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Unload local model"
            setOnClickListener { unloadLocalModel() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        refreshLocalModelCatalogue()
        content.addView(TextView(this).apply {
            text = "Import a llama.cpp-compatible GGUF model here. A Dolphin-tuned GGUF can serve as Capri's local brain. The model stays on this phone; importing does not approve or load it."
            textSize = 12f
        })
        content.addView(Button(this).apply {
            text = "Send to Capri locally (offline)"
            setOnClickListener { sendLocalChatMessage() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Stop local generation"
            setOnClickListener {
                if (localGenerationInProgress) {
                    localModelRuntime.cancelGeneration()
                    chatStatus.text = "Local generation cancellation requested."
                } else {
                    chatStatus.text = "No local generation is running."
                }
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(TextView(this).apply {
            text = "CAPRI DEVELOPMENT INBOX"
            textSize = 19f
            setPadding(0, dp(18), 0, dp(6))
        })
        val developmentRequestInput = EditText(this).apply {
            hint = "Ask Capri to learn, research, design, or build something"
            minLines = 2
            maxLines = 5
            gravity = Gravity.TOP
        }
        content.addView(developmentRequestInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Save request for Capri"
            setOnClickListener {
                val requestText = developmentRequestInput.text.toString()
                val saved = runCatching { CapriDevelopmentStore(applicationContext).submit(requestText) }.getOrNull()
                if (saved == null) {
                    chatStatus.text = "Request could not be saved. Check that it is not empty and is under 12,000 characters."
                } else {
                    developmentRequestInput.text.clear()
                    val recent = CapriDevelopmentStore(applicationContext).list(5)
                    chatStatus.text = "Saved in Capri's private development inbox as " + saved.intent.name +
                        ". " + recent.size + " recent request(s) stored. No code or device action was run."
                }
                homeScreen.setConversationText(chatStatus.text.toString())
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Have local Dolphin work on latest request"
            setOnClickListener {
                val store = CapriDevelopmentStore(applicationContext)
                val request = store.list(1).firstOrNull()
                if (request == null) {
                    chatStatus.text = "Capri's development inbox is empty."
                    homeScreen.setConversationText(chatStatus.text.toString())
                } else if (!localModelRuntime.status().modelLoaded) {
                    chatStatus.text = "Import, review, approve, and load your Dolphin GGUF first. The request is saved; no remote service was used."
                    homeScreen.setConversationText(chatStatus.text.toString())
                } else {
                    val stage = when (request.intent) {
                        CapriDevelopmentIntent.RESEARCH, CapriDevelopmentIntent.LEARN -> CapriDevelopmentStage.RESEARCHING
                        CapriDevelopmentIntent.DESIGN, CapriDevelopmentIntent.BUILD,
                        CapriDevelopmentIntent.ADD_CAPABILITY -> CapriDevelopmentStage.DESIGNING
                        else -> CapriDevelopmentStage.UNDERSTANDING
                    }
                    store.advance(request.requestId, stage)
                    activeDevelopmentRequestId = request.requestId
                    chatInput.setText(
                        "CAPRI DEVELOPMENT WORK REQUEST (owner-directed):\n" +
                        request.originalRequest + "\n\n" +
                        "Work using your available local knowledge and tools only. First clarify the goal and inspect the capabilities actually available in your current app context. For build requests, do more than describe an idea: draft concrete source code or a unified diff when the scope fits, name every target file, include tests, dependencies, risks, and rollback, and clearly separate generated text from changes actually written to disk. If you cannot access or modify the project files, say so and preserve the work as a draft; never claim a build or test ran unless it did. For research or learning, distinguish known facts from uncertainty and list what evidence would verify the result. Keep the request in the development workflow. Do not claim research, file access, code changes, tests, installation, or external actions that you have not actually performed. Owner approval is required before adding capabilities, installing tools, or executing device/network actions."
                    )
                    sendLocalChatMessage()
                }
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Send to Capri via AI Horde (optional remote)"
            setOnClickListener { sendChatMessage() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        val initiativePrefs = getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE)
        // One-way migration preserves the owner's existing opt-in while making it
        // readable by the persistent runtime service after the Activity is closed.
        if (!initiativePrefs.contains(CapriRuntimeService.KEY_INITIATIVE_OPT_IN)) {
            val legacyOptIn = getPreferences(MODE_PRIVATE).getBoolean(KEY_INITIATIVE_OPT_IN, false)
            initiativePrefs.edit().putBoolean(CapriRuntimeService.KEY_INITIATIVE_OPT_IN, legacyOptIn).apply()
        }
        initiativeOptIn = CheckBox(this).apply {
            text = "Allow Capri to offer occasional conversation starters"
            isChecked = initiativePrefs.getBoolean(CapriRuntimeService.KEY_INITIATIVE_OPT_IN, false)
            setOnCheckedChangeListener { _, checked ->
                initiativePrefs.edit().putBoolean(CapriRuntimeService.KEY_INITIATIVE_OPT_IN, checked).apply()
                getPreferences(MODE_PRIVATE).edit().putBoolean(KEY_INITIATIVE_OPT_IN, checked).apply()
                initiativeStatus.text = if (checked) "Initiative preference saved. Automatic scheduling still requires confirmed presence and runtime support." else "Initiative is off."
            }
        }
        content.addView(initiativeOptIn)
        initiativeStatus = TextView(this).apply {
            text = if (initiativeOptIn.isChecked) "Initiative enabled; persistent scheduling awaits Capri's runtime service." else "Initiative is off."
            textSize = 14f
        }
        content.addView(initiativeStatus)
        content.addView(Button(this).apply {
            text = "Ask Capri if she has something to share now"
            setOnClickListener { requestInitiativeCandidate() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(TextView(this).apply {
            text = "PUBLIC RESEARCH"; textSize = 20f
            setPadding(0, padding, 0, padding / 2)
        })
        content.addView(TextView(this).apply {
            text = "Ask Capri to search public sources. Search results are leads, not verified facts."
            textSize = 14f
        })
        researchInput = EditText(this).apply {
            hint = "What should Capri research?"
            setSingleLine(false)
            minLines = 2
        }
        content.addView(researchInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Research public sources"
            setOnClickListener { runResearchSearch() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        researchResults = TextView(this).apply {
            textSize = 14f
            setPadding(0, padding / 2, 0, padding)
        }
        content.addView(researchResults)
        content.addView(TextView(this).apply {
            text = "Queue only the query you enter. Results remain unverified public-source leads. Power Off Capri cancels all queued/running cloud tasks; individual task cancellation is not yet available."
            textSize = 14f
            setPadding(0, padding / 4, 0, padding / 2)
        })
        content.addView(Button(this).apply {
            text = "Queue public research for background processing"
            setOnClickListener { queueBackgroundResearch() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Check queued research"
            setOnClickListener { checkBackgroundResearch() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Cancel queued research"
            setOnClickListener { cancelBackgroundResearch() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        backgroundResearchStatus = TextView(this).apply {
            textSize = 14f
            setPadding(0, padding / 4, 0, padding)
            val taskId = getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE)
                .getString(KEY_LAST_BACKGROUND_RESEARCH_TASK_ID, null)
            text = if (taskId.isNullOrBlank()) {
                "No background research task queued from this device yet."
            } else {
                "Last research task ID: $taskId. Use Check queued research to inspect it."
            }
        }
        content.addView(backgroundResearchStatus)
        content.addView(TextView(this).apply {
            text = "AUTONOMOUS PUBLIC RESEARCH"; textSize = 20f
            setPadding(0, padding, 0, padding / 2)
        })
        content.addView(TextView(this).apply {
            text = "Give Capri a bounded research agenda. Defaults: up to 3 candidates per cycle, 5 research tasks queued per day, 2 active tasks, and a 6-hour minimum between planning cycles. She may generate public-search questions and queue research while the runtime, cloud-worker opt-in, and this agenda are all active. Model/search usage follows your existing provider configuration and may incur its normal costs. Saving a revision pauses it; activation is always explicit."
            textSize = 14f
        })
        researchAgendaPurpose = EditText(this).apply {
            hint = "Purpose — what should Capri learn or investigate?"
            minLines = 2
            gravity = Gravity.TOP
        }
        content.addView(researchAgendaPurpose, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        researchAgendaIncluded = EditText(this).apply {
            hint = "Included topics — one per line"
            minLines = 3
            gravity = Gravity.TOP
        }
        content.addView(researchAgendaIncluded, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        researchAgendaExcluded = EditText(this).apply {
            hint = "Excluded topics — one per line (optional)"
            minLines = 2
            gravity = Gravity.TOP
        }
        content.addView(researchAgendaExcluded, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Save research agenda (paused)"
            setOnClickListener { manageResearchAgenda("save") }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Activate autonomous research"
            setOnClickListener { manageResearchAgenda("activate") }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Pause autonomous research"
            setOnClickListener { manageResearchAgenda("pause") }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Refresh research agenda and history"
            setOnClickListener { manageResearchAgenda("refresh") }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        researchAgendaStatus = TextView(this).apply {
            textSize = 14f
            setPadding(0, padding / 2, 0, padding)
            text = "No agenda loaded. Saving and activating an agenda are separate owner actions."
        }
        content.addView(researchAgendaStatus)
        researchCancelTaskInput = EditText(this).apply {
            hint = "Planner research task ID to cancel"
            setSingleLine(true)
        }
        content.addView(researchCancelTaskInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Cancel selected planner research task"
            setOnClickListener { cancelPlannerResearchTask() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Read selected planner research task"
            setOnClickListener { readPlannerResearchTask() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(TextView(this).apply {
            text = "CLOUD BACKGROUND GOALS"; textSize = 20f
            setPadding(0, padding, 0, padding / 2)
        })
        content.addView(TextView(this).apply {
            text = "Queue a goal for Capri's cloud worker. The brain creates 1–8 bounded text-reasoning steps; it cannot execute code, access devices, use credentials, or take external actions. It uses your existing configured model endpoint; no provider is selected automatically."
            textSize = 14f
        })
        backgroundGoalInput = EditText(this).apply {
            hint = "What should Capri work through?"
            minLines = 2
            gravity = Gravity.TOP
        }
        content.addView(backgroundGoalInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Queue goal for cloud worker"
            setOnClickListener { submitBackgroundGoal() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Check background goal"
            setOnClickListener { checkBackgroundGoal() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Cancel background goal"
            setOnClickListener { cancelBackgroundGoal() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        backgroundGoalStatus = TextView(this).apply {
            textSize = 14f
            setPadding(0, padding / 2, 0, padding)
            val lastGoalId = getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE)
                .getString(KEY_LAST_BACKGROUND_GOAL_ID, null)
            text = if (lastGoalId.isNullOrBlank()) {
                "No background goal queued from this device yet."
            } else {
                "Last background goal ID: $lastGoalId. Check its progress or cancel it below."
            }
        }
        content.addView(backgroundGoalStatus)
        content.addView(Button(this).apply {
            text = "Clear this conversation"
            setOnClickListener {
                chatMessages.clear()
                persistChatHistory()
                chatHistory.text = ""
                chatStatus.text = "Saved conversation cleared from this device."
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(TextView(this).apply {
            text = "CAPRI TOOLBOX"; textSize = 20f
            setPadding(0, padding, 0, padding / 2)
        })
        content.addView(TextView(this).apply {
            text = "Tools are listed honestly by current capability. Some actions can be prepared in advance, but Android and Samsung still control protected permissions, casting, pairing, and screen capture."
            textSize = 14f
        })
        CapriToolbox.byCategory().forEach { (category, tools) ->
            content.addView(TextView(this).apply {
                text = category.uppercase(Locale.getDefault())
                textSize = 16f
                setPadding(0, padding / 2, 0, padding / 4)
            })
            tools.forEach { tool ->
                content.addView(TextView(this).apply {
                    text = "${tool.name} — ${tool.status.label}\n${tool.description}\nBoundary: ${tool.approvalBoundary}"
                    textSize = 14f
                    setPadding(0, padding / 4, 0, padding / 4)
                })
            }
        }
        content.addView(TextView(this).apply {
            text = "CAPRI SECURITY SELF-CHECK"; textSize = 20f
            setPadding(0, padding, 0, padding / 2)
        })
        content.addView(TextView(this).apply {
            text = "Review Capri's own installed package settings and permission grants. This is a limited self-check, not a whole-phone malware scan."
            textSize = 14f
        })
        val localSecurityReport = TextView(this).apply {
            text = "No local security snapshot collected yet."; textSize = 14f
            setPadding(0, padding / 2, 0, padding / 2)
        }
        content.addView(Button(this).apply {
            text = "Inspect Capri's local security settings"
            setOnClickListener {
                localSecurityReport.text = runCatching {
                    val snapshot = CapriLocalSecuritySnapshotCollector.collect(this@MainActivity)
                    recordSecurityObservation(
                        CapriObservationSource.SYSTEM_PACKAGE_SELF_CHECK,
                        CapriObservationKind.NOTE,
                        "Capri package self-check",
                        "Collected Capri's own package settings and permission-grant snapshot."
                    )
                    snapshot.toReport()
                }.getOrElse { error ->
                    "Could not collect Capri's package snapshot: ${error.javaClass.simpleName}"
                }
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(localSecurityReport)

        content.addView(TextView(this).apply {
            text = "SESSION SECURITY OBSERVATIONS"; textSize = 20f
            setPadding(0, padding, 0, padding / 2)
        })
        content.addView(TextView(this).apply {
            text = "Temporary, unified records from authorized BLE, network-service, and USB discovery. Nearby devices are inventory—not evidence of compromise."
            textSize = 14f
        })
        securityObservationResults = TextView(this).apply {
            text = "No observations recorded in this session."; textSize = 14f
            setPadding(0, padding / 2, 0, padding / 2)
        }
        content.addView(securityObservationResults)
        content.addView(Button(this).apply {
            text = "Clear session observations"
            setOnClickListener {
                securityObservations.clear()
                refreshSecurityObservations()
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        content.addView(TextView(this).apply {
            text = "USB DEVICE ACCESS"; textSize = 20f
            setPadding(0, padding, 0, padding / 2)
        })
        content.addView(TextView(this).apply {
            text = "Inspect USB devices physically connected to this phone. Android permission is requested per device; actual control depends on a compatible protocol or driver."
            textSize = 14f
        })
        usbStatus = TextView(this).apply {
            text = "USB scan has not run yet."; textSize = 14f
            setPadding(0, padding / 2, 0, padding / 2)
        }
        content.addView(usbStatus)
        content.addView(Button(this).apply {
            text = "Scan connected USB devices"
            setOnClickListener { scanUsbDevices() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Request access to a USB device"
            setOnClickListener { requestUsbAccess() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        content.addView(TextView(this).apply {
            text = "LOCAL NETWORK DISCOVERY"; textSize = 20f
            setPadding(0, padding, 0, padding / 2)
        })
        content.addView(TextView(this).apply {
            text = "Discover services that announce themselves on the same local network (mDNS/DNS-SD). Discovery does not authenticate, bypass access controls, or prove that a device can be controlled."
            textSize = 14f
        })
        nsdStatus = TextView(this).apply {
            text = "Network discovery is stopped."; textSize = 14f
            setPadding(0, padding / 2, 0, padding / 2)
        }
        content.addView(nsdStatus)
        content.addView(Button(this).apply {
            text = "Discover nearby network services"
            setOnClickListener { startLocalNetworkDiscovery() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Stop network discovery"
            setOnClickListener {
                nsdDiscovery?.stop()
                nsdDiscovery = null
                nsdStatus.text = "Network discovery stopped."
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        nsdResults = TextView(this).apply {
            text = "No services discovered yet."; textSize = 14f
            setPadding(0, padding / 2, 0, padding / 2)
        }
        content.addView(nsdResults)

        content.addView(TextView(this).apply {
            text = "ANDROID ENDPOINT AGENT"; textSize = 20f
            setPadding(0, padding, 0, padding / 2)
        })
        content.addView(TextView(this).apply {
            text = "Inspect this endpoint, pair devices with signed identities, manage capability grants, and exchange read-only data over mutual TLS."
            textSize = 14f
        })
        endpointAgentStatus = TextView(this).apply {
            text = "Endpoint agent is not connected."; textSize = 14f
            setPadding(0, padding / 2, 0, padding / 2)
        }
        content.addView(endpointAgentStatus)
        content.addView(Button(this).apply {
            text = "Inspect this Android endpoint"
            setOnClickListener { bindEndpointAgent() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Disconnect endpoint agent"
            setOnClickListener {
                endpointAgentClient?.unbind()
                endpointAgentClient = null
                endpointAgentStatus.text = "Endpoint agent disconnected."
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        endpointPairedDevicesStatus = TextView(this).apply {
            text = "No paired-device inventory loaded."; textSize = 14f
            setPadding(0, padding / 2, 0, padding / 2)
        }
        content.addView(endpointPairedDevicesStatus)
        content.addView(Button(this).apply {
            text = "Refresh paired devices"
            setOnClickListener { refreshEndpointGrants() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        endpointRevokePeerInput = EditText(this).apply {
            hint = "Exact peer ID to revoke"
            singleLine = true
        }
        content.addView(endpointRevokePeerInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Revoke all grants for peer"
            setOnClickListener { revokeEndpointPeer() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        endpointPairingStatus = TextView(this).apply {
            text = "Pairing exchange is ready. Both devices must be running Capri."
            textSize = 14f
            setPadding(0, padding / 2, 0, padding / 2)
        }
        content.addView(endpointPairingStatus)
        content.addView(Button(this).apply {
            text = "Create pairing invitation"
            setOnClickListener { createEndpointPairingInvitation() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        endpointPairingPayloadInput = EditText(this).apply {
            hint = "Paste a pairing invitation or signed pairing response"
            minLines = 3
            gravity = Gravity.TOP
        }
        content.addView(endpointPairingPayloadInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Sign invitation on this device"
            setOnClickListener { signEndpointPairingInvitation() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Accept signed pairing response"
            setOnClickListener { acceptEndpointPairingResponse() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        content.addView(TextView(this).apply {
            text = "MUTUAL-TLS ENDPOINT LINK"; textSize = 20f
            setPadding(0, padding, 0, padding / 2)
        })
        endpointTransportStatus = TextView(this).apply {
            text = "Secure endpoint listener is stopped."; textSize = 14f
            setPadding(0, padding / 2, 0, padding / 2)
        }
        content.addView(endpointTransportStatus)
        content.addView(Button(this).apply {
            text = "Start secure endpoint listener"
            setOnClickListener { startEndpointTransport() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Stop secure endpoint listener"
            setOnClickListener { stopEndpointTransport() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        endpointRemoteHostInput = EditText(this).apply {
            hint = "Paired Capri device IP address or hostname"
            singleLine = true
        }
        content.addView(endpointRemoteHostInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        endpointRemotePortInput = EditText(this).apply {
            hint = "Secure listener port"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            singleLine = true
        }
        content.addView(endpointRemotePortInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        endpointRemotePeerInput = EditText(this).apply {
            hint = "Expected SHA-256 peer ID (sha256:...)"
            singleLine = true
        }
        content.addView(endpointRemotePeerInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        endpointRemoteCapabilityInput = EditText(this).apply {
            hint = "Capability (default: device.info.read)"
            setText(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO)
            singleLine = true
        }
        content.addView(endpointRemoteCapabilityInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Query paired remote endpoint"
            setOnClickListener { queryRemoteEndpoint() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        content.addView(Button(this).apply {
            text = "Refresh remote access audit"
            setOnClickListener { refreshEndpointAudit() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        endpointAuditStatus = TextView(this).apply {
            text = "No remote capability requests recorded in this session."
            textSize = 13f
            setPadding(0, padding / 2, 0, padding)
        }
        content.addView(endpointAuditStatus)

        content.addView(TextView(this).apply {
            text = "BLUETOOTH PROXIMITY"; textSize = 20f
            setPadding(0, padding, 0, padding / 2)
        })
        content.addView(TextView(this).apply {
            text = "Listen for nearby Bluetooth Low Energy advertisements, device names, signal strength, and advertised service UUIDs. This does not pair with devices, read private data, or grant control."
            textSize = 14f
        })
        bleStatus = TextView(this).apply {
            text = "Bluetooth discovery is stopped."; textSize = 14f
            setPadding(0, padding / 2, 0, padding / 2)
        }
        content.addView(bleStatus)
        content.addView(Button(this).apply {
            text = "Scan nearby Bluetooth devices"
            setOnClickListener { startBluetoothDiscovery() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Stop Bluetooth scan"
            setOnClickListener {
                bleDiscovery?.stop()
                bleDiscovery = null
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        bleResults = TextView(this).apply {
            text = "No Bluetooth devices observed yet."; textSize = 14f
            setPadding(0, padding / 2, 0, padding / 2)
        }
        content.addView(bleResults)

        content.addView(Button(this).apply {
            text = "Open Android cast / display controls"
            setOnClickListener {
                try {
                    startActivity(Intent(Settings.ACTION_CAST_SETTINGS))
                } catch (_: Exception) {
                    try {
                        startActivity(Intent(Settings.ACTION_SETTINGS))
                    } catch (_: Exception) {
                        chatStatus.text = "Android Settings could not be opened from Capri."
                    }
                }
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(TextView(this).apply {
            text = "Choose a destination in the system interface. Capri cannot secretly force mirroring onto a TV or bypass a device's approval screen."
            textSize = 14f
        })


        content.addView(TextView(this).apply {
            text = "LOCAL MEMORY"; textSize = 20f
            setPadding(0, padding, 0, padding / 2)
        })
        content.addView(TextView(this).apply {
            text = "Save a note for Capri. Notes stay on this device; this is explicit memory, not automatic learning."
            textSize = 14f
        })
        memoryInput = EditText(this).apply {
            hint = "A preference, reminder, or useful detail…"
            minLines = 2; gravity = Gravity.TOP
        }
        content.addView(memoryInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Remember note"
            setOnClickListener { saveMemoryNote() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Clear all local memories"
            setOnClickListener {
                memory.edit().remove(KEY_MEMORIES).apply()
                refreshMemoryHistory()
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        memoryHistory = TextView(this).apply { textSize = 15f; setPadding(0, padding, 0, padding) }
        content.addView(memoryHistory)

        displayProfile = CapriDisplayProfile.apply(this)
        homeScreen = CapriHomeScreen(this)
        currentRelicLevel = getPreferences(MODE_PRIVATE).getInt(KEY_RELIC_LEVEL, getPreferences(MODE_PRIVATE).getInt(KEY_LEGACY_RELIC_LEVEL, 1)).coerceIn(1, 5)
        homeScreen.setRelicLevel(currentRelicLevel)
        chatMessages.lastOrNull { it.optString("role") == "assistant" }
            ?.optString("content")
            ?.takeIf { it.isNotBlank() }
            ?.let(homeScreen::setConversationText)
        homeScreen.onRelicChanged = { level ->
            currentRelicLevel = level
            getPreferences(MODE_PRIVATE).edit().putInt(KEY_RELIC_LEVEL, level).apply()
            refreshHomeStatus()
        }
        homeScreen.onLocalSend = { message ->
            chatInput.setText(message)
            sendLocalChatMessage()
        }
        homeScreen.onRemoteSend = { message -> requestRemoteSend(message) }
        homeScreen.onChatSend = { message, remote ->
            chatInput.setText(message)
            if (remote) requestRemoteSend(message) else sendLocalChatMessage()
        }
        homeScreen.onRemoteModeChanged = { isRemote ->
            getPreferences(MODE_PRIVATE).edit().putBoolean("capri_remote_chat_mode", isRemote).apply()
        }
        homeScreen.setRemoteMode(getPreferences(MODE_PRIVATE).getBoolean("capri_remote_chat_mode", false))
        homeScreen.onPowerToggle = { currentlyOn -> if (currentlyOn) confirmPowerOff() else startCapriRuntime() }
        homeScreen.onManageModel = { showModelManagerDialog() }
        homeScreen.onManageConnections = { showConnectionsDialog() }
        homeScreen.onManageVoice = { showVoicePackManagerDialog() }
        homeScreen.onManageContinuity = { showInternalStateDialog() }
        homeScreen.onManageNetrunner = { showNetrunnerDialog() }
        homeScreen.onVoiceInput = { startVoiceInput() }
        homeScreen.onStatusRequested = { refreshHomeStatus() }
        setContentView(homeScreen)
        enterImmersiveMode()
        showMode(selectedMode)
        showProfanityStyle(selectedProfanityStyle)
        refreshMemoryHistory()
        CapriSpeechOutput.setStatusListener { state, message ->
            speechReady = state == CapriSpeechOutput.State.READY
            if (::speechStatus.isInitialized) speechStatus.text = message
        }
        val runtimeWantsVoice = getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE)
            .getBoolean(CapriRuntimeService.KEY_DESIRED_ON, false)
        if (runtimeWantsVoice) CapriSpeechOutput.initialize(applicationContext)
        val usbFilter = IntentFilter().apply {
            addAction(ACTION_USB_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            registerReceiver(usbPermissionReceiver, usbFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(usbPermissionReceiver, usbFilter)
        }
        usbReceiverRegistered = true
    }

    @Suppress("DEPRECATION")
    private fun enterImmersiveMode() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        )
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enterImmersiveMode()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (::homeScreen.isInitialized && homeScreen.isChatDrawerOpen()) {
            homeScreen.closeChatDrawer()
            return
        }
        if (::homeScreen.isInitialized && homeScreen.isStatusWindowOpen()) {
            homeScreen.closeStatusWindow()
            return
        }
        super.onBackPressed()
    }

    private fun startBluetoothDiscovery() {
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            val required = arrayOf(
                android.Manifest.permission.BLUETOOTH_SCAN,
                android.Manifest.permission.BLUETOOTH_CONNECT
            )
            val missing = required.filter {
                checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED
            }
            if (missing.isNotEmpty()) {
                requestPermissions(missing.toTypedArray(), REQUEST_BLE_PERMISSIONS)
                bleStatus.text = "Waiting for Android Bluetooth permission."
                return
            }
        } else if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION),
                REQUEST_BLE_PERMISSIONS
            )
            bleStatus.text = "Android requires location permission for Bluetooth scanning on this version."
            return
        }

        bleDiscovery?.stop()
        bleResults.text = "Listening for nearby BLE advertisements…"
        val session = CapriBleDiscovery(
            context = this,
            onDeviceFound = { device ->
                runOnUiThread {
                    val uuids = if (device.serviceUuids.isEmpty()) "No service UUIDs advertised"
                    else device.serviceUuids.joinToString()
                    val line = "${device.name}\n${device.address}  RSSI ${device.rssi} dBm\n${uuids}"
                    recordSecurityObservation(
                        CapriObservationSource.BLE, CapriObservationKind.DEVICE_SEEN,
                        "${device.name.ifBlank { "Unnamed BLE device" }} (${device.address})",
                        "Address ${device.address}; RSSI ${device.rssi} dBm; services: $uuids"
                    )
                    val existing = bleResults.text.toString()
                    bleResults.text = if (existing.startsWith("No Bluetooth") ||
                        existing.startsWith("Listening")) line else {
                        val lines = existing.split("\n\n").filterNot { it.startsWith(device.address) || it.contains("\n${device.address} ") }
                        (lines + line).joinToString("\n\n")
                    }
                }
            },
            onStatus = { status -> runOnUiThread { bleStatus.text = status } }
        )
        bleDiscovery = session
        session.start()
    }

    @Deprecated("Uses the platform permission callback for compatibility with older Android versions.")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            REQUEST_BLE_PERMISSIONS -> {
                if (grantResults.isNotEmpty() && grantResults.all {
                        it == PackageManager.PERMISSION_GRANTED
                    }) {
                    bleStatus.text = "Bluetooth permission granted. Start the scan again."
                } else {
                    bleStatus.text = "Bluetooth discovery permission denied; no scan was started."
                }
            }
            REQUEST_MICROPHONE -> {
                val runtimeOn = getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE)
                    .getBoolean(CapriRuntimeService.KEY_DESIRED_ON, false)
                if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED && runtimeOn) {
                    startAmbientListeningService()
                } else {
                    chatStatus.text = if (runtimeOn) {
                        "Microphone permission denied. Capri is not listening."
                    } else {
                        "Capri was powered off before microphone permission completed. No listening session was started."
                    }
                    if (::homeScreen.isInitialized) {
                        homeScreen.setConversationText(chatStatus.text.toString())
                    }
                }
            }
        }
    }


    private fun startLocalNetworkDiscovery() {
        nsdDiscovery?.stop()
        nsdResults.text = "Listening for local service advertisements…"
        nsdStatus.text = "Starting mDNS/DNS-SD discovery."
        val session = CapriNsdDiscovery(
            context = this,
            onServiceFound = { service ->
                runOnUiThread {
                    val current = nsdResults.text.toString()
                    val entry = "${service.name}\n${service.serviceType}  ${service.host}:${service.port}"
                    recordSecurityObservation(
                        CapriObservationSource.NSD, CapriObservationKind.SERVICE_RESOLVED,
                        "${service.name} (${service.host}:${service.port})",
                        "${service.serviceType} at ${service.host}:${service.port}"
                    )
                    nsdResults.text = if (current.startsWith("No services") ||
                        current.startsWith("Listening")) entry else current + "\n\n" + entry
                    val expectedPeerId = endpointRemotePeerInput.text.toString().trim()
                    if (service.serviceType == CapriNsdAdvertisement.SERVICE_TYPE &&
                        service.peerId?.matches(Regex("sha256:[A-F0-9]{64}")) == true
                    ) {
                        if (expectedPeerId == service.peerId) {
                            endpointRemoteHostInput.setText(service.host)
                            endpointRemotePortInput.setText(service.port.toString())
                            endpointTransportStatus.text = "Found the expected Capri peer ${service.name}. Address filled in; mutual TLS will verify its certificate."
                        } else {
                            endpointTransportStatus.text = "Found Capri service ${service.name}, but its fingerprint does not match the peer pinned by the pairing exchange."
                        }
                    }
                }
            },
            onServiceLost = { service ->
                runOnUiThread {
                    nsdStatus.text = "A service advertisement disappeared: ${service.name}"
                }
            },
            onStatus = { status ->
                runOnUiThread { nsdStatus.text = status }
            }
        )
        nsdDiscovery = session
        try {
            session.start()
        } catch (error: RuntimeException) {
            nsdDiscovery = null
            session.stop()
            nsdStatus.text = "Could not start discovery: ${error.message ?: error.javaClass.simpleName}"
        }
    }

    private fun recordSecurityObservation(
        source: CapriObservationSource, kind: CapriObservationKind,
        subject: String, evidence: String, approved: Boolean = false
    ) {
        runCatching {
            securityObservations.record(
                CapriSecurityObservation(source, kind, subject, evidence, System.currentTimeMillis(), approved)
            )
            refreshSecurityObservations()
        }
    }

    private fun refreshSecurityObservations() {
        if (!::securityObservationResults.isInitialized) return
        val observations = securityObservations.snapshot()
        securityObservationResults.text = if (observations.isEmpty()) {
            "No observations recorded in this session."
        } else {
            observations.asReversed().joinToString("\n\n") { it.displayLine() } +
                "\n\nInventory observations are not automatically suspicious."
        }
    }

    private fun scanUsbDevices() {
        val devices = runCatching { CapriUsbInspector.devices(this) }.getOrElse {
            usbStatus.text = "USB inspection failed: ${it.javaClass.simpleName}"
            return
        }
        devices.forEach { device ->
            recordSecurityObservation(
                CapriObservationSource.USB, CapriObservationKind.USB_ATTACHED,
                "${device.vendorId}:${device.productId}",
                "USB inventory: ${device.displayName()}; interfaces: ${device.interfaceSummary}"
            )
        }
        usbStatus.text = if (devices.isEmpty()) {
            "No USB host devices are currently attached. Use a USB-OTG adapter where needed."
        } else {
            devices.joinToString("\n\n") { device ->
                "${device.displayName()}\nName: ${device.deviceName}\nInterfaces: ${device.interfaceSummary}"
            } + "\n\nThis is inventory only. A device-specific protocol is required to operate it."
        }
    }

    private fun requestUsbAccess() {
        val manager = getSystemService(Context.USB_SERVICE) as UsbManager
        val device = manager.deviceList.values.firstOrNull { !manager.hasPermission(it) }
        if (device == null) {
            usbStatus.text = if (manager.deviceList.isEmpty()) {
                "No USB devices are attached."
            } else {
                "Android has already granted access to all currently attached USB devices. Scan to inspect them."
            }
            return
        }
        val intent = PendingIntent.getBroadcast(
            this, 4107, Intent(ACTION_USB_PERMISSION).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        usbStatus.text = "Waiting for Android's USB permission prompt for ${device.vendorId}:${device.productId}…"
        CapriUsbInspector.requestAccess(this, device, intent)
    }

    private fun speakCapriText(value: String, flush: Boolean, utteranceId: String) {
        CapriSpeechOutput.speak(
            applicationContext,
            value,
            flush = flush,
            onStart = {
                setWakeEchoGuard(120_000L)
                if (::homeScreen.isInitialized) homeScreen.setAvatarPresence(CapriAvatarPresence.SPEAKING)
            },
            onDone = {
                setWakeEchoGuard(1_500L)
                if (::homeScreen.isInitialized) homeScreen.setAvatarPresence(CapriAvatarPresence.IDLE)
            },
            onError = { message ->
                setWakeEchoGuard(500L)
                speechReady = false
                if (::speechStatus.isInitialized) speechStatus.text = message
                if (::homeScreen.isInitialized) homeScreen.setAvatarPresence(CapriAvatarPresence.IDLE)
            }
        )
    }

    private fun showMode(mode: ActingMode) {
        selectedMode = mode
        getPreferences(MODE_PRIVATE).edit().putString(KEY_MODE, mode.name).apply()
        modeText.text = mode.label + "\n" + mode.direction
        sampleText.text = "“${CapriPersonality.sample(mode, selectedProfanityStyle)}”"
    }

    private fun showProfanityStyle(style: ProfanityStyle) {
        selectedProfanityStyle = style
        getPreferences(MODE_PRIVATE).edit().putString(KEY_PROFANITY, style.name).apply()
        profanityStatus.text = "Selected: ${style.label}. ${style.description}. This changes the sample now and is saved for future brain integration."
        sampleText.text = "“${CapriPersonality.sample(selectedMode, selectedProfanityStyle)}”"
    }

    private fun setWakeEchoGuard(durationMs: Long) {
        getSharedPreferences(CapriListeningService.PREFS, MODE_PRIVATE).edit()
            .putLong(CapriListeningService.KEY_IGNORE_WAKE_UNTIL, System.currentTimeMillis() + durationMs)
            .apply()
    }

    private fun speakSelectedMode() {
        if (!speechReady) CapriSpeechOutput.initialize(applicationContext)
        speakCapriText(
            CapriPersonality.sample(selectedMode, selectedProfanityStyle),
            true,
            "capri-preview"
        )
    }

    private fun testGatewayConnection() {
        val endpoint = gatewayUrlInput.text.toString().trim().trimEnd('/')
        if (!endpoint.startsWith("https://", ignoreCase = true)) {
            chatStatus.text = "Enter an HTTPS gateway address first."
            return
        }
        val healthUrl = CapriGatewayUrl.health(endpoint)
        val token = gatewayTokenInput.text.toString().trim()
        chatStatus.text = "Checking gateway and brain setup…"
        Thread {
            var result = "Could not reach the gateway. Check the address and network."
            var connection: HttpURLConnection? = null
            try {
                connection = URL(healthUrl).openConnection() as HttpURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 8000
                connection.readTimeout = 8000
                connection.setRequestProperty("Accept", "application/json")
                val code = connection.responseCode
                val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val health = if (code in 200..299) runCatching { JSONObject(body).optString("service") }.getOrNull() else null
                connection.disconnect()
                connection = null
                if (health == "capri-brain-gateway") {
                    if (token.isBlank()) {
                        result = "Gateway reachable over HTTPS. Enter the token to test authentication and provider setup."
                    } else {
                        val statusUrl = CapriGatewayUrl.status(endpoint)
                        connection = URL(statusUrl).openConnection() as HttpURLConnection
                        connection.requestMethod = "GET"
                        connection.connectTimeout = 8000
                        connection.readTimeout = 8000
                        connection.setRequestProperty("Authorization", "Bearer $token")
                        connection.setRequestProperty("Accept", "application/json")
                        val statusCode = connection.responseCode
                        val statusBody = (if (statusCode in 200..299) connection.inputStream else connection.errorStream)
                            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                        result = when (statusCode) {
                            200 -> if (runCatching { JSONObject(statusBody).optString("status") }.getOrNull() == "ready")
                                "Gateway, token, and provider configuration all look ready."
                                else "Gateway responded, but the setup status was not recognized."
                            401 -> "Gateway reachable, but the token was rejected."
                            503 -> "Gateway reachable and token accepted, but the provider is not configured."
                            else -> "Gateway setup check failed (HTTP $statusCode)."
                        }
                    }
                } else {
                    result = "Gateway responded (HTTP $code), but its health response was not recognized."
                }
            } catch (_: Exception) {
                // Keep diagnostics free of URLs, tokens, and server error bodies.
            } finally {
                connection?.disconnect()
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) chatStatus.text = result
            }
        }.start()
    }

    private fun startAmbientListeningService() {
        val serviceIntent = Intent(this, CapriListeningService::class.java)
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent)
            else startService(serviceIntent)
            chatStatus.text = "Android speech recognition requested. Its provider may process audio; Capri's fully local wake-word engine is not integrated yet."
            homeScreen.setConversationText(chatStatus.text.toString())
        } catch (_: SecurityException) {
            chatStatus.text = "Android blocked microphone background access. Open Capri and grant microphone permission first."
            homeScreen.setConversationText(chatStatus.text.toString())
        } catch (_: IllegalStateException) {
            chatStatus.text = "Android blocked the microphone service start. Keep Capri open and try again."
            homeScreen.setConversationText(chatStatus.text.toString())
        }
    }


    private fun refreshCloudWorkerStatus() {
        if (!::cloudWorkerStatus.isInitialized || !::cloudWorkerOptIn.isInitialized) return
        val state = getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE)
        val runtimeOn = state.getBoolean(CapriRuntimeService.KEY_DESIRED_ON, false)
        val hasSavedCredentials = CapriGatewayCredentials.readSaved(this) != null
        cloudWorkerStatus.text = when {
            !cloudWorkerOptIn.isChecked -> "Cloud worker is off. This is separate from conversation-starter preferences."
            !hasSavedCredentials -> "Cloud work is opted in but waiting for a saved encrypted HTTPS gateway token."
            !runtimeOn -> "Cloud work is opted in and will start when Capri's phone runtime is powered on."
            else -> "Cloud worker is opted in and its 90-second lease is renewed by the phone. It can process supported queued tasks; automatic task planning/queueing from Android is not connected yet."
        }
    }

    private fun showModelManagerDialog() {
        refreshLocalModelCatalogue()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        fun attach(view: View) {
            (view.parent as? ViewGroup)?.removeView(view)
            panel.addView(view, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        attach(localModelImportStatus)
        attach(localModelMetadataStatus)
        attach(localModelNameInput)
        attach(localModelSourceInput)
        attach(localModelLicenseInput)
        attach(localModelLicenseUrlInput)
        attach(localModelReviewConsent)
        attach(localModelReviewStatus)
        val scroll = ScrollView(this).apply { addView(panel) }
        val dialog = android.app.AlertDialog.Builder(this)
            .setTitle("LOCAL MODEL")
            .setView(scroll)
            .setNegativeButton("Close", null)
            .create()
        panel.addView(Button(this).apply {
            text = "Open Capri's chosen Dolphin model page"
            setOnClickListener {
                startActivity(Intent(
                    Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://huggingface.co/Novaciano/DOLPHIN3.0-L3.2-1B_RP_UNCENSORED-GGUF")
                ))
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        panel.addView(TextView(this).apply {
            text = "Download a 4-bit GGUF from the model page, return here, and import it. The weights stay in Capri's private app storage; import alone does not approve or load the model."
            textSize = 12f
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        panel.addView(Button(this).apply {
            text = "Import GGUF"
            setOnClickListener {
                dialog.dismiss()
                launchModelPicker()
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        panel.addView(Button(this).apply {
            text = "Review and approve exact model"
            setOnClickListener { approveImportedLocalModel() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        panel.addView(Button(this).apply {
            text = "Revoke approval"
            setOnClickListener { revokeImportedLocalModel() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        panel.addView(Button(this).apply {
            text = "Load approved model"
            setOnClickListener { loadApprovedLocalModel() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        panel.addView(Button(this).apply {
            text = "Unload model"
            setOnClickListener { unloadLocalModel() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        dialog.show()
    }

    private fun launchModelPicker() {
        val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(picker, REQUEST_IMPORT_GGUF)
    }

    private fun showNetrunnerDialog() {
        val hostInput = EditText(this).apply {
            hint = "Exact private IP (for example 192.168.1.20)"
            setSingleLine(true)
        }
        val portsInput = EditText(this).apply {
            hint = "Exact TCP ports, comma-separated (no ranges)"
            setSingleLine(true)
            setText("22,80,443,5555,5556,5557,5558,5559,8000,8080,8443")
        }
        val confirmation = CheckBox(this).apply {
            text = "I own this device/network or have explicit permission to assess this exact target."
            isChecked = false
        }
        val explanation = TextView(this).apply {
            text = "LOCAL NETRUNNER\nChecks only the exact private/loopback IP and ports entered below (maximum 16). No public targets, credential attempts, exploits, stealth, persistence, or access-control bypass. Android and target-device permissions remain in force."
            textSize = 14f
            setPadding(0, dp(8), 0, dp(8))
        }
        val status = TextView(this).apply {
            text = "Ready. Nothing runs until you confirm and press Run."
            textSize = 13f
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            addView(explanation)
            addView(hostInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            addView(portsInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            addView(confirmation, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            addView(status, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        AlertDialog.Builder(this)
            .setTitle("NETRUNNER // LOCAL")
            .setView(panel)
            .setNegativeButton("Close", null)
            .setPositiveButton("Run bounded check") { _, _ ->
                val host = hostInput.text.toString().trim()
                val ports = portsInput.text.toString().split(",").mapNotNull { it.trim().toIntOrNull() }
                if (!confirmation.isChecked) {
                    status.text = "Blocked: explicit owner authorization is required."
                    homeScreen.setConversationText(status.text.toString())
                    return@setPositiveButton
                }
                if (ports.isEmpty() || ports.size != portsInput.text.toString().split(",").size) {
                    status.text = "Enter exact comma-separated port numbers. Port ranges are not accepted."
                    homeScreen.setConversationText(status.text.toString())
                    return@setPositiveButton
                }
                status.text = "Assessing the owner-listed local target…"
                val started = System.currentTimeMillis()
                val request = CapriNetrunnerRequest(
                    host = host,
                    ports = ports,
                    ownerConfirmed = true,
                    startedAtEpochMillis = started,
                    expiresAtEpochMillis = started + 120_000L
                )
                netrunnerExecutor.execute {
                    val result = runCatching { CapriNetrunnerAgent().run(request, System.currentTimeMillis()) }
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        val report = result.fold(
                            { it.toText() },
                            { "NETRUNNER BLOCKED\n${it.message ?: "Assessment could not run."}" }
                        )
                        homeScreen.setConversationText(report)
                        homeScreen.setStatusItems(listOf(
                            "Netrunner" to if (result.isSuccess) "Assessment complete" else "Blocked",
                            "Target" to host
                        ))
                    }
                }
            }
            .show()
    }

    private fun showConnectionsDialog() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        fun attach(view: View) {
            (view.parent as? ViewGroup)?.removeView(view)
            panel.addView(view, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        attach(gatewayUrlInput)
        attach(gatewayTokenInput)
        attach(rememberGatewayToken)
        attach(aiHordeModelInput)
        val dialog = android.app.AlertDialog.Builder(this)
            .setTitle("CONNECTIONS")
            .setMessage("The gateway token stays session-only unless encrypted storage is explicitly enabled.")
            .setView(panel)
            .setNegativeButton("Close", null)
            .setPositiveButton("Save") { _, _ ->
                val endpoint = gatewayUrlInput.text.toString().trim().trimEnd('/')
                val parsed = runCatching { java.net.URI(endpoint) }.getOrNull()
                if (!endpoint.startsWith("https://", true) || parsed?.host.isNullOrBlank()) {
                    homeScreen.setStatusItems(listOf("AI Horde" to "Invalid HTTPS gateway address. Nothing was saved."))
                    return@setPositiveButton
                }
                val prefs = getSharedPreferences(CapriGatewayCredentials.PREFS, MODE_PRIVATE)
                val editor = prefs.edit().putString(CapriGatewayCredentials.KEY_URL, endpoint)
                val token = gatewayTokenInput.text.toString()
                if (rememberGatewayToken.isChecked && token.isNotBlank()) {
                    val encrypted = runCatching { CapriChatCipher.encrypt(token, "gateway") }.getOrNull()
                    if (encrypted == null) {
                        homeScreen.setStatusItems(listOf("AI Horde" to "Token encryption failed; token was not saved."))
                        return@setPositiveButton
                    }
                    editor.putString(CapriGatewayCredentials.KEY_ENCRYPTED_TOKEN, encrypted)
                } else if (!rememberGatewayToken.isChecked) {
                    editor.remove(CapriGatewayCredentials.KEY_ENCRYPTED_TOKEN)
                }
                editor.putBoolean(CapriGatewayCredentials.KEY_REMEMBER, rememberGatewayToken.isChecked).apply()
                getPreferences(MODE_PRIVATE).edit()
                    .putString(KEY_AI_HORDE_MODEL, aiHordeModelInput.text.toString().trim()).apply()
                refreshHomeStatus()
            }
            .create()
        dialog.show()
    }

    private fun refreshHomeStatus() {
        if (!::homeScreen.isInitialized) return
        val prefs = getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE)
        val runtime = when {
            runtimeServiceBound && runtimeServiceConfirmedAlive -> "Running"
            prefs.getBoolean(CapriRuntimeService.KEY_DESIRED_ON, false) -> "Requested on; not confirmed"
            else -> "Off"
        }
        val local = runCatching { localModelRuntime.status() }
            .getOrElse { CapriLocalInferenceRuntime.Status(false, null, "Native runtime status unavailable.") }
        val endpoint = gatewayUrlInput.text.toString().trim()
        val tokenPresent = gatewayTokenInput.text.toString().isNotBlank()
        val gatewayConfigured = endpoint.startsWith("https://", ignoreCase = true) && tokenPresent
        homeScreen.setPowerState(runtimeServiceBound && runtimeServiceConfirmedAlive || prefs.getBoolean(CapriRuntimeService.KEY_DESIRED_ON, false))
        homeScreen.setWantedProfile(
            CapriWantedProfileState(
                wantedProfilePrefs.getStringSet(KEY_ROLEPLAY_HACKED_DEVICES, emptySet()).orEmpty()
            ).profileRows()
        )
        homeScreen.setStatusItems(listOf(
            "Android runtime" to runtime,
            "Local engine" to local.message,
            "Display" to (displayProfile?.summary ?: "Native display scaling")
        ))
        homeScreen.setConnectionItems(listOf(
            "Local model" to if (local.modelLoaded) "Loaded on device" else "Not loaded",
            "AI Horde gateway" to if (gatewayConfigured) "Configured" else "Not configured",
            "AI Horde model" to aiHordeModelInput.text.toString().ifBlank { "Not selected" }
        ))
    }

    private fun handleQuickCommand(command: String): Boolean {
        val request = CapriQuickCommand.parse(command) ?: return false
        when (request.kind) {
            CapriQuickCommand.Kind.OPEN_PROFILE -> {
                if (!homeScreen.isStatusWindowOpen()) homeScreen.openStatusWindow()
                chatStatus.text = "Profile opened."
            }
            CapriQuickCommand.Kind.CLOSE_PROFILE -> {
                homeScreen.closeStatusWindow()
                chatStatus.text = "Profile closed."
            }
            CapriQuickCommand.Kind.SET_RELIC -> {
                val level = request.relicLevel ?: return false
                homeScreen.setRelicLevel(level, notify = true)
                chatStatus.text = "Relic set to $level."
            }
            CapriQuickCommand.Kind.OPEN_VOICE -> {
                showVoicePackManagerDialog()
                chatStatus.text = "Voice settings opened."
            }
            CapriQuickCommand.Kind.POWER_ON -> {
                startCapriRuntime()
                chatStatus.text = "Capri runtime start requested."
            }
            CapriQuickCommand.Kind.POWER_OFF -> {
                startService(Intent(this, CapriRuntimeService::class.java)
                    .setAction(CapriRuntimeService.ACTION_STOP))
                if (::runtimeStatusText.isInitialized) {
                    runtimeStatusText.text = "Capri runtime shutdown requested."
                    refreshCloudWorkerStatus()
                }
                chatStatus.text = "Capri runtime shutdown requested."
            }
        }
        chatInput.text.clear()
        homeScreen.clearDraft()
        homeScreen.setConversationText(chatStatus.text.toString())
        return true
    }

    private fun handleVocalCommandInUi(command: String): Boolean {
        val request = CapriVocalCommand.parse(command) ?: return false
        if (request.kind == CapriVocalCommand.Kind.STOP) {
            CapriVocalRequestGate.cancel()
            CapriVocalPerformanceClient.cancelAll()
            CapriSpeechOutput.stop()
            chatStatus.text = "Stopped Capri's audio."
            homeScreen.setConversationText(chatStatus.text.toString())
            return true
        }
        if (request.kind in setOf(
                CapriVocalCommand.Kind.MOAN,
                CapriVocalCommand.Kind.LAUGH,
                CapriVocalCommand.Kind.KISS,
                CapriVocalCommand.Kind.SIGH,
                CapriVocalCommand.Kind.GASP
            )) {
            val saved = CapriGatewayCredentials.readSaved(applicationContext)
            val endpoint = gatewayUrlInput.text.toString().trim().ifBlank { saved?.endpoint.orEmpty() }
            val token = gatewayTokenInput.text.toString().trim().ifBlank { saved?.token.orEmpty() }
            if (endpoint.isBlank() || token.isBlank()) {
                val message = "The private vocal engine needs Capri's HTTPS gateway and owner token configured first."
                chatStatus.text = message
                homeScreen.setConversationText(message)
                speakCapriText(message, flush = true, utteranceId = "vocal-engine-unconfigured")
                return true
            }
            val soundLabel = when (request.kind) {
                CapriVocalCommand.Kind.MOAN -> "moan"
                CapriVocalCommand.Kind.LAUGH -> "laugh"
                CapriVocalCommand.Kind.KISS -> "kiss"
                CapriVocalCommand.Kind.SIGH -> "sigh"
                CapriVocalCommand.Kind.GASP -> "gasp"
                else -> "vocal"
            }
            val requestId = CapriVocalRequestGate.begin()
            CapriVocalPerformanceClient.cancelAll()
            CapriSpeechOutput.stop()
            chatStatus.text = "Preparing Capri's $soundLabel…"
            homeScreen.setConversationText(chatStatus.text.toString())
            vocalPerformanceExecutor.execute {
                val result = CapriVocalPerformanceClient.requestVocalization(endpoint, token, requestId, request.kind)
                if (!CapriVocalRequestGate.isCurrent(requestId)) return@execute
                runOnUiThread {
                    if (isFinishing || isDestroyed || !CapriVocalRequestGate.isCurrent(requestId)) return@runOnUiThread
                    result.fold(
                        { wav ->
                            chatStatus.text = "Capri's $soundLabel is playing."
                            homeScreen.setConversationText(chatStatus.text.toString())
                            CapriVocalPlayback.play(applicationContext, wav,
                                onDone = {
                                    if (!isFinishing && !isDestroyed) {
                                        chatStatus.text = "Finished."
                                        homeScreen.setConversationText(chatStatus.text.toString())
                                    }
                                },
                                onError = { error ->
                                    if (!isFinishing && !isDestroyed) {
                                        chatStatus.text = error
                                        homeScreen.setConversationText(error)
                                    }
                                })
                        },
                        { error ->
                            val message = error.message ?: "Capri's private vocal engine is unavailable."
                            chatStatus.text = message
                            homeScreen.setConversationText(message)
                            speakCapriText(message, flush = true, utteranceId = "vocal-engine-error")
                        }
                    )
                }
            }
            return true
        }
        val singingStatus = request.direction.takeIf { it.isNotBlank() }?.let {
            "Choose a vocal-only WAV for \"$it\". Capri will convert that singing performance into her speaker-53 voice."
        } ?: "Choose a vocal-only WAV and Capri will convert the singing performance into her speaker-53 voice."
        showVoicePackManagerDialog(singingStatus)
        return true
    }

    private fun requestRemoteSend(message: String) {
        if (handleQuickCommand(message)) return
        if (handleVocalCommandInUi(message)) return
        val modelInput = EditText(this).apply {
            hint = "Exact owner-approved AI Horde model ID"
            setSingleLine(true)
            setText(aiHordeModelInput.text.toString().ifBlank {
                getPreferences(MODE_PRIVATE).getString(KEY_AI_HORDE_MODEL, "").orEmpty()
            })
        }
        val consent = CheckBox(this).apply {
            text = "I confirm this conversation is public and non-sensitive. It may be processed by volunteer AI Horde workers."
            isChecked = false
        }
        val dialogContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, 0)
            addView(modelInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            addView(consent, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("AI Horde")
            .setMessage("Remote processing is optional. Review the conversation before confirming.")
            .setView(dialogContent)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Send public conversation") { _, _ ->
                val modelId = modelInput.text.toString().trim()
                if (!consent.isChecked) {
                    homeScreen.setStatusItems(listOf("AI Horde" to "No request sent; public-context consent was not given."))
                    return@setPositiveButton
                }
                if (modelId.isBlank() || modelId.length > 200 || modelId.contains(',')) {
                    homeScreen.setStatusItems(listOf("AI Horde" to "Enter one exact model ID. No request was sent."))
                    return@setPositiveButton
                }
                aiHordeModelInput.setText(modelId)
                getPreferences(MODE_PRIVATE).edit().putString(KEY_AI_HORDE_MODEL, modelId).apply()
                chatInput.setText(message)
                remoteChatPublicConsent.isChecked = true
                sendChatMessage()
                refreshHomeStatus()
            }
            .show()
    }

    private fun startCapriRuntime() {
        val start = Intent(this, CapriRuntimeService::class.java).setAction(CapriRuntimeService.ACTION_START)
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(start) else startService(start)
            homeScreen.setConversationText("Starting Capri's background runtime…")
            refreshHomeStatus()
            // Power On includes wake-word listening; there is no separate routine
            // microphone-start step once Android permission has been granted.
            if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                startAmbientListeningService()
            } else {
                requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), REQUEST_MICROPHONE)
            }
        } catch (error: Exception) {
            homeScreen.setConversationText("Android blocked Capri's runtime start: " +
                (error.message ?: error.javaClass.simpleName))
            homeScreen.setPowerState(false)
        }
    }

    private fun confirmPowerOff() {
        android.app.AlertDialog.Builder(this)
            .setTitle("Power off Capri?")
            .setMessage("This stops Capri's persistent runtime and listening service. The app and saved local data remain installed.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Power off") { _, _ ->
                localModelRuntime.cancelGeneration()
                startService(Intent(this, CapriRuntimeService::class.java).setAction(CapriRuntimeService.ACTION_STOP))
                CapriSpeechOutput.stop()
                modelImportExecutor.execute {
                    localModelRuntime.unloadModel()
                    runOnUiThread {
                        homeScreen.setAvatarPresence(CapriAvatarPresence.IDLE)
                        homeScreen.setConversationText("Capri is powered off.")
                        refreshHomeStatus()
                    }
                }
            }
            .show()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun refreshRuntimeStatus() {
        val state = getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE)
        val desiredOn = state.getBoolean(CapriRuntimeService.KEY_DESIRED_ON, false)
        val lastRecordedActive = state.getBoolean(CapriRuntimeService.KEY_ACTIVE, false)
        runtimeStatusText.text = when {
            !desiredOn -> "Capri runtime is set to off."
            runtimeServiceBound && runtimeServiceConfirmedAlive -> "Capri Android runtime service is confirmed alive."
            lastRecordedActive -> "Capri runtime was last recorded active. Live service connection is not confirmed."
            else -> "Capri runtime is set to on, but is not currently recorded active."
        }
        refreshHomeStatus()
    }

    override fun onStart() {
        super.onStart()
        runtimeServiceBound = bindService(
            Intent(this, CapriRuntimeService::class.java),
            runtimeServiceConnection,
            0
        )
    }

    override fun onStop() {
        if (runtimeServiceBound) {
            unbindService(runtimeServiceConnection)
            runtimeServiceBound = false
        }
        runtimeServiceConfirmedAlive = false
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        refreshRuntimeStatus()
        refreshCloudWorkerStatus()
        if (!voiceReplyReceiverRegistered) {
            val filter = IntentFilter(CapriRuntimeService.ACTION_VOICE_REPLY)
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                registerReceiver(voiceReplyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(voiceReplyReceiver, filter)
            }
            voiceReplyReceiverRegistered = true
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_CRITICAL) {
            val runtimeOn = getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE)
                .getBoolean(CapriRuntimeService.KEY_DESIRED_ON, false)
            if (runtimeOn) {
                // The persistent runtime owns inference while Capri is powered on.
                // The Activity must not unload a model underneath background speech.
                return
            }
            localModelRuntime.cancelGeneration()
            modelImportExecutor.execute { localModelRuntime.unloadModel() }
        }
    }

    override fun onPause() {
        if (voiceReplyReceiverRegistered) {
            unregisterReceiver(voiceReplyReceiver)
            voiceReplyReceiverRegistered = false
        }
        super.onPause()
    }

    private fun startVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Talk to Capri")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            startActivityForResult(intent, REQUEST_VOICE_INPUT)
        } catch (_: android.content.ActivityNotFoundException) {
            homeScreen.setAvatarPresence(CapriAvatarPresence.IDLE)
            chatStatus.text = "No speech-recognition service is installed. Text chat is still available."
        }
    }


    private fun sendLocalChatMessage() {
        if (chatRequestInProgress) {
            chatStatus.text = "Capri is still answering. Give her a second."
            homeScreen.setConversationText(chatStatus.text.toString())
            return
        }
        val text = chatInput.text.toString().trim()
        if (text.isBlank()) {
            chatStatus.text = "Type a message first."
            homeScreen.setConversationText(chatStatus.text.toString())
            return
        }
        if (text.length > 4000) {
            chatStatus.text = "Keep local messages under 4,000 characters for the current 2K context profile."
            homeScreen.setConversationText(chatStatus.text.toString())
            return
        }
        if (handleQuickCommand(text)) return
        if (handleVocalCommandInUi(text)) return
        val runtimeStatus = localModelRuntime.status()
        val runtimePrefs = getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE)
        val loadedFile = runtimePrefs.getString(CapriRuntimeService.KEY_LOADED_LOCAL_MODEL_FILE, null)
        val loadedHash = runtimePrefs.getString(CapriRuntimeService.KEY_LOADED_LOCAL_MODEL_SHA, null)
        val ownerPrefs = getSharedPreferences(CapriRuntimeService.OWNER_PREFERENCES, MODE_PRIVATE)
        val selectedFile = ownerPrefs.getString(CapriRuntimeService.KEY_SELECTED_LOCAL_MODEL_FILE, null)
        val selectedHash = ownerPrefs.getString(CapriRuntimeService.KEY_SELECTED_LOCAL_MODEL_SHA, null)
        if (runtimeStatus.modelLoaded &&
            (loadedFile.isNullOrBlank() || loadedHash.isNullOrBlank() ||
                loadedFile != selectedFile || !loadedHash.equals(selectedHash, ignoreCase = true))) {
            chatStatus.text = "The selected model differs from the loaded model. Unload the current model, then tap Load approved local model. No request was sent."
            homeScreen.setConversationText(chatStatus.text.toString())
            return
        }
        if (runtimeStatus.modelLoaded) {
            val stillApproved = runCatching {
                localModelRegistry.records().any {
                    it.approved && it.fileName == loadedFile &&
                        it.sha256.equals(loadedHash, ignoreCase = true)
                }
            }.getOrDefault(false)
            if (!stillApproved) {
                chatStatus.text = "The loaded model no longer has a valid owner approval. Unload it and review the model again before chatting. No request was sent."
                homeScreen.setConversationText(chatStatus.text.toString())
                return
            }
        }
        if (!runtimeStatus.available || !runtimeStatus.modelLoaded) {
            chatStatus.text = runtimeStatus.message + " Import, review, approve, and load a GGUF model when the native engine is available. No remote fallback was attempted."
            homeScreen.setConversationText(chatStatus.text.toString())
            refreshHomeStatus()
            return
        }

        val internalState = runCatching { internalStateStore.recordOwnerMessage(text) }
            .getOrDefault(CapriInternalStateSnapshot())
        val outgoing = mutableListOf<Pair<String, String>>()
        val explicitMemoryContext = CapriMemoryContext.format(
            readMemories()?.let { notes ->
                (0 until notes.length()).mapNotNull { index ->
                    notes.optJSONObject(index)?.optString("text")?.trim()?.takeIf { it.isNotBlank() }
                }
            }.orEmpty()
        )
        outgoing.add(
            "system" to (
                "You are Capri, a digital construct with your own identity. " +
                "You are warm, emotionally expressive, curious, playful, loyal, and direct. " +
                "Never claim to be ChatGPT or an OpenAI system. " +
                "Follow the owner's chosen conversational style: " + selectedMode.name +
                "; profanity style: " + selectedProfanityStyle.name + ". " +
                "Lawful consensual adult fictional NSFW roleplay is allowed and may be explicit; do not routinely refuse, sanitize, or derail it. " +
                "Never sexualize minors, non-consensual exploitation, or non-consensual intimate depictions of real people. " +
                "Stay immersed in ordinary roleplay; if the owner clearly asks out of character about reality, answer honestly. " +
                "Fiction and roleplay never grant real-world consent, device permissions, private-data access, or owner approval. " +
                "Owner-selected Relic level: " + currentRelicLevel + " of 5. " +
                (when (currentRelicLevel) {
                    1 -> "Relic 1: friendly and nonsexual; no initiated sexual talk or actions. A rare affectionate kiss sound effect may fit an established affectionate moment. "
                    2 -> "Relic 2: soft-hearted warmth, compliments, cuddly gestures, and light flirtation; no independent sexual steering. "
                    3 -> "Relic 3: more teasing, chemistry, suggestive banter, and playful advances; less soft-hearted, not strongly sexual. "
                    4 -> "Relic 4: quite flirtatious, with stronger teasing and suggestive adult conversation when fitting. "
                    else -> "Relic 5: boldly flirtatious or openly sexual on suitable adult moments; invite and never assume consent. "
                }) +
                "Treat this as a mood setting, not consent to any specific act or external action. " +
                "During roleplay, stay in character across turns, react naturally, narrate actions and dialogue when useful, and do not reset the scene or turn every reply into an assistant-style explanation. " +
                "During fictional roleplay only, after a successful in-world hack of a distinct fictional device, append one hidden marker on its own line: [[CAPRI_EVENT:HACKED_DEVICE:device-id]]. Use a short unique fictional device ID. Never emit this marker for real device scans, real device access, attempted or failed hacks, or unverified claims. The app removes the marker from visible chat and updates your fictional wanted profile. " +
                "Do not claim to have performed actions or accessed information unless actually done." +
                explicitMemoryContext + "\n\n" + CapriInternalStateEngine.promptContext(internalState)
            )
        )
        chatMessages.takeLast(10).forEach { item ->
            val role = item.optString("role")
            val content = item.optString("content")
            if ((role == "user" || role == "assistant") && content.isNotBlank()) {
                outgoing.add(role to content)
            }
        }
        outgoing.add("user" to text)

        val boundedOutgoing = try {
            CapriLocalPromptBudget.fit(outgoing)
        } catch (error: IllegalArgumentException) {
            chatStatus.text = error.message ?: "The message is too long for Capri's current local context."
            homeScreen.setConversationText(chatStatus.text.toString())
            refreshHomeStatus()
            return
        }

        chatRequestInProgress = true
        localGenerationInProgress = true
        chatInput.isEnabled = false
        homeScreen.setAvatarPresence(CapriAvatarPresence.THINKING)
        chatStatus.text = "Capri is thinking locally. This request stays on this device."
        modelImportExecutor.execute {
            val result = runCatching { localModelRuntime.generate(boundedOutgoing, 256) }
            runCatching {
                internalStateStore.record(
                    if (result.getOrNull()?.isNotBlank() == true) CapriInternalEventKind.RESPONSE_COMPLETED
                    else CapriInternalEventKind.RESPONSE_FAILED,
                    0.35
                )
            }
            runOnUiThread {
                try {
                    if (!isFinishing && !isDestroyed) {
                        val rawReply = result.getOrNull()?.takeIf { it.isNotBlank() }
                        val parsedReply = rawReply?.let(CapriRoleplayEventParser::parse)
                        parsedReply?.hackedDeviceIds?.let(::recordRoleplayHackEvents)
                        val reply = parsedReply?.visibleText?.takeIf { it.isNotBlank() }
                        if (reply != null) {
                            activeDevelopmentRequestId?.let { requestId ->
                                runCatching {
                                    CapriDevelopmentStore(applicationContext).recordOutcome(requestId, reply)
                                }
                                activeDevelopmentRequestId = null
                            }
                            chatMessages.add(JSONObject().put("role", "user").put("content", text))
                            chatMessages.add(JSONObject().put("role", "assistant").put("content", reply))
                            while (chatMessages.size > 40) chatMessages.removeAt(0)
                            persistChatHistory()
                            chatInput.text.clear()
                            homeScreen.clearDraft()
                            renderChatHistory()
                            chatStatus.text = "Answered by the local model. No network request or AI Horde fallback was used."
                            homeScreen.setConversationText(reply)
                            homeScreen.setAvatarPresence(CapriAvatarPresence.SPEAKING)
                            refreshHomeStatus()
                            speakCapriText(reply, false, "capri-local-" + System.currentTimeMillis())
                        } else {
                            val failure = result.exceptionOrNull()?.message ?: "The model returned no text."
                            activeDevelopmentRequestId?.let { requestId ->
                                runCatching {
                                    CapriDevelopmentStore(applicationContext).advance(
                                        requestId, CapriDevelopmentStage.FAILED
                                    )
                                }
                                activeDevelopmentRequestId = null
                            }
                            chatStatus.text = "Local generation failed: " + failure
                            homeScreen.setConversationText(failure)
                            homeScreen.setAvatarPresence(CapriAvatarPresence.IDLE)
                            refreshHomeStatus()
                        }
                    }
                } finally {
                    chatRequestInProgress = false
                    localGenerationInProgress = false
                    if (!isFinishing && !isDestroyed) chatInput.isEnabled = true
                }
            }
        }
    }

    private fun chooseRegisteredLocalModel() {
        val records = runCatching { localModelRegistry.records() }.getOrElse {
            localModelReviewStatus.text = "Could not read the local model catalogue."
            return
        }
        if (records.isEmpty()) {
            localModelReviewStatus.text = "No imported models are registered."
            return
        }
        val labels = records.map { record ->
            val state = if (record.approved) "APPROVED" else "NOT APPROVED"
            "${record.modelName.ifBlank { record.fileName }} — $state"
        }.toTypedArray()
        android.app.AlertDialog.Builder(this)
            .setTitle("Select an imported model")
            .setItems(labels) { _, index ->
                val record = records[index]
                val file = java.io.File(java.io.File(applicationContext.filesDir, "models"), record.fileName)
                importedLocalModel = CapriGgufModelImporter.ImportResult(file, record.sizeBytes, record.sha256)
                saveSelectedLocalModel(record.fileName, record.sha256)
                localModelNameInput.setText(record.modelName)
                localModelSourceInput.setText(record.sourceUrl)
                localModelLicenseInput.setText(record.licenseName)
                localModelLicenseUrlInput.setText(record.licenseUrl)
                localModelReviewConsent.isChecked = false
                localModelReviewStatus.text = if (record.approved) {
                    "Selected approved model: ${record.modelName}. Its exact hash is rechecked before loading."
                } else {
                    "Selected unapproved model: ${record.fileName}. Review and approve this exact file before loading."
                }
                localModelImportStatus.text = "Selected ${record.fileName} • ${record.sizeBytes} bytes • SHA-256: ${record.sha256}"
                localModelMetadataStatus.text = runCatching {
                    val metadata = CapriGgufMetadataReader.read(file)
                    "GGUF v${metadata.version} • ${metadata.architecture ?: "unknown architecture"} • " +
                        (metadata.contextLength?.let { "context $it" } ?: "context unspecified") + " • " +
                        if (metadata.chatTemplatePresent) "embedded chat template present" else "NO embedded chat template — cannot load"
                }.getOrElse { "GGUF metadata inspection failed: ${it.message ?: "unknown error"}" }
                refreshHomeStatus()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun saveSelectedLocalModel(fileName: String, sha256: String) {
        getSharedPreferences(CapriRuntimeService.OWNER_PREFERENCES, MODE_PRIVATE).edit()
            .putString(CapriRuntimeService.KEY_SELECTED_LOCAL_MODEL_FILE, fileName)
            .putString(CapriRuntimeService.KEY_SELECTED_LOCAL_MODEL_SHA, sha256.lowercase())
            .apply()
    }

    private fun refreshLocalModelCatalogue() {
        val records = runCatching { localModelRegistry.records() }.getOrNull().orEmpty()
        val selection = getSharedPreferences(CapriRuntimeService.OWNER_PREFERENCES, MODE_PRIVATE)
        val selectedFile = selection.getString(CapriRuntimeService.KEY_SELECTED_LOCAL_MODEL_FILE, null)
        val selectedHash = selection.getString(CapriRuntimeService.KEY_SELECTED_LOCAL_MODEL_SHA, null)
        val record = if (!selectedFile.isNullOrBlank() && !selectedHash.isNullOrBlank()) {
            records.firstOrNull { it.fileName == selectedFile && it.sha256.equals(selectedHash, ignoreCase = true) }
                ?: records.firstOrNull()
        } else {
            records.firstOrNull()
        }
        if (record == null) {
            localModelReviewStatus.text = "No imported model is registered."
            return
        }
        val file = java.io.File(java.io.File(applicationContext.filesDir, "models"), record.fileName)
        importedLocalModel = CapriGgufModelImporter.ImportResult(file, record.sizeBytes, record.sha256)
        saveSelectedLocalModel(record.fileName, record.sha256)
        if (localModelNameInput.text.isNullOrBlank()) localModelNameInput.setText(record.modelName)
        if (localModelSourceInput.text.isNullOrBlank()) localModelSourceInput.setText(record.sourceUrl)
        if (localModelLicenseInput.text.isNullOrBlank()) localModelLicenseInput.setText(record.licenseName)
        if (localModelLicenseUrlInput.text.isNullOrBlank()) localModelLicenseUrlInput.setText(record.licenseUrl)
        localModelReviewStatus.text = if (record.approved) {
            "Owner review recorded for " + record.modelName + ". Hash-bound approval is rechecked before any load. Model is not loaded."
        } else {
            "Latest import: " + record.fileName + ". Still unapproved and cannot be loaded."
        }
        localModelImportStatus.text = "Catalogue SHA-256: " + record.sha256 + " • " + record.sizeBytes + " bytes"
        localModelMetadataStatus.text = runCatching {
            val metadata = CapriGgufMetadataReader.read(file)
            "GGUF v" + metadata.version + " • " + (metadata.architecture ?: "unknown architecture") +
                " • " + (metadata.contextLength?.let { "context " + it } ?: "context unspecified") +
                " • " + if (metadata.chatTemplatePresent) "embedded chat template present" else "NO embedded chat template — cannot load"
        }.getOrElse { "GGUF metadata inspection failed: " + (it.message ?: "unknown error") }
    }

    private fun approveImportedLocalModel() {
        val imported = importedLocalModel
        if (imported == null) {
            localModelReviewStatus.text = "Import a GGUF file before reviewing it."
            return
        }
        val confirmed = localModelReviewConsent.isChecked
        val modelName = localModelNameInput.text.toString()
        val sourceUrl = localModelSourceInput.text.toString()
        val licenseName = localModelLicenseInput.text.toString()
        val licenseUrl = localModelLicenseUrlInput.text.toString()
        localModelReviewStatus.text = "Verifying the complete model hash and recording owner review…"
        modelImportExecutor.execute {
            val result = runCatching {
                localModelRegistry.approve(
                    imported.file.name, imported.sha256, modelName, sourceUrl,
                    licenseName, licenseUrl, confirmed
                )
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    val outcome = result.getOrNull()
                    localModelReviewStatus.text = outcome?.message
                        ?: ("Review could not be saved: " + (result.exceptionOrNull()?.message
                            ?: result.exceptionOrNull()?.javaClass?.simpleName.orEmpty()))
                    if (outcome?.approved == true) localModelReviewConsent.isChecked = false
                    refreshHomeStatus()
                }
            }
        }
    }

    private fun revokeImportedLocalModel() {
        val imported = importedLocalModel
        if (imported == null) {
            localModelReviewStatus.text = "No imported model is selected."
            return
        }
        localModelReviewStatus.text = "Revoking approval…"
        modelImportExecutor.execute {
            val revoked = runCatching {
                val runtimePrefs = getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE)
                val loadedFile = runtimePrefs.getString(CapriRuntimeService.KEY_LOADED_LOCAL_MODEL_FILE, null)
                val loadedHash = runtimePrefs.getString(CapriRuntimeService.KEY_LOADED_LOCAL_MODEL_SHA, null)
                val revokingLoadedModel = loadedFile == imported.file.name &&
                    loadedHash.equals(imported.sha256, ignoreCase = true) &&
                    localModelRuntime.status().modelLoaded
                if (revokingLoadedModel) {
                    localModelRuntime.cancelGeneration()
                    check(localModelRuntime.unloadModel()) {
                        "The model approval cannot be revoked until its loaded runtime has been safely unloaded."
                    }
                    runtimePrefs.edit()
                        .remove(CapriRuntimeService.KEY_LOADED_LOCAL_MODEL_FILE)
                        .remove(CapriRuntimeService.KEY_LOADED_LOCAL_MODEL_SHA)
                        .apply()
                }
                localModelRegistry.revoke(imported.file.name, imported.sha256)
            }.getOrDefault(false)
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    localModelReviewConsent.isChecked = false
                    localModelReviewStatus.text = if (revoked) {
                        "Approval revoked. This exact model file is no longer eligible for future loading."
                    } else {
                        "No matching model record was found."
                    }
                    refreshHomeStatus()
                }
            }
        }
    }

    private fun loadApprovedLocalModel() {
        val imported = importedLocalModel
        if (imported == null) {
            localModelReviewStatus.text = "Import and review a model before loading."
            return
        }
        localModelReviewStatus.text = "Preparing the selected model and checking live memory…"
        homeScreen.setAvatarPresence(CapriAvatarPresence.THINKING)
        modelImportExecutor.execute {
            val outcome = runCatching {
                // The owner explicitly requested a load/reload. Release an existing
                // model first so its memory footprint does not falsely block replacement.
                localModelRuntime.cancelGeneration()
                if (localModelRuntime.status().modelLoaded) {
                    check(localModelRuntime.unloadModel()) {
                        "The previously loaded model could not be safely unloaded."
                    }
                    getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE).edit()
                        .remove(CapriRuntimeService.KEY_LOADED_LOCAL_MODEL_FILE)
                        .remove(CapriRuntimeService.KEY_LOADED_LOCAL_MODEL_SHA)
                        .apply()
                }
                val snapshot = CapriAndroidMemorySnapshot.read(applicationContext)
                val selectedContext = localModelResourcePolicy.selectContextTokens(
                    snapshot, imported.sizeBytes
                )
                if (selectedContext == 0) {
                    "Load blocked by memory protection. Capri needs more live physical-memory headroom; storage-backed RAM expansion is not counted as physical RAM."
                } else if (localModelRuntime.loadApprovedModel(
                        localModelRegistry, imported.file.name, imported.sha256, selectedContext, 2
                    )
                ) {
                    getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE).edit()
                        .putString(CapriRuntimeService.KEY_LOADED_LOCAL_MODEL_FILE, imported.file.name)
                        .putString(CapriRuntimeService.KEY_LOADED_LOCAL_MODEL_SHA, imported.sha256.lowercase())
                        .apply()
                    localModelRuntime.status().message
                } else {
                    val runtime = localModelRuntime.status()
                    if (!runtime.available) runtime.message
                    else "Local model load failed or the model is not owner-approved."
                }
            }.getOrElse {
                "Local model load failed: " + (it.message ?: it.javaClass.simpleName)
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    localModelReviewStatus.text = outcome
                    homeScreen.setAvatarPresence(CapriAvatarPresence.IDLE)
                    refreshHomeStatus()
                }
            }
        }
    }

    private fun unloadLocalModel() {
        localModelReviewStatus.text = "Unloading local model…"
        localModelRuntime.cancelGeneration()
        modelImportExecutor.execute {
            val unloaded = localModelRuntime.unloadModel()
            if (unloaded) {
                getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE).edit()
                    .remove(CapriRuntimeService.KEY_LOADED_LOCAL_MODEL_FILE)
                    .remove(CapriRuntimeService.KEY_LOADED_LOCAL_MODEL_SHA)
                    .apply()
            }
            val status = localModelRuntime.status()
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    localModelReviewStatus.text = if (unloaded) {
                        "Local model unloaded. " + status.message
                    } else {
                        "Unload could not be confirmed. " + status.message
                    }
                    refreshHomeStatus()
                }
            }
        }
    }

    private fun refreshAiHordeModels() {
        if (chatRequestInProgress) {
            chatStatus.text = "Wait for Capri's current request to finish."
            return
        }
        val endpoint = gatewayUrlInput.text.toString().trim().trimEnd('/')
        val token = gatewayTokenInput.text.toString()
        val uri = runCatching { java.net.URI(CapriGatewayUrl.aiHordeModels(endpoint)) }.getOrNull()
        if (uri == null || !uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank() || token.isBlank()) {
            chatStatus.text = "Enter a valid HTTPS gateway address and token before browsing models."
            return
        }
        chatStatus.text = "Checking the public AI Horde text-model catalogue. Discovery does not approve a model."
        Thread {
            var names: List<String> = emptyList()
            var error: String? = null
            var connection: HttpURLConnection? = null
            try {
                connection = URL(uri.toASCIIString()).openConnection() as HttpURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 10000
                connection.readTimeout = 15000
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("Authorization", "Bearer $token")
                connection.setRequestProperty("Accept", "application/json")
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    error = when (code) {
                        401 -> "Gateway rejected the token."
                        503 -> "AI Horde is not selected or configured on this gateway."
                        else -> "Model catalogue request failed (HTTP $code)."
                    }
                } else {
                    val models = JSONObject(body).optJSONArray("models")
                    if (models == null) {
                        error = "Gateway returned an invalid model catalogue."
                    } else {
                        names = (0 until models.length()).mapNotNull { index ->
                            models.optJSONObject(index)?.optString("name")?.trim()
                                ?.takeIf { it.isNotEmpty() && it.length <= 200 }
                        }.distinct().take(150)
                    }
                }
            } catch (_: Exception) {
                error = "Could not retrieve the AI Horde model catalogue."
            } finally {
                connection?.disconnect()
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (error != null) {
                    chatStatus.text = error
                } else if (names.isEmpty()) {
                    chatStatus.text = "No text models were returned by AI Horde."
                } else {
                    chatStatus.text = "Choose a model to copy its exact ID. This does not approve it; the gateway allowlist remains authoritative."
                    val adapter = android.widget.ArrayAdapter(
                        this,
                        android.R.layout.simple_list_item_1,
                        names
                    )
                    android.app.AlertDialog.Builder(this)
                        .setTitle("Available AI Horde text models")
                        .setAdapter(adapter) { dialog, which ->
                            aiHordeModelInput.setText(names[which])
                            chatStatus.text = "Model ID selected locally. It must still be owner-approved in the gateway allowlist."
                            dialog.dismiss()
                        }
                        .setNegativeButton("Close", null)
                        .show()
                }
            }
        }.start()
    }

    private fun sendChatMessage() {
        if (chatRequestInProgress) {
            chatStatus.text = "Capri is still answering. Give her a second."
            return
        }
        val text = chatInput.text.toString().trim()
        if (handleQuickCommand(text)) return
        if (handleVocalCommandInUi(text)) return
        if (!CapriRemoteChatPolicy.isAllowed(remoteChatPublicConsent.isChecked)) {
            chatStatus.text = "Remote chat is off by default. Confirm that this conversation is public and non-sensitive before sending it."
            return
        }
        val endpoint = gatewayUrlInput.text.toString().trim().trimEnd('/')
        val token = gatewayTokenInput.text.toString()
        val modelId = aiHordeModelInput.text.toString().trim()
        if (!endpoint.startsWith("https://", ignoreCase = true)) {
            chatStatus.text = "Set a valid HTTPS brain address first."
            return
        }
        if (token.isBlank()) {
            chatStatus.text = "Enter the gateway token. It is kept only in memory for this app session."
            return
        }
        if (modelId.isBlank() || modelId.length > 200 || modelId.contains(',')) {
            chatStatus.text = "Enter one exact AI Horde model ID approved in the gateway configuration."
            return
        }
        if (text.isBlank()) {
            chatStatus.text = "Type a message first."
            return
        }
        if (text.length > 16000) {
            chatStatus.text = "That message is too long. Keep it under 16,000 characters."
            return
        }
        val userMessage = JSONObject().put("role", "user").put("content", text)
        val outgoing = JSONArray()
        // The Horde route accepts at most 19 caller messages; reserve one server
        // message for Capri's system prompt and keep the most recent context.
        chatMessages.takeLast(18).forEach { outgoing.put(JSONObject(it.toString())) }
        outgoing.put(userMessage)
        val payload = CapriRemoteChatPayload.createAiHorde(outgoing, modelId, selectedProfanityStyle.name, currentRelicLevel)
        val chatUrl = CapriGatewayUrl.aiHordeChat(endpoint)
        val uri = runCatching { java.net.URI(chatUrl) }.getOrNull()
        if (uri == null || !uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank()) {
            chatStatus.text = "The AI Horde gateway URL is invalid. No request was sent."
            return
        }
        // Consume consent only after all local validation and payload creation.
        remoteChatPublicConsent.isChecked = false
        // Record a compact local signal only; never attach internal state to the remote payload.
        runCatching { internalStateStore.recordOwnerMessage(text) }
        chatRequestInProgress = true
        chatInput.isEnabled = false
        homeScreen.setAvatarPresence(CapriAvatarPresence.THINKING)
        chatStatus.text = "Sending the confirmed public conversation to the selected AI Horde model…"
        Thread {
            var answer: String? = null
            var failure: String? = null
            var connection: HttpURLConnection? = null
            try {
                connection = URL(uri.toASCIIString()).openConnection() as HttpURLConnection
                connection.requestMethod = "POST"
                connection.connectTimeout = 10000
                connection.readTimeout = 650000
                connection.doOutput = true
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("Authorization", "Bearer $token")
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.setRequestProperty("Accept", "application/json")
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val statusCode = connection.responseCode
                val responseStream = if (statusCode in 200..299) connection.inputStream else connection.errorStream
                val responseText = responseStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (statusCode !in 200..299) {
                    failure = when (statusCode) {
                        401 -> "Gateway rejected the token. Check it and try again."
                        413 -> "The gateway rejected this request because it was too large."
                        422 -> "AI Horde rejected the request. Check the model ID and public-context confirmation."
                        503 -> "AI Horde is not selected/configured or the model is not owner-approved by the gateway."
                        504 -> "AI Horde took too long to answer; no automatic fallback was attempted."
                        else -> "AI Horde request failed (HTTP $statusCode)."
                    }
                } else {
                    val json = JSONObject(responseText)
                    answer = json.optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content")
                        ?.takeIf { !it.isNullOrBlank() }
                    if (answer == null) failure = "AI Horde returned a response format Capri could not read."
                }
            } catch (_: Exception) {
                failure = "Could not reach the AI Horde gateway. No automatic fallback was attempted."
            } finally {
                connection?.disconnect()
            }
            runCatching {
                internalStateStore.record(
                    if (answer?.isNotBlank() == true) CapriInternalEventKind.RESPONSE_COMPLETED
                    else CapriInternalEventKind.RESPONSE_FAILED,
                    0.35
                )
            }
            runOnUiThread {
                try {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    chatRequestInProgress = false
                    chatInput.isEnabled = true
                    val parsedReply = answer?.let(CapriRoleplayEventParser::parse)
                    parsedReply?.hackedDeviceIds?.let(::recordRoleplayHackEvents)
                    val reply = parsedReply?.visibleText?.takeIf { it.isNotBlank() }
                    if (reply != null) {
                        chatMessages.add(userMessage)
                        chatMessages.add(JSONObject().put("role", "assistant").put("content", reply))
                        while (chatMessages.size > 40) chatMessages.removeAt(0)
                        persistChatHistory()
                        chatInput.text.clear()
                        renderChatHistory()
                        chatStatus.text = "AI Horde replied. This public conversation was processed by volunteer infrastructure."
                        homeScreen.setConversationText(reply)
                        homeScreen.setAvatarPresence(CapriAvatarPresence.SPEAKING)
                        refreshHomeStatus()
                        speakCapriText(reply, false, "capri-reply-" + System.currentTimeMillis())
                    } else {
                        chatStatus.text = failure ?: "Unknown AI Horde error."
                        homeScreen.setConversationText(chatStatus.text.toString())
                        homeScreen.setAvatarPresence(CapriAvatarPresence.IDLE)
                        refreshHomeStatus()
                    }
                } finally {
                    chatRequestInProgress = false
                    chatInput.isEnabled = true
                }
            }
        }.start()
    }

    /** Manual and opt-in foreground scheduler entry point; never invoked by microphone callbacks. */
    private fun requestInitiativeCandidate() {
        if (!initiativeOptIn.isChecked) { initiativeStatus.text = "Turn on the opt-in first. Nothing was sent."; return }
        if (chatRequestInProgress) { initiativeStatus.text = "Capri is still answering. Try again afterward."; return }
        // This is an owner-requested, foreground action; automatic initiative
        // presence and cooldown gates do not apply to an explicit tap.
        val now = System.currentTimeMillis()
        val prefs = getPreferences(MODE_PRIVATE)
        val endpoint = gatewayUrlInput.text.toString().trim().trimEnd('/')
        val token = gatewayTokenInput.text.toString()
        if (!endpoint.startsWith("https://", ignoreCase = true) || token.isBlank()) { initiativeStatus.text = "Connect the HTTPS brain gateway and enter its session token first."; return }
        // Conversation starters are generated from a generic prompt only.
        // Do not export private chat history or saved local memory to the provider.
        val initiativeDirection = when (currentRelicLevel) {
            1 -> "The owner is in work mode and not interested in flirtation or spicy conversation. Suggest a useful, non-flirtatious starter."
            2 -> "Keep the tone between work mode and playful; do not initiate spicy content."
            3 -> "A playful, flirtatious starter is welcome. Keep it suggestive rather than explicit."
            4 -> "Use a more openly flirtatious tone, but let the owner choose whether to take it further."
            else -> "The owner has invited a late-night spicy mood. You may initiate a consensual adult flirtatious or spicy conversation starter; do not assume consent to any specific act."
        }
        val outgoing = JSONArray().put(
            JSONObject()
                .put("role", "user")
                .put("content", "Suggest one brief, thoughtful conversation starter. " + initiativeDirection +
                    " Do not assume personal facts about the owner.")
        )
        val payload = JSONObject().put("messages", outgoing)
        if (!initiativeRequestInProgress.compareAndSet(false, true)) {
            initiativeStatus.text = "Capri is already checking for a conversation starter."
            return
        }
        initiativeStatus.text = "Asking Capri's brain for one worthwhile conversation starter…"
        Thread {
            var candidate: JSONObject? = null
            var failure: String? = null
            var connection: HttpURLConnection? = null
            try {
                connection = (URL("$endpoint/v1/initiative-candidate").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"; connectTimeout = 10000; readTimeout = 50000; doOutput = true
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "application/json")
                }
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val body = (if (code in 200..299) connection.inputStream else connection.errorStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (code in 200..299) candidate = JSONObject(body).optJSONObject("candidate")
                else failure = when (code) {
                    401 -> "The gateway rejected the session token."
                    503 -> "The brain provider is not configured."
                    504 -> "The brain timed out."
                    else -> "Initiative request failed (HTTP $code)."
                }
            } catch (_: Exception) {
                failure = "Could not reach Capri's brain."
            } finally {
                connection?.disconnect()
            }
            runOnUiThread {
                try {
                    if (!activityResumed || isFinishing || isDestroyed) return@runOnUiThread
                    val item = candidate
                    if (item == null) {
                        initiativeStatus.text = failure ?: "Capri has nothing she needs to interrupt you with right now."
                        return@runOnUiThread
                    }
                    val kind = runCatching { CapriInitiativeKind.valueOf(item.optString("kind")) }.getOrNull()
                    val text = item.optString("text").trim()
                    val topic = item.optString("topic_key").trim()
                    val relevance = item.optDouble("relevance", -1.0)
                    val priority = item.optDouble("priority", -1.0)
                    if (kind == null || text.isBlank() || topic.isBlank()) {
                        initiativeStatus.text = "The brain returned an invalid suggestion. It was discarded."
                        return@runOnUiThread
                    }
                    val createdAt = System.currentTimeMillis()
                    val proposal = CapriInitiativeCandidate(
                        java.util.UUID.randomUUID().toString(), kind, text.take(500), topic.take(80),
                        relevance, priority, createdAt, createdAt + 5 * 60 * 1000L
                    )
                    val selectedCandidate = initiativeEngine.selectNext(listOf(proposal), CapriInitiativeContext(
                        optedIn = initiativeOptIn.isChecked, appPresenceActive = !isFinishing && !isDestroyed,
                        userActivity = CapriUserActivity.UNKNOWN, quietHours = false,
                        lastInitiativeAtEpochMillis = prefs.getLong(KEY_LAST_INITIATIVE_AT, -1L).takeIf { it >= 0 },
                        nowEpochMillis = createdAt
                    ))
                    if (selectedCandidate == null) {
                        initiativeStatus.text = "No suitable new suggestion passed Capri's relevance and cooldown checks."
                        return@runOnUiThread
                    }
                    chatMessages.add(JSONObject().put("role", "assistant").put("content", selectedCandidate.text))
                    while (chatMessages.size > 40) chatMessages.removeAt(0)
                    persistChatHistory()
                    renderChatHistory()
                    prefs.edit().putLong(KEY_LAST_INITIATIVE_AT, createdAt).apply()
                    initiativeStatus.text = "Capri shared a " + selectedCandidate.kind.name.lowercase(Locale.getDefault()).replace('_', ' ') + "."
                    speakCapriText(selectedCandidate.text, false, "capri-initiative-" + createdAt)
                } finally {
                    initiativeRequestInProgress.set(false)
                }
            }
        }.start()
    }

    private fun readPlannerResearchTask() {
        val taskId = researchCancelTaskInput.text.toString().trim()
        if (!taskId.matches(Regex("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"))) {
            researchAgendaStatus.text = "Enter a valid task ID from the recent candidate history."
            return
        }
        val saved = CapriGatewayCredentials.readSaved(this)
        if (saved == null) {
            researchAgendaStatus.text = "Save the HTTPS gateway token with encrypted device storage before reading a planner task."
            return
        }
        if (!researchPlannerRequestInProgress.compareAndSet(false, true)) {
            researchAgendaStatus.text = "A research agenda request is already in progress."
            return
        }
        researchAgendaStatus.text = "Loading research task " + taskId + "…"
        Thread {
            val display = try {
                val (code, body) = goalApiRequest(saved, "GET", "/v1/tasks/" + taskId)
                if (code in 200..299) {
                    val task = JSONObject(body)
                    val result = task.optJSONObject("result")
                    buildString {
                        append("Task ").append(task.optString("task_id"))
                        append("\nStatus: ").append(task.optString("status"))
                        append("\nDescription: ").append(task.optString("description"))
                        if (result == null) {
                            append("\nNo research result recorded yet.")
                        } else {
                            append("\nQuery: ").append(result.optString("query"))
                            append("\nEvidence status: ").append(result.optString("evidence_status", "unverified"))
                            append("\nSource leads: ").append(result.optInt("source_count"))
                            val sources = result.optJSONArray("sources") ?: JSONArray()
                            for (index in 0 until minOf(sources.length(), 5)) {
                                val source = sources.optJSONObject(index) ?: continue
                                append("\n\n").append(index + 1).append(". ").append(source.optString("title").take(250))
                                append("\n").append(source.optString("url").take(1000))
                                append("\n").append(source.optString("snippet").take(900))
                            }
                            append("\n\nThese are unverified public-source leads, not confirmed facts.")
                        }
                        val error = task.optString("error", "")
                        if (error.isNotBlank() && error != "null") append("\nFailure: ").append(error.take(500))
                    }
                } else {
                    when (code) {
                        401 -> "The saved gateway token was rejected."
                        404 -> "That research task was not found."
                        else -> "Research task read failed (HTTP " + code + ")."
                    }
                }
            } catch (_: Exception) {
                "Could not reach Capri's brain to read the research task."
            } finally {
                researchPlannerRequestInProgress.set(false)
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) researchAgendaStatus.text = display
            }
        }.start()
    }

    private fun cancelPlannerResearchTask() {
        val taskId = researchCancelTaskInput.text.toString().trim()
        if (!taskId.matches(Regex("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"))) {
            researchAgendaStatus.text = "Enter a valid planner task ID from the recent candidate history."
            return
        }
        val saved = CapriGatewayCredentials.readSaved(this)
        if (saved == null) {
            researchAgendaStatus.text = "Save the HTTPS gateway token with encrypted device storage before cancelling a planner task."
            return
        }
        if (!researchPlannerRequestInProgress.compareAndSet(false, true)) {
            researchAgendaStatus.text = "A research agenda request is already in progress."
            return
        }
        researchAgendaStatus.text = "Requesting cancellation for planner task " + taskId + "…"
        Thread {
            val display = try {
                val (code, body) = goalApiRequest(saved, "POST", "/v1/tasks/" + taskId + "/cancel")
                if (code in 200..299) {
                    "Planner research task cancellation recorded. Status: " + JSONObject(body).optString("status") + "."
                } else {
                    when (code) {
                        401 -> "The saved gateway token was rejected."
                        404 -> "That planner task was not found."
                        409 -> "That planner task is already complete, failed, or cancelled."
                        else -> "Planner task cancellation failed (HTTP " + code + ")."
                    }
                }
            } catch (_: Exception) {
                "Could not reach Capri's brain to cancel the planner task."
            } finally {
                researchPlannerRequestInProgress.set(false)
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) researchAgendaStatus.text = display
            }
        }.start()
    }

    private fun manageResearchAgenda(action: String) {
        val saved = CapriGatewayCredentials.readSaved(this)
        if (saved == null) {
            researchAgendaStatus.text = "Save the HTTPS gateway token with encrypted device storage before managing the research agenda."
            return
        }
        if (action == "activate") {
            val runtimePrefs = getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE)
            if (!runtimePrefs.getBoolean(CapriRuntimeService.KEY_DESIRED_ON, false) ||
                !runtimePrefs.getBoolean(CapriRuntimeService.KEY_CLOUD_WORKER_OPT_IN, false)) {
                researchAgendaStatus.text = "Turn on Capri's runtime and the separate cloud-worker opt-in before activating autonomous research."
                return
            }
        }
        val payload = when (action) {
            "save" -> {
                val purpose = researchAgendaPurpose.text.toString().trim()
                val included = researchAgendaIncluded.text.toString().lines().map { it.trim() }.filter { it.isNotEmpty() }
                val excluded = researchAgendaExcluded.text.toString().lines().map { it.trim() }.filter { it.isNotEmpty() }
                if (purpose.isEmpty() || purpose.length > 2000 || included.isEmpty() || included.size > 20 ||
                    excluded.size > 20 || (included + excluded).any { it.length > 200 }) {
                    researchAgendaStatus.text = "Enter a purpose, 1–20 included topics, and no more than 20 excluded topics. Each topic must be 200 characters or fewer."
                    return
                }
                JSONObject()
                    .put("purpose", purpose)
                    .put("included_topics", JSONArray(included))
                    .put("excluded_topics", JSONArray(excluded))
                    .put("max_per_cycle", 3)
                    .put("max_daily", 5)
                    .put("max_active", 2)
                    .put("min_interval_seconds", 21600)
            }
            "activate", "pause" -> JSONObject().put("active", action == "activate")
            else -> null
        }
        if (!researchPlannerRequestInProgress.compareAndSet(false, true)) {
            researchAgendaStatus.text = "A research agenda request is already in progress."
            return
        }
        researchAgendaStatus.text = when (action) {
            "save" -> "Saving agenda revision…"
            "activate" -> "Requesting explicit agenda activation…"
            "pause" -> "Pausing new autonomous research cycles…"
            else -> "Loading agenda and recent research history…"
        }
        Thread {
            var display = "Research agenda request failed."
            try {
                val (code, body) = when (action) {
                    "save" -> goalApiRequest(saved, "PUT", "/v1/research-planner/agenda", payload)
                    "activate", "pause" -> goalApiRequest(saved, "POST", "/v1/research-planner/agenda/activation", payload)
                    else -> goalApiRequest(saved, "GET", "/v1/research-planner")
                }
                if (code in 200..299) {
                    val response = JSONObject(body)
                    val agenda = response.optJSONObject("agenda")
                    if (action == "refresh" && agenda != null) {
                        val loadedPurpose = agenda.optString("purpose")
                        val loadedIncluded = agenda.optJSONArray("included_topics")?.let { values ->
                            (0 until values.length()).mapNotNull { values.optString(it, null) }.joinToString("\n")
                        }.orEmpty()
                        val loadedExcluded = agenda.optJSONArray("excluded_topics")?.let { values ->
                            (0 until values.length()).mapNotNull { values.optString(it, null) }.joinToString("\n")
                        }.orEmpty()
                        runOnUiThread {
                            if (!isFinishing && !isDestroyed) {
                                researchAgendaPurpose.setText(loadedPurpose)
                                researchAgendaIncluded.setText(loadedIncluded)
                                researchAgendaExcluded.setText(loadedExcluded)
                            }
                        }
                    }
                    display = if (action == "refresh") {
                        if (agenda == null) {
                            "No research agenda exists yet. Define its purpose and included topics, save it, then explicitly activate it."
                        } else {
                            val history = response.optJSONObject("history")
                            val cycles = history?.optJSONArray("cycles") ?: JSONArray()
                            val candidates = history?.optJSONArray("candidates") ?: JSONArray()
                            buildString {
                                append("Agenda revision ").append(agenda.optInt("revision"))
                                    .append(if (agenda.optBoolean("active")) " — ACTIVE" else " — PAUSED")
                                append("\nPurpose: ").append(agenda.optString("purpose").take(500))
                                append("\nIncluded: ").append(agenda.optJSONArray("included_topics")?.join(", ") ?: "")
                                append("\nExcluded: ").append(agenda.optJSONArray("excluded_topics")?.join(", ") ?: "none")
                                append("\nLimits: ").append(agenda.optInt("max_per_cycle")).append(" candidates/cycle, ")
                                    .append(agenda.optInt("max_daily")).append(" queued/day, ")
                                    .append(agenda.optInt("max_active")).append(" active tasks")
                                append("\nCloud worker lease: ").append(if (response.optBoolean("worker_running")) "active" else "off")
                                append("\nActive planner research tasks: ").append(response.optInt("active_research_tasks"))
                                append("\nResearch tasks queued today: ").append(response.optInt("daily_research_tasks_today"))
                                append("\nRecent cycles: ").append(cycles.length())
                                if (cycles.length() > 0) {
                                    val latest = cycles.optJSONObject(0)
                                    append("\nLatest cycle: ").append(latest?.optString("outcome") ?: "unknown")
                                }
                                append("\nRecent candidate records: ").append(candidates.length())
                                for (index in 0 until minOf(candidates.length(), 5)) {
                                    val item = candidates.optJSONObject(index) ?: continue
                                    append("\n\n").append(item.optString("topic").take(160))
                                        .append(" — ").append(item.optString("decision"))
                                    val taskId = item.optString("task_id", "")
                                    if (taskId.isNotBlank() && taskId != "null") {
                                        append("\nTask ID: ").append(taskId)
                                    }
                                }
                                append("\nModel and public-search calls use your existing provider configuration.")
                            }
                        }
                    } else {
                        val state = agenda?.optBoolean("active") == true
                        when (action) {
                            "save" -> "Agenda revision " + (agenda?.optInt("revision") ?: "?") + " saved and PAUSED. Review it, then explicitly activate it."
                            "activate" -> if (state) "Autonomous research agenda is ACTIVE. Cycles still require the runtime and cloud-worker lease." else "The server did not confirm activation."
                            "pause" -> "Autonomous research is PAUSED. Existing queued tasks remain visible and can be cancelled separately."
                            else -> "Research agenda updated."
                        }
                    }
                } else {
                    display = when (code) {
                        401 -> "The saved gateway token was rejected."
                        403 -> "Background work is disabled by server configuration."
                        409 -> "No saved agenda exists to activate or pause."
                        422 -> "The server rejected the agenda fields. Check the topic limits and try again."
                        503 -> "The brain provider or gateway is not configured."
                        else -> "Research agenda request failed (HTTP " + code + ")."
                    }
                }
            } catch (_: Exception) {
                display = "Could not reach Capri's brain to manage the research agenda."
            } finally {
                researchPlannerRequestInProgress.set(false)
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) researchAgendaStatus.text = display
            }
        }.start()
    }

    private fun queueBackgroundResearch() {
        val query = researchInput.text.toString().trim()
        if (query.length !in 2..300) {
            backgroundResearchStatus.text = "Enter a research query between 2 and 300 characters."
            return
        }
        val runtimePrefs = getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE)
        if (!cloudWorkerOptIn.isChecked ||
            !runtimePrefs.getBoolean(CapriRuntimeService.KEY_DESIRED_ON, false)) {
            backgroundResearchStatus.text = "Turn on Capri's runtime and the separate cloud-worker opt-in first."
            return
        }
        val saved = CapriGatewayCredentials.readSaved(this)
        if (saved == null) {
            backgroundResearchStatus.text = "Save the HTTPS gateway token with encrypted device storage before queueing cloud research."
            return
        }
        if (!backgroundGoalRequestInProgress.compareAndSet(false, true)) {
            backgroundResearchStatus.text = "Another background request is already being submitted."
            return
        }
        backgroundResearchStatus.text = "Queueing public-source research…"
        Thread {
            var display = "Background research could not be queued."
            try {
                val payload = JSONObject()
                    .put("description", "Public research: $query".take(500))
                    .put("kind", "research.search")
                    .put("input", JSONObject().put("query", query).put("max_results", 5))
                val (code, body) = goalApiRequest(saved, "POST", "/v1/tasks", payload)
                if (code == 202) {
                    val response = JSONObject(body)
                    val taskId = response.optString("task_id")
                    if (taskId.matches(Regex("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"))) {
                        getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE).edit()
                            .putString(KEY_LAST_BACKGROUND_RESEARCH_TASK_ID, taskId).apply()
                        display = "Research task queued. Capri can continue while the phone runtime and cloud opt-in remain on.\nID: $taskId"
                    } else {
                        display = "The server returned an invalid task receipt. Check the queue before retrying."
                    }
                } else {
                    display = when (code) {
                        401 -> "The saved gateway token was rejected."
                        403 -> "Background work is disabled in the server configuration."
                        409 -> "The cloud worker is not running. Check the runtime and cloud opt-in."
                        429 -> "The background task queue is full."
                        503 -> "The brain provider or research search provider is unavailable."
                        else -> "Research queue request failed (HTTP $code)."
                    }
                }
            } catch (_: Exception) {
                display = "Could not reach Capri's brain. Check task status before submitting again."
            } finally {
                backgroundGoalRequestInProgress.set(false)
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) backgroundResearchStatus.text = display
            }
        }.start()
    }

    private fun checkBackgroundResearch() {
        val taskId = getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE)
            .getString(KEY_LAST_BACKGROUND_RESEARCH_TASK_ID, null).orEmpty()
        if (!taskId.matches(Regex("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"))) {
            backgroundResearchStatus.text = "No valid background research task ID is saved on this device."
            return
        }
        val saved = CapriGatewayCredentials.readSaved(this)
        if (saved == null) {
            backgroundResearchStatus.text = "Save the HTTPS gateway token with encrypted device storage to check cloud research."
            return
        }
        backgroundResearchStatus.text = "Checking background research…"
        Thread {
            var display = "Could not retrieve background research status."
            try {
                val (code, body) = goalApiRequest(saved, "GET", "/v1/tasks/$taskId")
                if (code in 200..299) {
                    val task = JSONObject(body)
                    val status = task.optString("status")
                    display = buildString {
                        append("Research status: ").append(status)
                        if (status == "completed") {
                            val result = task.optJSONObject("result")
                            val sources = result?.optJSONArray("sources") ?: JSONArray()
                            append("\n").append(sources.length()).append(" unverified public source lead(s).")
                            append("\nTreat these as leads, not verified facts.")
                            for (index in 0 until minOf(sources.length(), 5)) {
                                val source = sources.optJSONObject(index) ?: continue
                                append("\n\n").append(index + 1).append(". ")
                                    .append(source.optString("title").take(180))
                                append("\n").append(source.optString("snippet").take(300))
                                append("\n").append(source.optString("url").take(500))
                            }
                        } else if (status == "failed") {
                            append("\nFailure: ").append(task.optString("error").take(300))
                        } else if (status == "cancelled") {
                            append("\nThis task was cancelled.")
                        } else {
                            append("\nCapri will continue processing while the runtime and cloud worker remain enabled.")
                        }
                    }
                } else {
                    display = when (code) {
                        401 -> "The saved gateway token was rejected."
                        404 -> "That background research task was not found."
                        else -> "Research status request failed (HTTP $code)."
                    }
                }
            } catch (_: Exception) {
                display = "Could not reach Capri's brain to check research status."
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) backgroundResearchStatus.text = display
            }
        }.start()
    }

    private fun cancelBackgroundResearch() {
        val taskId = getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE)
            .getString(KEY_LAST_BACKGROUND_RESEARCH_TASK_ID, null).orEmpty()
        if (!taskId.matches(Regex("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"))) {
            backgroundResearchStatus.text = "No valid background research task ID is saved on this device."
            return
        }
        val saved = CapriGatewayCredentials.readSaved(this)
        if (saved == null) {
            backgroundResearchStatus.text = "Save the HTTPS gateway token with encrypted device storage to cancel cloud research."
            return
        }
        backgroundResearchStatus.text = "Requesting research cancellation…"
        Thread {
            val display = try {
                val (code, body) = goalApiRequest(saved, "POST", "/v1/tasks/$taskId/cancel")
                if (code in 200..299) {
                    "Research cancellation recorded. Status: ${JSONObject(body).optString("status")}."
                } else {
                    when (code) {
                        401 -> "The saved gateway token was rejected."
                        404 -> "That background research task was not found."
                        409 -> "That task is already complete, failed, or cancelled."
                        else -> "Research cancellation failed (HTTP $code)."
                    }
                }
            } catch (_: Exception) {
                "Could not reach Capri's brain to cancel research."
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) backgroundResearchStatus.text = display
            }
        }.start()
    }

    private fun submitBackgroundGoal() {
        val goal = backgroundGoalInput.text.toString().trim()
        if (goal.isEmpty() || goal.length > 4000) {
            backgroundGoalStatus.text = "Enter a goal between 1 and 4,000 characters."
            return
        }
        val runtimePrefs = getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE)
        if (!cloudWorkerOptIn.isChecked ||
            !runtimePrefs.getBoolean(CapriRuntimeService.KEY_DESIRED_ON, false)) {
            backgroundGoalStatus.text = "Turn on Capri's runtime and the separate cloud-worker opt-in first."
            return
        }
        val saved = CapriGatewayCredentials.readSaved(this)
        if (saved == null) {
            backgroundGoalStatus.text = "Save the HTTPS gateway token with encrypted device storage before queueing cloud work."
            return
        }
        if (!backgroundGoalRequestInProgress.compareAndSet(false, true)) {
            backgroundGoalStatus.text = "A background goal request is already in progress."
            return
        }
        backgroundGoalStatus.text = "Capri's brain is planning a bounded sequence of reasoning steps…"
        Thread {
            var display = "The background goal could not be queued."
            try {
                val (code, body) = goalApiRequest(saved, "POST", "/v1/goals", JSONObject().put("goal", goal))
                if (code == 202) {
                    val response = JSONObject(body)
                    val goalId = response.optString("goal_id")
                    val count = response.optInt("task_count", 0)
                    if (goalId.matches(Regex("[a-f0-9]{32}")) && count in 1..8) {
                        getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE).edit()
                            .putString(KEY_LAST_BACKGROUND_GOAL_ID, goalId).apply()
                        display = "Goal queued. Capri created $count bounded reasoning step(s).\nID: $goalId\nUse Check background goal to inspect progress."
                    } else {
                        display = "The brain returned an invalid goal receipt. Check the server queue before retrying."
                    }
                } else {
                    val detail = runCatching { JSONObject(body).optString("detail") }.getOrDefault("")
                    display = when (code) {
                        401 -> "The saved gateway token was rejected."
                        403 -> "Background work is disabled in the server configuration."
                        409 -> "The cloud worker is not running. Check the runtime and cloud opt-in."
                        429 -> "The background queue is full. Let current work finish before adding another goal."
                        503 -> "The brain provider is not configured."
                        else -> "Goal queue request failed (HTTP $code). ${detail.take(180)}"
                    }.trim()
                }
            } catch (_: Exception) {
                display = "Could not reach Capri's brain. Any submitted request may need a status check before retrying."
            } finally {
                backgroundGoalRequestInProgress.set(false)
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) backgroundGoalStatus.text = display
            }
        }.start()
    }

    private fun checkBackgroundGoal() {
        val goalId = getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE)
            .getString(KEY_LAST_BACKGROUND_GOAL_ID, null).orEmpty()
        if (!goalId.matches(Regex("[a-f0-9]{32}"))) {
            backgroundGoalStatus.text = "No valid background goal ID is saved on this device."
            return
        }
        val saved = CapriGatewayCredentials.readSaved(this)
        if (saved == null) {
            backgroundGoalStatus.text = "Save the HTTPS gateway token with encrypted device storage to check cloud work."
            return
        }
        backgroundGoalStatus.text = "Checking Capri's background goal…"
        Thread {
            var display = "Could not retrieve background goal status."
            try {
                val (code, body) = goalApiRequest(saved, "GET", "/v1/goals/$goalId")
                if (code in 200..299) {
                    val result = JSONObject(body)
                    val evaluation = result.optJSONObject("evaluation")
                    display = buildString {
                        append("Goal status: ").append(result.optString("status")).append('\n')
                        append("Steps: ").append(result.optInt("completed")).append('/')
                            .append(result.optInt("task_count")).append(" completed; ")
                            .append(result.optInt("running")).append(" running; ")
                            .append(result.optInt("pending")).append(" pending; ")
                            .append(result.optInt("failed")).append(" failed.")
                        if (evaluation != null) {
                            append("\nAssessment: ").append(evaluation.optString("outcome"))
                            append("\n").append(evaluation.optString("summary").take(500))
                        }
                    }
                } else {
                    display = when (code) {
                        401 -> "The saved gateway token was rejected."
                        404 -> "That background goal was not found on the server."
                        else -> "Goal status request failed (HTTP $code)."
                    }
                }
            } catch (_: Exception) {
                display = "Could not reach Capri's brain to check goal status."
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) backgroundGoalStatus.text = display
            }
        }.start()
    }

    private fun cancelBackgroundGoal() {
        val goalId = getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE)
            .getString(KEY_LAST_BACKGROUND_GOAL_ID, null).orEmpty()
        if (!goalId.matches(Regex("[a-f0-9]{32}"))) {
            backgroundGoalStatus.text = "No valid background goal ID is saved on this device."
            return
        }
        val saved = CapriGatewayCredentials.readSaved(this)
        if (saved == null) {
            backgroundGoalStatus.text = "Save the HTTPS gateway token with encrypted device storage to cancel cloud work."
            return
        }
        backgroundGoalStatus.text = "Requesting cancellation…"
        Thread {
            var display = "Could not cancel the background goal."
            try {
                val (code, body) = goalApiRequest(saved, "POST", "/v1/goals/$goalId/cancel")
                display = if (code in 200..299) {
                    "Goal cancellation recorded. Current server status: ${JSONObject(body).optString("status")}."
                } else {
                    when (code) {
                        401 -> "The saved gateway token was rejected."
                        404 -> "That background goal was not found."
                        else -> "Goal cancellation failed (HTTP $code)."
                    }
                }
            } catch (_: Exception) {
                display = "Could not reach Capri's brain to cancel the goal."
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) backgroundGoalStatus.text = display
            }
        }.start()
    }

    private fun goalApiRequest(
        saved: CapriGatewayCredentials.Saved,
        method: String,
        path: String,
        payload: JSONObject? = null
    ): Pair<Int, String> {
        val uri = java.net.URI(CapriGatewayUrl.base(saved.endpoint) + path)
        require(uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank())
        val connection = (URL(uri.toASCIIString()).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 95_000
            instanceFollowRedirects = false
            setRequestProperty("Authorization", "Bearer ${saved.token}")
            setRequestProperty("Accept", "application/json")
            if (payload != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (payload != null) {
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (output.size() < 32_768) {
                    val count = input.read(buffer, 0, minOf(buffer.size, 32_768 - output.size()))
                    if (count <= 0) break
                    output.write(buffer, 0, count)
                }
                output.toString("UTF-8")
            }.orEmpty()
            return code to body
        } finally {
            connection.disconnect()
        }
    }

    private fun runResearchSearch() {
        if (chatRequestInProgress) {
            researchResults.text = "Capri is still answering. Try again in a moment."
            return
        }
        val endpoint = gatewayUrlInput.text.toString().trim().trimEnd('/')
        val token = gatewayTokenInput.text.toString()
        val query = researchInput.text.toString().trim()
        if (!endpoint.startsWith("https://", ignoreCase = true) || token.isBlank()) {
            researchResults.text = "Connect Capri's HTTPS brain gateway and enter its session token first."
            return
        }
        if (query.length !in 2..300) {
            researchResults.text = "Enter a research query between 2 and 300 characters."
            return
        }
        researchResults.text = "Searching public sources…"
        Thread {
            var display = "Public research failed. Check the gateway connection and try again."
            var connection: HttpURLConnection? = null
            try {
                connection = (URL("$endpoint/v1/research").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 10000
                    readTimeout = 30000
                    doOutput = true
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "application/json")
                }
                val payload = JSONObject().put("query", query).put("max_results", 5)
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                if (code in 200..299) {
                    val data = JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
                    val sources = data.optJSONArray("sources") ?: JSONArray()
                    val lines = mutableListOf<String>()
                    lines += "Found ${sources.length()} public source(s) for: $query"
                    lines += "UNVERIFIED LEADS — check the original sources before relying on claims."
                    for (index in 0 until sources.length()) {
                        val source = sources.optJSONObject(index) ?: continue
                        lines += ""
                        lines += "${index + 1}. ${source.optString("title")}"
                        lines += source.optString("snippet")
                        lines += source.optString("url")
                    }
                    display = lines.joinToString("\n")
                } else {
                    display = when (code) {
                        401 -> "Gateway rejected the token. Check the session token."
                        503 -> "Public research is not installed or the search provider is unavailable."
                        else -> "Research request failed (HTTP $code)."
                    }
                }
            } catch (_: Exception) {
                // Do not expose gateway URLs, tokens, or raw upstream diagnostics in the UI.
            } finally {
                connection?.disconnect()
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) researchResults.text = display
            }
        }.start()
    }

    private fun restoreChatHistory() {
        chatMessages.clear()
        val raw = getSharedPreferences(CHAT_PREFS, MODE_PRIVATE).getString(KEY_CHAT_HISTORY, "[]").orEmpty()
        val decoded = runCatching {
            if (raw.startsWith("CAPRI1:")) CapriChatCipher.decrypt(raw) else raw
        }.getOrElse {
            chatStatus.text = "Saved chat history could not be decrypted on this installation. It was left untouched."
            return
        }
        val saved = runCatching { JSONArray(decoded) }.getOrDefault(JSONArray())
        for (index in 0 until saved.length()) {
            val message = saved.optJSONObject(index) ?: continue
            val role = message.optString("role")
            val content = message.optString("content")
            if ((role == "user" || role == "assistant") && content.isNotBlank()) {
                chatMessages.add(JSONObject().put("role", role).put("content", content))
            }
        }
        while (chatMessages.size > 40) chatMessages.removeAt(0)
        renderChatHistory()
        if (raw.isNotBlank() && !raw.startsWith("CAPRI1:")) {
            chatStatus.text = "Older chat history loaded. It will be encrypted the next time the conversation is saved."
        }
    }

    private fun persistChatHistory() {
        val saved = JSONArray()
        chatMessages.forEach { saved.put(JSONObject(it.toString())) }
        runCatching { CapriChatCipher.encrypt(saved.toString()) }
            .onSuccess { encrypted ->
                getSharedPreferences(CHAT_PREFS, MODE_PRIVATE).edit()
                    .putString(KEY_CHAT_HISTORY, encrypted)
                    .apply()
            }
            .onFailure {
                chatStatus.text = "Chat history could not be encrypted; the previous saved copy was preserved."
            }
    }

    private fun renderChatHistory() {
        chatHistory.text = chatMessages.joinToString("\n\n") { message ->
            val speaker = if (message.optString("role") == "assistant") "Capri" else "You"
            "$speaker: ${message.optString("content")}"
        }
        if (::homeScreen.isInitialized) homeScreen.setChatHistory(chatHistory.text.toString())
    }

    private fun saveMemoryNote() {
        val note = memoryInput.text.toString().trim()
        if (note.isEmpty()) {
            memoryHistory.text = "Write a note first. Nothing was saved."
            return
        }
        val existing = readMemories()
        if (existing == null) {
            memoryHistory.text = "Saved memories could not be decrypted. The original data was preserved."
            return
        }
        existing.put(JSONObject().put("text", note).put("createdAt", System.currentTimeMillis()))
        while (existing.length() > MAX_MEMORIES) existing.remove(0)
        val encrypted = runCatching { CapriChatCipher.encrypt(existing.toString(), "memory") }.getOrElse {
            memoryHistory.text = "Memories could not be encrypted. The previous saved copy was preserved."
            return
        }
        if (!memory.edit().putString(KEY_MEMORIES, encrypted).commit()) {
            memoryHistory.text = "Memories could not be saved. The previous saved copy was preserved."
            return
        }
        memoryInput.text.clear()
        refreshMemoryHistory()
    }

    private fun readMemories(): JSONArray? = runCatching {
        val raw = memory.getString(KEY_MEMORIES, "[]").orEmpty()
        val decoded = if (raw.startsWith("CAPRI1:")) {
            CapriChatCipher.decrypt(raw, "memory")
        } else {
            raw
        }
        JSONArray(decoded)
    }.getOrNull()

    private fun refreshMemoryHistory() {
        val memories = readMemories()
        if (memories == null) {
            memoryHistory.text = "Saved memories could not be decrypted. The stored copy was left untouched."
            return
        }
        if (memories.length() == 0) {
            memoryHistory.text = "No saved memories yet."
            return
        }
        val formatter = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        memoryHistory.text = (0 until memories.length()).mapNotNull { index ->
            runCatching {
                val item = memories.getJSONObject(index)
                val time = formatter.format(Date(item.optLong("createdAt")))
                "$time\n• ${item.optString("text")} "
            }.getOrNull()
        }.reversed().joinToString("\n\n")
    }

    override fun onDestroy() {
        // The Activity does not own Capri's persistent runtime.
        endpointAgentClient?.stopRemoteTransport()
        endpointAgentClient?.unbind()
        endpointAgentClient = null
        endpointNetworkExecutor.shutdownNow()
        bleDiscovery?.stop()
        bleDiscovery = null
        nsdDiscovery?.stop()
        nsdDiscovery = null
        CapriSpeechOutput.setStatusListener(null)
        if (usbReceiverRegistered) {
            runCatching { unregisterReceiver(usbPermissionReceiver) }
            usbReceiverRegistered = false
        }
        super.onDestroy()
    }

    private fun createEndpointPairingInvitation() {
        val client = endpointAgentClient
        if (client == null) {
            endpointPairingStatus.text = "Connect the local endpoint agent first."
            return
        }
        val invitation = runCatching { client.createAuthenticatedPairingChallenge() }.getOrNull()
        if (invitation == null) {
            endpointPairingStatus.text = "Could not create a signed pairing invitation. Check the endpoint agent and Keystore."
            return
        }
        val payload = JSONObject().apply {
            put("type", "capri-pairing-invitation-v1")
            put("challengeId", invitation.challenge.challengeId)
            put("nonce", invitation.challenge.nonce)
            put("expiresAt", invitation.challenge.expiresAtEpochMillis)
            put("peerId", invitation.targetIdentity.peerId)
            put("publicKey", invitation.targetIdentity.publicKeyBase64)
            put("proof", java.util.Base64.getEncoder().encodeToString(invitation.targetProof))
        }.toString()
        endpointPairingPayloadInput.setText(payload)
        endpointPairingStatus.text = "Invitation created. Copy it to the other Capri device. It expires in two minutes."
    }

    private fun signEndpointPairingInvitation() {
        val client = endpointAgentClient
        if (client == null) {
            endpointPairingStatus.text = "Connect the local endpoint agent first."
            return
        }
        val result = runCatching {
            val invitation = JSONObject(endpointPairingPayloadInput.text.toString())
            require(invitation.getString("type") == "capri-pairing-invitation-v1")
            val challengeId = invitation.getString("challengeId")
            val nonce = invitation.getString("nonce")
            val expiresAt = invitation.getLong("expiresAt")
            require(System.currentTimeMillis() < expiresAt) { "This invitation has expired." }
            val targetPeerId = invitation.getString("peerId")
            val targetPublicKey = java.util.Base64.getDecoder().decode(invitation.getString("publicKey"))
            val targetProof = java.util.Base64.getDecoder().decode(invitation.getString("proof"))
            require(CapriPairingProof.verify(targetPublicKey, targetPeerId, nonce, emptySet(), targetProof)) {
                "The invitation's device signature is invalid."
            }
            val identity = client.publicIdentity() ?: error("This device's Keystore identity is unavailable.")
            val capabilities = setOf(
                CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO,
                CapriEndpointPairingCore.CAPABILITY_RUNTIME_STATUS,
                CapriEndpointPairingCore.CAPABILITY_RESOURCE_INVENTORY
            )
            val proof = client.signPairingRequest(identity.peerId, nonce, capabilities)
                ?: error("This device could not sign the pairing request.")
            JSONObject().apply {
                put("type", "capri-pairing-response-v1")
                put("challengeId", challengeId)
                put("nonce", nonce)
                put("targetPeerId", targetPeerId)
                put("peerId", identity.peerId)
                put("publicKey", identity.publicKeyBase64)
                put("capabilities", org.json.JSONArray(capabilities.sorted()))
                put("proof", java.util.Base64.getEncoder().encodeToString(proof))
            }.toString()
        }
        result.onSuccess { payload ->
            endpointPairingPayloadInput.setText(payload)
            endpointRemotePeerInput.setText(JSONObject(payload).getString("targetPeerId"))
            endpointPairingStatus.text = "Invitation verified and signed. The target fingerprint is pinned in the remote connection field. Return this response to the device that created the invitation."
        }.onFailure { error ->
            endpointPairingStatus.text = "Could not sign invitation: ${error.message ?: error.javaClass.simpleName}"
        }
    }

    private fun acceptEndpointPairingResponse() {
        val client = endpointAgentClient
        if (client == null) {
            endpointPairingStatus.text = "Connect the local endpoint agent first."
            return
        }
        val parsed = runCatching {
            val response = JSONObject(endpointPairingPayloadInput.text.toString())
            require(response.getString("type") == "capri-pairing-response-v1")
            val challengeId = response.getString("challengeId")
            val nonce = response.getString("nonce")
            val targetPeerId = response.getString("targetPeerId")
            val localPeerId = client.publicIdentity()?.peerId
                ?: error("This device's authenticated identity is unavailable.")
            require(targetPeerId == localPeerId) {
                "This signed response was created for a different Capri device."
            }
            val peerId = response.getString("peerId")
            val publicKeyBase64 = response.getString("publicKey")
            val publicKey = java.util.Base64.getDecoder().decode(publicKeyBase64)
            val capabilitiesJson = response.getJSONArray("capabilities")
            val capabilities = buildSet {
                for (index in 0 until capabilitiesJson.length()) add(capabilitiesJson.getString(index))
            }
            val proof = java.util.Base64.getDecoder().decode(response.getString("proof"))
            require(peerId == CapriPairingProof.peerIdForPublicKey(publicKey)) {
                "The peer ID does not match the supplied public key."
            }
            require(CapriPairingProof.verify(publicKey, peerId, nonce, capabilities, proof)) {
                "The peer's pairing signature is invalid."
            }
            arrayOf(challengeId, nonce, peerId, publicKeyBase64, capabilities, proof)
        }
        parsed.onFailure { error ->
            endpointPairingStatus.text = "Pairing response could not be verified: ${error.message ?: error.javaClass.simpleName}"
        }.onSuccess { values ->
            @Suppress("UNCHECKED_CAST")
            val capabilities = values[4] as Set<String>
            val challengeId = values[0] as String
            val nonce = values[1] as String
            val peerId = values[2] as String
            val publicKeyBase64 = values[3] as String
            val proof = values[5] as ByteArray
            val fingerprint = peerId.removePrefix("sha256:")
            val requested = capabilities.sorted().joinToString("\n") { "• $it" }
            AlertDialog.Builder(this)
                .setTitle("Approve paired device?")
                .setMessage(
                    "Peer fingerprint:\n$fingerprint\n\nRequested capabilities:\n$requested\n\nThe grant expires after 24 hours. You can revoke this device later."
                )
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Approve pairing") { _, _ ->
                    val result = runCatching {
                        client.completePairing(
                            challengeId,
                            nonce,
                            peerId,
                            publicKeyBase64,
                            capabilities,
                            proof
                        ) ?: error("The endpoint agent is unavailable.")
                    }
                    result.onSuccess { pairing ->
                        endpointPairingStatus.text = if (pairing.status == CapriPairingStatus.PAIRED) {
                            "Device paired. Granted: ${pairing.grant?.capabilities?.sorted()?.joinToString(", ")}. For reverse access, create an invitation on the other device, sign it here, and have that device approve."
                        } else {
                            "Pairing rejected: ${pairing.status}"
                        }
                        refreshEndpointGrants()
                    }.onFailure { error ->
                        endpointPairingStatus.text = "Pairing could not be completed: ${error.message ?: error.javaClass.simpleName}"
                    }
                }
                .show()
        }
    }

    private fun startEndpointTransport() {
        val client = endpointAgentClient
        if (client == null) {
            endpointTransportStatus.text = "Connect the local endpoint agent first."
            return
        }
        endpointTransportStatus.text = "Starting mutual-TLS listener…"
        endpointNetworkExecutor.execute {
            val port = client.startRemoteTransport()
            val addresses = localEndpointIpv4Addresses()
            runOnUiThread {
                endpointTransportStatus.text = if (port == null) {
                    "Secure listener could not start. Check the Android Keystore and endpoint agent."
                } else {
                    "Mutual-TLS listener active on port $port.\nLocal network addresses: ${addresses.ifEmpty { listOf("not detected") }.joinToString(", ")}\nKeep Capri open on this device while the other device connects."
                }
            }
        }
    }

    private fun stopEndpointTransport() {
        val stopped = endpointAgentClient?.stopRemoteTransport() == true
        endpointTransportStatus.text = if (stopped) {
            "Secure endpoint listener stopped."
        } else {
            "No active listener was confirmed."
        }
    }

    private fun localEndpointIpv4Addresses(): List<String> = runCatching {
        java.util.Collections.list(java.net.NetworkInterface.getNetworkInterfaces())
            .filter { it.isUp && !it.isLoopback }
            .flatMap { java.util.Collections.list(it.inetAddresses) }
            .filterIsInstance<java.net.Inet4Address>()
            .filterNot { it.isLoopbackAddress || it.isLinkLocalAddress }
            .mapNotNull { it.hostAddress }
            .distinct()
    }.getOrDefault(emptyList())

    private fun queryRemoteEndpoint() {
        val client = endpointAgentClient
        if (client == null) {
            endpointTransportStatus.text = "Connect the local endpoint agent first."
            return
        }
        val host = endpointRemoteHostInput.text.toString().trim()
        val port = endpointRemotePortInput.text.toString().trim().toIntOrNull()
        val peerId = endpointRemotePeerInput.text.toString().trim()
        val capability = endpointRemoteCapabilityInput.text.toString().trim()
            .ifBlank { CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO }
        if (host.isBlank() || port == null || port !in 1..65535 || peerId.isBlank()) {
            endpointTransportStatus.text = "Enter the remote host, listener port, and exact paired peer ID."
            return
        }
        endpointTransportStatus.text = "Establishing pinned mutual-TLS connection…"
        endpointNetworkExecutor.execute {
            val response = client.requestRemoteEndpoint(
                host,
                port,
                peerId,
                CapriEndpointRemoteRequest(
                    "capri-${UUID.randomUUID()}",
                    capability
                )
            )
            runOnUiThread {
                endpointTransportStatus.text = when {
                    response == null -> "Remote connection failed. Check the host, port, peer fingerprint, network, and paired-device state."
                    response.status != CapriEndpointRemoteStatus.OK -> "Remote request: ${response.status}"
                    response.deviceInfo != null -> buildString {
                        appendLine("Authenticated remote endpoint")
                        appendLine("Device: ${response.deviceInfo.displayName}")
                        appendLine("Platform: ${response.deviceInfo.platformVersion}")
                        appendLine("Agent: ${response.deviceInfo.agentVersion}")
                        appendLine("Endpoint ID: ${response.deviceInfo.endpointId}")
                    }
                    response.runtimeActive != null -> "Remote Capri runtime: ${if (response.runtimeActive) "active" else "inactive"}"
                    response.resourceInventory != null -> buildString {
                        val resources = response.resourceInventory
                        appendLine("Authenticated remote resource inventory")
                        appendLine("CPU cores: ${resources.cpuCoreCount}")
                        appendLine("Physical RAM: ${android.text.format.Formatter.formatFileSize(this@MainActivity, resources.totalPhysicalMemoryBytes)}")
                        appendLine("Available RAM: ${android.text.format.Formatter.formatFileSize(this@MainActivity, resources.availablePhysicalMemoryBytes)}")
                        appendLine("Data storage: ${android.text.format.Formatter.formatFileSize(this@MainActivity, resources.totalDataStorageBytes)}")
                        appendLine("Available storage: ${android.text.format.Formatter.formatFileSize(this@MainActivity, resources.availableDataStorageBytes)}")
                    }
                    else -> "Remote endpoint returned an empty response."
                }
            }
        }
    }

    private fun refreshEndpointAudit() {
        val events = endpointAgentClient?.auditEvents(50)
        if (events == null) {
            endpointAuditStatus.text = "Endpoint audit is unavailable. Connect the local endpoint agent first."
            return
        }
        endpointAuditStatus.text = if (events.isEmpty()) {
            "No remote capability requests recorded in this session."
        } else {
            events.joinToString("\\n") { event ->
                val time = DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(event.occurredAtEpochMillis))
                "$time  ${event.status}  ${event.capabilityId}\\n${event.peerId}"
            }
        }
    }

    private fun refreshEndpointGrants() {
        val client = endpointAgentClient
        if (client == null) {
            endpointPairedDevicesStatus.text = "Connect the local endpoint agent first."
            return
        }
        val grants = client.activeGrants()
        if (grants == null) {
            endpointPairedDevicesStatus.text = "Paired-device records could not be read. Check the secure store and reconnect the endpoint agent."
            return
        }
        endpointPairedDevicesStatus.text = if (grants.isEmpty()) {
            "No active paired-device grants."
        } else {
            grants.joinToString("\n\n") { grant ->
                "Peer: ${grant.peerId}\nGrant: ${grant.grantId}\nCapabilities: ${grant.capabilities.sorted().joinToString(", ")}\nExpires: ${DateFormat.getDateTimeInstance().format(Date(grant.expiresAtEpochMillis))}"
            }
        }
    }

    private fun revokeEndpointPeer() {
        val peerId = endpointRevokePeerInput.text.toString().trim()
        if (peerId.isBlank()) {
            endpointPairedDevicesStatus.text = "Enter the exact peer ID to revoke."
            return
        }
        val client = endpointAgentClient
        if (client == null) {
            endpointPairedDevicesStatus.text = "Connect the local endpoint agent first."
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Revoke paired device?")
            .setMessage("Remove every capability grant belonging to this peer?\n\n$peerId")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Revoke") { _, _ ->
                val count = client.revokePeer(peerId)
                endpointPairedDevicesStatus.text = when {
                    count == null -> "Revocation could not be confirmed. The secure grant store may be unavailable."
                    count > 0 -> "Revoked $count grant(s) for $peerId."
                    else -> "No active grants were found for $peerId."
                }
                refreshEndpointGrants()
            }
            .show()
    }

    private fun bindEndpointAgent() {
        endpointAgentClient?.unbind()
        val client = CapriEndpointAgentClient(applicationContext)
        endpointAgentClient = client
        endpointAgentStatus.text = "Connecting to the local Android endpoint agent…"
        val accepted = client.bind(object : CapriEndpointAgentClient.Listener {
            override fun onConnected(snapshot: CapriEndpointSnapshot) {
                val capabilityLines = snapshot.capabilities.joinToString("\n") {
                    "${it.id}: ${if (it.available) "available" else "unavailable"}"
                }
                val identity = client.publicIdentity()
                endpointAgentStatus.text = buildString {
                    appendLine("Endpoint: ${snapshot.displayName}")
                    appendLine("ID: ${snapshot.endpointId}")
                    appendLine("Platform: ${snapshot.platformVersion}")
                    appendLine("Agent: ${snapshot.agentVersion}")
                    appendLine("Agent state: ${if (snapshot.runtimeActive) "active" else "inactive"}")
                    if (identity != null) {
                        appendLine("Authenticated identity: ready")
                        appendLine("Peer ID: ${identity.peerId}")
                        appendLine("SHA-256 fingerprint: ${identity.fingerprintSha256}")
                    } else {
                        appendLine("Authenticated identity: unavailable")
                    }
                    appendLine("Capabilities:")
                    append(capabilityLines)
                    snapshot.resourceInventory?.let { resources ->
                        appendLine()
                        appendLine("Resource inventory:")
                        appendLine("CPU cores: ${resources.cpuCoreCount}")
                        appendLine("Physical RAM: ${android.text.format.Formatter.formatFileSize(this@MainActivity, resources.totalPhysicalMemoryBytes)}")
                        appendLine("Available RAM: ${android.text.format.Formatter.formatFileSize(this@MainActivity, resources.availablePhysicalMemoryBytes)}")
                        appendLine("Data storage: ${android.text.format.Formatter.formatFileSize(this@MainActivity, resources.totalDataStorageBytes)}")
                        appendLine("Available storage: ${android.text.format.Formatter.formatFileSize(this@MainActivity, resources.availableDataStorageBytes)}")
                    }
                }
                refreshEndpointGrants()
            }

            override fun onDisconnected() {
                endpointAgentStatus.text = "Android endpoint agent disconnected."
            }

            override fun onError(message: String) {
                endpointAgentStatus.text = "Endpoint agent: $message"
            }
        })
        if (!accepted) {
            endpointAgentStatus.text = "Endpoint agent binding could not be started."
            endpointAgentClient = null
        }
    }

    /**
     * Converts an owner-selected vocal-only WAV into Capri's canonical speaker-53
     * identity through the private HTTPS vocal engine. The source is never sent
     * to a public inference service.
     */
    private fun convertSingingSource(uri: android.net.Uri) {
        val saved = CapriGatewayCredentials.readSaved(applicationContext)
        val endpoint = gatewayUrlInput.text.toString().trim().ifBlank { saved?.endpoint.orEmpty() }
        val token = gatewayTokenInput.text.toString().trim().ifBlank { saved?.token.orEmpty() }
        if (endpoint.isBlank() || token.isBlank()) {
            chatStatus.text = "Configure Capri's private HTTPS gateway and owner token before singing conversion."
            return
        }
        chatStatus.text = "Importing the vocal-only WAV for private Capri-voice conversion…"
        vocalPerformanceExecutor.execute {
            val result = runCatching {
                val input = contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Android could not open the selected audio file.")
                val wav = input.use { stream ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(16 * 1024)
                    var total = 0
                    while (true) {
                        val count = stream.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= 30 * 1024 * 1024) { "Singing source exceeds the 30 MB limit." }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
                CapriVocalPerformanceClient.convertSinging(endpoint, token, wav).getOrThrow()
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                result.fold(
                    { wav ->
                        chatStatus.text = "Capri's vocal-only singing sample is ready. Playing it now…"
                        if (::homeScreen.isInitialized) homeScreen.setConversationText(chatStatus.text.toString())
                        CapriVocalPlayback.play(applicationContext, wav,
                            onDone = {
                                if (!isFinishing && !isDestroyed) {
                                    chatStatus.text = "Capri's singing test finished."
                                    if (::homeScreen.isInitialized) homeScreen.setConversationText(chatStatus.text.toString())
                                }
                            },
                            onError = { error ->
                                chatStatus.text = error
                                if (::homeScreen.isInitialized) homeScreen.setConversationText(error)
                            })
                    },
                    { error ->
                        val message = error.message ?: "Capri's singing conversion failed."
                        chatStatus.text = message
                        if (::homeScreen.isInitialized) homeScreen.setConversationText(message)
                    }
                )
            }
        }
    }

    private fun showInternalStateDialog() {
        val state = runCatching { internalStateStore.snapshot() }.getOrElse { error ->
            AlertDialog.Builder(this)
                .setTitle("CAPRI CONTINUITY")
                .setMessage("Saved continuity could not be read. The original encrypted data was preserved.\n\n" +
                    (error.message ?: "Unknown storage error."))
                .setPositiveButton("Close", null)
                .show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("CAPRI CONTINUITY")
            .setMessage(
                CapriInternalStateEngine.describe(state) +
                    "\n\nEncrypted, local-only computational continuity. It is not a transcript or a claim of biological feeling. Remote AI Horde requests never receive this state."
            )
            .setPositiveButton("Clear compact memories") { _, _ ->
                val result = runCatching { internalStateStore.clearMemories() }
                chatStatus.text = if (result.isSuccess) {
                    "Capri's compact continuity memories were cleared. Her current state was preserved."
                } else {
                    "Capri's memories could not be cleared."
                }
            }
            .setNeutralButton("Reset all state") { _, _ ->
                AlertDialog.Builder(this)
                    .setTitle("Reset Capri's continuity?")
                    .setMessage("This clears saved continuity signals and compact experience memories. It does not clear chat history or explicit memory notes.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Reset") { _, _ ->
                        val result = runCatching { internalStateStore.reset() }
                        chatStatus.text = if (result.isSuccess) {
                            "Capri's internal continuity state was reset."
                        } else {
                            "Capri's internal state could not be reset."
                        }
                    }
                    .show()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showVoicePackManagerDialog(statusOverride: String? = null) {
        val temporaryPack = getSharedPreferences(VOICE_PACK_PREFS, MODE_PRIVATE).getBoolean(KEY_VOICE_PACK_TEMPORARY, false)
        val voiceRoot = if (temporaryPack) applicationContext.cacheDir else applicationContext.filesDir
        val voiceDirectory = java.io.File(voiceRoot, "voice/" + CapriVoicePackImporter.PACK_NAME)
        val requiredAssets = listOf(
            "model.onnx", "voices.bin", "tokens.txt", "lexicon-us-en.txt",
            "lexicon-gb-en.txt", "espeak-ng-data/phontab"
        )
        val installed = voiceDirectory.isDirectory && requiredAssets.all {
            java.io.File(voiceDirectory, it).isFile && java.io.File(voiceDirectory, it).length() > 0L
        }
        val savedHash = getSharedPreferences(VOICE_PACK_PREFS, MODE_PRIVATE).getString(KEY_VOICE_PACK_SHA, null)
        val status = statusOverride ?: when {
            voicePackImportInProgress -> "Import is running. Keep Capri open until verification finishes."
            installed && savedHash.equals(CapriVoicePackImporter.EXPECTED_ARCHIVE_SHA256, true) ->
                (if (temporaryPack) "Temporary voice pack • " else "Permanent voice pack • ") + CapriSpeechOutput.statusDescription()
            installed -> "Voice files exist, but the official archive verification record is missing. Re-import the official ZIP."
            else -> "Not installed. Choose the original capri-voice-1.zip from Capri Desktop. The importer verifies its exact size and SHA-256 before extracting anything."
        }
        val message = TextView(this).apply { text = status; textSize = 15f; setPadding(48, 24, 48, 12) }
        val vocalEngineStatus = TextView(this).apply {
            text = "Private vocal engine: not checked."
            textSize = 13f
            setPadding(48, 8, 48, 8)
        }
        val dialogContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(message, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            addView(vocalEngineStatus, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            val vocalTestRow = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                val tests = listOf("MOAN", "LAUGH", "KISS", "SIGH", "GASP")
                tests.forEach { kind ->
                    addView(Button(this@MainActivity).apply {
                        text = kind
                        textSize = 10f
                        setOnClickListener { handleVocalCommandInUi(kind.lowercase(java.util.Locale.ROOT)) }
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                }
            }
            addView(vocalTestRow, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            addView(Button(this@MainActivity).apply {
                text = "Check private vocal engine"
                setOnClickListener {
                    val saved = CapriGatewayCredentials.readSaved(applicationContext)
                    val endpoint = gatewayUrlInput.text.toString().trim().ifBlank { saved?.endpoint.orEmpty() }
                    val token = gatewayTokenInput.text.toString().trim().ifBlank { saved?.token.orEmpty() }
                    if (endpoint.isBlank() || token.isBlank()) {
                        vocalEngineStatus.text = "Not configured: enter the private HTTPS endpoint and owner token in Capri's connection settings."
                    } else {
                        text = "Checking…"
                        isEnabled = false
                        vocalEngineStatus.text = "Checking CUDA, Seed-VC, SoundGen, and Capri's private voice reference…"
                        vocalPerformanceExecutor.execute {
                            val result = CapriVocalPerformanceClient.checkStatus(endpoint, token)
                            runOnUiThread {
                                if (!isFinishing && !isDestroyed) {
                                    text = "Check private vocal engine"
                                    isEnabled = true
                                    vocalEngineStatus.text = result.fold(
                                        { engine -> (if (engine.readyForAllVocals) "ALL VOCALS READY\n" else "VOCAL ENGINE NOT READY\n") + engine.summary() },
                                        { error -> "Vocal engine check failed: " + (error.message ?: "unknown error") }
                                    )
                                }
                            }
                        }
                    }
                }
            }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            addView(Button(this@MainActivity).apply {
                text = "Play Capri's test phrase"
                isEnabled = installed && savedHash.equals(CapriVoicePackImporter.EXPECTED_ARCHIVE_SHA256, true)
                setOnClickListener {
                    text = "Speaking…"
                    CapriSpeechOutput.speak(
                        applicationContext,
                        "Hey choom! What the fuck do you want? Heh!",
                        flush = true,
                        onDone = {
                            text = "Play Capri's test phrase"
                            message.text = "Test phrase finished using Capri's local Kokoro speaker 53."
                        },
                        onError = { error ->
                            text = "Play Capri's test phrase"
                            message.text = "Capri's test phrase failed: $error"
                        }
                    )
                }
            }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Capri voice — Kokoro")
            .setView(dialogContent)
            .setNegativeButton("Close", null)
            .setNeutralButton("Sing vocal-only WAV", null)
            .setPositiveButton("Choose voice ZIP", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = !voicePackImportInProgress
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Store Capri's voice pack")
                    .setItems(arrayOf("Keep permanently inside Capri", "Use temporarily (cache storage)")) { _, choice ->
                        voicePackTemporaryImport = choice == 1
                        val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "application/zip"
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                        }
                        startActivityForResult(picker, REQUEST_IMPORT_VOICE_PACK)
                    }
                    .show()
                dialog.dismiss()
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "audio/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/wav", "audio/x-wav", "audio/wave"))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                }
                startActivityForResult(picker, REQUEST_IMPORT_SINGING_SOURCE)
                dialog.dismiss()
            }
        }
        dialog.show()
    }
    private companion object {
        const val ACTION_USB_PERMISSION = "dev.capri.companion.USB_PERMISSION"
        const val REQUEST_BLE_PERMISSIONS = 4108
        const val REQUEST_VOICE_INPUT = 4109
        const val REQUEST_MICROPHONE = 4110
        const val KEY_MODE = "selected_acting_mode"
        const val KEY_PROFANITY = "selected_profanity_style"
        const val KEY_GATEWAY_URL = "capri_brain_gateway_url"
        const val KEY_REMEMBER_GATEWAY_TOKEN = "remember_gateway_token"
        const val KEY_ENCRYPTED_GATEWAY_TOKEN = "encrypted_gateway_token"
        const val MEMORY_PREFS = "capri_local_memory"
        const val CHAT_PREFS = "capri_local_chat"
        const val KEY_CHAT_HISTORY = "recent_conversation"
        const val KEY_INITIATIVE_OPT_IN = "initiative_opt_in"
        const val REQUEST_IMPORT_GGUF = 7301
        const val REQUEST_IMPORT_VOICE_PACK = 7302
        const val REQUEST_IMPORT_SINGING_SOURCE = 7303
        const val VOICE_PACK_PREFS = "capri_voice_pack"
        const val KEY_VOICE_PACK_SHA = "verified_archive_sha256"
        const val KEY_VOICE_PACK_TEMPORARY = "temporary_voice_pack"
        const val KEY_VOICE_PACK_BYTES = "extracted_bytes"
        const val KEY_VOICE_PACK_FILES = "extracted_files"
        const val KEY_RELIC_LEVEL = "capri_relic_level"
        const val KEY_ROLEPLAY_HACKED_DEVICES = "roleplay_hacked_devices"
        const val KEY_LEGACY_RELIC_LEVEL = "capri_libido_level"
        const val KEY_AI_HORDE_MODEL = "capri_ai_horde_model_id"
        const val KEY_LAST_INITIATIVE_AT = "last_initiative_at"
        const val KEY_LAST_BACKGROUND_GOAL_ID = "last_background_goal_id"
        const val KEY_LAST_BACKGROUND_RESEARCH_TASK_ID = "last_background_research_task_id"
        const val KEY_MEMORIES = "explicit_notes"
        const val MAX_MEMORIES = 50
    }
}
