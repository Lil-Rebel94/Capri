package dev.capri.companion

/**
 * Evidence-first triage for owner-authorized covert-access investigations.
 * This class scores supplied observations only; it does not scan devices or claim certainty.
 */
enum class CapriAccessSignal {
    UNKNOWN_AUTHENTICATION_PATH,
    UNEXPECTED_PERSISTENCE,
    REENTRY_AFTER_REVOCATION,
    UNEXPECTED_REMOTE_CONTROL_CHANNEL,
    AUDIT_RECORD_GAP,
    PRIVILEGE_CHANGE_WITHOUT_APPROVAL,
    INTEGRITY_MISMATCH
}

enum class CapriFindingLevel { INFORMATIONAL, NEEDS_REVIEW, HIGH_CONCERN }

data class CapriAccessObservation(
    val signal: CapriAccessSignal,
    val evidence: String,
    val source: String,
    val observedAtEpochMillis: Long,
    val independentlyCorroborated: Boolean = false,
    val knownApprovedChange: Boolean = false
)

data class CapriAccessFinding(
    val level: CapriFindingLevel,
    val signals: Set<CapriAccessSignal>,
    val evidence: List<String>,
    val caveats: List<String>
)

object CapriAccessTriage {
    fun assess(observations: List<CapriAccessObservation>): CapriAccessFinding {
        val usable = observations.filter {
            it.evidence.isNotBlank() && it.source.isNotBlank() && it.observedAtEpochMillis >= 0
        }
        val unexplained = usable.filterNot { it.knownApprovedChange }
        val signals = unexplained.map { it.signal }.toSet()
        val corroborated = unexplained.count { it.independentlyCorroborated }
        val level = when {
            signals.isEmpty() -> CapriFindingLevel.INFORMATIONAL
            CapriAccessSignal.REENTRY_AFTER_REVOCATION in signals &&
                (corroborated > 0 || signals.size >= 2) -> CapriFindingLevel.HIGH_CONCERN
            signals.size >= 3 && corroborated >= 2 -> CapriFindingLevel.HIGH_CONCERN
            else -> CapriFindingLevel.NEEDS_REVIEW
        }
        val caveats = buildList {
            add("A triage level is not proof that a backdoor exists.")
            add("Legitimate management tools, updates, VPNs, accessibility services, and user actions may explain signals.")
            if (usable.size != observations.size) add("Some observations were ignored because evidence, source, or timestamp was invalid.")
            if (unexplained.isEmpty()) add("No unexplained valid indicators were supplied; this does not prove the system is clean.")
            add("Results are limited to evidence supplied by the caller and platform visibility.")
        }
        return CapriAccessFinding(
            level = level,
            signals = signals,
            evidence = unexplained.map { "${it.source} @ ${it.observedAtEpochMillis}: ${it.evidence}" },
            caveats = caveats
        )
    }
}
