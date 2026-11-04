package dev.capri.companion

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

/**
 * Frame-based renderer for Capri's actual Edgerunners 2 character art.
 *
 * Art is loaded only from authorized app assets. Each appearance mode has its
 * own frame set; a missing outfit never falls back to a different outfit.
 */
class CapriAnimeAvatarView(context: Context) : View(context), CapriAvatarRenderer {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val destination = RectF()
    private val framesByMode = linkedMapOf<CapriAvatarMode, Map<String, List<Bitmap>>>()
    private val portraitsByMode = linkedMapOf<CapriAvatarMode, Bitmap>()
    private var activePortrait: Bitmap? = null
    private var activeFrames: List<Bitmap> = emptyList()
    private var frameIndex = 0
    private var lastFrameAt = 0L
    private var attached = false
    private var currentState = "IDLE"
    private var currentMode = CapriAvatarMode.NORMAL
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
        contentDescription = "Capri anime avatar: ${currentMode.label.lowercase()}, ${requested.lowercase()}, ${frame.expression}"
        invalidate()
    }

    /** Selects the requested art pack; unavailable modes show a clear missing-assets state. */
    fun setMode(mode: CapriAvatarMode) {
        if (mode == currentMode) return
        currentMode = mode
        selectFrames(currentState)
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
        val bitmap = activeFrames.getOrNull(frameIndex) ?: activePortrait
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
        val manifest = runCatching {
            context.assets.open(MANIFEST_PATH).bufferedReader().use { it.readText() }
                .let(CapriAvatarAssetManifest::parse)
        }.getOrElse {
            assetMessage = "CAPRI AVATAR MANIFEST UNAVAILABLE"
            return
        }

        // Missing optional images are isolated per file. One empty drop slot
        // must never prevent the other three portraits from loading.
        manifest.portraitsByMode.forEach { (mode, relativePath) ->
            val portrait = runCatching {
                context.assets.open("$ASSET_ROOT/$relativePath").use {
                    BitmapFactory.decodeStream(it)
                }
            }.getOrNull()
            if (portrait != null) portraitsByMode[mode] = portrait
        }

        manifest.framesByMode.forEach { (mode, states) ->
            val decodedStates = linkedMapOf<String, List<Bitmap>>()
            states.forEach { (state, paths) ->
                val decoded = paths.mapNotNull { relativePath ->
                    runCatching {
                        context.assets.open("$ASSET_ROOT/$relativePath").use {
                            BitmapFactory.decodeStream(it)
                        }
                    }.getOrNull()
                }
                if (decoded.isNotEmpty()) decodedStates[state.name] = decoded
            }
            if (decodedStates.isNotEmpty()) framesByMode[mode] = decodedStates
        }

        assetMessage = when {
            framesByMode.isNotEmpty() -> "CAPRI // ANIME FRAME SET READY"
            portraitsByMode.isNotEmpty() -> "CAPRI // TEMPORARY PORTRAITS READY"
            else -> "ADD CAPRI PORTRAITS TO THE FOUR DROP FOLDERS"
        }
    }

    private fun selectFrames(state: String) {
        currentState = state
        val modeFrames = framesByMode[currentMode]
        activeFrames = modeFrames?.get(state)
            ?: modeFrames?.get("IDLE")
            ?: emptyList()
        activePortrait = portraitsByMode[currentMode]
        assetMessage = when {
            activeFrames.isNotEmpty() -> "CAPRI // ${currentMode.label.uppercase()} ANIMATED ART READY"
            activePortrait != null -> "CAPRI // ${currentMode.label.uppercase()} TEMPORARY PORTRAIT"
            currentMode != CapriAvatarMode.NORMAL -> "${currentMode.label.uppercase()} ART NOT INSTALLED"
            framesByMode.isEmpty() && portraitsByMode.isEmpty() -> "CAPRI ANIME ART NOT INSTALLED"
            else -> "CAPRI NORMAL FRAME SET EMPTY"
        }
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
