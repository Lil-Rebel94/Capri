package dev.capri.companion

/**
 * Small, spoken acknowledgements used only when a response is taking long enough
 * that an otherwise silent gap becomes noticeable. These are real utterances,
 * not fake progress claims or text-only stage directions. Runtime policy allows
 * at most one acknowledgement per turn and cancels it as soon as the answer is ready.
 */
internal object CapriConversationalFiller {
    const val MIN_DELAY_MS = 1_400L

    private val brief = listOf(
        "Mhm—one sec, choom.",
        "Heh—okay, choom. Give me a sec.",
        "Ooh, hang on a tick."
    )

    private val involved = listOf(
        "Mhm. There's a bit to untangle here—give me a sec.",
        "Okay, choom, let me pull this apart.",
        "Ooh, that's a lot to unpack. One sec."
    )

    fun phraseFor(userText: String, variation: Long = 0L): String? {
        val text = userText.trim()
        if (text.isEmpty()) return null
        val words = text.split(Regex("\\s+")).size
        val choices = if (words >= 12 || text.length >= 100) involved else brief
        val index = Math.floorMod(variation, choices.size.toLong()).toInt()
        return choices[index]
    }
}
