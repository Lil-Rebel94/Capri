package dev.capri.companion

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriVocalEngineStatusTest {
    @Test
    fun completePrivateEngineReportsAllVocalPathsReady() {
        val status = CapriVocalPerformanceClient.EngineStatus(
            cudaAvailable = true,
            seedVcInstalled = true,
            capriReferenceReady = true,
            soundgenRuntime = true,
            singingConversionReady = true,
            moanRendererReady = true,
            laughRendererReady = true,
            kissRendererReady = true,
            sighRendererReady = true,
            gaspRendererReady = true
        )
        assertTrue(status.readyForAllVocals)
        assertTrue(status.summary().contains("Singing conversion: ready"))
        assertTrue(status.summary().contains("Moan/laugh/sigh/gasp: ready"))
        assertTrue(status.summary().contains("Kiss sound: ready"))
    }

    @Test
    fun missingVoiceInfrastructureIsReportedWithoutPretendingReady() {
        val status = CapriVocalPerformanceClient.EngineStatus(
            cudaAvailable = false,
            seedVcInstalled = false,
            capriReferenceReady = false,
            soundgenRuntime = false,
            singingConversionReady = false,
            moanRendererReady = false,
            laughRendererReady = false,
            kissRendererReady = false,
            sighRendererReady = false,
            gaspRendererReady = false
        )
        assertFalse(status.readyForAllVocals)
        val summary = status.summary()
        assertTrue(summary.contains("Missing: CUDA GPU"))
        assertTrue(summary.contains("Missing: Seed-VC installation"))
        assertTrue(summary.contains("Missing: private Capri speaker-53 reference WAV"))
        assertTrue(summary.contains("Missing: R 4.x / SoundGen"))
    }
}
