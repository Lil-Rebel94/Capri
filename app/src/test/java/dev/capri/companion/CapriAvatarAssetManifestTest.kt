package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriAvatarAssetManifestTest {
    @Test
    fun parsesOrderedFramesForEachPresentationState() {
        val manifest = CapriAvatarAssetManifest.parse(
            """{"version":1,"states":{"IDLE":["frames/idle_01.png","frames/idle_02.png"],"SPEAKING":["frames/talk_01.png"]}}"""
        )

        assertEquals(
            listOf("frames/idle_01.png", "frames/idle_02.png"),
            manifest.framesFor(CapriAvatarState.IDLE)
        )
        assertEquals(listOf("frames/talk_01.png"), manifest.framesFor(CapriAvatarState.SPEAKING))
    }

    @Test
    fun missingStateFallsBackToIdleFrames() {
        val manifest = CapriAvatarAssetManifest.parse(
            """{"version":1,"states":{"IDLE":["frames/idle.png"],"THINKING":[]}}"""
        )

        assertEquals(
            listOf("frames/idle.png"),
            manifest.framesFor(CapriAvatarState.THINKING)
        )
    }

    @Test
    fun rejectsPathsOutsideFrameDirectoryAndTraversal() {
        val manifest = CapriAvatarAssetManifest.parse(
            """{"version":1,"states":{"IDLE":["../secret.png","/absolute.png","other/file.png","frames/../escape.png","frames/good.png"]}}"""
        )

        assertEquals(listOf("frames/good.png"), manifest.framesFor(CapriAvatarState.IDLE))
    }

    @Test
    fun rejectsUnknownManifestVersions() {
        var rejected = false
        try {
            CapriAvatarAssetManifest.parse("""{"version":2,"states":{}}""")
        } catch (_: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)
    }
}
