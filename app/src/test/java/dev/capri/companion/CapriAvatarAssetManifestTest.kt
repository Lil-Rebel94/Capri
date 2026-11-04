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
            manifest.framesFor(CapriAvatarState.IDLE, CapriAvatarMode.NORMAL)
        )
        assertEquals(
            listOf("frames/talk_01.png"),
            manifest.framesFor(CapriAvatarState.SPEAKING, CapriAvatarMode.NORMAL)
        )
    }

    @Test
    fun missingNormalStateFallsBackToNormalIdleFrames() {
        val manifest = CapriAvatarAssetManifest.parse(
            """{"version":1,"states":{"IDLE":["frames/idle.png"],"THINKING":[]}}"""
        )

        assertEquals(
            listOf("frames/idle.png"),
            manifest.framesFor(CapriAvatarState.THINKING, CapriAvatarMode.NORMAL)
        )
    }

    @Test
    fun parsesIndependentOutfitFramesInVersionTwoManifest() {
        val manifest = CapriAvatarAssetManifest.parse(
            """{
              "version":2,
              "states":{"IDLE":["frames/normal_idle.png"]},
              "modes":{
                "MAID":{"IDLE":["frames/maid_idle.png"],"SPEAKING":["frames/maid_talk.png"]},
                "CAT":{"IDLE":["frames/cat_idle.png"]},
                "NSFW":{"IDLE":["frames/nsfw_idle.png"]}
              }
            }"""
        )

        assertEquals(
            listOf("frames/maid_talk.png"),
            manifest.framesFor(CapriAvatarState.SPEAKING, CapriAvatarMode.MAID)
        )
        assertEquals(
            listOf("frames/cat_idle.png"),
            manifest.framesFor(CapriAvatarState.THINKING, CapriAvatarMode.CAT)
        )
        assertEquals(
            listOf("frames/nsfw_idle.png"),
            manifest.framesFor(CapriAvatarState.IDLE, CapriAvatarMode.NSFW)
        )
    }

    @Test
    fun missingOutfitAssetsNeverFallBackToNormalAppearance() {
        val manifest = CapriAvatarAssetManifest.parse(
            """{"version":2,"states":{"IDLE":["frames/normal.png"]},"modes":{"MAID":{"SPEAKING":["frames/maid_talk.png"]}}}"""
        )

        assertEquals(emptyList<String>(), manifest.framesFor(CapriAvatarState.IDLE, CapriAvatarMode.MAID))
        assertEquals(
            listOf("frames/maid_talk.png"),
            manifest.framesFor(CapriAvatarState.THINKING, CapriAvatarMode.MAID)
        )
    }

    @Test
    fun rejectsPathsOutsideFrameDirectoryAndTraversal() {
        val manifest = CapriAvatarAssetManifest.parse(
            """{"version":1,"states":{"IDLE":["../secret.png","/absolute.png","other/file.png","frames/../escape.png","frames/good.png"]}}"""
        )

        assertEquals(
            listOf("frames/good.png"),
            manifest.framesFor(CapriAvatarState.IDLE, CapriAvatarMode.NORMAL)
        )
    }

    @Test
    fun parsesTemporaryPortraitSlotForEachAppearanceMode() {
        val manifest = CapriAvatarAssetManifest.parse(
            """{
              "version":2,
              "modes":{
                "NORMAL":{"portrait":"portraits/normal/normal.png"},
                "MAID":{"portrait":"portraits/maid/maid.png"},
                "CAT":{"portrait":"portraits/cat/cat.png"},
                "NSFW":{"portrait":"portraits/nsfw/nsfw.png"}
              }
            }"""
        )

        assertEquals("portraits/normal/normal.png", manifest.portraitFor(CapriAvatarMode.NORMAL))
        assertEquals("portraits/maid/maid.png", manifest.portraitFor(CapriAvatarMode.MAID))
        assertEquals("portraits/cat/cat.png", manifest.portraitFor(CapriAvatarMode.CAT))
        assertEquals("portraits/nsfw/nsfw.png", manifest.portraitFor(CapriAvatarMode.NSFW))
    }

    @Test
    fun rejectsPortraitPathsOutsidePortraitDirectoryAndTraversal() {
        val manifest = CapriAvatarAssetManifest.parse(
            """{
              "version":2,
              "modes":{
                "NORMAL":{"portrait":"../secret.png"},
                "MAID":{"portrait":"/absolute.png"},
                "CAT":{"portrait":"frames/not-a-portrait.png"},
                "NSFW":{"portrait":"portraits/nsfw/nsfw.png"}
              }
            }"""
        )

        assertEquals(null, manifest.portraitFor(CapriAvatarMode.NORMAL))
        assertEquals(null, manifest.portraitFor(CapriAvatarMode.MAID))
        assertEquals(null, manifest.portraitFor(CapriAvatarMode.CAT))
        assertEquals("portraits/nsfw/nsfw.png", manifest.portraitFor(CapriAvatarMode.NSFW))
    }

    @Test
    fun rejectsUnknownManifestVersions() {
        var rejected = false
        try {
            CapriAvatarAssetManifest.parse("""{"version":3,"states":{}}""")
        } catch (_: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)
    }
}
