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

/** Resolves only artifacts actually produced by the active preview renderer. */
fun interface CapriAvatarPreviewImageProvider {
    fun imageFor(artifact: CapriAvatarPreviewArtifact): android.graphics.Bitmap?
}

/**
 * Android review UI for a prepared before/after preview.
 * Approve remains disabled unless both exact render artifacts resolve to images.
 * Flat 2D images expose zoom/pan only; this view never fabricates rotation.
 */
class CapriAvatarPreviewDialog(
    private val context: Context,
    private val prepared: CapriAvatarPreparedPreview,
    private val imageProvider: CapriAvatarPreviewImageProvider,
    private val onApprove: (CapriAvatarPreviewSession) -> Unit,
    private val onReject: (CapriAvatarPreviewSession) -> Unit
) {
    private val beforeView = CapriPreviewImageView(context)
    private val afterView = CapriPreviewImageView(context)
    private val approveButton = Button(context)
    private var dialog: AlertDialog? = null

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

        val capabilities = prepared.session.capabilities
        val capabilityLabel = TextView(context).apply {
            text = buildString {
                append(if (capabilities.supportsOrbit) "ORBIT AVAILABLE" else "ORBIT UNAVAILABLE // 2D OR NO DEPTH DATA")
                append("  •  ")
                append(if (capabilities.supportsZoom) "ZOOM" else "NO ZOOM")
                append("  •  ")
                append(if (capabilities.supportsPan) "PAN" else "NO PAN")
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
        controls.addView(controlButton("−") {
            if (capabilities.supportsZoom) transformBoth { it.zoomBy(0.8f) }
        })
        controls.addView(controlButton("RESET") {
            beforeView.resetView()
            afterView.resetView()
        })
        controls.addView(controlButton("+") {
            if (capabilities.supportsZoom) transformBoth { it.zoomBy(1.25f) }
        })
        root.addView(controls)

        val scroll = ScrollView(context).apply { addView(root) }
        approveButton.text = "APPROVE & APPLY"
        approveButton.isEnabled = beforeBitmap != null && afterBitmap != null &&
            prepared.session.status == CapriAvatarPreviewStatus.READY
        approveButton.setOnClickListener {
            val approved = prepared.session.approve()
            onApprove(approved)
            dialog?.dismiss()
        }
        dialog = AlertDialog.Builder(context)
            .setTitle("CAPRI // APPEARANCE REVIEW")
            .setView(scroll)
            .setPositiveButton("APPROVE & APPLY", null)
            .setNegativeButton("REJECT", null)
            .setNeutralButton("CLOSE", null)
            .create()
        dialog?.setOnShowListener {
            val positive = dialog?.getButton(AlertDialog.BUTTON_POSITIVE)
            positive?.isEnabled = approveButton.isEnabled
            positive?.setOnClickListener {
                onApprove(prepared.session.approve())
                dialog?.dismiss()
            }
            dialog?.getButton(AlertDialog.BUTTON_NEGATIVE)?.setOnClickListener {
                onReject(prepared.session.reject())
                dialog?.dismiss()
            }
        }
        dialog?.show()
        return dialog!!
    }

    private fun transformBoth(change: (CapriAvatarViewportController) -> Unit) {
        // These camera controllers describe only 2D zoom. They deliberately
        // cannot enable orbit for a flat image.
        val caps = prepared.session.capabilities
        val controller = CapriAvatarViewportController(caps)
        runCatching { change(controller) }.onSuccess {
            beforeView.setZoom(controller.state.zoom)
            afterView.setZoom(controller.state.zoom)
        }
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

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()
}

/** Pinch-to-zoom and drag-to-pan for one genuine rendered preview image. */
private class CapriPreviewImageView(context: Context) : ImageView(context), View.OnTouchListener {
    private val imageMatrix = Matrix()
    private var scale = 1f
    private var lastX = 0f
    private var lastY = 0f
    private val detector = ScaleGestureDetector(context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                setZoom(scale * detector.scaleFactor)
                return true
            }
        })

    init {
        scaleType = ScaleType.MATRIX
        background = ColorDrawable(0xFF101817.toInt())
        adjustViewBounds = true
        setOnTouchListener(this)
        contentDescription = "Avatar preview; pinch to zoom and drag to pan"
    }

    fun setZoom(value: Float) {
        val next = value.coerceIn(0.5f, 4f)
        val factor = next / scale
        scale = next
        imageMatrix.postScale(factor, factor, (width / 2f), (height / 2f))
        imageMatrix.also { imageMatrix ->
            imageMatrix.getValues(FloatArray(9))
        }
        imageMatrix.let { this.imageMatrix.set(it) }
        imageMatrix = this.imageMatrix
        setImageMatrix(this.imageMatrix)
    }

    fun resetView() {
        scale = 1f
        imageMatrix.reset()
        setImageMatrix(imageMatrix)
    }

    override fun onTouch(view: View, event: MotionEvent): Boolean {
        detector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastY = event.y
            }
            MotionEvent.ACTION_MOVE -> if (!detector.isInProgress) {
                imageMatrix.postTranslate(event.x - lastX, event.y - lastY)
                setImageMatrix(imageMatrix)
                lastX = event.x
                lastY = event.y
            }
        }
        return true
    }
}
