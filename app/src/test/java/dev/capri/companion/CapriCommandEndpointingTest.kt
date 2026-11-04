package dev.capri.companion

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class CapriCommandEndpointingTest {
    private val loudFrame = ShortArray(CapriCommandEndpointing.SAMPLES_PER_FRAME) { 2_000 }
    private val quietFrame = ShortArray(CapriCommandEndpointing.SAMPLES_PER_FRAME)

    @Test
    fun waitsForSpeechThenThreeSecondsOfSilence() {
        val policy = CapriCommandEndpointing()
        policy.begin(0L)
        assertEquals(CapriCommandEndpointing.Outcome.CONTINUE, policy.acceptPcm16(loudFrame, 100L))
        assertEquals(CapriCommandEndpointing.Outcome.CONTINUE, policy.acceptPcm16(quietFrame, 2_900L))
        assertEquals(CapriCommandEndpointing.Outcome.COMPLETE, policy.acceptPcm16(quietFrame, 3_100L))
        assertEquals(CapriCommandEndpointing.Outcome.COMPLETE, policy.acceptPcm16(quietFrame, 3_200L))
    }

    @Test
    fun silenceBeforeAnySpeechUsesNoSpeechTimeout() {
        val policy = CapriCommandEndpointing()
        policy.begin(1_000L)
        assertEquals(CapriCommandEndpointing.Outcome.CONTINUE, policy.acceptPcm16(quietFrame, 8_900L))
        assertEquals(CapriCommandEndpointing.Outcome.NO_SPEECH_TIMEOUT, policy.acceptPcm16(quietFrame, 9_000L))
    }

    @Test
    fun maxDurationBoundsLongCommand() {
        val policy = CapriCommandEndpointing(maxCommandDurationMs = 10_000L, noSpeechTimeoutMs = 5_000L)
        policy.begin(0L)
        assertEquals(CapriCommandEndpointing.Outcome.CONTINUE, policy.acceptPcm16(loudFrame, 100L))
        assertEquals(CapriCommandEndpointing.Outcome.MAX_DURATION, policy.acceptPcm16(loudFrame, 10_000L))
    }

    @Test
    fun cancelResetsState() {
        val policy = CapriCommandEndpointing()
        policy.begin(0L)
        policy.cancel()
        assertEquals(CapriCommandEndpointing.Outcome.CANCELLED, policy.acceptPcm16(loudFrame, 100L))
    }

    @Test
    fun rejectsSilenceOutsideRequestedRange() {
        try {
            CapriCommandEndpointing(silenceToCompleteMs = 1_000L)
            throw AssertionError("Expected invalid silence duration to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }
    @Test
    fun lowLevelNoiseDoesNotCountAsSpeech() {
        val policy = CapriCommandEndpointing()
        val noiseFrame = ShortArray(CapriCommandEndpointing.SAMPLES_PER_FRAME) { 100 }
        policy.begin(0L)
        assertEquals(CapriCommandEndpointing.Outcome.CONTINUE, policy.acceptPcm16(noiseFrame, 7_900L))
        assertEquals(CapriCommandEndpointing.Outcome.NO_SPEECH_TIMEOUT, policy.acceptPcm16(noiseFrame, 8_000L))
    }

    @Test
    fun silenceDurationCanBeConfiguredWithinTwoToFiveSeconds() {
        val policy = CapriCommandEndpointing(silenceToCompleteMs = 5_000L)
        policy.begin(0L)
        assertEquals(CapriCommandEndpointing.Outcome.CONTINUE, policy.acceptPcm16(loudFrame, 100L))
        assertEquals(CapriCommandEndpointing.Outcome.CONTINUE, policy.acceptPcm16(quietFrame, 5_000L))
        assertEquals(CapriCommandEndpointing.Outcome.COMPLETE, policy.acceptPcm16(quietFrame, 5_100L))
    }

}

class CapriPcm16RingBufferTest {
    @Test
    fun preservesOnlyMostRecentSamples() {
        val buffer = CapriPcm16RingBuffer(4)
        buffer.append(shortArrayOf(1, 2, 3))
        buffer.append(shortArrayOf(4, 5, 6))
        assertArrayEquals(shortArrayOf(3, 4, 5, 6), buffer.snapshot())
    }

    @Test
    fun clearZeroesAndEmptiesBuffer() {
        val buffer = CapriPcm16RingBuffer(3)
        buffer.append(shortArrayOf(10, 20, 30))
        buffer.clear()
        assertEquals(0, buffer.sizeSamples)
        assertArrayEquals(shortArrayOf(), buffer.snapshot())
    }

    @Test
    fun appendHonorsExplicitLength() {
        val buffer = CapriPcm16RingBuffer(4)
        buffer.append(shortArrayOf(1, 2, 3), length = 2)
        assertArrayEquals(shortArrayOf(1, 2), buffer.snapshot())
    }
}
