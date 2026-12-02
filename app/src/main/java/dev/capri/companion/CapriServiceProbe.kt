package dev.capri.companion

import java.io.IOException
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException

enum class CapriPortState {
    OPEN,
    CLOSED_OR_REJECTED,
    TIMED_OUT,
    UNREACHABLE,
    BLOCKED_BY_SCOPE
}

data class CapriPortProbeResult(
    val host: String,
    val port: Int,
    val state: CapriPortState,
    val detail: String
)

/**
 * Performs one bounded TCP connect check against an explicitly scoped host/port.
 * It does not send application payloads, authenticate, exploit, or enumerate ports.
 */
class CapriServiceProbe(
    private val connectTimeoutMillis: Int = DEFAULT_TIMEOUT_MILLIS
) {
    init {
        require(connectTimeoutMillis in 250..5_000) {
            "Connect timeout must be between 250 and 5000 milliseconds."
        }
    }

    fun checkTcpPort(
        scope: CapriAssessmentScope,
        host: String,
        port: Int,
        nowEpochMillis: Long,
        sessionLifecycle: CapriSessionLifecycle? = null,
        sessionId: String? = null
    ): CapriPortProbeResult {
        require((sessionLifecycle == null) == (sessionId == null)) {
            "A session lifecycle and session ID must be supplied together."
        }
        val decision = CapriAssessmentScopePolicy.authorize(
            scope = scope,
            host = host,
            port = port,
            testClass = CapriAssessmentTestClass.ACTIVE_SERVICE_CHECK,
            nowEpochMillis = nowEpochMillis
        )
        if (!decision.allowed) {
            return CapriPortProbeResult(host, port, CapriPortState.BLOCKED_BY_SCOPE, decision.reason)
        }

        return try {
            if (sessionLifecycle != null && sessionId != null) {
                val socket = Socket()
                val registered = sessionLifecycle.registerCleanup(
                    sessionId,
                    "tcp-$port"
                ) {
                    if (!socket.isClosed) socket.close()
                    socket.isClosed
                }
                if (!registered) {
                    socket.close()
                    return CapriPortProbeResult(
                        host, port, CapriPortState.BLOCKED_BY_SCOPE,
                        "The session could not register ownership of this socket."
                    )
                }
                socket.connect(InetSocketAddress(host, port), connectTimeoutMillis)
            } else {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), connectTimeoutMillis)
                }
            }
            CapriPortProbeResult(
                host, port, CapriPortState.OPEN,
                "TCP connection established; this confirms reachability, not authorization or device control."
            )
        } catch (_: SocketTimeoutException) {
            CapriPortProbeResult(host, port, CapriPortState.TIMED_OUT, "Connection attempt timed out.")
        } catch (_: ConnectException) {
            CapriPortProbeResult(host, port, CapriPortState.CLOSED_OR_REJECTED, "Connection was refused or rejected.")
        } catch (error: IOException) {
            CapriPortProbeResult(
                host, port, CapriPortState.UNREACHABLE,
                "Connection could not be completed: ${error.javaClass.simpleName}."
            )
        }
    }

    companion object {
        const val DEFAULT_TIMEOUT_MILLIS = 1_200
    }
}
