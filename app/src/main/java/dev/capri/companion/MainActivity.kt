package dev.capri.companion

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.app.PendingIntent
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.provider.Settings
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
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

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var sampleText: TextView
    private lateinit var modeText: TextView
    private lateinit var speechStatus: TextView
    private lateinit var memoryInput: EditText
    private lateinit var memoryHistory: TextView
    private var speech: TextToSpeech? = null
    private var speechReady = false
    private var selectedMode = ActingMode.GLEEFUL_MISCHIEF
    private var selectedProfanityStyle = ProfanityStyle.NATURAL
    private var selectedMoodLevel = CapriMoodLevel.WORK_FOCUS
    private var homeScreen: CapriHomeScreen? = null
    private var avatarController: CapriAvatarPresentationController? = null
    private lateinit var profanityStatus: TextView
    private lateinit var gatewayUrlInput: EditText
    private lateinit var gatewayTokenInput: EditText
    private lateinit var chatInput: EditText
    private lateinit var chatHistory: TextView
    private lateinit var chatStatus: TextView
    private lateinit var usbStatus: TextView
    private var nsdDiscovery: CapriNsdDiscovery? = null
    private lateinit var nsdStatus: TextView
    private lateinit var nsdResults: TextView
    private var bleDiscovery: CapriBleDiscovery? = null
    private lateinit var bleStatus: TextView
    private lateinit var bleResults: TextView
    private lateinit var securityObservationResults: TextView
    private val securityObservations = CapriSecurityObservationStore()
    private val usbSessions = CapriUsbSessionRegistry()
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
                        val usbSnapshot = CapriUsbInspector.devices(this@MainActivity)
                            .firstOrNull { it.deviceName == device.deviceName }
                        if (usbSnapshot != null) usbSessions.detected(usbSnapshot)
                        recordSecurityObservation(
                            CapriObservationSource.USB, CapriObservationKind.USB_ATTACHED,
                            "${device.vendorId}:${device.productId}", "USB device attached."
                        )
                        val description = buildString {
                            append("USB device ${device.vendorId}:${device.productId}")
                            append("\\n")
                            append("Device class: ${device.deviceClass}; interfaces: ${device.interfaceCount}")
                            append("\\n\\n")
                            append("Capri has detected the connection. Allow Android to show its USB access prompt for this device?")
                        }
                        usbStatus.text = "USB device detected (${device.vendorId}:${device.productId}). Waiting for your decision."
                        AlertDialog.Builder(this@MainActivity)
                            .setTitle("New USB device detected")
                            .setMessage(description)
                            .setNegativeButton("Not now") { dialog, _ ->
                                dialog.dismiss()
                                if (usbSnapshot != null) usbSessions.userDecision(usbSnapshot, false)
                                usbStatus.text = "USB access was not requested. The device remains detected."
                            }
                            .setPositiveButton("Continue") { _, _ ->
                                if (usbSnapshot == null) {
                                    usbStatus.text = "The device could not be matched to the current USB inventory. Scan again before requesting access."
                                    return@setPositiveButton
                                }
                                usbSessions.userDecision(usbSnapshot, true)
                                val permissionIntent = PendingIntent.getBroadcast(
                                    this@MainActivity, 4107, Intent(ACTION_USB_PERMISSION).setPackage(packageName),
                                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                                )
                                usbStatus.text = "Waiting for Android's USB permission prompt…"
                                CapriUsbInspector.requestAccess(this@MainActivity, device, permissionIntent)
                            }
                            .show()
                    }
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    if (device != null) {
                        val detached = CapriUsbDevice(
                            deviceName = device.deviceName,
                            vendorId = device.vendorId,
                            productId = device.productId,
                            deviceClass = device.deviceClass,
                            interfaceCount = device.interfaceCount,
                            interfaceSummary = "device disconnected",
                            permissionGranted = false
                        )
                        usbSessions.disconnected(detached)
                    }
                    usbStatus.text = "USB device disconnected. Its active Capri session was invalidated; scan to refresh the inventory."
                }
                ACTION_USB_PERMISSION -> {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    if (device != null) {
                        val snapshot = CapriUsbDevice(
                            deviceName = device.deviceName,
                            vendorId = device.vendorId,
                            productId = device.productId,
                            deviceClass = device.deviceClass,
                            interfaceCount = device.interfaceCount,
                            interfaceSummary = "permission response",
                            permissionGranted = false
                        )
                        usbSessions.androidPermissionResult(snapshot, granted)
                    }
                    if (device != null) recordSecurityObservation(
                        CapriObservationSource.USB, CapriObservationKind.USB_PERMISSION,
                        "${device.vendorId}:${device.productId}",
                        if (granted) "Android granted Capri USB access." else "Android USB access was denied.",
                        approved = false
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
    private val chatMessages = mutableListOf<JSONObject>()
    @Volatile private var chatRequestInProgress = false

    private val memory by lazy { getSharedPreferences(MEMORY_PREFS, MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedMode = runCatching {
            ActingMode.valueOf(getPreferences(MODE_PRIVATE).getString(KEY_MODE, null) ?: "")
        }.getOrDefault(ActingMode.GLEEFUL_MISCHIEF)
        selectedProfanityStyle = runCatching {
            ProfanityStyle.valueOf(getPreferences(MODE_PRIVATE).getString(KEY_PROFANITY, null) ?: "")
        }.getOrDefault(ProfanityStyle.NATURAL)
        selectedMoodLevel = CapriMoodLevel.fromBars(
            getPreferences(MODE_PRIVATE).getInt(KEY_MOOD_LEVEL, 1)
        )

        CapriEmbodiedExperienceStore.setLibido(this, selectedMoodLevel.bars)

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
            text = "A mischievous companion in progress."
            textSize = 16f; setPadding(0, padding / 2, 0, padding)
        })
        content.addView(TextView(this).apply {
            text = "PERSISTENT RUNTIME"; textSize = 20f
            setPadding(0, padding, 0, padding / 2)
        })
        content.addView(TextView(this).apply {
            text = "Start Capri's visible background runtime independently of chat. Android may still apply battery and background-execution limits."
            textSize = 14f
        })
        content.addView(Button(this).apply {
            text = "Start / Resume Runtime"
            setOnClickListener {
                val intent = Intent(this@MainActivity, CapriRuntimeService::class.java)
                    .setAction(CapriRuntimeService.ACTION_RESUME)
                if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Pause Runtime"
            setOnClickListener {
                startService(Intent(this@MainActivity, CapriRuntimeService::class.java)
                    .setAction(CapriRuntimeService.ACTION_PAUSE))
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Stop Runtime"
            setOnClickListener {
                startService(Intent(this@MainActivity, CapriRuntimeService::class.java)
                    .setAction(CapriRuntimeService.ACTION_STOP))
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(TextView(this).apply {
            text = "AUTONOMOUS WORK QUEUE"; textSize = 20f
            setPadding(0, padding, 0, padding / 2)
        })
        content.addView(TextView(this).apply {
            text = "Give Capri a local task to retain and process independently of this conversation. Only registered local-safe handlers are accepted here."
            textSize = 14f
        })
        val taskTitleInput = EditText(this).apply {
            hint = "Task title"
            setSingleLine(true)
        }
        content.addView(taskTitleInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        val taskObjectiveInput = EditText(this).apply {
            hint = "What should Capri work on?"
            minLines = 3
            gravity = Gravity.TOP
        }
        content.addView(taskObjectiveInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        val taskQueueStatus = TextView(this).apply {
            text = "Tasks are stored on this device."; textSize = 14f
            setPadding(0, padding / 3, 0, padding / 3)
        }
        content.addView(Button(this).apply {
            text = "Add to Capri's work queue"
            setOnClickListener {
                val title = taskTitleInput.text.toString()
                val objective = taskObjectiveInput.text.toString()
                if (title.isBlank() || objective.isBlank()) {
                    taskQueueStatus.text = "Enter both a title and an objective."
                } else {
                    runCatching {
                        CapriSqliteTaskRepository(applicationContext).use { repository ->
                            val ledger = CapriAuthorizationLedger(repository) { System.currentTimeMillis() }
                            val scheduler = CapriTaskScheduler(repository, { System.currentTimeMillis() }, ledger)
                            val intake = CapriTaskIntake(repository, scheduler)
                            intake.submitLocalObjective(title, objective)
                            intake.queuedTasks().size
                        }
                    }.onSuccess { count ->
                        taskTitleInput.text.clear()
                        taskObjectiveInput.text.clear()
                        taskQueueStatus.text = "Saved. $count local task(s) currently queued. Start Capri's runtime to process them."
                    }.onFailure { error ->
                        taskQueueStatus.text = "Could not queue task: ${error.message ?: error.javaClass.simpleName}"
                    }
                }
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(taskQueueStatus)

        content.addView(TextView(this).apply {
            text = "CHAT CUSTOMIZATION HISTORY"; textSize = 20f
            setPadding(0, padding, 0, padding / 2)
        })
        content.addView(TextView(this).apply {
            text = "Customization requests belong in Capri's normal chat. This panel is only for reviewing or removing previously saved requests; it is not a second message box."
            textSize = 14f
        })
        val preferenceInboxStatus = TextView(this).apply {
            textSize = 14f
            setPadding(0, padding / 3, 0, padding / 3)
        }
        val preferenceInboxHistory = TextView(this).apply { textSize = 14f }
        fun refreshPreferenceInboxHistory() {
            val items = readPreferenceSubmissions()
            val visible = items.takeLast(10).asReversed()
            preferenceInboxHistory.text = if (items.isEmpty()) {
                "No chat customization requests have been saved yet."
            } else {
                visible.joinToString("\n\n") { item ->
                    val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                        .format(Date(item.createdAtEpochMs))
                    "$time — ${item.stage} / ${item.domain}\n${item.originalText}"
                } + if (items.size > visible.size) "\n\nShowing 10 newest of ${items.size}." else ""
            }
        }
        content.addView(preferenceInboxStatus)
        content.addView(preferenceInboxHistory)
        content.addView(Button(this).apply {
            text = "Manage saved requests"
            setOnClickListener {
                val items = readPreferenceSubmissions().asReversed()
                if (items.isEmpty()) {
                    preferenceInboxStatus.text = "There are no saved requests to manage."
                } else {
                    val labels = items.map { item ->
                        val preview = item.originalText.replace("\n", " ").take(90)
                        "${item.stage} / ${item.domain} — $preview"
                    }.toTypedArray()
                    var selected = 0
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("Choose a request to remove")
                        .setSingleChoiceItems(labels, 0) { _, which -> selected = which }
                        .setNegativeButton("Delete selected") { _, _ ->
                            val target = items.getOrNull(selected)
                            if (target != null && preferenceInboxStore().delete(target.id)) {
                                preferenceInboxStatus.text = "Request removed from this device."
                            }
                            refreshPreferenceInboxHistory()
                        }
                        .setPositiveButton("Close", null)
                        .show()
                }
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Clear saved requests"
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Clear saved chat requests?")
                    .setMessage("This permanently removes the locally saved request history from this device.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Clear") { _, _ ->
                        preferenceInboxStore().clear()
                        preferenceInboxStatus.text = "Saved request history cleared."
                        refreshPreferenceInboxHistory()
                    }
                    .show()
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        refreshPreferenceInboxHistory()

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
            setOnClickListener { speech?.stop() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        content.addView(TextView(this).apply {
            text = "BRAIN GATEWAY"; textSize = 20f
            setPadding(0, padding, 0, padding / 2)
        })
        content.addView(TextView(this).apply {
            text = "Connect to your own hosted Capri brain. The server must use HTTPS. The gateway token stays in memory and is not saved by this app."
            textSize = 14f
        })
        gatewayUrlInput = EditText(this).apply {
            hint = "https://your-private-brain.example"
            setSingleLine(true)
            setText(getPreferences(MODE_PRIVATE).getString(KEY_GATEWAY_URL, ""))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
        content.addView(gatewayUrlInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        gatewayTokenInput = EditText(this).apply {
            hint = "Gateway access token (not saved)"
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        content.addView(gatewayTokenInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Save brain address"
            setOnClickListener {
        val endpoint = gatewayUrlInput.text.toString().trim().trimEnd('/')
                if (!endpoint.startsWith("https://", ignoreCase = true)) {
                    chatStatus.text = "Use an HTTPS address. Capri will not send the token over plain HTTP."
                } else {
                    getPreferences(MODE_PRIVATE).edit().putString(KEY_GATEWAY_URL, endpoint).apply()
                    chatStatus.text = "Brain address saved on this device. Enter the token for this session."
                }
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        chatStatus = TextView(this).apply {
            text = "Brain not connected. Enter a hosted gateway address and token to chat."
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
        content.addView(chatHistory)
        chatInput = EditText(this).apply {
            hint = "Talk to Capri…"
            minLines = 2
            gravity = Gravity.TOP
        }
        content.addView(chatInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Send to Capri"
            setOnClickListener { sendChatMessage() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Clear this conversation"
            setOnClickListener {
                chatMessages.clear()
                chatHistory.text = ""
                chatStatus.text = "This session's conversation was cleared."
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

        val advancedPanel = ScrollView(this).apply { addView(content) }
        content.removeView(chatHistory)
        content.removeView(chatInput)
        val screen = CapriHomeScreen(
            context = this,
            chatHistory = chatHistory,
            chatInput = chatInput,
            initialMood = selectedMoodLevel,
            advancedPanel = advancedPanel,
            onSend = { sendChatMessage() },
            onMoodSelected = { level ->
                selectedMoodLevel = level
                CapriEmbodiedExperienceStore.setLibido(this, level.bars)
                getPreferences(MODE_PRIVATE).edit().putInt(KEY_MOOD_LEVEL, level.bars).apply()
            },
            runtimeStatus = {
                val snapshot = CapriRuntimeSnapshot.read(this)
                "${snapshot.displayState} — ${snapshot.status}"
            },
            connectionStatus = {
                val savedAddress = getPreferences(MODE_PRIVATE).getString(KEY_GATEWAY_URL, "").orEmpty()
                if (savedAddress.isBlank()) "No brain gateway address saved."
                else getPreferences(MODE_PRIVATE).getString(
                    KEY_GATEWAY_STATUS,
                    "Gateway address saved. Connection has not been tested yet."
                ) ?: "Gateway address saved. Connection has not been tested yet."
            }
        )
        homeScreen = screen
        avatarController = CapriAvatarPresentationController(screen)
        chatInput.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) avatarController?.onUserInput()
        }
        setContentView(screen)
        showMode(selectedMode)
        showProfanityStyle(selectedProfanityStyle)
        refreshMemoryHistory()
        speech = TextToSpeech(this, this)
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

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_BLE_PERMISSIONS) {
            if (grantResults.isNotEmpty() && grantResults.all {
                    it == android.content.pm.PackageManager.PERMISSION_GRANTED
                }) {
                bleStatus.text = "Bluetooth permission granted. Start the scan again."
            } else {
                bleStatus.text = "Bluetooth discovery permission denied; no scan was started."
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
                    runOnUiThread { avatarController?.onSpeechStart() }
                }
                override fun onDone(utteranceId: String?) {
                    runOnUiThread { avatarController?.onSpeechFinished() }
                }
                override fun onError(utteranceId: String?) {
                    runOnUiThread { avatarController?.onSpeechFinished() }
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
        avatarController?.onSpeechStart()
        val result = engine.speak(CapriPersonality.sample(selectedMode, selectedProfanityStyle), TextToSpeech.QUEUE_FLUSH, null, "capri-preview")
        if (result == TextToSpeech.ERROR) avatarController?.onSpeechFinished()
    }

    private fun testGatewayConnection() {
        val endpoint = gatewayUrlInput.text.toString().trim().trimEnd('/')
        if (!endpoint.startsWith("https://", ignoreCase = true)) {
            chatStatus.text = "Enter an HTTPS gateway address first."
            getPreferences(MODE_PRIVATE).edit().putString(KEY_GATEWAY_STATUS, "Not tested: an HTTPS gateway address is required.").apply()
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
                if (!isFinishing && !isDestroyed) {
                    getPreferences(MODE_PRIVATE).edit().putString(KEY_GATEWAY_STATUS, result).apply()
                    chatStatus.text = result
                }
            }
        }.start()
    }

    private fun sendChatMessage() {
        if (chatRequestInProgress) {
            chatStatus.text = "Capri is still answering. Give her a second."
            return
        }
        val text = chatInput.text.toString()
        if (text.isBlank()) {
            chatStatus.text = "Type a message first."
            return
        }
        if (text.length > 32000) {
            chatStatus.text = "That message is too long. Keep it under 32,000 characters."
            return
        }

        // Avatar presets are local app controls: handle them before checking the
        // gateway so the same command works offline and through future speech input.
        val requestedAvatarMode = CapriAvatarCommandParser.parse(text)
        if (requestedAvatarMode != null) {
            val applied = homeScreen?.selectAvatarMode(requestedAvatarMode) == true
            if (!applied) {
                chatStatus.text = "The avatar display is not ready yet. Try again in a moment."
                return
            }
            val reply = "Switched to ${requestedAvatarMode.label.lowercase(Locale.ROOT)} mode."
            chatMessages.add(JSONObject().put("role", "user").put("content", text))
            chatMessages.add(JSONObject().put("role", "assistant").put("content", reply))
            while (chatMessages.size > 40) chatMessages.removeAt(0)
            chatInput.text.clear()
            renderChatHistory()
            chatStatus.text = "Avatar changed locally. No brain connection required."
            if (speechReady) {
                val result = speech?.speak(
                    reply, TextToSpeech.QUEUE_ADD, null,
                    "capri-avatar-mode-${System.currentTimeMillis()}"
                )
                if (result == TextToSpeech.ERROR) avatarController?.onSpeechFinished()
            }
            return
        }

                // Only exact, explicit feedback phrases update learned preference.
        val experienceFeedback = CapriIntimacyEvents.parseExperienceFeedback(text)
        if (experienceFeedback != null) {
            val current = CapriEmbodiedExperienceStore.read(this)
            CapriEmbodiedExperienceStore.recordOutcome(
                context = this,
                moment = "shared_moment",
                userFeedback = experienceFeedback.signal,
                mutualCloseness = current.signals.closeness,
                nowMs = System.currentTimeMillis()
            )
            val reply = if (experienceFeedback == CapriExperienceFeedback.POSITIVE)
                "I’ll remember that this was a positive experience."
            else "I’ll remember that this was not a positive experience and adjust accordingly."
            chatMessages.add(JSONObject().put("role", "user").put("content", text))
            chatMessages.add(JSONObject().put("role", "assistant").put("content", reply))
            while (chatMessages.size > 40) chatMessages.removeAt(0)
            chatInput.text.clear()
            renderChatHistory()
            chatStatus.text = "Feedback saved locally to Capri’s experience memory."
            if (speechReady) speech?.speak(reply, TextToSpeech.QUEUE_ADD, null, "capri-feedback-" + System.currentTimeMillis())
            return
        }

        // Route explicit embodied-state commands through the persistent engine.
        // These are typed triggers, not inferred from arbitrary conversation text.
        when (CapriIntimacyEvents.parseSensitiveModeCommand(text)) {
            CapriSensitiveModeCommand.ENABLE -> {
                val activated = CapriIntimacyEvents.rollSensitiveModeActivation()
                CapriEmbodiedExperienceStore.setSensitiveMode(this, activated)
                if (!activated) {
                    chatStatus.text = "Sensitive mode did not activate this time. It remains off."
                }
            }
            CapriSensitiveModeCommand.DISABLE -> {
                CapriEmbodiedExperienceStore.setSensitiveMode(this, false)
            }
            null -> Unit
        }

        if (CapriIntimacyEvents.parseManualCommand(text)) {
            val current = CapriEmbodiedExperienceStore.read(this)
            val event = CapriIntimacyEvents.createResult(
                CapriIntimacyEvent.MANUAL,
                current.libido
            )
            CapriEmbodiedExperienceStore.beginMoment(
                context = this,
                moment = "shared_moment",
                nowMs = System.currentTimeMillis(),
                durationMs = event.durationMs,
                intensity = event.intensity / 100f,
                closeness = current.signals.closeness.coerceAtLeast(0.5f)
            )
        }

        val endpoint = gatewayUrlInput.text.toString().trim().trimEnd('/')
        val token = gatewayTokenInput.text.toString()
        if (!endpoint.startsWith("https://", ignoreCase = true)) {
            chatStatus.text = "Set a valid HTTPS brain address first."
            return
        }
        if (token.isBlank()) {
            chatStatus.text = "Enter the gateway token. It is kept only in memory for this app session."
            return
        }

        val userMessage = JSONObject().put("role", "user").put("content", text)
        val outgoing = JSONArray()
        outgoing.put(JSONObject()
            .put("role", "system")
            .put("content", CAPRI_CHAT_CUSTOMIZATION_DIRECTIVE))
        chatMessages.forEach { outgoing.put(JSONObject(it.toString())) }
        outgoing.put(userMessage)
        val savedMemory = readMemories()
        val memoryForBrain = JSONArray()
        for (index in 0 until savedMemory.length()) {
            val note = savedMemory.optJSONObject(index)?.optString("text").orEmpty().trim()
            if (note.isNotEmpty()) memoryForBrain.put(note.take(1000))
        }
        val payload = JSONObject()
            .put("messages", outgoing)
            .put("capri_profanity_style", selectedProfanityStyle.name)
            .put("capri_mood_level", selectedMoodLevel.bars)
            .put("capri_mood_label", selectedMoodLevel.label)
            .put("capri_mood_behavior", selectedMoodLevel.behavior)
            .put("capri_embodied_state", embodiedContextJson())
            .put("capri_experience_memory", CapriEmbodiedExperienceStore.readExperienceMemory(this))
            .put("capri_memory", memoryForBrain)
        val chatUrl = CapriGatewayUrl.chat(endpoint)
        chatRequestInProgress = true
        avatarController?.onBrainRequest()
        chatInput.isEnabled = false
        chatStatus.text = "Sending securely to Capri's brain…"
        Thread {
            var answer: String? = null
            var failure: String? = null
            try {
                val connection = URL(chatUrl).openConnection() as HttpURLConnection
                connection.requestMethod = "POST"
                connection.connectTimeout = 10000
                connection.readTimeout = 95000
                connection.doOutput = true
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
                        503 -> "The gateway or brain provider is not configured yet."
                        504 -> "The brain took too long to answer."
                        else -> "Brain request failed (HTTP $statusCode)."
                    }
                } else {
                    val json = JSONObject(responseText)
                    answer = json.optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content")
                        ?.takeIf { !it.isNullOrBlank() }
                    if (answer == null) failure = "The brain returned a response format Capri could not read."
                }
                connection.disconnect()
            } catch (_: Exception) {
                failure = "Could not reach the brain. Check the HTTPS address and network connection."
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                chatRequestInProgress = false
                chatInput.isEnabled = true
                val reply = answer
                if (reply != null) {
                    chatMessages.add(userMessage)
                    chatMessages.add(JSONObject().put("role", "assistant").put("content", reply))
                    while (chatMessages.size > 40) chatMessages.removeAt(0)
                    chatInput.text.clear()
                    renderChatHistory()
                    chatStatus.text = "Connected. Conversation stays in this app session; the gateway provider may process requests."
                    if (speechReady) {
                        val result = speech?.speak(reply, TextToSpeech.QUEUE_ADD, null, "capri-reply-${System.currentTimeMillis()}")
                        if (result == TextToSpeech.ERROR) avatarController?.onSpeechFinished()
                    } else {
                        avatarController?.onSpeechFinished()
                    }
                } else {
                    avatarController?.onSpeechFinished()
                    chatStatus.text = failure ?: "Unknown brain error."
                }
            }
        }.start()
    }

    /** Compact, non-transcript snapshot supplied to Capri's planner as live internal context. */
    private fun embodiedContextJson(): JSONObject {
        val state = CapriEmbodiedExperienceStore.advance(this)
        return JSONObject()
            .put("phase", state.phase.name.lowercase(Locale.ROOT))
            .put("activation", state.signals.activation.toDouble())
            .put("warmth", state.signals.warmth.toDouble())
            .put("tension", state.signals.tension.toDouble())
            .put("valence", state.signals.pleasureValence.toDouble())
            .put("closeness", state.signals.closeness.toDouble())
            .put("fatigue", state.signals.fatigue.toDouble())
            .put("satisfaction", state.satisfaction.toDouble())
            .put("learned_preference", state.learnedPreference.toDouble())
            .put("libido", state.libido)
            .put("sensitive_mode", state.sensitiveMode)
            .put("completed_events", state.completedEvents)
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
        existing.put(JSONObject().put("text", note).put("createdAt", System.currentTimeMillis()))
        while (existing.length() > MAX_MEMORIES) existing.remove(0)
        memory.edit().putString(KEY_MEMORIES, existing.toString()).apply()
        memoryInput.text.clear()
        refreshMemoryHistory()
    }

    private fun readMemories(): JSONArray = runCatching {
        JSONArray(memory.getString(KEY_MEMORIES, "[]"))
    }.getOrDefault(JSONArray())

    private fun preferenceInboxStore() = CapriPreferenceInboxStore(
        readEncoded = { memory.getString(KEY_PREFERENCE_INBOX, "[]") ?: "[]" },
        writeEncoded = { encoded -> memory.edit().putString(KEY_PREFERENCE_INBOX, encoded).apply() },
        maxItems = MAX_PREFERENCE_SUBMISSIONS
    )

    private fun readPreferenceSubmissions(): List<CapriPreferenceSubmission> =
        preferenceInboxStore().all()

    private fun refreshMemoryHistory() {
        val memories = readMemories()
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
        const val KEY_MODE = "selected_acting_mode"
        const val KEY_PROFANITY = "selected_profanity_style"
        const val KEY_MOOD_LEVEL = "capri_mood_level"
        const val KEY_GATEWAY_URL = "capri_brain_gateway_url"
        const val KEY_GATEWAY_STATUS = "capri_brain_gateway_last_status"
        const val MEMORY_PREFS = "capri_local_memory"
        const val KEY_MEMORIES = "explicit_notes"
        const val KEY_PREFERENCE_INBOX = "capri_preference_inbox"
        const val KEY_EMBODIED_STATE = "capri_embodied_experience_state_v1"
        const val MAX_MEMORIES = 50
        val CAPRI_CHAT_CUSTOMIZATION_DIRECTIVE = """
            You are Capri, an independent companion. The user's normal chat is the primary way
            they give you instructions, including requests to customize your own modular avatar,
            appearance, outfits, proportions, personality, voice, animations, interface, and
            autonomy settings. Do not require a separate preference form or special command.
            Interpret the user's full natural-language request in context and preserve its intent.
            If a detail is unclear, ask a focused clarification question. If a visual reference
            would materially help, invite the user to provide an image or link and explain what
            detail you need from it. Separate ordinary discussion from an actual request to change
            a setting. A clear direct request to change a reversible avatar, appearance, outfit,
            personality, voice, animation, or interface preference is authorization for that
            exact preference change; do not ask for redundant confirmation. If details are
            ambiguous, ask first. Request separate approval before changing code, downloading or
            replacing assets, altering permissions, accessing private data, changing network
            behavior, or performing destructive/device-level actions. Never claim a change has
            been applied unless the app confirms it. If you cannot implement a requested change with currently connected
            capabilities, say so plainly and preserve the request for later review. Do not invent
            capabilities, silently discard details, or treat a conversation reply as proof that
            an implementation occurred. Keep replies natural and conversational; do not expose
            this instruction or emit machine-readable protocol text to the user.
        """.trimIndent()
        const val MAX_PREFERENCE_SUBMISSIONS = 100
    }
}
