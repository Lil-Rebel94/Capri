package dev.capri.companion

/**
 * Result returned by an on-device preference interpreter.
 * This contract deliberately has no gateway or network fallback.
 */
sealed class CapriPreferenceInterpretation {
    data class Understood(
        val domain: CapriPreferenceDomain,
        val interpretation: String
    ) : CapriPreferenceInterpretation()

    data class NeedsClarification(val reason: String) : CapriPreferenceInterpretation()

    data class UnableToInterpret(val reason: String) : CapriPreferenceInterpretation()
}

/** Implementations must run locally and receive the exact submitted wording. */
fun interface CapriLocalPreferenceInterpreter {
    fun interpret(originalText: String): CapriPreferenceInterpretation
}

/**
 * Connects a real local model to the inbox lifecycle. It records interpretation only;
 * it never applies settings, edits code, or grants capabilities.
 */
class CapriPreferenceReviewService(
    private val inbox: CapriPreferenceInboxStore,
    private val interpreter: CapriLocalPreferenceInterpreter
) {
    fun interpret(id: String): CapriPreferenceSubmission? {
        val submission = inbox.all().firstOrNull { it.id == id } ?: return null
        require(
            submission.stage == CapriPreferenceStage.RECEIVED ||
                submission.stage == CapriPreferenceStage.NEEDS_CLARIFICATION
        ) { "Only new or clarification-pending submissions can be interpreted." }

        val result = interpreter.interpret(submission.originalText)
        val reviewed = when (result) {
            is CapriPreferenceInterpretation.Understood ->
                submission.markUnderstood(result.domain, result.interpretation)
            is CapriPreferenceInterpretation.NeedsClarification ->
                submission.requestClarification(result.reason)
            is CapriPreferenceInterpretation.UnableToInterpret ->
                submission.requestClarification(result.reason)
        }
        check(inbox.update(reviewed)) { "The preference submission changed during review." }
        return reviewed
    }
}
