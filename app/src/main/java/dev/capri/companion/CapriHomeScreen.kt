package dev.capri.companion

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Native HUD shell with a replaceable avatar surface. The current renderer
 * displays Capri-specific anime frame sequences; a layered 2.5D rig can replace it.
 */
class CapriHomeScreen(
    context: Context,
    private val chatHistory: TextView,
    private val chatInput: EditText,
    initialMood: CapriMoodLevel,
    private val advancedPanel: ScrollView,
    private val onSend: () -> Unit,
    private val onMoodSelected: (CapriMoodLevel) -> Unit,
    private val runtimeStatus: () -> String,
    private val connectionStatus: () -> String
) : LinearLayout(context), CapriAvatarRenderer {
    private val green = Color.rgb(92, 255, 155)
    private val red = Color.rgb(255, 70, 91)
    private val muted = Color.rgb(115, 143, 130)
    private val panel = Color.rgb(10, 18, 17)
    private val moodBars = mutableListOf<TextView>()
    private val moodCaption = TextView(context)
    private val avatarStateLabel = TextView(context)
    private lateinit var animeAvatar: CapriAnimeAvatarView
    private var latestAvatarFrame = CapriAvatarFrame(CapriAvatarState.IDLE, "neutral")
    private var selectedMood = initialMood
    private var selectedAvatarMode = CapriAvatarMode.NORMAL
    private var glitchStartedAt = 0L
    private var glitchDurationMs = 0L
    private var glitchAttached = false
    private val glitchPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glitchTick = object : Runnable {
        override fun run() {
            if (!glitchAttached || glitchDurationMs <= 0L) return
            if (System.currentTimeMillis() - glitchStartedAt >= glitchDurationMs) {
                glitchDurationMs = 0L
                invalidate()
            } else {
                invalidate()
                postDelayed(this, GLITCH_FRAME_MS)
            }
        }
    }
    private lateinit var avatarModeButton: TextView

    init {
        orientation = VERTICAL
        setPadding(dp(16), dp(12), dp(16), dp(12))
        setBackgroundColor(Color.rgb(3, 7, 8))

        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(label("CAPRI", 25f, green, true), LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        header.addView(label("NEURAL INTERFACE  //  01", 9f, muted, false))
        val advanced = TextView(context).apply {
            text = "⋯"
            textSize = 28f
            gravity = Gravity.CENTER
            setTextColor(green)
            contentDescription = "Open advanced controls"
            setPadding(dp(12), 0, dp(4), 0)
            setOnClickListener { showAdvancedPanel() }
        }
        header.addView(advanced)
        addView(header)

        val divider = View(context).apply { setBackgroundColor(Color.rgb(29, 75, 53)) }
        addView(divider, LayoutParams(LayoutParams.MATCH_PARENT, dp(1)))

        val portraitRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, dp(6))
        }
        portraitRow.addView(label("SOUL CHIP", 11f, green, true), LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        val portraitLauncher = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = outline(red)
            setPadding(dp(8), dp(5), dp(10), dp(5))
            contentDescription = "Open Capri secondary portrait and live status window"
            setOnClickListener { showStatusWindow() }
        }
        portraitLauncher.addView(TextView(context).apply {
            text = "◉"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(green)
            setPadding(dp(4), 0, dp(8), 0)
        })
        portraitLauncher.addView(TextView(context).apply {
            text = "PORTRAIT  /  STATUS"
            textSize = 9f
            typeface = Typeface.MONOSPACE
            setTextColor(red)
        })
        portraitRow.addView(portraitLauncher)
        addView(portraitRow)

        val avatarSurface = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(8, 22, 18), Color.rgb(5, 9, 12), Color.rgb(18, 8, 13))
            ).apply {
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), Color.rgb(38, 100, 68))
            }
            contentDescription = "Capri from Cyberpunk Edgerunners 2 anime frame renderer"
            setPadding(dp(12), dp(22), dp(12), dp(22))
        }
        // Render Capri's actual anime-frame asset set here. No generic human avatar
        // or invented redesign is substituted when the reference frames are absent.
        animeAvatar = CapriAnimeAvatarView(context)
        avatarSurface.addView(animeAvatar, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        avatarStateLabel.apply {
            text = "STATE  //  IDLE"
            textSize = 9f
            typeface = Typeface.MONOSPACE
            setTextColor(green)
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        }
        avatarSurface.addView(avatarStateLabel)
        val avatarParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
            topMargin = dp(4)
            bottomMargin = dp(10)
        }
        addView(avatarSurface, avatarParams)

        selectedAvatarMode = runCatching {
            CapriAvatarMode.valueOf(context.getSharedPreferences(AVATAR_PREFS, Context.MODE_PRIVATE)
                .getString(KEY_AVATAR_MODE, CapriAvatarMode.NORMAL.name) ?: CapriAvatarMode.NORMAL.name)
        }.getOrDefault(CapriAvatarMode.NORMAL)
        selectedAvatarMode = avatarModeForMood(selectedMood)
        animeAvatar.setMode(selectedAvatarMode)
        avatarModeButton = TextView(context).apply {
            textSize = 10f
            typeface = Typeface.MONOSPACE
            setTextColor(red)
            setPadding(0, dp(8), 0, dp(4))
            contentDescription = "Change Capri appearance mode"
            setOnClickListener { showAvatarModePicker() }
        }
        refreshAvatarModeLabel()
        addView(avatarModeButton)
        addView(label("LIBIDO  //  INTERACTION INTENSITY", 10f, muted, true))
        val bars = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(7), 0, dp(2))
        }
        CapriMoodLevel.entries.forEach { level ->
            val bar = TextView(context).apply {
                text = "▰"
                textSize = 24f
                gravity = Gravity.CENTER
                typeface = Typeface.MONOSPACE
                setPadding(dp(3), 0, dp(3), 0)
                contentDescription = "Set libido level ${level.bars}: ${level.label}"
                setOnClickListener {
                    selectedMood = level
                    selectAvatarMode(avatarModeForMood(level))
                    onMoodSelected(level)
                    refreshMoodBars()
                }
            }
            moodBars.add(bar)
            bars.addView(bar, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        }
        addView(bars)
        moodCaption.textSize = 10f
        moodCaption.typeface = Typeface.MONOSPACE
        moodCaption.setTextColor(green)
        moodCaption.gravity = Gravity.CENTER
        addView(moodCaption)
        refreshMoodBars()

        val historyScroll = ScrollView(context).apply {
            isFillViewport = false
            addView(chatHistory, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        historyScroll.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(104))
        addView(historyScroll)

        val composer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = outline(Color.rgb(42, 103, 72))
            setPadding(dp(8), dp(4), dp(4), dp(4))
        }
        chatInput.apply {
            hint = "Message Capri…"
            setHintTextColor(muted)
            setTextColor(Color.WHITE)
            textSize = 14f
            background = null
            minLines = 1
            maxLines = 3
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        composer.addView(chatInput, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        val send = TextView(context).apply {
            text = "➤"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(green)
            contentDescription = "Send message to Capri"
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setOnClickListener { onSend() }
        }
        composer.addView(send)
        val composerParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6)
        }
        addView(composer, composerParams)
    }

    /** Runs a whole-screen expressive glitch without blocking touch, chat, or rendering. */
    fun triggerOrgasmGlitch(durationMs: Long): Boolean {
        val boundedDuration = durationMs.coerceIn(MIN_GLITCH_MS, MAX_GLITCH_MS)
        glitchStartedAt = System.currentTimeMillis()
        glitchDurationMs = boundedDuration
        removeCallbacks(glitchTick)
        post(glitchTick)
        invalidate()
        return true
    }

    fun isGlitching(): Boolean = glitchDurationMs > 0L &&
        System.currentTimeMillis() - glitchStartedAt < glitchDurationMs

    override fun dispatchDraw(canvas: Canvas) {
        val elapsed = if (isGlitching()) System.currentTimeMillis() - glitchStartedAt else 0L
        if (elapsed == 0L) {
            super.dispatchDraw(canvas)
            return
        }
        val phase = elapsed.toFloat() / glitchDurationMs.coerceAtLeast(1L).toFloat()
        val pulse = kotlin.math.sin(elapsed.toDouble() / 47.0).toFloat()
        val strength = 1f - (phase * 0.22f)
        val shift = dp(2).toFloat() * pulse * strength
        val save = canvas.save()
        canvas.translate(shift, 0f)
        super.dispatchDraw(canvas)
        canvas.restoreToCount(save)
        val bandY = ((elapsed * 7L) % height.coerceAtLeast(1)).toFloat()
        glitchPaint.color = red
        glitchPaint.alpha = (34 * strength).toInt().coerceIn(0, 50)
        canvas.drawRect(0f, bandY, width.toFloat(), bandY + dp(3), glitchPaint)
        glitchPaint.color = green
        glitchPaint.alpha = (25 * strength).toInt().coerceIn(0, 40)
        val secondBandY = (bandY + dp(17)) % height.coerceAtLeast(1)
        canvas.drawRect(0f, secondBandY, width.toFloat(), secondBandY + dp(2), glitchPaint)
        glitchPaint.color = Color.WHITE
        glitchPaint.alpha = (10 * strength).toInt().coerceIn(0, 14)
        val scanStep = dp(5).coerceAtLeast(3)
        var y = 0
        while (y < height) {
            canvas.drawRect(0f, y.toFloat(), width.toFloat(), y + dp(1).toFloat(), glitchPaint)
            y += scanStep
        }
        glitchPaint.alpha = 255
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        glitchAttached = true
        if (isGlitching()) post(glitchTick)
    }

    override fun onDetachedFromWindow() {
        glitchAttached = false
        removeCallbacks(glitchTick)
        super.onDetachedFromWindow()
    }

    override fun render(frame: CapriAvatarFrame) {
        latestAvatarFrame = frame
        animeAvatar.render(frame)
        avatarStateLabel.text = "STATE  //  ${frame.state.name}  ·  ${frame.expression.uppercase()}"
        avatarStateLabel.alpha = 0.65f + (frame.intensity * 0.35f)
    }

    /** Applies a mode from a direct chat/voice command and persists it locally. */
    fun selectAvatarMode(mode: CapriAvatarMode): Boolean {
        selectedAvatarMode = mode
        animeAvatar.setMode(mode)
        context.getSharedPreferences(AVATAR_PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_AVATAR_MODE, mode.name).apply()
        refreshAvatarModeLabel()
        return true
    }

    private fun showAvatarModePicker() {
        val modes = CapriAvatarMode.entries
        AlertDialog.Builder(context)
            .setTitle("CAPRI // APPEARANCE")
            .setSingleChoiceItems(modes.map { it.label }.toTypedArray(), modes.indexOf(selectedAvatarMode)) { dialog, which ->
                val chosen = modes[which]
                selectAvatarMode(chosen)
                dialog.dismiss()
            }
            .setNegativeButton("CLOSE", null)
            .show()
    }

    private fun refreshAvatarModeLabel() {
        if (::avatarModeButton.isInitialized) avatarModeButton.text = "APPEARANCE  //  ${selectedAvatarMode.label.uppercase()}  ▾"
    }

    private fun avatarModeForMood(mood: CapriMoodLevel): CapriAvatarMode = when (mood.bars) {
        1, 2 -> CapriAvatarMode.NORMAL
        3 -> CapriAvatarMode.MAID
        4 -> CapriAvatarMode.CAT
        else -> CapriAvatarMode.NSFW
    }

    private fun refreshMoodBars() {
        moodBars.forEachIndexed { index, bar ->
            val active = index < selectedMood.bars
            bar.setTextColor(if (active) green else Color.rgb(48, 65, 58))
            bar.alpha = if (active) 1f else 0.8f
            bar.isSelected = index == selectedMood.bars - 1
        }
        moodCaption.text = "${selectedMood.bars}/5  •  ${selectedMood.label.uppercase()}"
    }

    private fun showStatusWindow() {
        val details = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(8))
            background = GradientDrawable().apply {
                setColor(panel)
                cornerRadius = dp(8).toFloat()
                setStroke(dp(1), green)
            }
        }
        val portraitPreview = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(18), dp(12), dp(18))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(8, 25, 18), Color.rgb(7, 10, 13), Color.rgb(25, 8, 14))
            ).apply {
                cornerRadius = dp(7).toFloat()
                setStroke(dp(1), Color.rgb(38, 100, 68))
            }
        }
        val secondaryAvatar = CapriAnimeAvatarView(context).apply {
            setMode(CapriAvatarMode.NORMAL)
            render(latestAvatarFrame)
        }
        portraitPreview.addView(
            secondaryAvatar,
            LayoutParams(LayoutParams.MATCH_PARENT, dp(148))
        )
        portraitPreview.addView(label("CAPRI // SECONDARY ANIME VIEW", 9f, muted, true))
        details.addView(portraitPreview)
        details.addView(label("CAPRI // SOUL CHIP", 17f, green, true))
        details.addView(label("LIVE RUNTIME", 10f, muted, true))
        details.addView(label(runtimeStatus(), 12f, Color.WHITE, false))
        details.addView(label("BRAIN CONNECTION", 10f, muted, true))
        details.addView(label(connectionStatus(), 12f, Color.WHITE, false))
        AlertDialog.Builder(context)
            .setView(details)
            .setNegativeButton("CLOSE", null)
            .show()
    }

    private fun showAdvancedPanel() {
        (advancedPanel.parent as? ViewGroup)?.removeView(advancedPanel)
        AlertDialog.Builder(context)
            .setTitle("CAPRI // ADVANCED SYSTEMS")
            .setView(advancedPanel)
            .setPositiveButton("CLOSE", null)
            .show()
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean): TextView =
        TextView(context).apply {
            text = value
            textSize = size
            setTextColor(color)
            typeface = if (bold) Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) else Typeface.MONOSPACE
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(3), 0, dp(3))
        }

    private fun outline(color: Int) = GradientDrawable().apply {
        setColor(panel)
        cornerRadius = dp(6).toFloat()
        setStroke(dp(1), color)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val AVATAR_PREFS = "capri_avatar_preferences"
        private const val KEY_AVATAR_MODE = "avatar_mode"
        private const val MIN_GLITCH_MS = 2_000L
        private const val MAX_GLITCH_MS = 7_000L
        private const val GLITCH_FRAME_MS = 32L
    }
}
