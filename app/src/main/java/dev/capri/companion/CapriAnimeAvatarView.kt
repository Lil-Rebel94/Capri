package dev.capri.companion

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import org.json.JSONObject

/**
 * Frame-based renderer for Capri's actual Edgerunners 2 character art.
 *
 * Art is intentionally loaded from app/src/main/assets/capri/avatar rather than
 * approximated with a generic human avatar or newly invented character design.
 * Add only reference frames/sprites that the project has permission to use.
 */
class CapriAnimeAvatarView(context: Context) : View(context), CapriAvatarRenderer {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val destination = RectF()
    private val framesByState = linkedMapOf<String, List<Bitmap>>()
    private var activeFrames: List<Bitmap> = emptyList()
    private var frameIndex = 0
    private var lastFrameAt = 0L
    private var attached = false
    private var currentState = "IDLE"
    private var assetMessage = "CAPRI ANIME FRAME ASSETS NOT INSTALLED"

    private val animationTick = object : Runnable {
        override fun run() {
            if (!attached || activeFrames.size < 2) return
            val now = System.currentTimeMillis()
            if (now - lastFrameAt >= FRAME_INTERVAL_MS) {
                frameIndex = (frameIndex + 1) % activeFrames.size
                lastFrameAt = now
                invalidate()
            }
            postDelayed(this, FRAME_TICK_MS)
        }
    }

    init {
        setBackgroundColor(Color.TRANSPARENT)
        contentDescription = "Capri from Cyberpunk Edgerunners 2 anime avatar"
        loadManifest()
        selectFrames("IDLE")
    }

    override fun render(frame: CapriAvatarFrame) {
        val requested = frame.state.name
        if (requested != currentState) selectFrames(requested)
        contentDescription = "Capri anime avatar: ${requested.lowercase()}, ${frame.expression}"
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        lastFrameAt = System.currentTimeMillis()
        removeCallbacks(animationTick)
        post(animationTick)
    }

    override fun onDetachedFromWindow() {
        attached = false
        removeCallbacks(animationTick)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bitmap = activeFrames.getOrNull(frameIndex)
        if (bitmap != null && !bitmap.isRecycled) {
            val scale = minOf(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height)
            val drawWidth = bitmap.width * scale
            val drawHeight = bitmap.height * scale
            destination.set(
                (width - drawWidth) / 2f,
                (height - drawHeight) / 2f,
                (width + drawWidth) / 2f,
                (height + drawHeight) / 2f
            )
            canvas.drawBitmap(bitmap, null, destination, paint)
        } else {
            paint.color = Color.rgb(255, 70, 91)
            paint.textSize = 11f * resources.displayMetrics.density
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(assetMessage, width / 2f, height / 2f, paint)
            paint.color = Color.WHITE
        }
    }

    private fun loadManifest() {
        try {
            val manifestText = context.assets.open(MANIFEST_PATH).bufferedReader().use { it.readText() }
            val manifest = JSONObject(manifestText)
            val states = manifest.optJSONObject("states") ?: return
            val allowedStates = setOf("IDLE", "LISTENING", "THINKING", "SPEAKING", "REACTING")
            for (state in allowedStates) {
                val names = states.optJSONArray(state) ?: continue
                val decoded = mutableListOf<Bitmap>()
                for (index in 0 until names.length()) {
                    val relativePath = names.optString(index)
                    if (!relativePath.startsWith("frames/") || relativePath.contains("..")) continue
                    val bitmap = context.assets.open("$ASSET_ROOT/$relativePath").use {
                        BitmapFactory.decodeStream(it)
                    }
                    if (bitmap != null) decoded += bitmap
                }
                if (decoded.isNotEmpty()) framesByState[state] = decoded
            }
            assetMessage = if (framesByState.isEmpty()) {
                "CAPRI FRAME SET EMPTY"
            } else {
                "CAPRI // ANIME FRAME SET READY"
            }
        } catch (_: Exception) {
            assetMessage = "CAPRI ANIME FRAME ASSETS NOT INSTALLED"
        }
    }

    private fun selectFrames(state: String) {
        currentState = state
        activeFrames = framesByState[state]
            ?: framesByState["IDLE"]
            ?: emptyList()
        frameIndex = 0
        lastFrameAt = System.currentTimeMillis()
        removeCallbacks(animationTick)
        if (attached && activeFrames.size > 1) post(animationTick)
        invalidate()
    }

    companion object {
        private const val ASSET_ROOT = "capri/avatar"
        private const val MANIFEST_PATH = "$ASSET_ROOT/manifest.json"
        private const val FRAME_INTERVAL_MS = 140L
        private const val FRAME_TICK_MS = 40L
    }
}
