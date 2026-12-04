package dev.capri.companion

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Owner-authenticated WAV transport through Capri's private HTTPS gateway. */
internal object CapriVocalPerformanceClient {
    private const val MAX_AUDIO_BYTES = 30 * 1024 * 1024
    private val activeRequests = ConcurrentHashMap<Long, HttpURLConnection>()

    /** Disconnects in-flight mobile requests; the private server may still finish its current inference. */
    fun cancelAll() {
        activeRequests.entries.toList().forEach { (requestId, connection) ->
            if (activeRequests.remove(requestId, connection)) connection.disconnect()
        }
    }

    fun requestMoan(endpoint: String, token: String, requestId: Long): Result<ByteArray> =
        requestVocalization(endpoint, token, requestId, CapriVocalCommand.Kind.MOAN)

    data class EngineStatus(
        val cudaAvailable: Boolean,
        val seedVcInstalled: Boolean,
        val capriReferenceReady: Boolean,
        val soundgenRuntime: Boolean,
        val singingConversionReady: Boolean,
        val moanRendererReady: Boolean,
        val laughRendererReady: Boolean,
        val kissRendererReady: Boolean,
        val sighRendererReady: Boolean,
        val gaspRendererReady: Boolean
    ) {
        val readyForAllVocals: Boolean
            get() = moanRendererReady && laughRendererReady && kissRendererReady &&
                sighRendererReady && gaspRendererReady

        fun summary(): String = buildList {
            add(if (singingConversionReady) "Singing conversion: ready" else "Singing conversion: unavailable")
            add(if (moanRendererReady) "Moan/laugh/sigh/gasp: ready" else "Voiced effects: unavailable")
            add(if (kissRendererReady) "Kiss sound: ready" else "Kiss sound: unavailable")
            if (!cudaAvailable) add("Missing: CUDA GPU")
            if (!seedVcInstalled) add("Missing: Seed-VC installation")
            if (!capriReferenceReady) add("Missing: private Capri speaker-53 reference WAV")
            if (!soundgenRuntime) add("Missing: R 4.x / SoundGen")
        }.joinToString("\\n")
    }

    /** Checks the private vocal service without generating or uploading audio. */
    fun checkStatus(endpoint: String, token: String): Result<EngineStatus> = runCatching {
        val connection = open(endpoint, token, "/v1/status", "GET")
        try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException(when (code) {
                    401 -> "Vocal engine rejected the saved credentials."
                    503 -> "Private vocal engine is not configured."
                    else -> "Vocal engine status check returned HTTP $code."
                })
            }
            val json = org.json.JSONObject(body)
            EngineStatus(
                cudaAvailable = json.optBoolean("cuda_available"),
                seedVcInstalled = json.optBoolean("seed_vc_installed"),
                capriReferenceReady = json.optBoolean("capri_reference_ready"),
                soundgenRuntime = json.optBoolean("soundgen_runtime"),
                singingConversionReady = json.optBoolean("singing_conversion_ready"),
                moanRendererReady = json.optBoolean("moan_renderer_ready"),
                laughRendererReady = json.optBoolean("laugh_renderer_ready"),
                kissRendererReady = json.optBoolean("kiss_renderer_ready"),
                sighRendererReady = json.optBoolean("sigh_renderer_ready"),
                gaspRendererReady = json.optBoolean("gasp_renderer_ready")
            )
        } finally {
            connection.disconnect()
        }
    }

    fun requestVocalization(
        endpoint: String,
        token: String,
        requestId: Long,
        kind: CapriVocalCommand.Kind
    ): Result<ByteArray> = runCatching {
        require(kind in setOf(
            CapriVocalCommand.Kind.MOAN,
            CapriVocalCommand.Kind.LAUGH,
            CapriVocalCommand.Kind.KISS,
            CapriVocalCommand.Kind.SIGH,
            CapriVocalCommand.Kind.GASP
        )) { "Unsupported non-verbal vocalization." }
        check(CapriVocalRequestGate.isCurrent(requestId)) { "Vocal request was cancelled." }
        val slug = kind.name.lowercase(java.util.Locale.ROOT)
        val connection = open(endpoint, token, "/v1/vocalize/$slug", "POST")
        activeRequests[requestId] = connection
        try {
            check(CapriVocalRequestGate.isCurrent(requestId)) { "Vocal request was cancelled." }
            connection.doOutput = true
            connection.setRequestProperty("Content-Length", "0")
            connection.outputStream.use { }
            readWavResponse(connection)
        } finally {
            activeRequests.remove(requestId, connection)
            connection.disconnect()
        }
    }

    fun convertSinging(endpoint: String, token: String, wav: ByteArray): Result<ByteArray> = runCatching {
        require(isWav(wav)) { "Select a valid WAV singing source." }
        require(wav.size <= MAX_AUDIO_BYTES) { "Singing source exceeds 30 MB." }
        val boundary = "CapriBoundary" + UUID.randomUUID().toString().replace("-", "")
        val connection = open(endpoint, token, "/v1/vocal/sing/convert", "POST")
        try {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            DataOutputStream(connection.outputStream).use { output ->
                output.writeBytes("--$boundary\r\n")
                output.writeBytes("Content-Disposition: form-data; name=\"audio\"; filename=\"singing.wav\"\r\n")
                output.writeBytes("Content-Type: audio/wav\r\n\r\n")
                output.write(wav)
                output.writeBytes("\r\n--$boundary--\r\n")
                output.flush()
            }
            readWavResponse(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun open(endpoint: String, token: String, path: String, method: String): HttpURLConnection {
        require(token.isNotBlank()) { "A saved gateway token is required." }
        val base = CapriGatewayUrl.base(endpoint)
        val uri = java.net.URI(base + path)
        require(uri.scheme.equals("https", true) && !uri.host.isNullOrBlank()) {
            "A valid HTTPS gateway address is required."
        }
        return (URL(uri.toASCIIString()).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 8_000
            readTimeout = 240_000
            instanceFollowRedirects = false
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "audio/wav")
        }
    }

    private fun readWavResponse(connection: HttpURLConnection): ByteArray {
        val code = connection.responseCode
        if (code !in 200..299) {
            connection.errorStream?.close()
            throw IllegalStateException(
                when (code) {
                    401 -> "Capri's gateway rejected the saved credentials."
                    503 -> "Capri's private vocal engine is not configured or ready."
                    else -> "Capri's vocal engine returned HTTP $code."
                }
            )
        }
        val output = ByteArrayOutputStream()
        connection.inputStream.use { input ->
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                require(total <= MAX_AUDIO_BYTES) { "Capri's audio response exceeded 30 MB." }
                output.write(buffer, 0, count)
            }
        }
        val bytes = output.toByteArray()
        require(isWav(bytes)) { "Capri's vocal engine did not return a valid WAV." }
        return bytes
    }

    private fun isWav(bytes: ByteArray): Boolean =
        bytes.size >= 44 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'A'.code.toByte() &&
            bytes[10] == 'V'.code.toByte() &&
            bytes[11] == 'E'.code.toByte()
}
