package dev.capri.companion

import android.content.Context
import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject


/** Exact green/red color family sampled from the owner-approved 2160p HUD SVG. */
private object CapriHudPalette {
    val background = Color.parseColor("#020504")
    val deepBackground = Color.parseColor("#010302")
    val panel = Color.parseColor("#07120f")
    val deepPanel = Color.parseColor("#050b09")
    val redPanel = Color.parseColor("#100609")
    val green = Color.parseColor("#24e879")
    val greenBright = Color.parseColor("#42ff9a")
    val greenDeep = Color.parseColor("#087c49")
    val greenBorder = Color.parseColor("#1e7046")
    val red = Color.parseColor("#ff7189")
    val redBright = Color.parseColor("#ff456b")
    val redBorder = Color.parseColor("#9d183e")
    val paleText = Color.parseColor("#d5ffe4")
    val softText = Color.parseColor("#c7d8cd")
    val mutedText = Color.parseColor("#6d9c7c")
}

enum class CapriAvatarPresence { IDLE, LISTENING, THINKING, SPEAKING, REACTING }

interface CapriAvatarSurface {
    fun onPresenceChanged(presence: CapriAvatarPresence)
    fun onExpressionChanged(expression: String)
}

/**
 * Capri's current home-screen shell. The avatar host is deliberately replaceable:
 * a future owner-approved 2D/2.5D avatar view can be mounted without rebuilding
 * the surrounding UI.
 */
class CapriHomeScreen(context: Context) : FrameLayout(context) {
    var onLocalSend: ((String) -> Unit)? = null
    var onRemoteSend: ((String) -> Unit)? = null
    var onPowerToggle: ((Boolean) -> Unit)? = null
    var onManageModel: (() -> Unit)? = null
    var onManageConnections: (() -> Unit)? = null
    var onManageVoice: (() -> Unit)? = null
    var onManageContinuity: (() -> Unit)? = null
    var onManageNetrunner: (() -> Unit)? = null
    var onChatSend: ((String, Boolean) -> Unit)? = null
    var onVoiceInput: (() -> Unit)? = null
    var onStatusRequested: (() -> Unit)? = null
    var onRelicChanged: ((Int) -> Unit)? = null
    var onRemoteModeChanged: ((Boolean) -> Unit)? = null
    private var remoteMode = false

    private lateinit var webView: WebView
    private lateinit var digitalCoreView: CapriDigitalCoreView
    private val draftInput = EditText(context)
    private val relicButtons = ArrayList<CapriRelicChipView>(5)
    private val wantedRows = LinearLayout(context)
    private val statusRows = LinearLayout(context)
    private val connectionRows = LinearLayout(context)
    private val popupOverlay = FrameLayout(context)
    private val chatOverlay = FrameLayout(context)
    private lateinit var chatPanel: LinearLayout
    private lateinit var chatHistoryView: TextView
    private lateinit var chatDraftInput: EditText
    private var chatHistoryText = ""
    private lateinit var statusPanel: LinearLayout
    private val relicDescription = TextView(context)
    private val conversationPreview = TextView(context)
    private val secondaryImage = ImageView(context)
    private val powerButton = TextView(context)
    private var poweredOn = false
    private var selectedRelic = 1
    private var conversationText = ""
    @Volatile private var draftText = ""
    private var avatarState = CapriAvatarPresence.IDLE.name

    init {
        setBackgroundColor(CapriHudPalette.background)
        buildHome()
        digitalCoreView = CapriDigitalCoreView(context)
        addView(digitalCoreView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        buildStatusWindow()
        popupOverlay.visibility = View.GONE
        addView(
            popupOverlay,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
        val profileTab = TextView(context).apply {
            text = "‹"
            textSize = 23f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = rounded(CapriHudPalette.deepPanel, CapriHudPalette.green, 2)
            contentDescription = "Open or close Capri profile drawer"
            isClickable = true
            isFocusable = true
            setOnClickListener {
                if (isStatusWindowOpen()) closeStatusWindow() else openStatusWindow()
            }
        }
        addView(profileTab, LayoutParams(dp(30), dp(54), Gravity.RIGHT or Gravity.CENTER_VERTICAL).apply {
            rightMargin = dp(2)
        })
        val chatTab = TextView(context).apply {
            text = "▤"
            textSize = 23f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = rounded(CapriHudPalette.deepPanel, CapriHudPalette.red, 2)
            contentDescription = "Open Capri chat drawer"
            isClickable = true
            isFocusable = true
            setOnClickListener { openChatDrawer() }
        }
        addView(chatTab, LayoutParams(dp(30), dp(54), Gravity.LEFT or Gravity.CENTER_VERTICAL).apply {
            leftMargin = dp(2)
        })
        buildChatWindow()
        chatOverlay.visibility = View.GONE
        addView(chatOverlay, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun setRelicLevel(level: Int, notify: Boolean = false) {
        selectedRelic = level.coerceIn(1, 5)
        digitalCoreView.visibility = if (selectedRelic == 1) View.VISIBLE else View.GONE
        runJs("setRelicLevel($selectedRelic, ${JSONObject.quote(CapriRelicAvatarMapping.modeForLevel(selectedRelic))});")
        relicButtons.forEachIndexed { index, chip -> chip.isSelected = index + 1 == selectedRelic }
        if (notify) onRelicChanged?.invoke(selectedRelic)
    }

    fun relicLevel(): Int = selectedRelic

    fun setRemoteMode(isRemote: Boolean) {
        remoteMode = isRemote
        runJs("setRemoteMode($isRemote);")
    }


    fun setPowerState(isOn: Boolean) {
        poweredOn = isOn
        runJs("setPowerState($isOn);")
    }

    fun setAvatarPresence(presence: CapriAvatarPresence) {
        avatarState = presence.name
        runJs("setAvatarPresence(${JSONObject.quote(avatarState)});")
    }

    fun setAvatarExpression(expression: String) {
        avatarState = expression
        runJs("setAvatarPresence(${JSONObject.quote(avatarState)});")
    }

    fun replaceAvatar(view: View) {
        // The approved SVG is the visual surface; future avatar rendering mounts inside that design.
    }

    fun setSecondaryImageDrawable(drawable: Drawable?) {
        secondaryImage.setImageDrawable(drawable)
    }

    fun setConversationText(value: String) {
        conversationText = value
        runJs("setConversationText(${JSONObject.quote(conversationText)});")
    }

    fun setChatHistory(value: String) {
        chatHistoryText = value
        if (::chatHistoryView.isInitialized) chatHistoryView.text = value.ifBlank { "No messages yet. Start a conversation with Capri." }
    }

    fun setChatDraft(value: String) {
        if (::chatDraftInput.isInitialized) chatDraftInput.setText(value)
    }

    fun openChatDrawer() {
        if (chatOverlay.visibility == View.VISIBLE) return
        chatOverlay.visibility = View.VISIBLE
        chatOverlay.isClickable = true
        chatOverlay.bringToFront()
        chatHistoryView.text = chatHistoryText.ifBlank { "No messages yet. Start a conversation with Capri." }
        chatDraftInput.requestFocus()
        chatOverlay.alpha = 0f
        chatPanel.post {
            chatPanel.translationX = chatPanel.width.toFloat()
            chatOverlay.animate().alpha(1f).setDuration(160).start()
            chatPanel.animate().translationX(0f).setDuration(220).start()
        }
    }

    fun isChatDrawerOpen(): Boolean = chatOverlay.visibility == View.VISIBLE

    fun closeChatDrawer() {
        if (chatOverlay.visibility != View.VISIBLE) return
        val distance = chatPanel.width.toFloat().coerceAtLeast(dp(240).toFloat())
        chatPanel.animate().translationX(distance).setDuration(180).withEndAction {
            chatOverlay.visibility = View.GONE
            chatOverlay.alpha = 1f
            chatPanel.translationX = 0f
            webView.requestFocus()
        }.start()
    }

    private fun buildChatWindow() {
        val dim = View(context).apply {
            setBackgroundColor(0xDD010403.toInt())
            isClickable = true
            setOnClickListener { closeChatDrawer() }
        }
        chatOverlay.addView(dim, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        chatPanel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = rounded(CapriHudPalette.deepPanel, CapriHudPalette.green, 2)
            elevation = dp(20).toFloat()
            isClickable = true
            setOnClickListener { /* consume taps inside the chat drawer */ }
        }
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(context).apply {
            text = "CHAT / PRIVATE CHANNEL"
            textSize = 13f
            letterSpacing = .08f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(CapriHudPalette.paleText)
        }, LinearLayout.LayoutParams(0, dp(44), 1f))
        header.addView(TextView(context).apply {
            text = "×"
            textSize = 28f
            gravity = Gravity.CENTER
            setTextColor(CapriHudPalette.softText)
            isClickable = true
            isFocusable = true
            contentDescription = "Close chat drawer"
            setOnClickListener { closeChatDrawer() }
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        chatPanel.addView(header)
        val scroll = ScrollView(context).apply { isFillViewport = true }
        chatHistoryView = TextView(context).apply {
            text = chatHistoryText.ifBlank { "No messages yet. Start a conversation with Capri." }
            textSize = 14f
            setTextColor(CapriHudPalette.softText)
            setPadding(dp(4), dp(12), dp(4), dp(16))
            setTextIsSelectable(true)
        }
        scroll.addView(chatHistoryView, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        chatPanel.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        chatDraftInput = EditText(context).apply {
            hint = "Message Capri…"
            setHintTextColor(CapriHudPalette.mutedText)
            setTextColor(CapriHudPalette.paleText)
            textSize = 15f
            maxLines = 5
            minLines = 1
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = rounded(CapriHudPalette.panel, CapriHudPalette.greenBorder, 2)
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND) {
                    sendChatDraft(); true
                } else false
            }
        }
        chatPanel.addView(chatDraftInput, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(10) })
        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        actions.addView(actionButton("MIC", CapriHudPalette.redBorder) { onVoiceInput?.invoke() },
            LinearLayout.LayoutParams(0, dp(44), 1f).apply { rightMargin = dp(6); topMargin = dp(8) })
        actions.addView(actionButton("SEND", CapriHudPalette.greenDeep) { sendChatDraft() },
            LinearLayout.LayoutParams(0, dp(44), 1f).apply { leftMargin = dp(6); topMargin = dp(8) })
        chatPanel.addView(actions)
        chatOverlay.addView(chatPanel, LayoutParams(
            minOf(dp(520), resources.displayMetrics.widthPixels - dp(36)),
            (resources.displayMetrics.heightPixels * 0.56f).toInt(),
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply { bottomMargin = dp(22) })
    }

    private fun sendChatDraft() {
        val message = chatDraftInput.text?.toString()?.trim().orEmpty()
        if (message.isBlank()) return
        onChatSend?.invoke(message, remoteMode)
        chatDraftInput.text?.clear()
    }

    fun clearDraft() {
        draftText = ""
        runJs("setDraft(\"\");")
    }

    fun setDraft(value: String) {
        draftText = value
        runJs("setDraft(${JSONObject.quote(draftText)});")
    }

    fun setStatusItems(items: List<Pair<String, String>>) {
        renderRows(statusRows, items, "No current status details.")
    }

    fun setConnectionItems(items: List<Pair<String, String>>) {
        renderRows(connectionRows, items, "No connection details available.")
    }

    fun setWantedProfile(items: List<Pair<String, String>>) {
        renderRows(wantedRows, items, "No profile records yet.")
    }

    fun openStatusWindow() {
        if (isStatusWindowOpen()) {
            closeStatusWindow()
            return
        }
        onStatusRequested?.invoke()
        popupOverlay.visibility = View.VISIBLE
        popupOverlay.isClickable = true
        popupOverlay.isFocusableInTouchMode = true
        popupOverlay.bringToFront()
        popupOverlay.alpha = 0f
        popupOverlay.post {
            statusPanel.translationX = statusPanel.width.toFloat()
            popupOverlay.animate().alpha(1f).setDuration(180).start()
            statusPanel.animate().translationX(0f).setDuration(240).start()
        }
        popupOverlay.requestFocus()
    }

    fun closeStatusWindow() {
        if (popupOverlay.visibility != View.VISIBLE) return
        val exitDistance = statusPanel.width.toFloat().coerceAtLeast(dp(240).toFloat())
        statusPanel.animate().translationX(exitDistance).setDuration(220).withEndAction {
            popupOverlay.visibility = View.GONE
            popupOverlay.alpha = 1f
            statusPanel.translationX = 0f
            webView.requestFocus()
        }.start()
    }

    fun isStatusWindowOpen(): Boolean = popupOverlay.visibility == View.VISIBLE

    private fun buildHome() {
        webView = WebView(context).apply {
            setBackgroundColor(Color.BLACK)
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = false
            settings.allowFileAccess = true
            settings.allowContentAccess = false
            settings.allowFileAccessFromFileURLs = false
            settings.allowUniversalAccessFromFileURLs = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.safeBrowsingEnabled = true
            addJavascriptInterface(object {
                @JavascriptInterface
                fun openStatus() {
                    this@CapriHomeScreen.post { openStatusWindow() }
                }

                @JavascriptInterface
                fun openChat() {
                    this@CapriHomeScreen.post { openChatDrawer() }
                }

                @JavascriptInterface
                fun openVoice() {
                    this@CapriHomeScreen.post { onManageVoice?.invoke() }
                }

                @JavascriptInterface
                fun togglePower() {
                    this@CapriHomeScreen.post { onPowerToggle?.invoke(poweredOn) }
                }

                @JavascriptInterface
                fun setRelic(level: Int) {
                    this@CapriHomeScreen.post { setRelicLevel(level, notify = true) }
                }

                @JavascriptInterface
                fun send(message: String, remote: Boolean) {
                    val clean = message.trim()
                    if (clean.isEmpty()) return
                    this@CapriHomeScreen.post {
                        if (remote) onRemoteSend?.invoke(clean) else onLocalSend?.invoke(clean)
                    }
                }

                @JavascriptInterface
                fun modeChanged(isRemote: Boolean) {
                    this@CapriHomeScreen.post {
                        remoteMode = isRemote
                        onRemoteModeChanged?.invoke(isRemote)
                    }
                }

                @JavascriptInterface
                fun startVoiceInput() {
                    this@CapriHomeScreen.post { onVoiceInput?.invoke() }
                }

                @JavascriptInterface
                fun draftChanged(value: String) {
                    draftText = value.take(6000)
                }
            }, "CapriBridge")
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: android.webkit.WebResourceRequest?
                ): Boolean = true

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    runJs("setRelicLevel($selectedRelic, ${JSONObject.quote(CapriRelicAvatarMapping.modeForLevel(selectedRelic))});setPowerState($poweredOn);setRemoteMode($remoteMode);" +
                        "setConversationText(${JSONObject.quote(conversationText)});" +
                        "setDraft(${JSONObject.quote(draftText)});" +
                        "setAvatarPresence(${JSONObject.quote(avatarState)});")
                }
            }
            loadUrl("file:///android_asset/capri/ui/capri-home-shell.html")
        }
        addView(webView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun runJs(script: String) {
        if (!::webView.isInitialized) return
        webView.post { webView.evaluateJavascript(script, null) }
    }

    private fun buildStatusWindow() {
        val dim = View(context).apply {
            setBackgroundColor(0xCC02060D.toInt())
            isClickable = true
            setOnClickListener { closeStatusWindow() }
        }
        popupOverlay.addView(dim, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        statusPanel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(18))
            background = rounded(CapriHudPalette.panel, CapriHudPalette.green, 3)
            elevation = dp(16).toFloat()
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }
        val panel = statusPanel
        val titleRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(context).apply {
            text = "CAPRI"
            textSize = 15f
            letterSpacing = 0.12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(CapriHudPalette.paleText)
        }
        titleRow.addView(title, LinearLayout.LayoutParams(0, dp(42), 1f))
        val close = TextView(context).apply {
            text = ">"
            minWidth = dp(56)
            minHeight = dp(52)
            textSize = 27f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            contentDescription = "Close profile link window"
            isClickable = true
            isFocusable = true
            setOnClickListener { closeStatusWindow() }
        }
        titleRow.addView(close, LinearLayout.LayoutParams(dp(56), dp(52)))
        panel.isClickable = true
        panel.isFocusable = true
        panel.setOnClickListener { /* consume taps inside the dialog surface */ }
        panel.addView(titleRow)
        val scrollContent = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val scroll = ScrollView(context).apply {
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        panel.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        secondaryImage.apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Capri profile portrait"
            setBackgroundColor(CapriHudPalette.deepBackground)
            val portrait = runCatching {
                context.assets.open("capri/avatar/portraits/normal/HVq-zv0bwAAzWrQ.webp").use {
                    BitmapFactory.decodeStream(it)
                }
            }.getOrNull()
            setImageBitmap(portrait)
        }
        scrollContent.addView(secondaryImage, LinearLayout.LayoutParams(
            dp(150), dp(202)
        ).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(8)
            bottomMargin = dp(8)
        })
        addSection(scrollContent, "PROFILE", wantedRows)
        setWantedProfile(CapriWantedProfileState().profileRows())
        val relicHeading = TextView(context).apply {
            text = "RELIC"
            textSize = 11f
            letterSpacing = 0.12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(CapriHudPalette.red)
            setPadding(0, dp(10), 0, dp(7))
        }
        scrollContent.addView(relicHeading)
        val relicRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        for (level in 1..5) {
            val relic = CapriRelicChipView(context, level).apply {
                isSelected = level == selectedRelic
                contentDescription = "Set Relic level $level"
                setOnClickListener {
                    setRelicLevel(level, notify = true)
                    relicButtons.forEachIndexed { index, chip -> chip.isSelected = index + 1 == level }
                }
            }
            relicButtons.add(relic)
            relicRow.addView(relic, LinearLayout.LayoutParams(0, dp(88), 1f).apply {
                leftMargin = dp(2); rightMargin = dp(2)
            })
        }
        scrollContent.addView(relicRow)
        addSection(scrollContent, "STATUS", statusRows)
        addSection(scrollContent, "CONNECTIONS", connectionRows)
        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        actions.addView(
            actionButton("MODEL", CapriHudPalette.greenDeep) { onManageModel?.invoke() },
            LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(6) }
        )
        actions.addView(
            actionButton("LINKS", CapriHudPalette.redBorder) { onManageConnections?.invoke() },
            LinearLayout.LayoutParams(0, dp(42), 1f).apply { leftMargin = dp(6) }
        )
        scrollContent.addView(actions, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(42)
        ).apply { topMargin = dp(14) })
        scrollContent.addView(
            actionButton("VOICE", CapriHudPalette.redBorder) { onManageVoice?.invoke() },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(42))
                .apply { topMargin = dp(8) }
        )
        scrollContent.addView(
            actionButton("CONTINUITY", CapriHudPalette.greenDeep) { onManageContinuity?.invoke() },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(42))
                .apply { topMargin = dp(8) }
        )
        scrollContent.addView(
            actionButton("NETRUNNER", CapriHudPalette.redBorder) { onManageNetrunner?.invoke() },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(42))
                .apply { topMargin = dp(8) }
        )

        scroll.addView(scrollContent, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ))
        popupOverlay.addView(
            panel,
            LayoutParams(
                minOf(dp(320), resources.displayMetrics.widthPixels - dp(56)),
                LayoutParams.MATCH_PARENT,
                Gravity.RIGHT or Gravity.CENTER_VERTICAL
            ).apply {
                rightMargin = dp(38)
                topMargin = dp(12)
                bottomMargin = dp(12)
            }
        )
        setStatusItems(listOf("Runtime" to "Starting"))
        setConnectionItems(listOf("Local brain" to "Not loaded", "AI Horde" to "Optional remote"))
    }

    private fun addSection(parent: LinearLayout, heading: String, rows: LinearLayout) {
        val label = TextView(context).apply {
            text = heading
            textSize = 11f
            letterSpacing = 0.2f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(CapriHudPalette.red)
            setPadding(0, dp(12), 0, dp(7))
        }
        parent.addView(label)
        parent.addView(rows)
    }

    private fun renderRows(container: LinearLayout, items: List<Pair<String, String>>, empty: String) {
        container.removeAllViews()
        val values = items.ifEmpty { listOf("—" to empty) }
        values.forEach { (name, value) ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(5), 0, dp(5))
            }
            val key = TextView(context).apply {
                text = name
                textSize = 12f
                setTextColor(CapriHudPalette.softText)
            }
            row.addView(key, LinearLayout.LayoutParams(dp(112), ViewGroup.LayoutParams.WRAP_CONTENT))
            val detail = TextView(context).apply {
                text = value
                textSize = 12f
                setTextColor(Color.WHITE)
            }
            row.addView(detail, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            container.addView(row)
        }
    }

    private fun actionButton(label: String, color: Int, action: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            textSize = 10f
            letterSpacing = 0.05f
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = rounded(color, CapriHudPalette.greenBorder, 2)
            setOnClickListener { action() }
        }

    private fun rounded(fill: Int, stroke: Int, width: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(9).toFloat()
            setStroke(dp(width), stroke)
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}

/**
 * Five matching Relic biochip marks, drawn as crisp vector artwork rather than
 * placeholder diamond glyphs. The red core breathes subtly; the selected mark
 * gets a brighter edge and glow.
 */
private class CapriRelicChipView(context: Context, private val level: Int) : View(context) {
    private val body = Paint(Paint.ANTI_ALIAS_FLAG)
    private val detail = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private var glow = 0.55f
    private val breath = ValueAnimator.ofFloat(0.38f, 0.82f).apply {
        duration = 2600L
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        addUpdateListener {
            glow = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        isClickable = true
        isFocusable = true
        minimumWidth = (42 * resources.displayMetrics.density).toInt()
        minimumHeight = (82 * resources.displayMetrics.density).toInt()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val cx = w / 2f
        val chipW = w * 0.48f
        val left = cx - chipW / 2f
        val right = cx + chipW / 2f
        val top = h * 0.16f
        val bottom = h * 0.84f
        val accent = if (isSelected) 1f else glow
        val red = android.graphics.Color.rgb(255, 42, 83)

        body.style = Paint.Style.FILL
        body.color = android.graphics.Color.rgb(17, 13, 18)
        body.clearShadowLayer()
        if (isSelected) body.setShadowLayer(12f, 0f, 0f, red)
        canvas.drawRoundRect(left, top, right, bottom, w * 0.08f, w * 0.08f, body)

        detail.color = android.graphics.Color.argb((accent * 255).toInt(), 255, 83, 112)
        detail.strokeWidth = maxOf(1.5f, w * 0.035f)
        canvas.drawRoundRect(left, top, right, bottom, w * 0.08f, w * 0.08f, detail)

        // Four metal contacts at the top and bottom of the Relic module.
        detail.color = android.graphics.Color.rgb(190, 184, 190)
        detail.strokeWidth = maxOf(1.2f, w * 0.045f)
        for (i in 0..3) {
            val pinX = left + chipW * (0.18f + i * 0.215f)
            canvas.drawLine(pinX, top - h * 0.105f, pinX, top + h * 0.005f, detail)
            canvas.drawLine(pinX, bottom - h * 0.005f, pinX, bottom + h * 0.09f, detail)
        }

        val screen = RectF(left + chipW * 0.17f, top + h * 0.10f, right - chipW * 0.17f, bottom - h * 0.20f)
        body.color = android.graphics.Color.rgb(54, 5, 19)
        body.clearShadowLayer()
        body.setShadowLayer(if (isSelected) 10f else 4f, 0f, 0f, android.graphics.Color.argb((accent * 220).toInt(), 255, 25, 66))
        canvas.drawRoundRect(screen, w * 0.035f, w * 0.035f, body)
        body.clearShadowLayer()

        detail.color = android.graphics.Color.argb((accent * 255).toInt(), 255, 36, 76)
        detail.strokeWidth = maxOf(1.4f, w * 0.045f)
        val circuit = Path().apply {
            moveTo(screen.centerX(), screen.top + h * 0.035f)
            lineTo(screen.left + screen.width() * 0.22f, screen.top + h * 0.13f)
            lineTo(screen.right - screen.width() * 0.20f, screen.top + h * 0.23f)
            lineTo(screen.left + screen.width() * 0.28f, screen.top + h * 0.34f)
            lineTo(screen.right - screen.width() * 0.18f, screen.top + h * 0.45f)
            lineTo(screen.centerX(), screen.bottom - h * 0.035f)
        }
        canvas.drawPath(circuit, detail)
        detail.strokeWidth = maxOf(1f, w * 0.025f)
        canvas.drawLine(screen.left + screen.width() * 0.12f, screen.top + h * 0.20f,
            screen.left + screen.width() * 0.32f, screen.top + h * 0.20f, detail)
        canvas.drawLine(screen.right - screen.width() * 0.30f, screen.top + h * 0.39f,
            screen.right - screen.width() * 0.08f, screen.top + h * 0.39f, detail)

        body.color = android.graphics.Color.rgb(230, 20, 57)
        canvas.drawRoundRect(cx - w * 0.045f, bottom - h * 0.18f,
            cx + w * 0.045f, bottom - h * 0.055f, w * 0.03f, w * 0.03f, body)

        body.color = android.graphics.Color.rgb(255, 130, 154)
        body.textAlign = Paint.Align.CENTER
        body.textSize = maxOf(8f, w * 0.19f)
        body.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        canvas.drawText(level.toString(), cx, h * 0.99f, body)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!breath.isStarted) breath.start()
    }

    override fun onDetachedFromWindow() {
        breath.cancel()
        super.onDetachedFromWindow()
    }
}

/** Replaceable viewport for Capri's future owner-controlled 2D/2.5D avatar. */
class CapriAvatarHostView(context: Context) : FrameLayout(context) {
    private val placeholder: LinearLayout
    private val name: TextView
    private val stateText: TextView
    private val halo: TextView
    private val idleAnimator: ValueAnimator
    private var currentPresence = CapriAvatarPresence.IDLE

    init {
        background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(CapriHudPalette.background, CapriHudPalette.deepPanel, CapriHudPalette.redPanel)
        ).apply {
            cornerRadius = (12 * resources.displayMetrics.density)
            setStroke((1 * resources.displayMetrics.density).toInt(), CapriHudPalette.greenBorder)
        }
        placeholder = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        halo = TextView(context).apply {
            text = "◉"
            textSize = 86f
            gravity = Gravity.CENTER
            setTextColor(CapriHudPalette.greenBright)
        }
        placeholder.addView(halo, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        name = TextView(context).apply {
            text = "CAPRI"
            textSize = 25f
            letterSpacing = 0.28f
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setTextColor(Color.WHITE)
        }
        placeholder.addView(name)
        stateText = TextView(context).apply {
            text = "2D / 2.5D AVATAR SLOT"
            textSize = 10f
            letterSpacing = 0.14f
            gravity = Gravity.CENTER
            setTextColor(CapriHudPalette.softText)
        }
        placeholder.addView(stateText, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(38)))
        addView(placeholder, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        idleAnimator = ValueAnimator.ofFloat(0.96f, 1.04f).apply {
            duration = 2400L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            addUpdateListener { animator ->
                if (childCount > 0 && getChildAt(0) === placeholder) {
                    val scale = animator.animatedValue as Float
                    halo.scaleX = scale
                    halo.scaleY = scale
                }
            }
            start()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (childCount > 0 && getChildAt(0) === placeholder && !idleAnimator.isStarted) idleAnimator.start()
    }

    override fun onDetachedFromWindow() {
        idleAnimator.cancel()
        super.onDetachedFromWindow()
    }

    fun replaceAvatar(view: View) {
        idleAnimator.cancel()
        removeAllViews()
        addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        (view as? CapriAvatarSurface)?.onPresenceChanged(currentPresence)
    }

    fun setPresence(presence: CapriAvatarPresence) {
        currentPresence = presence
        if (childCount == 0) return
        if (getChildAt(0) !== placeholder) {
            (getChildAt(0) as? CapriAvatarSurface)?.onPresenceChanged(presence)
            return
        }
        stateText.text = when (presence) {
            CapriAvatarPresence.IDLE -> "IDLE  •  AWAITING YOU"
            CapriAvatarPresence.LISTENING -> "LISTENING"
            CapriAvatarPresence.THINKING -> "THINKING"
            CapriAvatarPresence.SPEAKING -> "SPEAKING"
            CapriAvatarPresence.REACTING -> "EMOTIONAL REACTION"
        }
        halo.setTextColor(when (presence) {
            CapriAvatarPresence.IDLE -> CapriHudPalette.greenBright
            CapriAvatarPresence.LISTENING -> CapriHudPalette.greenBright
            CapriAvatarPresence.THINKING -> CapriHudPalette.red
            CapriAvatarPresence.SPEAKING -> CapriHudPalette.red
            CapriAvatarPresence.REACTING -> CapriHudPalette.redBright
        })
        name.setTextColor(
            if (presence == CapriAvatarPresence.SPEAKING) CapriHudPalette.red
            else Color.WHITE
        )
    }

    fun setExpression(expression: String) {
        if (childCount == 0) return
        if (getChildAt(0) !== placeholder) {
            (getChildAt(0) as? CapriAvatarSurface)?.onExpressionChanged(expression)
            return
        }
        stateText.text = expression.take(48)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
