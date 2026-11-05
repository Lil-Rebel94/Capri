package dev.capri.companion

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.concurrent.atomic.AtomicLong

/** Plays completed private-engine WAVs and deletes their temporary files afterward. */
internal object CapriVocalPlayback {
    private val main = Handler(Looper.getMainLooper())
    private val generation = AtomicLong(0L)
    @Volatile private var player: MediaPlayer? = null
    @Volatile private var currentFile: File? = null

    fun play(
        context: Context,
        wav: ByteArray,
        onDone: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        if (wav.size < 44 || !wav.copyOfRange(0, 4).contentEquals(byteArrayOf(82, 73, 70, 70)) ||
            !wav.copyOfRange(8, 12).contentEquals(byteArrayOf(87, 65, 86, 69))) {
            onError?.let { callback -> main.post { callback("The vocal engine returned invalid audio.") } }
            return
        }
        val request = generation.incrementAndGet()
        main.post {
            if (generation.get() != request) return@post
            releaseCurrent()
            val file = File(context.cacheDir, "capri-vocal-$request.wav")
            try {
                file.writeBytes(wav)
                val media = MediaPlayer()
                player = media
                currentFile = file
                media.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                media.setDataSource(file.absolutePath)
                media.setOnPreparedListener {
                    if (generation.get() == request) it.start() else releaseCurrent()
                }
                media.setOnCompletionListener {
                    if (generation.get() == request) {
                        releaseCurrent()
                        onDone?.invoke()
                    }
                }
                media.setOnErrorListener { _, _, _ ->
                    if (generation.get() == request) {
                        releaseCurrent()
                        onError?.invoke("Android could not play Capri's vocal audio.")
                    }
                    true
                }
                media.prepareAsync()
            } catch (error: Exception) {
                releaseCurrent()
                onError?.invoke(error.message ?: "Capri's vocal audio could not be prepared.")
            }
        }
    }

    fun stop() {
        generation.incrementAndGet()
        main.post { releaseCurrent() }
    }

    private fun releaseCurrent() {
        runCatching { player?.stop() }
        runCatching { player?.reset() }
        runCatching { player?.release() }
        player = null
        runCatching { currentFile?.delete() }
        currentFile = null
    }
}
