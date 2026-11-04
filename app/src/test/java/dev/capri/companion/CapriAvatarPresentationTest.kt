package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Test

class CapriAvatarPresentationTest {
    private class RecordingRenderer : CapriAvatarRenderer {
        val frames = mutableListOf<CapriAvatarFrame>()
        override fun render(frame: CapriAvatarFrame) { frames += frame }
    }

    @Test
    fun interactionEventsProduceRendererFrames() {
        val renderer = RecordingRenderer()
        val controller = CapriAvatarPresentationController(renderer)

        controller.onUserInput()
        controller.onBrainRequest()
        controller.onSpeechStart()
        controller.onSpeechFinished()

        assertEquals(
            listOf(
                CapriAvatarState.LISTENING,
                CapriAvatarState.THINKING,
                CapriAvatarState.SPEAKING,
                CapriAvatarState.IDLE
            ),
            renderer.frames.map { it.state }
        )
    }

    @Test
    fun reactionIntensityIsClampedToRendererRange() {
        val renderer = RecordingRenderer()
        val controller = CapriAvatarPresentationController(renderer)
        controller.react("surprised", 4f)
        assertEquals(CapriAvatarState.REACTING, renderer.frames.single().state)
        assertEquals(1f, renderer.frames.single().intensity)
        assertEquals("surprised", renderer.frames.single().expression)
    }
}
