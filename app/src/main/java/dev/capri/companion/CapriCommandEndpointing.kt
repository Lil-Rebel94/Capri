package dev.capri.companion

import kotlin.math.sqrt

/**
 * Pure-Kotlin endpointing policy for the future local AudioRecord pipeline.
 *
 * Input frames are 16 kHz mono PCM16. This class does not open a microphone,
 * retain audio, or invoke a speech provider. The caller owns bounded audio
 * storage and must discard it after COMPLETE, NO_SPEECH_TIMEOUT, MAX_DURATION, or cancel().
 */
internal class CapriCommandEndpointing(
    private val silenceToCompleteMs: Long = DEFAULT_SILENCE_TO_COMPLETE_MS,
    private val noSpeechTimeoutMs: Long = DEFAULT_NO_SPEECH_TIMEOUT_MS,
    private val maxCommandDurationMs: Long = DEFAULT_MAX_COMMAND_DURATION_MS,
    private val speechRmsThreshold: Float = DEFAULT_SPEECH_RMS_THRESHOLD
) {
    enum class Outcome { CONTINUE, COMPLETE, NO_SPEECH_TIMEOUT, MAX_DURATION, CANCELLED }

    private var startedAtMs: Long? = null
    private var lastSpeechAtMs: Long? = null
    private var speechObserved = false
    private var finished = false
    private var terminalOutcome: Outcome? = null

    init {
        require(silenceToCompleteMs in 2_000L..5_000L)
        require(noSpeechTimeoutMs > 0L)
        require(maxCommandDurationMs >= noSpeechTimeoutMs)
        require(speechRmsThreshold in 0f..1f)
    }

    fun begin(nowMs: Long) {
        startedAtMs = nowMs
        lastSpeechAtMs = null
        speechObserved = false
        finished = false
        terminalOutcome = null
    }

    fun acceptPcm16(frame: ShortArray, nowMs: Long): Outcome {
        if (finished) return terminalOutcome ?: Outcome.CANCELLED
        val started = startedAtMs ?: error("Call begin() before accepting audio")
        if (nowMs < started) return Outcome.CONTINUE

        if (nowMs - started >= maxCommandDurationMs) {
            finished = true
            terminalOutcome = Outcome.MAX_DURATION
            return Outcome.MAX_DURATION
        }

        if (frame.isNotEmpty() && rms(frame) >= speechRmsThreshold) {
            speechObserved = true
            lastSpeechAtMs = nowMs
            return Outcome.CONTINUE
        }

        if (!speechObserved) {
            if (nowMs - started >= noSpeechTimeoutMs) {
                finished = true
                terminalOutcome = Outcome.NO_SPEECH_TIMEOUT
                return Outcome.NO_SPEECH_TIMEOUT
            }
            return Outcome.CONTINUE
        }

        val lastSpeech = lastSpeechAtMs ?: started
        if (nowMs - lastSpeech >= silenceToCompleteMs) {
            finished = true
            terminalOutcome = Outcome.COMPLETE
            return Outcome.COMPLETE
        }
        return Outcome.CONTINUE
    }

    fun cancel() {
        startedAtMs = null
        lastSpeechAtMs = null
        speechObserved = false
        finished = true
        terminalOutcome = Outcome.CANCELLED
    }

    private fun rms(frame: ShortArray): Float {
        var sumSquares = 0.0
        for (sample in frame) {
            val normalized = sample.toDouble() / Short.MAX_VALUE.toDouble()
            sumSquares += normalized * normalized
        }
        return sqrt(sumSquares / frame.size).toFloat()
    }

    companion object {
        const val SAMPLE_RATE_HZ = 16_000
        const val FRAME_DURATION_MS = 100L
        const val SAMPLES_PER_FRAME = 1_600
        const val DEFAULT_SILENCE_TO_COMPLETE_MS = 3_000L
        const val DEFAULT_NO_SPEECH_TIMEOUT_MS = 8_000L
        const val DEFAULT_MAX_COMMAND_DURATION_MS = 30_000L
        const val DEFAULT_SPEECH_RMS_THRESHOLD = 0.015f
    }
}

/**
 * Fixed-capacity PCM16 ring buffer for a short wake-boundary pre-roll.
 * No input array is retained. The owner must clear it after every command.
 */
internal class CapriPcm16RingBuffer(capacitySamples: Int) {
    private val samples: ShortArray
    private var writeIndex = 0
    private var size = 0

    init {
        require(capacitySamples > 0)
        samples = ShortArray(capacitySamples)
    }

    val sizeSamples: Int get() = size
    val capacitySamples: Int get() = samples.size

    fun append(input: ShortArray, length: Int = input.size) {
        require(length in 0..input.size)
        for (i in 0 until length) {
            samples[writeIndex] = input[i]
            writeIndex = (writeIndex + 1) % samples.size
            if (size < samples.size) size++
        }
    }

    fun snapshot(): ShortArray {
        val result = ShortArray(size)
        val start = (writeIndex - size + samples.size) % samples.size
        for (i in 0 until size) {
            result[i] = samples[(start + i) % samples.size]
        }
        return result
    }

    fun clear() {
        samples.fill(0)
        writeIndex = 0
        size = 0
    }
}
