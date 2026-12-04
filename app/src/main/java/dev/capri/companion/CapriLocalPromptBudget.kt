package dev.capri.companion

/**
 * Keeps local chat prompts inside a conservative character budget before
 * llama.cpp tokenization. The native runtime still performs the authoritative
 * token/context check; this prevents the normal UI history from routinely
 * sending an oversized 3K-context prompt.
 */
internal object CapriLocalPromptBudget {
    const val MAX_INPUT_CHARACTERS = 6_200
    private const val MAX_MESSAGES = 12

    fun fit(messages: List<Pair<String, String>>): List<Pair<String, String>> {
        require(messages.size >= 2) { "Local chat needs a system prompt and a current user message." }
        val system = messages.first()
        val current = messages.last()
        require(system.first == "system") { "Local chat must begin with its system prompt." }
        require(current.first == "user") { "Local chat must end with the current user message." }
        require(system.second.isNotBlank()) { "Local system prompt is empty." }
        require(current.second.isNotBlank()) { "Current user message is empty." }

        val mandatoryCharacters = system.second.length + current.second.length
        require(mandatoryCharacters <= MAX_INPUT_CHARACTERS) {
            "Your message is too long for Capri's current 3K local context. Shorten it and try again."
        }

        val selectedHistory = ArrayDeque<Pair<String, String>>()
        var usedCharacters = mandatoryCharacters
        val history = messages.subList(1, messages.lastIndex)
        for (message in history.asReversed()) {
            if (selectedHistory.size >= MAX_MESSAGES - 2) break
            if (message.first != "user" && message.first != "assistant") continue
            if (message.second.isBlank()) continue
            if (usedCharacters + message.second.length > MAX_INPUT_CHARACTERS) break
            selectedHistory.addFirst(message)
            usedCharacters += message.second.length
        }

        return buildList {
            add(system)
            addAll(selectedHistory)
            add(current)
        }
    }
}
