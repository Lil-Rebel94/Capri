package dev.capri.companion

/** Small, deterministic commands that can be completed locally without an LLM. */
internal object CapriQuickCommand {
    enum class Kind { OPEN_PROFILE, CLOSE_PROFILE, SET_RELIC, OPEN_VOICE, POWER_ON, POWER_OFF }
    data class Request(val kind: Kind, val relicLevel: Int? = null)

    private val openProfile = Regex("""^(?:open|show|go to) (?:the )?(?:profile|profile link)$""", RegexOption.IGNORE_CASE)
    private val closeProfile = Regex("""^(?:close|hide) (?:the )?profile$""", RegexOption.IGNORE_CASE)
    private val setRelic = Regex("""^(?:set )?relic(?: level)?(?: to)? ([1-5])$""", RegexOption.IGNORE_CASE)
    private val openVoice = Regex("""^(?:open|show) (?:the )?(?:voice|voice settings|voice panel)$""", RegexOption.IGNORE_CASE)
    private val powerOn = Regex("""^(?:power on capri|start capri)$""", RegexOption.IGNORE_CASE)
    private val powerOff = Regex("""^(?:power off|turn off|shutdown) capri$""", RegexOption.IGNORE_CASE)

    fun parse(command: String): Request? {
        val normalized = command.trim().replace(Regex("""\\s+"""), " ").trimEnd('.', '!', '?')
        if (normalized.isBlank()) return null
        return when {
            openProfile.matches(normalized) -> Request(Kind.OPEN_PROFILE)
            closeProfile.matches(normalized) -> Request(Kind.CLOSE_PROFILE)
            openVoice.matches(normalized) -> Request(Kind.OPEN_VOICE)
            powerOn.matches(normalized) -> Request(Kind.POWER_ON)
            powerOff.matches(normalized) -> Request(Kind.POWER_OFF)
            else -> setRelic.matchEntire(normalized)?.let {
                Request(Kind.SET_RELIC, it.groupValues[1].toInt())
            }
        }
    }
}
