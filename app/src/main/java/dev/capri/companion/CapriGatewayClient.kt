package dev.capri.companion

import java.net.HttpURLConnection
import java.net.URL

/**
 * Small HTTPS-only client for checking the authenticated brain gateway.
 * It never logs credentials or response bodies and performs no retry loop.
 */
internal object CapriGatewayClient {
    fun checkStatus(endpoint: String, token: String): Result<Int> = runCatching {
        require(token.isNotBlank()) { "A gateway token is required." }
        val uri = java.net.URI(CapriGatewayUrl.status(endpoint))
        require(uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()) {
            "A valid HTTPS gateway address is required."
        }
        val connection = (URL(uri.toASCIIString()).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            instanceFollowRedirects = false
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            stream?.use { input ->
                val buffer = ByteArray(4097)
                var total = 0
                while (total < 4096) {
                    val count = input.read(buffer, total, minOf(buffer.size - total, 4096 - total))
                    if (count < 0) break
                    total += count
                }
            }
            code
        } finally {
            connection.disconnect()
        }
    }
    /**
     * Calls one owner-authenticated cloud-worker lifecycle endpoint.
     * Only the three documented actions are accepted; credentials and bodies
     * are never logged or exposed to the UI.
     */
    fun workerAction(endpoint: String, token: String, action: String): Result<Int> = runCatching {
        require(action in setOf("start", "heartbeat", "stop")) { "Unsupported worker action." }
        require(token.isNotBlank()) { "A gateway token is required." }
        val uri = java.net.URI(CapriGatewayUrl.base(endpoint) + "/v1/worker/" + action)
        require(uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()) {
            "A valid HTTPS gateway address is required."
        }
        val connection = (URL(uri.toASCIIString()).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 5_000
            readTimeout = 5_000
            doOutput = true
            instanceFollowRedirects = false
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Length", "0")
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            stream?.use { input ->
                val buffer = ByteArray(2048)
                input.read(buffer) // Discard only a small response prefix; never retain server text.
            }
            code
        } finally {
            connection.disconnect()
        }
    }

}
