package dev.capri.companion

/**
 * Owner-defined scope for a bounded security assessment.
 * Every network adapter must call this policy before acting.
 */
enum class CapriAssessmentTestClass {
    PASSIVE_DISCOVERY,
    ACTIVE_SERVICE_CHECK,
    CONFIGURATION_AUDIT,
    NETWORK_BOUNDARY_PROBE,
    AUTHORIZED_EXPLOIT_VALIDATION
}

data class CapriAssessmentScope(
    val id: String,
    val hosts: Set<String>,
    val ports: Set<Int>,
    val allowedTests: Set<CapriAssessmentTestClass>,
    val startsAtEpochMillis: Long,
    val expiresAtEpochMillis: Long,
    val explicitlyAuthorizedForAdversarialTesting: Boolean = false
)

data class CapriScopeDecision(val allowed: Boolean, val reason: String)

object CapriAssessmentScopePolicy {
    fun validate(scope: CapriAssessmentScope): List<String> = buildList {
        if (!scope.id.matches(Regex("[a-zA-Z0-9_-]{3,64}"))) add("Invalid scope id.")
        if (scope.hosts.isEmpty() || scope.hosts.size > 128) add("Scope must contain 1 to 128 exact hosts.")
        if (scope.hosts.any { !isExactHost(it) }) add("Hosts must be exact IP addresses or DNS names; wildcards and CIDR ranges are not accepted.")
        if (scope.ports.isEmpty() || scope.ports.size > 256) add("Scope must contain 1 to 256 ports.")
        if (scope.ports.any { it !in 1..65535 }) add("Ports must be between 1 and 65535.")
        if (scope.allowedTests.isEmpty()) add("At least one test class must be selected.")
        if (scope.startsAtEpochMillis < 0 || scope.expiresAtEpochMillis <= scope.startsAtEpochMillis) {
            add("Scope time window is invalid.")
        }
        if ((CapriAssessmentTestClass.AUTHORIZED_EXPLOIT_VALIDATION in scope.allowedTests ||
                CapriAssessmentTestClass.NETWORK_BOUNDARY_PROBE in scope.allowedTests) && !scope.explicitlyAuthorizedForAdversarialTesting) {
            add("Boundary probes and exploit validation require explicit owner authorization.")
        }
    }

    fun authorize(
        scope: CapriAssessmentScope,
        host: String,
        port: Int,
        testClass: CapriAssessmentTestClass,
        nowEpochMillis: Long,
        explicitRunConfirmation: Boolean = false
    ): CapriScopeDecision {
        val errors = validate(scope)
        if (errors.isNotEmpty()) return CapriScopeDecision(false, errors.joinToString(" "))
        if (nowEpochMillis < scope.startsAtEpochMillis || nowEpochMillis >= scope.expiresAtEpochMillis) {
            return CapriScopeDecision(false, "Assessment scope is not currently active.")
        }
        if (host.trimEnd('.').lowercase() !in scope.hosts.map { it.trimEnd('.').lowercase() }) {
            return CapriScopeDecision(false, "Target host is outside the exact assessment scope.")
        }
        if (port !in scope.ports) return CapriScopeDecision(false, "Target port is outside the assessment scope.")
        if (testClass !in scope.allowedTests) return CapriScopeDecision(false, "Test class is not authorized by this scope.")
        if ((testClass == CapriAssessmentTestClass.AUTHORIZED_EXPLOIT_VALIDATION ||
                testClass == CapriAssessmentTestClass.NETWORK_BOUNDARY_PROBE) &&
            (!scope.explicitlyAuthorizedForAdversarialTesting || !explicitRunConfirmation)) {
            return CapriScopeDecision(false, "Boundary probes and adversarial validation requires explicit owner authorization and per-run confirmation for this run.")
        }
        return CapriScopeDecision(true, "Authorized by the active owner-defined assessment scope.")
    }

    private fun isExactHost(value: String): Boolean {
        val host = value.trim()
        if (host.isEmpty() || host.length > 253 || host.contains('*') || host.contains('/') ||
            host.contains(':') && !host.matches(Regex("[0-9a-fA-F:.]+"))) return false
        if (host.matches(Regex("[0-9.]+"))) {
            val parts = host.split(".")
            return parts.size == 4 && parts.all {
                it.toIntOrNull() in 0..255 && (it == "0" || !it.startsWith("0"))
            }
        }
        if (host.matches(Regex("[0-9a-fA-F:.]+"))) return host.contains(':')
        return host.split(".").all { label ->
            label.isNotEmpty() && label.length <= 63 &&
                label.matches(Regex("[a-zA-Z0-9](?:[a-zA-Z0-9-]*[a-zA-Z0-9])?"))
        }
    }
}
