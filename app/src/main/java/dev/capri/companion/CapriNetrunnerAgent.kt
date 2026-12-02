package dev.capri.companion

import java.net.InetAddress

/**
 * Owner-confirmed, bounded network assessment for explicitly named private-network
 * targets. This agent does not attempt authentication, exploitation, evasion,
 * credential handling, persistence, or access-control bypass.
 */
data class CapriNetrunnerRequest(
    val host: String,
    val ports: List<Int>,
    val ownerConfirmed: Boolean,
    val startedAtEpochMillis: Long,
    val expiresAtEpochMillis: Long
)

data class CapriNetrunnerReport(
    val host: String,
    val results: List<CapriPortProbeResult>,
    val completedAtEpochMillis: Long,
    val summary: String,
    val sessionReceipt: CapriSessionReceipt? = null
) {
    fun toText(): String = buildString {
        appendLine("CAPRI NETRUNNER — LOCAL AUTHORIZED ASSESSMENT")
        appendLine("Target: $host")
        appendLine(summary)
        results.forEach { result ->
            appendLine("${result.port}/tcp  ${result.state} — ${result.detail}")
        }
        sessionReceipt?.let { receipt ->
            appendLine("Session close-out: ${receipt.state} (${receipt.sessionId})")
        }
        appendLine("No login, exploit, or bypass attempts were made.")
    }
}

class CapriNetrunnerAgent(
    private val probe: CapriServiceProbe = CapriServiceProbe(),
    private val sessionLifecycle: CapriSessionLifecycle = CapriSessionLifecycle(),
    private val checkPort: (CapriAssessmentScope, String, Int, Long, String) -> CapriPortProbeResult =
        { scope, host, port, now, sessionId ->
            probe.checkTcpPort(scope, host, port, now, sessionLifecycle, sessionId)
        }
) {
    fun run(request: CapriNetrunnerRequest, nowEpochMillis: Long): CapriNetrunnerReport {
        require(request.ownerConfirmed) {
            "Owner confirmation is required before Capri can assess a target."
        }
        require(request.startedAtEpochMillis >= 0 &&
            request.expiresAtEpochMillis > request.startedAtEpochMillis &&
            request.expiresAtEpochMillis - request.startedAtEpochMillis <= MAX_WINDOW_MILLIS) {
            "Assessment time window must be positive and no longer than ten minutes."
        }
        require(nowEpochMillis in request.startedAtEpochMillis until request.expiresAtEpochMillis) {
            "Assessment authorization is not currently active."
        }
        val host = request.host.trim()
        require(isLiteralIpAddress(host)) {
            "Enter an exact private-network IP address. Hostnames and wildcard targets are not accepted."
        }
        require(isPrivateAddress(host)) {
            "This first netrunner build is restricted to loopback, link-local, and private-network addresses."
        }
        require(request.ports.isNotEmpty() && request.ports.size <= MAX_PORTS) {
            "Enter between 1 and $MAX_PORTS exact TCP ports."
        }
        require(request.ports.distinct().size == request.ports.size &&
            request.ports.all { it in 1..65535 }) {
            "Ports must be unique integers between 1 and 65535; ranges are not accepted."
        }

        val scope = CapriAssessmentScope(
            id = "netrunner-local",
            hosts = setOf(host),
            ports = request.ports.toSet(),
            allowedTests = setOf(CapriAssessmentTestClass.ACTIVE_SERVICE_CHECK),
            startsAtEpochMillis = request.startedAtEpochMillis,
            expiresAtEpochMillis = request.expiresAtEpochMillis
        )
        val session = sessionLifecycle.open(nowEpochMillis = nowEpochMillis)
        try {
            val results = request.ports.sorted().map { port ->
                checkPort(scope, host, port, nowEpochMillis, session.sessionId)
            }
            val open = results.count { it.state == CapriPortState.OPEN }
            val summary = "Checked ${results.size} owner-listed TCP ports; $open accepted a TCP connection."
            val completedAt = maxOf(nowEpochMillis, System.currentTimeMillis())
            val receipt = sessionLifecycle.close(session.sessionId, completedAt)
            return CapriNetrunnerReport(host, results, completedAt, summary, receipt)
        } catch (error: Exception) {
            sessionLifecycle.close(session.sessionId, maxOf(nowEpochMillis, System.currentTimeMillis()))
            throw error
        }
    }

    private fun isLiteralIpAddress(host: String): Boolean {
        if (host.isBlank() || host.length > 45 || host.any { it.isWhitespace() }) return false
        val ipv4 = host.split(".")
        if (ipv4.size == 4 && ipv4.all { part ->
                part.isNotEmpty() && part.length <= 3 && part.all(Char::isDigit) &&
                    (part == "0" || !part.startsWith("0")) && part.toIntOrNull() in 0..255
            }) return true
        return host.contains(':') && host.matches(Regex("[0-9a-fA-F:]+"))
    }

    private fun isPrivateAddress(host: String): Boolean = runCatching {
        val address = InetAddress.getByName(host)
        !address.isAnyLocalAddress && !address.isMulticastAddress &&
            (address.isLoopbackAddress || address.isLinkLocalAddress || address.isSiteLocalAddress)
    }.getOrDefault(false)

    companion object {
        const val MAX_PORTS = 16
        const val MAX_WINDOW_MILLIS = 10 * 60 * 1000L
    }
}
