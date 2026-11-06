package dev.capri.companion

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import java.io.File
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/** One process-wide, local-only speech engine shared by the foreground UI and background runtime. */
internal object CapriSpeechOutput {
    enum class State { MISSING, LOADING, READY, SPEAKING, ERROR }

    private const val PREFS = "capri_voice_pack"
    private const val PREF_SHA = "verified_archive_sha256"
    private const val PREF_TEMPORARY = "temporary_voice_pack"
    private const val MAX_TEXT_CHARS = 6000
    private const val MAX_SAMPLE_RATE = 48_000

    private val main = Handler(Looper.getMainLooper())
    private val requests = AtomicLong(0L)
    private val executor = ThreadPoolExecutor(
        1, 1, 0L, TimeUnit.MILLISECONDS, LinkedBlockingDeque<Runnable>()
    )
    @Volatile private var engine: OfflineTts? = null
    @Volatile private var track: AudioTrack? = null
    @Volatile private var statusListener: ((State, String) -> Unit)? = null
    @Volatile private var loading = false
    @Volatile private var currentState = State.MISSING
    @Volatile private var currentMessage = "Capri's original Kokoro voice engine is unloaded."

    fun setStatusListener(listener: ((State, String) -> Unit)?) {
        statusListener = listener
        listener?.let { callback -> main.post { callback(currentState, currentMessage) } }
    }

    fun isReady(): Boolean = engine != null && (currentState == State.READY || currentState == State.SPEAKING)

    fun statusDescription(): String = currentMessage

    fun initialize(context: Context) {
        val app = context.applicationContext
        if (engine != null || loading) return
        loading = true
        publish(State.LOADING, "Loading Capri's original local Kokoro voice…")
        executor.execute {
            try {
                // A queued speech request may have initialized the engine first.
                // The executor is serial, so check again here to avoid replacing
                // a live native engine and leaking its memory.
                if (engine == null) createEngine(app)
                publish(State.READY, "Capri's original voice is ready — Kokoro speaker 53, US English.")
            } catch (error: LinkageError) {
                publish(State.ERROR, "Capri's Kokoro native runtime could not load: " + (error.message ?: "missing native library."))
            } catch (error: OutOfMemoryError) {
                publish(State.ERROR, "Android did not have enough free memory to initialize Capri's original voice.")
            } catch (error: Exception) {
                publish(State.ERROR, error.message ?: "Capri's original voice could not be initialized.")
            } finally {
                loading = false
            }
        }
    }

    fun speak(
        context: Context,
        text: String,
        flush: Boolean = true,
        onStart: (() -> Unit)? = null,
        onDone: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        val spoken = text.trim()
        if (spoken.isEmpty()) return
        if (spoken.length > MAX_TEXT_CHARS) {
            val message = "This speech is too long for one safe voice request. Split it into shorter replies."
            onError?.let { callback -> main.post { callback(message) } }
            return
        }
        val app = context.applicationContext
        if (flush) stop()
        val request = requests.get()
        executor.execute {
            try {
                if (engine == null) createEngine(app)
                if (requests.get() != request) return@execute
                val activeEngine = engine ?: throw IllegalStateException("Capri's original voice is not initialized.")
                val speechChunks = CapriSpeechChunker.split(spoken)
                speechChunks.forEachIndexed { index, chunk ->
                    if (requests.get() != request) return@execute
                    val audio = activeEngine.generate(chunk, CapriVoiceIdentity.SPEAKER_ID, CapriVoiceIdentity.SPEED)
                    if (requests.get() != request) return@execute
                    require(audio.sampleRate in 8_000..MAX_SAMPLE_RATE) { "Kokoro returned an unsupported audio sample rate." }
                    require(audio.samples.isNotEmpty()) { "Capri's voice engine returned no audio." }
                    // Synthesize and play one natural phrase at a time. The exact
                    // canonical speaker is retained; no alternate voice is used.
                    play(audio.samples, audio.sampleRate, request, if (index == 0) onStart else null)
                }
                if (requests.get() == request) {
                    publish(State.READY, "Capri's original local voice is ready.")
                    onDone?.let { callback -> main.post { callback() } }
                }
            } catch (error: LinkageError) {
                if (requests.get() == request) {
                    val message = "Capri's Kokoro native runtime could not load: " + (error.message ?: "missing native library.")
                    publish(State.ERROR, message)
                    onError?.let { callback -> main.post { callback(message) } }
                }
            } catch (error: OutOfMemoryError) {
                if (requests.get() == request) {
                    val message = "Android ran out of memory while preparing Capri's voice audio."
                    publish(State.ERROR, message)
                    onError?.let { callback -> main.post { callback(message) } }
                }
            } catch (error: Exception) {
                if (requests.get() == request) {
                    val message = error.message ?: "Capri could not speak with her original voice."
                    publish(State.ERROR, message)
                    onError?.let { callback -> main.post { callback(message) } }
                }
            }
        }
    }

    fun stop() {
        CapriVocalPlayback.stop()
        requests.incrementAndGet()
        executor.queue.clear()
        runCatching { track?.pause() }
        runCatching { track?.flush() }
        runCatching { track?.stop() }
        if (engine != null) publish(State.READY, "Capri's original local voice is ready.")
    }

    /** Called when the owner powers Capri off or Android tears down the runtime service. */
    fun stopAndRelease() {
        stop()
        executor.execute {
            runCatching { engine?.release() }
            engine = null
            publish(State.MISSING, "Capri's voice engine is unloaded.")
        }
    }

    private fun createEngine(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val storageRoot = if (prefs.getBoolean(PREF_TEMPORARY, false)) context.cacheDir else context.filesDir
        val directory = File(storageRoot, "voice/${CapriVoiceIdentity.PACK_NAME}")
        val verified = prefs.getString(PREF_SHA, null)
        check(verified.equals(CapriVoicePackImporter.EXPECTED_ARCHIVE_SHA256, true)) {
            "Import the original Capri voice ZIP before enabling speech."
        }
        val model = File(directory, "model.onnx")
        val voices = File(directory, "voices.bin")
        val tokens = File(directory, "tokens.txt")
        val lexicon = File(directory, "lexicon-us-en.txt")
        val espeak = File(directory, "espeak-ng-data")
        val required = listOf(model, voices, tokens, lexicon, File(espeak, "phontab"))
        check(required.all { it.isFile && it.length() > 0L }) {
            "Capri's verified voice pack is incomplete. Re-import the original ZIP."
        }
        val config = OfflineTtsConfig(
            model = OfflineTtsModelConfig(
                kokoro = OfflineTtsKokoroModelConfig(
                    model = model.absolutePath,
                    voices = voices.absolutePath,
                    tokens = tokens.absolutePath,
                    dataDir = espeak.absolutePath,
                    lexicon = lexicon.absolutePath,
                    lang = "en-us"
                ),
                numThreads = 2,
                debug = false,
                provider = "cpu"
            ),
            maxNumSentences = 1
        )
        val created = OfflineTts(config = config)
        try {
            CapriVoiceIdentity.requireCompatibleSpeakerCount(created.numSpeakers())
            engine = created
        } catch (error: Exception) {
            created.release()
            throw error
        }
    }

    private fun play(
        samples: FloatArray,
        sampleRate: Int,
        request: Long,
        onStart: (() -> Unit)?
    ) {
        val minBytes = AudioTrack.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        check(minBytes > 0) { "Android could not allocate an audio output buffer." }
        val output = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minBytes, 8192))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = output
        try {
            check(output.state == AudioTrack.STATE_INITIALIZED) {
                "Android could not initialize audio playback."
            }
            output.play()
            publish(State.SPEAKING, "Capri is speaking in her original voice.")
            onStart?.let { callback -> main.post { callback() } }
            val buffer = ShortArray(4096)
            var offset = 0
            while (offset < samples.size && requests.get() == request) {
                val count = minOf(buffer.size, samples.size - offset)
                for (i in 0 until count) {
                    val value = samples[offset + i].coerceIn(-1.0f, 1.0f)
                    buffer[i] = (value * 32767.0f).toInt().toShort()
                }
                val written = output.write(buffer, 0, count, AudioTrack.WRITE_BLOCKING)
                check(written > 0) { "Android audio playback stopped unexpectedly." }
                offset += written
            }
            if (requests.get() == request) {
                // AudioTrack.write() only queues PCM; it does not mean the
                // speaker has finished playing it. Wait for the playback head
                // to consume every frame before releasing the track, otherwise
                // the final part of each phrase can be clipped.
                val expectedFrames = samples.size.toLong()
                val playbackDeadline = System.nanoTime() +
                    TimeUnit.MILLISECONDS.toNanos(expectedFrames * 1_000L / sampleRate + 5_000L)
                var playedFrames = output.playbackHeadPosition.toLong() and 0xffffffffL
                while (playedFrames < expectedFrames && requests.get() == request) {
                    check(System.nanoTime() < playbackDeadline) {
                        "Android audio playback did not finish before the safety timeout."
                    }
                    Thread.sleep(10L)
                    playedFrames = output.playbackHeadPosition.toLong() and 0xffffffffL
                }
                if (requests.get() == request) {
                    check(playedFrames >= expectedFrames) {
                        "Android audio playback ended before Capri's phrase finished."
                    }
                }
            }
        } finally {
            if (runCatching { output.playState == AudioTrack.PLAYSTATE_PLAYING }.getOrDefault(false)) {
                runCatching { output.stop() }
            }
            runCatching { output.release() }
            if (track === output) track = null
        }
    }

    private fun publish(state: State, message: String) {
        currentState = state
        currentMessage = message
        main.post { statusListener?.invoke(state, message) }
    }

    private fun statusMessage(state: State): String = when (state) {
        State.MISSING -> "Capri's original Kokoro voice engine is unloaded."
        State.LOADING -> "Loading Capri's original local Kokoro voice…"
        State.READY -> "Capri's original voice is ready — Kokoro speaker 53, US English."
        State.SPEAKING -> "Capri is speaking."
        State.ERROR -> "Capri's original voice is unavailable."
    }
}
