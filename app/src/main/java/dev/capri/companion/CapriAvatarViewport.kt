package dev.capri.companion

/**
 * Renderer-independent camera state for Capri's future avatar preview.
 *
 * This is interaction math only. A view must connect it to a renderer that
 * actually supports the advertised degrees of freedom before enabling controls.
 */
data class CapriAvatarViewportState(
    val yawDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val zoom: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f
) {
    init {
        require(yawDegrees.isFinite())
        require(pitchDegrees.isFinite())
        require(zoom.isFinite() && zoom in MIN_ZOOM..MAX_ZOOM)
        require(panX.isFinite() && panX in -MAX_PAN..MAX_PAN)
        require(panY.isFinite() && panY in -MAX_PAN..MAX_PAN)
    }

    companion object {
        const val MIN_ZOOM = 0.5f
        const val MAX_ZOOM = 4f
        const val MAX_PAN = 1f
        const val MIN_PITCH = -85f
        const val MAX_PITCH = 85f
    }
}

class CapriAvatarViewportController(
    private val capabilities: CapriAvatarViewportCapabilities,
    initial: CapriAvatarViewportState = CapriAvatarViewportState()
) {
    var state: CapriAvatarViewportState = initial
        private set

    fun orbit(deltaYaw: Float, deltaPitch: Float): CapriAvatarViewportState {
        check(capabilities.supportsOrbit) { "This renderer does not support real orbit rotation" }
        require(deltaYaw.isFinite() && deltaPitch.isFinite())
        state = state.copy(
            yawDegrees = wrapDegrees(state.yawDegrees + deltaYaw),
            pitchDegrees = (state.pitchDegrees + deltaPitch).coerceIn(
                CapriAvatarViewportState.MIN_PITCH,
                CapriAvatarViewportState.MAX_PITCH
            )
        )
        return state
    }

    fun zoomBy(factor: Float): CapriAvatarViewportState {
        check(capabilities.supportsZoom) { "This renderer does not support zoom" }
        require(factor.isFinite() && factor > 0f)
        state = state.copy(
            zoom = (state.zoom * factor).coerceIn(
                CapriAvatarViewportState.MIN_ZOOM,
                CapriAvatarViewportState.MAX_ZOOM
            )
        )
        return state
    }

    fun panBy(deltaX: Float, deltaY: Float): CapriAvatarViewportState {
        check(capabilities.supportsPan) { "This renderer does not support pan" }
        require(deltaX.isFinite() && deltaY.isFinite())
        state = state.copy(
            panX = (state.panX + deltaX).coerceIn(-CapriAvatarViewportState.MAX_PAN, CapriAvatarViewportState.MAX_PAN),
            panY = (state.panY + deltaY).coerceIn(-CapriAvatarViewportState.MAX_PAN, CapriAvatarViewportState.MAX_PAN)
        )
        return state
    }

    fun reset(): CapriAvatarViewportState {
        state = CapriAvatarViewportState()
        return state
    }

    private fun wrapDegrees(value: Float): Float {
        val wrapped = ((value + 180f) % 360f + 360f) % 360f - 180f
        return if (wrapped == -180f && value > 0f) 180f else wrapped
    }
}

/** Keeps two preview cameras aligned when the renderer supports synchronized comparison. */
class CapriAvatarComparisonViewport(
    private val capabilities: CapriAvatarViewportCapabilities
) {
    var state: CapriAvatarViewportState = CapriAvatarViewportState()
        private set

    fun updateFrom(controller: CapriAvatarViewportController): CapriAvatarViewportState {
        check(capabilities.supportsSynchronizedComparison) {
            "This renderer does not support synchronized before/after comparison"
        }
        state = controller.state
        return state
    }
}
