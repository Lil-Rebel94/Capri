package dev.capri.companion

/**
 * Presentation states requested by Capri's future avatar renderer.
 * These describe UI intent; they do not imply that a renderer or autonomous
 * avatar control is already installed.
 */
enum class CapriAvatarState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    REACTING
}

data class CapriAvatarFrame(
    val state: CapriAvatarState,
    val expression: String,
    val intensity: Float = 0.5f
) {
    init {
        require(intensity in 0f..1f)
    }
}

/**
 * Small renderer-facing contract. A future 2D/2.5D view consumes frames
 * and maps them to animation, expression, and pose.
 */
interface CapriAvatarRenderer {
    fun render(frame: CapriAvatarFrame)
}

class CapriAvatarPresentationController(
    private val renderer: CapriAvatarRenderer
) {
    @Volatile
    var currentFrame: CapriAvatarFrame = CapriAvatarFrame(
        CapriAvatarState.IDLE,
        "neutral"
    )
        private set

    fun setState(state: CapriAvatarState, expression: String = defaultExpression(state), intensity: Float = 0.5f) {
        val frame = CapriAvatarFrame(state, expression, intensity.coerceIn(0f, 1f))
        currentFrame = frame
        renderer.render(frame)
    }

    fun onUserInput() = setState(CapriAvatarState.LISTENING, "attentive", 0.65f)
    fun onBrainRequest() = setState(CapriAvatarState.THINKING, "focused", 0.7f)
    fun onSpeechStart() = setState(CapriAvatarState.SPEAKING, "speaking", 0.75f)
    fun onSpeechFinished() = setState(CapriAvatarState.IDLE, "neutral", 0.35f)
    fun react(expression: String = "curious", intensity: Float = 0.8f) =
        setState(CapriAvatarState.REACTING, expression, intensity)

    private fun defaultExpression(state: CapriAvatarState): String = when (state) {
        CapriAvatarState.IDLE -> "neutral"
        CapriAvatarState.LISTENING -> "attentive"
        CapriAvatarState.THINKING -> "focused"
        CapriAvatarState.SPEAKING -> "speaking"
        CapriAvatarState.REACTING -> "reactive"
    }
}
