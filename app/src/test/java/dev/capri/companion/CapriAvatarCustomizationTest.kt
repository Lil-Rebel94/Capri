package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriAvatarCustomizationTest {
    @Test
    fun defaultsMatchUserRequestedAdultCapriStyle() {
        val customization = CapriAvatarCustomization()
        assertTrue(customization.isAdultVariant)
        assertEquals(CapriAvatarOutfit.BASE, customization.outfit)
        assertEquals(CapriAvatarCoverage.CLOTHED, customization.coverage)
        assertEquals("42G-style", customization.bodyStyle.bustLabel)
        assertEquals(1.0f, customization.bodyStyle.bustEmphasis)
        assertEquals(1.0f, customization.bodyStyle.liftEmphasis)
        assertEquals(1.0f, customization.bodyStyle.hipEmphasis)
        assertEquals(1.0f, customization.bodyStyle.thighEmphasis)
        assertEquals(0.65f, customization.bodyStyle.thighGapEmphasis)
    }

    @Test
    fun maidAndCatOutfitsAreIndependentPresets() {
        assertEquals(CapriAvatarOutfit.MAID, CapriAvatarCustomization(outfit = CapriAvatarOutfit.MAID).outfit)
        assertEquals(CapriAvatarOutfit.CAT, CapriAvatarCustomization(outfit = CapriAvatarOutfit.CAT).outfit)
    }

    @Test
    fun adultVariantCanSelectFutureNudePresentation() {
        val customization = CapriAvatarCustomization(coverage = CapriAvatarCoverage.NUDE)
        assertTrue(customization.isAdultVariant)
        assertEquals(CapriAvatarCoverage.NUDE, customization.coverage)
    }

    @Test(expected = IllegalArgumentException::class)
    fun nonAdultVariantCannotSelectNudePresentation() {
        CapriAvatarCustomization(isAdultVariant = false, coverage = CapriAvatarCoverage.NUDE)
    }

    @Test(expected = IllegalArgumentException::class)
    fun bodyStyleRejectsOutOfRangeProportions() {
        CapriAvatarBodyStyle(bustEmphasis = 2f)
    }
}
