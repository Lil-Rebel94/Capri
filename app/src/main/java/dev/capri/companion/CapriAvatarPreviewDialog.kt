package dev.capri.companion

import android.app.AlertDialog
import android.content.Context
import android.graphics.Matrix
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.max
import kotlin.math.min

/** Resolves only artifacts actually produced by the active preview renderer. */
fun interface CapriAvatarPreviewImageProvider {
    fun imageFor(artifact: CapriAvatarPreviewArtifact): android.graphics.Bitmap?
}

/**
 * Android review UI for a prepared before/after preview.
 * Approval is disabled unless both exact render artifacts resolve to images.
 * Flat 2D images expose zoom/pan only; this view never fabricates rotation.
 */
class CapriAvatarPreviewDialog(
    private val context: Context,
    private val prepared: CapriAvatarPreparedPreview,
    private val imageProvider: CapriAvatarPreviewImageProvider,
    private val onApprove: (CapriAvatarPreviewSession) -> Unit,
    private val onReject: (CapriAvatarPreviewSession) -> Unit
) {
    private var dialog: AlertDialog? = null
    private var viewportZoom = 1f
    private var viewportPanX = 0f
    private var viewportPanY = 0f
    private val capabilities get() = prepared.session.capabilities
    private val beforeView = CapriPreviewImageView(
        context, capabilities.supportsZoom, capabilities.supportsPan, ::onViewportChanged
    )
    private val afterView = CapriPreviewImageView(
        context, capabilities.supportsZoom, capabilities.supportsPan, ::onViewportChanged
    )

    fun show(): AlertDialog {
        val beforeBitmap = imageProvider.imageFor(prepared.beforeArtifact)
        val afterBitmap = imageProvider.imageFor(prepared.proposedAfterArtifact)
        beforeView.setImageBitmap(beforeBitmap)
        afterView.setImageBitmap(afterBitmap)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        val notice = TextView(context).apply {
            text = if (beforeBitmap != null && afterBitmap != null) {
                "COMPARE // BEFORE  vs  PROPOSED AFTER"
            } else {
                "PREVIEW UNAVAILABLE // BOTH RENDERS MUST LOAD BEFORE APPROVAL"
            }
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(8))
        }
        root.addView(notice)

        val comparison = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        comparison.addView(imageColumn("BEFORE", beforeView), LinearLayout.LayoutParams(0, dp(280), 1f))
        comparison.addView(imageColumn("PROPOSED AFTER", afterView), LinearLayout.LayoutParams(0, dp(280), 1f))
        root.addView(comparison)

        val capabilityLabel = TextView(context).apply {
            text = buildString {
                append(if (capabilities.supportsOrbit) "ORBIT AVAILABLE" else "ORBIT UNAVAILABLE // 2D OR NO DEPTH DATA")
                append("  •  ")
                append(if (capabilities.supportsZoom) "ZOOM" else "NO ZOOM")
                append("  •  ")
                append(if (capabilities.supportsPan) "PAN" else "NO PAN")
                append("  •  ")
                append(if (capabilities.supportsSynchronizedComparison) "SYNCED VIEW" else "INDEPENDENT VIEWS")
            }
            textSize = 10f
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(4))
        }
        root.addView(capabilityLabel)

        val controls = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        controls.addView(controlButton("−") { changeSynchronizedZoom(0.8f) })
        controls.addView(controlButton("RESET") { resetViewport() })
        controls.addView(controlButton("+") { changeSynchronizedZoom(1.25f) })
        controls.children().forEach { it.isEnabled = capabilities.supportsZoom &&
            capabilities.supportsSynchronizedComparison }
        controls.getChildAt(1).isEnabled = true
        root.addView(controls)

        val scroll = ScrollView(context).apply { addView(root) }
        val canApprove = beforeBitmap != null && afterBitmap != null &&
            prepared.session.status == CapriAvatarPreviewStatus.READY
        dialog = AlertDialog.Builder(context)
            .setTitle("CAPRI // APPEARANCE REVIEW")
            .setView(scroll)
            .setPositiveButton("APPROVE & APPLY", null)
            .setNegativeButton("REJECT", null)
            .setNeutralButton("CLOSE", null)
            .create()
        dialog?.setOnShowListener {
            dialog?.getButton(AlertDialog.BUTTON_POSITIVE)?.apply {
                isEnabled = canApprove
                setOnClickListener {
                    onApprove(prepared.session.approve())
                    dialog?.dismiss()
                }
            }
            dialog?.getButton(AlertDialog.BUTTON_NEGATIVE)?.setOnClickListener {
                onReject(prepared.session.reject())
                dialog?.dismiss()
            }
        }
        dialog?.show()
        return dialog!!
    }

    private fun onViewportChanged(source: CapriPreviewImageView, zoom: Float, panX: Float, panY: Float) {
        viewportZoom = zoom
        viewportPanX = panX
        viewportPanY = panY
        if (capabilities.supportsSynchronizedComparison) {
            val peer = if (source === beforeView) afterView else beforeView
            peer.setViewport(zoom, panX, panY)
        }
    }

    private fun changeSynchronizedZoom(factor: Float) {
        if (!capabilities.supportsZoom || !capabilities.supportsSynchronizedComparison) return
        viewportZoom = (viewportZoom * factor).coerceIn(0.5f, 4f)
        applyViewportToBoth()
    }

    private fun resetViewport() {
        viewportZoom = 1f
        viewportPanX = 0f
        viewportPanY = 0f
        applyViewportToBoth()
    }

    private fun applyViewportToBoth() {
        beforeView.setViewport(viewportZoom, viewportPanX, viewportPanY)
        afterView.setViewport(viewportZoom, viewportPanX, viewportPanY)
    }

    private fun imageColumn(title: String, image: ImageView): View {
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        column.addView(TextView(context).apply {
            text = title
            textSize = 10f
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(28)))
        column.addView(image, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        return column
    }

    private fun controlButton(title: String, action: () -> Unit) =
        Button(context).apply { text = title; setOnClickListener { action() } }

    private fun LinearLayout.children(): List<View> =
        (0 until childCount).map(::getChildAt)

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()
}

/**
 * Pinch-to-zoom and drag-to-pan for a real preview bitmap. The base matrix first
 * fits the complete image inside the viewport; user transforms are layered on
 * top. Pan is normalized so synchronized before/after panes stay aligned.
 */
private class CapriPreviewImageView(
    context: Context,
    private val supportsZoom: Boolean,
    private val supportsPan: Boolean,
    private val onViewportChanged: (CapriPreviewImageView, Float, Float, Float) -> Unit
) : ImageView(context), View.OnTouchListener {
    private val fitMatrix = Matrix()
    private val displayMatrix = Matrix()
    private var zoom = 1f
    private var panX = 0f
    private var panY = 0f
    private var lastX = 0f
    private var lastY = 0f

    private val detector = ScaleGestureDetector(context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (!supportsZoom) return false
                zoom = (zoom * detector.scaleFactor).coerceIn(0.5f, 4f)
                applyViewport()
                onViewportChanged(this@CapriPreviewImageView, zoom, panX, panY)
                return true
            }
        })

    init {
        scaleType = ScaleType.MATRIX
        background = ColorDrawable(0xFF101817.toInt())
        adjustViewBounds = false
        setOnTouchListener(this)
        contentDescription = "Avatar preview; pinch to zoom and drag to pan"
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        applyViewport()
    }

    override fun setImageBitmap(bitmap: android.graphics.Bitmap?) {
        super.setImageBitmap(bitmap)
        post { applyViewport() }
    }

    fun setViewport(nextZoom: Float, nextPanX: Float, nextPanY: Float) {
        zoom = nextZoom.coerceIn(0.5f, 4f)
        panX = nextPanX.coerceIn(-1f, 1f)
        panY = nextPanY.coerceIn(-1f, 1f)
        applyViewport()
    }

    private fun applyViewport() {
        val image = drawable ?: return
        if (width <= 0 || height <= 0 || image.intrinsicWidth <= 0 || image.intrinsicHeight <= 0) return
        val fit = min(width.toFloat() / image.intrinsicWidth, height.toFloat() / image.intrinsicHeight)
        val renderedWidth = image.intrinsicWidth * fit
        val renderedHeight = image.intrinsicHeight * fit
        fitMatrix.setScale(fit, fit)
        fitMatrix.postTranslate((width - renderedWidth) / 2f, (height - renderedHeight) / 2f)
        displayMatrix.set(fitMatrix)
        displayMatrix.postScale(zoom, zoom, width / 2f, height / 2f)
        displayMatrix.postTranslate(panX * width, panY * height)
        imageMatrix = displayMatrix
    }

    override fun onTouch(view: View, event: MotionEvent): Boolean {
        detector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastY = event.y
            }
            MotionEvent.ACTION_MOVE -> if (!detector.isInProgress && supportsPan) {
                panX = (panX + (event.x - lastX) / max(1f, width.toFloat())).coerceIn(-1f, 1f)
                panY = (panY + (event.y - lastY) / max(1f, height.toFloat())).coerceIn(-1f, 1f)
                applyViewport()
                onViewportChanged(this, zoom, panX, panY)
                lastX = event.x
                lastY = event.y
            }
        }
        return supportsZoom || supportsPan
    }
}
