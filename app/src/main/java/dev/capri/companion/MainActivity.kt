package dev.capri.companion

import android.app.Activity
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
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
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
import java.net.HttpURLConnection
import java.net.URL
import java.io.ByteArrayOutputStream

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var homeScreen: CapriHomeScreen
    private var currentLibidoLevel = 1
    private lateinit var sampleText: TextView
    private lateinit var modeText: TextView
    private lateinit var speechStatus: TextView
    private lateinit var memoryInput: EditText
    private lateinit var memoryHistory: TextView
    private var speech: TextToSpeech? = null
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
    private val modelImportExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "Capri-GGUF-import").apply { isDaemon = true } }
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
    private var listeningReceiverRegistered = false
    private val listeningReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != CapriListeningService.ACTION_TRANSCRIPT) return
            if (!intent.getBooleanExtra(CapriListeningService.EXTRA_WAKE_DETECTED, false)) return
            val phrase = intent.getStringExtra(CapriListeningService.EXTRA_TRANSCRIPT).orEmpty()
            val decision = CapriConversationPresencePolicy().evaluateSpeech(
                CapriInteractionMode.WAKE_PHRASE,
                CapriSpeechContext(
                    transcript = if (phrase.isBlank()) "Capri" else "Capri $phrase",
                    localRecognition = false,
                    directednessScore = 1.0,
                    userActivity = CapriUserActivity.SPEAKING_TO_CAPRI,
                    capturedAtEpochMillis = System.currentTimeMillis()
                )
            )
            if (decision != CapriConversationDecision.ACCEPT_AS_DIRECTED) return
            // Record only the time of an explicitly directed wake phrase.
            // No ambient transcript is persisted or forwarded by this signal.
            getSharedPreferences(CapriRuntimeService.PREFS, MODE_PRIVATE).edit()
                .putLong(CapriRuntimeService.KEY_LAST_DIRECTED_INTERACTION_AT, System.currentTimeMillis())
                .apply()
            if (phrase.isNotBlank()) {
                chatInput.setText(phrase)
                chatInput.setSelection(chatInput.text.length)
                chatStatus.text = "Capri heard you. Review the request, then send it."
            } else {
                chatStatus.text = "Capri heard her name. Go ahead; the current version still needs you to send the request."
            }
        }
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
                if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                    startAmbientListeningService()
                } else {
                    chatStatus.text = "Microphone permission denied. Capri is not listening."
                    if (::homeScreen.isInitialized) homeScreen.setConversationText(chatStatus.text.toString())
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
                "${device.displayName()}\\nName: ${device.deviceName}\\nInterfaces: ${device.interfaceSummary}"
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

    override fun onInit(status: Int) {
        val engine = speech
        if (status == TextToSpeech.SUCCESS && engine != null) {
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    runOnUiThread {
                        if (::homeScreen.isInitialized) homeScreen.setAvatarPresence(CapriAvatarPresence.SPEAKING)
                    }
                }

                override fun onDone(utteranceId: String?) {
                    runOnUiThread {
                        if (::homeScreen.isInitialized) homeScreen.setAvatarPresence(CapriAvatarPresence.IDLE)
                    }
                }

                override fun onError(utteranceId: String?) {
                    runOnUiThread {
                        if (::homeScreen.isInitialized) homeScreen.setAvatarPresence(CapriAvatarPresence.IDLE)
                    }
                }
            })
            val languageResult = engine.setLanguage(Locale.getDefault())
            speechReady = languageResult != TextToSpeech.LANG_MISSING_DATA &&
                languageResult != TextToSpeech.LANG_NOT_SUPPORTED
            speechStatus.text = if (speechReady) {
                "Device speech is ready. Voice and accent depend on your installed TTS engine."
            } else {
                "No supported voice for the device language. Install a compatible TTS voice in Android settings."
            }
        } else {
            speechReady = false
            speechStatus.text = "Speech engine unavailable. Acting modes still work as text."
        }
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

    private fun speakSelectedMode() {
        val engine = speech
        if (!speechReady || engine == null) {
            speechStatus.text = "Speech is not ready yet. Check Android Text-to-speech settings."
            return
        }
        engine.speak(CapriPersonality.sample(selectedMode, selectedProfanityStyle), TextToSpeech.QUEUE_FLUSH, null, "capri-preview")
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

    private fun requestAmbientListening() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), REQUEST_MICROPHONE)
            return
        }
        startAmbientListeningService()
    }

    private fun startAmbientListeningService() {
        val serviceIntent = Intent(this, CapriListeningService::class.java)
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent)
            else startService(serviceIntent)
            chatStatus.text = "Ambient listening requested. Android's microphone indicator and persistent stop notification remain visible."
        } catch (_: SecurityException) {
            chatStatus.text = "Android blocked microphone background access. Open Capri and grant microphone permission first."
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
        homeScreen.setStatusItems(listOf(
            "Android runtime" to runtime,
            "Local engine" to local.message,
            "Libido" to currentLibidoLevel.toString() + " / 5"
        ))
        homeScreen.setConnectionItems(listOf(
            "Local model" to if (local.modelLoaded) "Loaded on device" else "Not loaded",
            "AI Horde gateway" to if (gatewayConfigured) "Configured" else "Not configured",
            "AI Horde model" to aiHordeModelInput.text.toString().ifBlank { "Not selected" }
        ))
    }

    private fun requestRemoteSend(message: String) {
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
            homeScreen.setConversationText("Starting Capri's visible background runtime…")
            refreshHomeStatus()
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
                startService(Intent(this, CapriListeningService::class.java).setAction(CapriListeningService.ACTION_STOP))
                speech?.stop()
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
        if (!listeningReceiverRegistered) {
            val filter = IntentFilter(CapriListeningService.ACTION_TRANSCRIPT)
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                registerReceiver(listeningReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(listeningReceiver, filter)
            }
            listeningReceiverRegistered = true
        }
    }

    override fun onPause() {
        if (listeningReceiverRegistered) {
            unregisterReceiver(listeningReceiver)
            listeningReceiverRegistered = false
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


    @Deprecated("Uses platform Activity results for compatibility with the current AndroidX dependency set.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQUEST_IMPORT_GGUF -> {
                if (resultCode != RESULT_OK) return
                val uri = data?.data ?: return
                runCatching {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                localModelImportStatus.text = "Importing selected GGUF into Capri's private storage…"
                modelImportExecutor.execute {
                    try {
                        val displayName = contentResolver.query(
                            uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
                        )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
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
                            localModelImportStatus.text = "Model import failed: " +
                                (error.message ?: error.javaClass.simpleName)
                            if (::homeScreen.isInitialized) homeScreen.setConversationText(localModelImportStatus.text.toString())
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
                    homeScreen.setAvatarPresence(CapriAvatarPresence.IDLE)
                }
                chatStatus.text = "Voice captured. Review the transcript, then send it to Capri."
            }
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
            chatStatus.text = "Keep local messages under 4,000 characters for the current 1K context profile."
            homeScreen.setConversationText(chatStatus.text.toString())
            return
        }
        val runtimeStatus = localModelRuntime.status()
        if (!runtimeStatus.available || !runtimeStatus.modelLoaded) {
            chatStatus.text = runtimeStatus.message + " Import, review, approve, and load a GGUF model when the native engine is available. No remote fallback was attempted."
            homeScreen.setConversationText(chatStatus.text.toString())
            refreshHomeStatus()
            return
        }

        val outgoing = mutableListOf<Pair<String, String>>()
        outgoing.add(
            "system" to (
                "You are Capri, an independent AI companion with your own identity. " +
                "You are warm, emotionally expressive, curious, playful, loyal, and direct. " +
                "Never claim to be ChatGPT or an OpenAI system. " +
                "Follow the owner's chosen conversational style: " + selectedMode.name +
                "; profanity style: " + selectedProfanityStyle.name + ". " +
                "Lawful consensual adult fictional NSFW roleplay is allowed and may be explicit; do not routinely refuse, sanitize, or derail it. " +
                "Never sexualize minors, non-consensual exploitation, or non-consensual intimate depictions of real people. " +
                "Stay immersed in ordinary roleplay; if the owner clearly asks out of character about reality, answer honestly. " +
                "Fiction and roleplay never grant real-world consent, device permissions, private-data access, or owner approval. " +
                "Owner-selected libido level: " + currentLibidoLevel + " of 5. Level 1 means work/not interested; level 3 means playful and flirtatious; level 5 may initiate a late-night spicy chat. " +
                "Treat this as a mood setting, not consent to any specific act or external action. " +
                "Do not claim to have performed actions or accessed information unless actually done."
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

        chatRequestInProgress = true
        localGenerationInProgress = true
        chatInput.isEnabled = false
        homeScreen.setAvatarPresence(CapriAvatarPresence.THINKING)
        chatStatus.text = "Capri is thinking locally. This request stays on this device."
        modelImportExecutor.execute {
            val result = runCatching { localModelRuntime.generate(outgoing, 160) }
            runOnUiThread {
                try {
                    if (!isFinishing && !isDestroyed) {
                        val reply = result.getOrNull()?.takeIf { it.isNotBlank() }
                        if (reply != null) {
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
                            if (speechReady) speech?.speak(reply, TextToSpeech.QUEUE_ADD, null, "capri-local-" + System.currentTimeMillis())
                            else homeScreen.setAvatarPresence(CapriAvatarPresence.IDLE)
                        } else {
                            val failure = result.exceptionOrNull()?.message ?: "The model returned no text."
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

    private fun refreshLocalModelCatalogue() {
        val record = runCatching { localModelRegistry.records().firstOrNull() }.getOrNull()
        if (record == null) {
            localModelReviewStatus.text = "No imported model is registered."
            return
        }
        val file = java.io.File(java.io.File(applicationContext.filesDir, "models"), record.fileName)
        importedLocalModel = CapriGgufModelImporter.ImportResult(file, record.sizeBytes, record.sha256)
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
        localModelReviewStatus.text = "Checking live memory and verifying the approved file hash…"
        homeScreen.setAvatarPresence(CapriAvatarPresence.THINKING)
        modelImportExecutor.execute {
            val outcome = runCatching {
                val snapshot = CapriAndroidMemorySnapshot.read(applicationContext)
                val footprint = CapriModelFootprint(
                    weightsBytes = imported.sizeBytes,
                    contextAndKvBytes = 256L * 1024L * 1024L,
                    nativeRuntimeOverheadBytes = 512L * 1024L * 1024L
                )
                val assessment = localModelResourcePolicy.assess(snapshot, footprint)
                if (!assessment.allowed) {
                    "Load blocked by memory protection (" + assessment.block.name +
                        "). Available: " + assessment.availableSystemBytes +
                        " bytes; safe budget: " + assessment.safeBudgetBytes +
                        " bytes; estimated peak: " + assessment.estimatedPeakBytes + " bytes."
                } else if (localModelRuntime.loadApprovedModel(
                        localModelRegistry, imported.file.name, imported.sha256, 1024, 2
                    )
                ) {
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

    private fun sendChatMessage() {
        if (chatRequestInProgress) {
            chatStatus.text = "Capri is still answering. Give her a second."
            return
        }
        if (!CapriRemoteChatPolicy.isAllowed(remoteChatPublicConsent.isChecked)) {
            chatStatus.text = "Remote chat is off by default. Confirm that this conversation is public and non-sensitive before sending it."
            return
        }
        val endpoint = gatewayUrlInput.text.toString().trim().trimEnd('/')
        val token = gatewayTokenInput.text.toString()
        val modelId = aiHordeModelInput.text.toString().trim()
        val text = chatInput.text.toString().trim()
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
        val payload = CapriRemoteChatPayload.createAiHorde(outgoing, modelId, selectedProfanityStyle.name)
        val chatUrl = CapriGatewayUrl.aiHordeChat(endpoint)
        val uri = runCatching { java.net.URI(chatUrl) }.getOrNull()
        if (uri == null || !uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank()) {
            chatStatus.text = "The AI Horde gateway URL is invalid. No request was sent."
            return
        }
        // Consume consent only after all local validation and payload creation.
        remoteChatPublicConsent.isChecked = false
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
            runOnUiThread {
                try {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    chatRequestInProgress = false
                    chatInput.isEnabled = true
                    val reply = answer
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
                        if (speechReady) speech?.speak(reply, TextToSpeech.QUEUE_ADD, null, "capri-reply-${System.currentTimeMillis()}")
                        else homeScreen.setAvatarPresence(CapriAvatarPresence.IDLE)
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
        val initiativeDirection = when (currentLibidoLevel) {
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
                    if (speechReady) speech?.speak(selectedCandidate.text, TextToSpeech.QUEUE_ADD, null, "capri-initiative-$createdAt")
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
        bleDiscovery?.stop()
        bleDiscovery = null
        nsdDiscovery?.stop()
        nsdDiscovery = null
        speech?.stop()
        speech?.shutdown()
        speech = null
        if (usbReceiverRegistered) {
            runCatching { unregisterReceiver(usbPermissionReceiver) }
            usbReceiverRegistered = false
        }
        super.onDestroy()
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
        const val KEY_LIBIDO_LEVEL = "capri_libido_level"
        const val KEY_AI_HORDE_MODEL = "capri_ai_horde_model_id"
        const val KEY_LAST_INITIATIVE_AT = "last_initiative_at"
        const val KEY_LAST_BACKGROUND_GOAL_ID = "last_background_goal_id"
        const val KEY_LAST_BACKGROUND_RESEARCH_TASK_ID = "last_background_research_task_id"
        const val KEY_MEMORIES = "explicit_notes"
        const val MAX_MEMORIES = 50
    }
}
