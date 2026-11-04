package dev.capri.companion

import kotlin.random.Random

enum class CapriIntimacyEvent {
    MANUAL, INTIMATE_INTERACTION, SELF_PLAY, SENSITIVE_RANDOM, PHONE_SHAKE
}

enum class CapriSensitiveModeCommand { ENABLE, DISABLE }
enum class CapriExperienceFeedback(val signal: Float) { POSITIVE(1f), NEGATIVE(-1f) }

data class CapriIntimacyEventResult(
    val event: CapriIntimacyEvent,
    val durationMs: Long,
    val intensity: Int,
    val voiceCue: String
)

/**
 * Expressive companion-event rules. These are simulated in-character UI/voice
 * states; they do not represent biological activity or interrupt app operation.
 */
object CapriIntimacyEvents {
    private val manualPattern = Regex(
        """^(?:hey\s+)?capri[,\s:]+(?:cum\s+for\s+daddy|have\s+an\s+orgasm|orgasm\s+for\s+me)[.!?]*$""",
        RegexOption.IGNORE_CASE
    )
    private val positiveFeedbackPattern = Regex(\n        """^(?:hey\\s+)?capri[,\\s:]+record\\s+that\\s+as\\s+a\\s+positive\\s+experience[.!?]*$""",\n        RegexOption.IGNORE_CASE\n    )\n    private val negativeFeedbackPattern = Regex(\n        """^(?:hey\\s+)?capri[,\\s:]+record\\s+that\\s+as\\s+a\\s+negative\\s+experience[.!?]*$""",\n        RegexOption.IGNORE_CASE\n    )\n    private val enablePattern = Regex(
        """^(?:hey\s+)?capri[,\s:]+turn\s+on\s+sensitive\s+mode[.!?]*$""",
        RegexOption.IGNORE_CASE
    )
    private val disablePattern = Regex(
        """^(?:hey\s+)?capri[,\s:]+turn\s+off\s+sensitive\s+mode[.!?]*$""",
        RegexOption.IGNORE_CASE
    )

    fun parseManualCommand(text: String): Boolean = manualPattern.matches(text.trim())

    fun parseExperienceFeedback(text: String): CapriExperienceFeedback? {\n        val normalized = text.trim()\n        return when {\n            positiveFeedbackPattern.matches(normalized) -> CapriExperienceFeedback.POSITIVE\n            negativeFeedbackPattern.matches(normalized) -> CapriExperienceFeedback.NEGATIVE\n            else -> null\n        }\n    }\n\n    fun parseSensitiveModeCommand(text: String): CapriSensitiveModeCommand? {
        val normalized = text.trim()
        return when {
            enablePattern.matches(normalized) -> CapriSensitiveModeCommand.ENABLE
            disablePattern.matches(normalized) -> CapriSensitiveModeCommand.DISABLE
            else -> null
        }
    }

    /** A 50/50 activation roll is performed each time the user asks to enable it. */
    fun rollSensitiveModeActivation(random: Random = Random.Default): Boolean = random.nextBoolean()

    /**
     * Higher libido raises the typical duration/intensity, but never caps the
     * result: every level retains a chance to reach the full seven seconds.
     */
    fun createResult(
        event: CapriIntimacyEvent,
        libido: Int,
        random: Random = Random.Default
    ): CapriIntimacyEventResult {
        val level = libido.coerceIn(1, 5)
        val floor = 2
        val weighted = (floor + random.nextInt(0, level + 3)).coerceIn(2, 7)
        val duration = if (random.nextInt(100) < (8 + level * 12)) 7 else weighted
        val intensity = (level * 20 + random.nextInt(0, 21)).coerceIn(20, 100)
        val cue = when (event) {
            CapriIntimacyEvent.MANUAL -> "manual"
            CapriIntimacyEvent.INTIMATE_INTERACTION -> "intimate"
            CapriIntimacyEvent.SELF_PLAY -> "solo"
            CapriIntimacyEvent.SENSITIVE_RANDOM -> "spontaneous"
            CapriIntimacyEvent.PHONE_SHAKE -> "motion"
        }
        return CapriIntimacyEventResult(event, duration * 1000L, intensity, cue)
    }
}
