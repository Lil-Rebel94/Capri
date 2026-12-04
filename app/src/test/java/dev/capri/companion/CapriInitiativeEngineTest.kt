package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class CapriInitiativeEngineTest {
    private val now = 10_000L
    private fun candidate(id: String, topic: String, priority: Double = 0.5, relevance: Double = 0.5) =
        CapriInitiativeCandidate(id, CapriInitiativeKind.OBSERVATION, "Grounded note $id",
            topic, relevance, priority, now - 100, now + 10_000)
    private fun context() = CapriInitiativeContext(true, true, CapriUserActivity.SPEAKING_TO_CAPRI,
        false, null, now, minimumCooldownMillis = 0)

    @Test fun selectsHighestWeightedCandidate() {
        val engine = CapriInitiativeEngine()
        val low = candidate("low", "low-topic", 0.2, 0.2)
        val high = candidate("high", "high-topic", 0.9, 0.9)
        assertSame(high, engine.selectNext(listOf(low, high), context()))
    }

    @Test fun neverSelectsExpiredOrFutureCandidates() {
        val engine = CapriInitiativeEngine()
        val expired = candidate("old", "old").copy(expiresAtEpochMillis = now - 1)
        val future = candidate("future", "future").copy(createdAtEpochMillis = now + 1)
        assertNull(engine.selectNext(listOf(expired, future), context()))
    }

    @Test fun deliveredCandidateAndTopicAreNotRepeated() {
        val engine = CapriInitiativeEngine(duplicateWindowMillis = 1000)
        val first = candidate("one", "same-topic")
        assertSame(first, engine.selectNext(listOf(first), context()))
        assertNull(engine.selectNext(listOf(first, candidate("two", "same-topic")), context()))
    }

    @Test fun optOutPreventsSelection() {
        val engine = CapriInitiativeEngine()
        val optedOut = context().copy(optedIn = false)
        assertNull(engine.selectNext(listOf(candidate("one", "topic")), optedOut))
    }

    @Test fun invalidCandidateIsRejected() {
        val engine = CapriInitiativeEngine()
        val invalid = candidate("bad", "topic").copy(relevance = 4.0)
        assertNull(engine.selectNext(listOf(invalid), context()))
    }
}
