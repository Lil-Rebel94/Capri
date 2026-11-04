package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriMoodLevelTest {
    @Test
    fun everyIntensityHasStableBarAndLabel() {
        assertEquals(1, CapriMoodLevel.WORK_FOCUS.bars)
        assertEquals(2, CapriMoodLevel.WARM.bars)
        assertEquals(3, CapriMoodLevel.PLAYFUL.bars)
        assertEquals(4, CapriMoodLevel.FLIRTY.bars)
        assertEquals(5, CapriMoodLevel.SPICY.bars)
        assertEquals("Work focus", CapriMoodLevel.WORK_FOCUS.label)
        assertEquals("Spicy", CapriMoodLevel.SPICY.label)
    }

    @Test
    fun barValuesAreClampedToSupportedRange() {
        assertEquals(CapriMoodLevel.WORK_FOCUS, CapriMoodLevel.fromBars(0))
        assertEquals(CapriMoodLevel.WORK_FOCUS, CapriMoodLevel.fromBars(1))
        assertEquals(CapriMoodLevel.PLAYFUL, CapriMoodLevel.fromBars(3))
        assertEquals(CapriMoodLevel.SPICY, CapriMoodLevel.fromBars(5))
        assertEquals(CapriMoodLevel.SPICY, CapriMoodLevel.fromBars(9))
    }

    @Test
    fun onlyExplicitSpicyLevelAllowsInitiatingSuggestiveBanter() {
        CapriMoodLevel.entries.filter { it != CapriMoodLevel.SPICY }.forEach {
            assertFalse(it.mayInitiatePlayfulFlirting)
        }
        assertTrue(CapriMoodLevel.SPICY.mayInitiatePlayfulFlirting)
    }
}
