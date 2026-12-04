package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriConversationPresencePolicyTest {
    private val policy = CapriConversationPresencePolicy()

    private fun event(text: String = "hello", local: Boolean = true, score: Double = 0.9,
        activity: CapriUserActivity = CapriUserActivity.UNKNOWN) =
        CapriSpeechContext(text, local, score, activity, 1000L)

    @Test fun noWakeWordModeCanAcceptDirectedSpeech() {
        assertEquals(CapriConversationDecision.ACCEPT_AS_DIRECTED,
            policy.evaluateSpeech(CapriInteractionMode.AMBIENT_NO_WAKE_WORD, event()))
    }

    @Test fun ambientModeRequiresLocalRecognition() {
        assertEquals(CapriConversationDecision.BLOCKED_BY_PRIVACY_MODE,
            policy.evaluateSpeech(CapriInteractionMode.AMBIENT_NO_WAKE_WORD, event(local = false)))
    }

    @Test fun ambiguousSpeechIsHeldForContext() {
        assertEquals(CapriConversationDecision.HOLD_FOR_MORE_CONTEXT,
            policy.evaluateSpeech(CapriInteractionMode.AMBIENT_NO_WAKE_WORD, event(score = 0.6)))
    }

    @Test fun wakePhraseModeStillRequiresCapri() {
        assertEquals(CapriConversationDecision.IGNORE,
            policy.evaluateSpeech(CapriInteractionMode.WAKE_PHRASE, event()))
        assertEquals(CapriConversationDecision.ACCEPT_AS_DIRECTED,
            policy.evaluateSpeech(CapriInteractionMode.WAKE_PHRASE, event("Capri, hello")))
    }

    @Test fun pauseBlocksSpeech() {
        assertEquals(CapriConversationDecision.BLOCKED_BY_PRIVACY_MODE,
            policy.evaluateSpeech(CapriInteractionMode.PAUSED, event()))
    }

    @Test fun initiativeHonorsOptInQuietHoursAndCooldown() {
        val now = 2_000_000L
        fun context(opted: Boolean = true, quiet: Boolean = false, last: Long? = null,
            activity: CapriUserActivity = CapriUserActivity.UNKNOWN) =
            CapriInitiativeContext(opted, true, activity, quiet, last, now)
        assertFalse(policy.mayInitiate(context()))
        assertTrue(policy.mayInitiate(context(activity = CapriUserActivity.SPEAKING_TO_CAPRI)))
        assertFalse(policy.mayInitiate(context(opted = false)))
        assertFalse(policy.mayInitiate(context(quiet = true)))
        assertFalse(policy.mayInitiate(context(last = now - 1_000L)))
    }

    @Test fun defaultInitiativeCooldownIsThirtyMinutes() {
        val now = 5_000_000L
        val context = CapriInitiativeContext(
            optedIn = true, appPresenceActive = true, userActivity = CapriUserActivity.SPEAKING_TO_CAPRI,
            quietHours = false, lastInitiativeAtEpochMillis = now - 30 * 60 * 1000L,
            nowEpochMillis = now
        )
        assertTrue(policy.mayInitiate(context))
        assertFalse(policy.mayInitiate(context.copy(userActivity = CapriUserActivity.UNKNOWN)))
        assertFalse(policy.mayInitiate(context.copy(lastInitiativeAtEpochMillis = now - 30 * 60 * 1000L + 1)))
    }

    @Test fun directedPresenceExpiresAfterThreeMinutes() {
        val now = 10_000_000L
        assertTrue(CapriConversationPresencePolicy.isDirectedPresenceFresh(now, now))
        assertTrue(CapriConversationPresencePolicy.isDirectedPresenceFresh(
            now - CapriConversationPresencePolicy.DIRECTED_PRESENCE_TTL_MILLIS, now))
        assertFalse(CapriConversationPresencePolicy.isDirectedPresenceFresh(
            now - CapriConversationPresencePolicy.DIRECTED_PRESENCE_TTL_MILLIS - 1L, now))
        assertFalse(CapriConversationPresencePolicy.isDirectedPresenceFresh(now + 1L, now))
        assertFalse(CapriConversationPresencePolicy.isDirectedPresenceFresh(0L, now))
        assertFalse(CapriConversationPresencePolicy.isDirectedPresenceFresh(now, now, -1L))
    }

    @Test fun initiativeWaitsWhenUserIsBusy() {
        val context = CapriInitiativeContext(true, true, CapriUserActivity.BUSY, false, null, 2_000_000L)
        assertFalse(policy.mayInitiate(context))
    }
}
