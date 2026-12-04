package dev.capri.companion

/**
 * Explicit boundary between passive device inventory and access-risk triage.
 *
 * Inventory observations (BLE, NSD, USB, package self-check) are deliberately
 * not accepted here. A caller must deliberately classify concrete evidence
 * as an access indicator before it can enter triage.
 */
data class CapriClassifiedAccessIndicator(
    val signal: CapriAccessSignal,
    val evidence: String,
    val source: String,
    val observedAtEpochMillis: Long,
    val independentlyCorroborated: Boolean = false,
    val knownApprovedChange: Boolean = false
)

object CapriSecurityTriageAdapter {
    fun assessExplicitIndicators(
        indicators: List<CapriClassifiedAccessIndicator>
    ): CapriAccessFinding {
        val observations = indicators.map {
            CapriAccessObservation(
                signal = it.signal,
                evidence = it.evidence,
                source = it.source,
                observedAtEpochMillis = it.observedAtEpochMillis,
                independentlyCorroborated = it.independentlyCorroborated,
                knownApprovedChange = it.knownApprovedChange
            )
        }
        return CapriAccessTriage.assess(observations)
    }
}
