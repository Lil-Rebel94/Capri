package dev.capri.companion

/**
 * Accepts a gateway base URL or any known endpoint URL and consistently derives
 * the three gateway routes. HTTPS validation remains the caller's responsibility.
 */
internal object CapriGatewayUrl {
    private val knownSuffixes = listOf(
        "/v1/vocal/sing/convert",
        "/v1/vocal/moan",
        "/v1/worker/heartbeat",
        "/v1/worker/start",
        "/v1/worker/stop",
        "/v1/aihorde/chat",
        "/v1/aihorde/models",
        "/v1/chat/completions",
        "/v1/status",
        "/v1/goals",
        "/v1/tasks",
        "/v1/improvement-proposals",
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
    fun aiHordeChat(endpoint: String): String = "${base(endpoint)}/v1/aihorde/chat"
    fun aiHordeModels(endpoint: String): String = "${base(endpoint)}/v1/aihorde/models"
}
