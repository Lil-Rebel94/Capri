package dev.capri.companion

enum class CapriInteractionMode { MANUAL_ONLY, WAKE_PHRASE, AMBIENT_NO_WAKE_WORD, PAUSED }
enum class CapriUserActivity { UNKNOWN, SPEAKING_TO_CAPRI, SPEAKING_TO_SOMEONE_ELSE, BUSY, SLEEPING, AWAY }
enum class CapriConversationDecision { ACCEPT_AS_DIRECTED, HOLD_FOR_MORE_CONTEXT, IGNORE, BLOCKED_BY_PRIVACY_MODE }

data class CapriSpeechContext(
    val transcript: String,
    val localRecognition: Boolean,
    val directednessScore: Double,
    val userActivity: CapriUserActivity,
    val capturedAtEpochMillis: Long
)

data class CapriInitiativeContext(
    val optedIn: Boolean,
    val appPresenceActive: Boolean,
    val userActivity: CapriUserActivity,
    val quietHours: Boolean,
    val lastInitiativeAtEpochMillis: Long?,
    val nowEpochMillis: Long,
    val minimumCooldownMillis: Long = CapriConversationPresencePolicy.DEFAULT_INITIATIVE_COOLDOWN_MILLIS
)

/**
 * Pure decision layer for the future persistent conversation loop.
 * Ambient no-wake-word recognition is accepted only when recognition is local.
 * This class does not access microphones, schedule work, or transmit transcripts.
 */
class CapriConversationPresencePolicy(
    private val minimumDirectedness: Double = DEFAULT_DIRECTEDNESS_THRESHOLD
) {
    init { require(minimumDirectedness in 0.0..1.0) }

    fun evaluateSpeech(mode: CapriInteractionMode, context: CapriSpeechContext): CapriConversationDecision {
        if (mode == CapriInteractionMode.PAUSED || mode == CapriInteractionMode.MANUAL_ONLY) {
            return CapriConversationDecision.BLOCKED_BY_PRIVACY_MODE
        }
        if (context.transcript.isBlank() || context.capturedAtEpochMillis < 0 ||
            context.directednessScore !in 0.0..1.0) return CapriConversationDecision.IGNORE

        if (mode == CapriInteractionMode.AMBIENT_NO_WAKE_WORD && !context.localRecognition) {
            return CapriConversationDecision.BLOCKED_BY_PRIVACY_MODE
        }
        if (context.userActivity == CapriUserActivity.SPEAKING_TO_SOMEONE_ELSE ||
            context.userActivity == CapriUserActivity.SLEEPING ||
            context.userActivity == CapriUserActivity.AWAY) return CapriConversationDecision.IGNORE

        if (mode == CapriInteractionMode.WAKE_PHRASE) {
            return if (context.transcript.trimStart().startsWith("Capri", ignoreCase = true) &&
                (context.transcript.trimStart().length == 5 ||
                    !context.transcript.trimStart()[5].isLetterOrDigit())) {
                CapriConversationDecision.ACCEPT_AS_DIRECTED
            } else CapriConversationDecision.IGNORE
        }
        return when {
            context.userActivity == CapriUserActivity.SPEAKING_TO_CAPRI ->
                CapriConversationDecision.ACCEPT_AS_DIRECTED
            context.directednessScore >= minimumDirectedness ->
                CapriConversationDecision.ACCEPT_AS_DIRECTED
            context.directednessScore >= minimumDirectedness * 0.65 ->
                CapriConversationDecision.HOLD_FOR_MORE_CONTEXT
            else -> CapriConversationDecision.IGNORE
        }
    }

    fun mayInitiate(context: CapriInitiativeContext): Boolean {
        if (!context.optedIn || !context.appPresenceActive || context.quietHours) return false
        if (context.nowEpochMillis < 0 || context.minimumCooldownMillis < 0) return false
        // Unknown presence is not evidence that the owner is available.
        // Initiative is allowed only during an explicitly classified conversation.
        if (context.userActivity != CapriUserActivity.SPEAKING_TO_CAPRI) return false
        val last = context.lastInitiativeAtEpochMillis ?: return true
        if (last < 0 || context.nowEpochMillis < last) return false
        return context.nowEpochMillis - last >= context.minimumCooldownMillis
    }

    companion object {
        const val DIRECTED_PRESENCE_TTL_MILLIS = 3 * 60 * 1000L

        /** A wake phrase is a short-lived presence hint, never standing permission. */
        fun isDirectedPresenceFresh(
            lastDirectedInteractionAtEpochMillis: Long,
            nowEpochMillis: Long,
            ttlMillis: Long = DIRECTED_PRESENCE_TTL_MILLIS
        ): Boolean {
            if (lastDirectedInteractionAtEpochMillis <= 0L || nowEpochMillis < 0L || ttlMillis < 0L) {
                return false
            }
            if (nowEpochMillis < lastDirectedInteractionAtEpochMillis) return false
            return nowEpochMillis - lastDirectedInteractionAtEpochMillis <= ttlMillis
        }

        const val DEFAULT_DIRECTEDNESS_THRESHOLD = 0.82
        const val DEFAULT_INITIATIVE_COOLDOWN_MILLIS = 30 * 60 * 1000L
    }
}
