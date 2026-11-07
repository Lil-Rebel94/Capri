package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriModelResourcePolicyTest {
    private val policy = CapriModelResourcePolicy()
    private val gib = 1024L * 1024L * 1024L

    private fun snapshot(
        available: Long = 3L * gib,
        lowMemory: Boolean = false,
        storageExpansionMb: Int = 8192
    ) = CapriMemorySnapshot(
        totalPhysicalBytes = 8L * gib,
        availableSystemBytes = available,
        appMemoryClassMb = 256,
        lowMemory = lowMemory,
        storageBackedExpansionMb = storageExpansionMb
    )

    private fun footprint(peak: Long = 1L * gib) =
        CapriModelFootprint(peak, 0L, 0L)

    @Test fun storageBackedEightGbDoesNotBecomeEightGbOfPhysicalBudget() {
        val withExpansion = policy.assess(snapshot(available = 1_500L * 1024L * 1024L), footprint())
        val withoutExpansion = policy.assess(
            snapshot(available = 1_500L * 1024L * 1024L, storageExpansionMb = 0),
            footprint()
        )

        assertFalse(withExpansion.allowed)
        assertFalse(withoutExpansion.allowed)
        assertEquals(withoutExpansion.safeBudgetBytes, withExpansion.safeBudgetBytes)
        assertEquals(8192, withExpansion.storageBackedExpansionMbObserved)
    }

    @Test fun selectsLargerContextOnlyWhenLiveMemoryCanCoverIt() {
        val roomy = snapshot(available = 3L * gib)
        val constrained = snapshot(available = 1_600L * 1024L * 1024L)
        assertEquals(3072, policy.selectContextTokens(roomy, 100L * 1024L * 1024L))
        assertEquals(2048, policy.selectContextTokens(constrained, 100L * 1024L * 1024L))
    }

    @Test fun refusesContextWhenPhysicalMemoryIsTooLowEvenWithStorageExpansion() {
        val result = policy.selectContextTokens(
            snapshot(available = 900L * 1024L * 1024L, storageExpansionMb = 8192),
            100L * 1024L * 1024L
        )
        assertEquals(0, result)
    }

    @Test fun admitsOnlyWhenLiveAvailableMemoryCoversPeakAndReserve() {
        val result = policy.assess(snapshot(available = 3L * gib), footprint(1L * gib))
        assertTrue(result.allowed)
        assertEquals(CapriModelLoadBlock.NONE, result.block)
        assertEquals(3L * gib, result.availableSystemBytes)
        assertTrue(result.safeBudgetBytes >= result.estimatedPeakBytes)
    }

    @Test fun blocksWhenAndroidReportsLowMemoryEvenIfArithmeticWouldFit() {
        val result = policy.assess(snapshot(available = 6L * gib, lowMemory = true), footprint())
        assertFalse(result.allowed)
        assertEquals(CapriModelLoadBlock.OS_LOW_MEMORY, result.block)
    }

    @Test fun blocksWhenModelPeakWouldConsumeReservedPhysicalMemory() {
        val result = policy.assess(
            snapshot(available = 1_500L * 1024L * 1024L),
            footprint(900L * 1024L * 1024L)
        )
        assertFalse(result.allowed)
        assertEquals(CapriModelLoadBlock.INSUFFICIENT_AVAILABLE_MEMORY, result.block)
    }

    @Test fun reportsConfiguredAppHeapClassButDoesNotMistakeItForTotalRam() {
        val result = policy.assess(snapshot(), footprint())
        assertTrue(result.allowed)
        assertEquals(256, snapshot().appMemoryClassMb)
        assertEquals(8L * gib, snapshot().totalPhysicalBytes)
    }
}
