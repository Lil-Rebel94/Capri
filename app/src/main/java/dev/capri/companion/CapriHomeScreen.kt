package dev.capri.companion

import android.content.Context
import android.animation.ValueAnimator
import android.graphics.Color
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
    var onVoice: (() -> Unit)? = null
    var onAmbientListening: (() -> Unit)? = null
    var onPowerToggle: ((Boolean) -> Unit)? = null
    var onManageModel: (() -> Unit)? = null
    var onManageConnections: (() -> Unit)? = null
    var onLibidoChanged: ((Int) -> Unit)? = null

    private val avatarHost = CapriAvatarHostView(context)
    private val draftInput = EditText(context)
    private val libidoButtons = ArrayList<TextView>(5)
    private val statusRows = LinearLayout(context)
    private val connectionRows = LinearLayout(context)
    private val popupOverlay = FrameLayout(context)
    private val libidoDescription = TextView(context)
    private val conversationPreview = TextView(context)
    private val secondaryImage = ImageView(context)
    private val powerButton = TextView(context)
    private lateinit var ambientButton: TextView
    private var poweredOn = false
    private var selectedLibido = 1

    init {
        setBackgroundColor(Color.rgb(5, 10, 20))
        buildHome()
        buildStatusWindow()
        popupOverlay.visibility = View.GONE
        addView(
            popupOverlay,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
    }

    fun setLibidoLevel(level: Int, notify: Boolean = false) {
        selectedLibido = level.coerceIn(1, 5)
        libidoButtons.forEachIndexed { index, view ->
            val selected = index + 1 == selectedLibido
            view.background = rounded(
                if (selected) Color.rgb(36, 105, 143) else Color.rgb(15, 27, 43),
                if (selected) Color.rgb(113, 222, 255) else Color.rgb(44, 66, 91),
                2
            )
            view.setTextColor(if (selected) Color.WHITE else Color.rgb(155, 177, 197))
            view.alpha = if (selected) 1f else 0.78f
        }
        libidoDescription.text = when (selectedLibido) {
            1 -> "WORK MODE  •  Not interested"
            2 -> "LEVEL 2  •  Between work mode and playful"
            3 -> "PLAYFUL  •  Flirtatious, spicy energy"
            4 -> "LEVEL 4  •  Between playful and late-night"
            else -> "LATE NIGHT  •  May initiate a spicy chat"
        }
        if (notify) onLibidoChanged?.invoke(selectedLibido)
    }

    fun libidoLevel(): Int = selectedLibido

    fun setAmbientListening(active: Boolean) {
        if (!::ambientButton.isInitialized) return
        ambientButton.text = if (active) "MIC ON" else "MIC"
        ambientButton.background = rounded(
            if (active) Color.rgb(117, 47, 77) else Color.rgb(39, 82, 112),
            if (active) Color.rgb(255, 143, 190) else Color.rgb(80, 139, 171),
            2
        )
        ambientButton.contentDescription = if (active) "Stop ambient listening" else "Start ambient listening"
    }

    fun setPowerState(isOn: Boolean) {
        poweredOn = isOn
        powerButton.setTextColor(if (isOn) Color.rgb(255, 142, 177) else Color.rgb(125, 220, 255))
        powerButton.contentDescription = if (isOn) "Power off Capri" else "Power on Capri"
    }

    fun setAvatarPresence(presence: CapriAvatarPresence) {
        avatarHost.setPresence(presence)
    }

    fun setAvatarExpression(expression: String) {
        avatarHost.setExpression(expression)
    }

    fun replaceAvatar(view: View) {
        avatarHost.replaceAvatar(view)
    }

    fun setSecondaryImageDrawable(drawable: Drawable?) {
        secondaryImage.setImageDrawable(drawable)
    }

    fun setConversationText(value: String) {
        conversationPreview.text = value
        conversationPreview.visibility = if (value.isBlank()) View.GONE else View.VISIBLE
    }

    fun clearDraft() {
        draftInput.text.clear()
    }

    fun setDraft(value: String) {
        draftInput.setText(value)
        draftInput.setSelection(draftInput.text.length)
    }

    fun setStatusItems(items: List<Pair<String, String>>) {
        renderRows(statusRows, items, "No current status details.")
    }

    fun setConnectionItems(items: List<Pair<String, String>>) {
        renderRows(connectionRows, items, "No connection details available.")
    }

    fun openStatusWindow() {
        popupOverlay.visibility = View.VISIBLE
    }

    fun closeStatusWindow() {
        popupOverlay.visibility = View.GONE
    }

    private fun buildHome() {
        val page = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val soulChip = TextView(context).apply {
            text = "SOUL CHIP"
            textSize = 15f
            letterSpacing = 0.24f
            setTextColor(Color.rgb(154, 226, 255))
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        header.addView(soulChip, LinearLayout.LayoutParams(0, dp(42), 1f))
        val chipLight = TextView(context).apply {
            text = "●"
            textSize = 18f
            setTextColor(Color.rgb(104, 224, 255))
            gravity = Gravity.CENTER
        }
        header.addView(chipLight, LinearLayout.LayoutParams(dp(34), dp(42)))
        powerButton.apply {
            text = "⏻"
            textSize = 24f
            gravity = Gravity.CENTER
            background = rounded(Color.rgb(24, 17, 31), Color.rgb(100, 51, 83), 2)
            setOnClickListener { onPowerToggle?.invoke(poweredOn) }
        }
        header.addView(powerButton, LinearLayout.LayoutParams(dp(44), dp(42)).apply {
            leftMargin = dp(8)
        })
        page.addView(header)

        val avatarArea = FrameLayout(context).apply {
            background = rounded(Color.rgb(7, 16, 29), Color.rgb(24, 66, 91), 3)
        }
        avatarArea.addView(
            avatarHost,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        val secondary = FrameLayout(context).apply {
            background = rounded(Color.rgb(13, 29, 46), Color.rgb(108, 76, 132), 2)
            elevation = dp(8).toFloat()
            setOnClickListener { openStatusWindow() }
            contentDescription = "Open status and connections window"
        }
        secondaryImage.apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(28, 57, 80), Color.rgb(83, 49, 90), Color.rgb(12, 24, 39))
            ).apply { cornerRadius = dp(8).toFloat() }
        }
        secondary.addView(
            secondaryImage,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
        val secondaryLabel = TextView(context).apply {
            text = "SYSTEM WINDOW  ↗"
            textSize = 9f
            letterSpacing = 0.12f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setBackgroundColor(0x99050A14.toInt())
        }
        secondary.addView(
            secondaryLabel,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(25), Gravity.BOTTOM)
        )
        avatarArea.addView(
            secondary,
            FrameLayout.LayoutParams(dp(112), dp(82), Gravity.BOTTOM or Gravity.END).apply {
                rightMargin = dp(12)
                bottomMargin = dp(12)
            }
        )
        conversationPreview.apply {
            text = ""
            textSize = 12f
            maxLines = 3
            setTextColor(Color.WHITE)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = rounded(0xCC0A1726.toInt(), Color.rgb(47, 105, 137), 1)
            visibility = View.GONE
        }
        avatarArea.addView(
            conversationPreview,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.START
            ).apply {
                leftMargin = dp(12)
                rightMargin = dp(132)
                bottomMargin = dp(12)
            }
        )
        page.addView(
            avatarArea,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = dp(14)
                bottomMargin = dp(16)
            }
        )

        val libidoHeader = TextView(context).apply {
            text = "LIBIDO"
            textSize = 12f
            letterSpacing = 0.22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(255, 160, 196))
        }
        page.addView(libidoHeader)
        val levels = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        for (level in 1..5) {
            val button = TextView(context).apply {
                text = level.toString()
                textSize = 16f
                gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD
                setOnClickListener { setLibidoLevel(level, notify = true) }
            }
            libidoButtons.add(button)
            levels.addView(button, LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                leftMargin = if (level == 1) 0 else dp(6)
            })
        }
        page.addView(levels, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) })
        libidoDescription.textSize = 11f
        libidoDescription.setTextColor(Color.rgb(179, 199, 218))
        page.addView(libidoDescription, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(26)
        ).apply { topMargin = dp(5) })
        setLibidoLevel(1)

        val composer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        draftInput.apply {
            hint = "Say something to Capri…"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.rgb(111, 133, 155))
            textSize = 14f
            maxLines = 2
            background = rounded(Color.rgb(13, 23, 38), Color.rgb(43, 70, 95), 2)
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        composer.addView(draftInput, LinearLayout.LayoutParams(0, dp(48), 1f))
        val voice = actionButton("◉", Color.rgb(39, 82, 112)) { onVoice?.invoke() }
        composer.addView(voice, LinearLayout.LayoutParams(dp(44), dp(48)).apply { leftMargin = dp(6) })
        ambientButton = actionButton("MIC", Color.rgb(39, 82, 112)) { onAmbientListening?.invoke() }
        composer.addView(ambientButton, LinearLayout.LayoutParams(dp(48), dp(48)).apply { leftMargin = dp(6) })
        val local = actionButton("LOCAL", Color.rgb(28, 99, 115)) {
            val text = draftInput.text.toString().trim()
            if (text.isNotEmpty()) onLocalSend?.invoke(text)
        }
        composer.addView(local, LinearLayout.LayoutParams(dp(58), dp(48)).apply { leftMargin = dp(6) })
        val remote = actionButton("HORDE", Color.rgb(91, 48, 100)) {
            val text = draftInput.text.toString().trim()
            if (text.isNotEmpty()) onRemoteSend?.invoke(text)
        }
        composer.addView(remote, LinearLayout.LayoutParams(dp(62), dp(48)).apply { leftMargin = dp(6) })
        page.addView(composer, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(10) })

        addView(page, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun buildStatusWindow() {
        val dim = View(context).apply {
            setBackgroundColor(0xCC02060D.toInt())
            setOnClickListener { closeStatusWindow() }
        }
        popupOverlay.addView(dim, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(18))
            background = rounded(Color.rgb(10, 20, 34), Color.rgb(81, 144, 177), 3)
            elevation = dp(16).toFloat()
        }
        val titleRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(context).apply {
            text = "CAPRI  /  SYSTEM"
            textSize = 15f
            letterSpacing = 0.12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(160, 228, 255))
        }
        titleRow.addView(title, LinearLayout.LayoutParams(0, dp(42), 1f))
        val close = TextView(context).apply {
            text = "×"
            textSize = 28f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setOnClickListener { closeStatusWindow() }
        }
        titleRow.addView(close, LinearLayout.LayoutParams(dp(40), dp(42)))
        panel.addView(titleRow)

        addSection(panel, "STATUS", statusRows)
        addSection(panel, "CONNECTIONS", connectionRows)
        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        actions.addView(
            actionButton("MODEL", Color.rgb(28, 99, 115)) { onManageModel?.invoke() },
            LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(6) }
        )
        actions.addView(
            actionButton("LINKS", Color.rgb(91, 48, 100)) { onManageConnections?.invoke() },
            LinearLayout.LayoutParams(0, dp(42), 1f).apply { leftMargin = dp(6) }
        )
        panel.addView(actions, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(42)
        ).apply { topMargin = dp(14) })

        popupOverlay.addView(
            panel,
            LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            ).apply {
                leftMargin = dp(22)
                rightMargin = dp(22)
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
            setTextColor(Color.rgb(255, 156, 197))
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
                setTextColor(Color.rgb(147, 177, 201))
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
            background = rounded(color, Color.rgb(80, 139, 171), 2)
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
            intArrayOf(Color.rgb(8, 19, 34), Color.rgb(23, 32, 57), Color.rgb(55, 31, 62))
        ).apply {
            cornerRadius = (12 * resources.displayMetrics.density)
            setStroke((1 * resources.displayMetrics.density).toInt(), Color.rgb(52, 114, 146))
        }
        placeholder = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        halo = TextView(context).apply {
            text = "◉"
            textSize = 86f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(112, 213, 255))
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
            setTextColor(Color.rgb(151, 192, 216))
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
            CapriAvatarPresence.IDLE -> Color.rgb(112, 213, 255)
            CapriAvatarPresence.LISTENING -> Color.rgb(120, 255, 220)
            CapriAvatarPresence.THINKING -> Color.rgb(255, 207, 120)
            CapriAvatarPresence.SPEAKING -> Color.rgb(255, 164, 207)
            CapriAvatarPresence.REACTING -> Color.rgb(206, 156, 255)
        })
        name.setTextColor(
            if (presence == CapriAvatarPresence.SPEAKING) Color.rgb(255, 164, 207)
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
