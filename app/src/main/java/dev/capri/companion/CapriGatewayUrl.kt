package dev.capri.companion

/**
 * Accepts a gateway base URL or any known endpoint URL and consistently derives
 * the three gateway routes. HTTPS validation remains the caller's responsibility.
 */
internal object CapriGatewayUrl {
    private val knownSuffixes = listOf(
        "/v1/chat/completions",
        "/v1/status",
        "/health"
    )

    fun base(endpoint: String): String {
        var normalized = endpoint.trim().trimEnd('/')
        for (suffix in knownSuffixes) {
            if (normalized.endsWith(suffix, ignoreCase = true)) {
                normalized = normalized.dropLast(suffix.length).trimEnd('/')
                break
            }
        }
        return normalized
    }

    fun health(endpoint: String): String = "${base(endpoint)}/health"
    fun status(endpoint: String): String = "${base(endpoint)}/v1/status"
    fun chat(endpoint: String): String = "${base(endpoint)}/v1/chat/completions"
}
