package dev.capri.companion

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriToolCapabilityTest {
    private fun capability(
        status: CapriCapabilityStatus,
        entryPoint: String? = "dev.capri.tools.NetworkProbe.run",
        evidence: String? = "Runtime probe succeeded",
        verifiedAt: Long? = 1_800_000_000_000,
        environment: String? = "Android 12 / test device"
    ) = CapriToolCapability(
        id = "network.probe",
        name = "Network probe",
        version = "1.0",
        implementationEntryPoint = entryPoint,
        supportedInputs = listOf("network range"),
        supportedOutputs = listOf("observed hosts"),
        requiredPermissions = listOf("ACCESS_NETWORK_STATE"),
        dependencies = listOf("Android connectivity service"),
        limitations = listOf("Only reports observable devices"),
        status = status,
        evidenceDescription = evidence,
        verifiedAtEpochMillis = verifiedAt,
        verifiedEnvironment = environment
    )

    @Test
    fun availableCapabilityWithEvidencePassesCatalogueGate() {
        assertTrue(capability(CapriCapabilityStatus.AVAILABLE)
            .mayBeInvokedAfterFreshRuntimeCheck())
    }

    @Test
    fun documentedCapabilityIsNotCallable() {
        assertFalse(capability(CapriCapabilityStatus.DOCUMENTED)
            .mayBeInvokedAfterFreshRuntimeCheck())
    }

    @Test
    fun implementedCapabilityIsNotCallableBeforeAvailabilityVerification() {
        assertFalse(capability(CapriCapabilityStatus.IMPLEMENTED)
            .mayBeInvokedAfterFreshRuntimeCheck())
    }

    @Test
    fun missingImplementationCannotBeMarkedAvailable() {
        val error = runCatching {
            capability(CapriCapabilityStatus.AVAILABLE, entryPoint = null)
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun missingRuntimeEvidenceCannotBeMarkedAvailable() {
        val error = runCatching {
            capability(CapriCapabilityStatus.AVAILABLE, evidence = null)
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun missingEnvironmentCannotBeMarkedAvailable() {
        val error = runCatching {
            capability(CapriCapabilityStatus.AVAILABLE, environment = null)
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun mockCapabilityMustUseTestOnlyEntryPoint() {
        val error = runCatching {
            capability(CapriCapabilityStatus.MOCK_TEST_ONLY)
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun testOnlyMockIsNeverCallable() {
        assertFalse(capability(
            CapriCapabilityStatus.MOCK_TEST_ONLY,
            entryPoint = "test:fake-network-probe"
        ).mayBeInvokedAfterFreshRuntimeCheck())
    }

    @Test
    fun unavailableAndDegradedCapabilitiesAreNotCallable() {
        assertFalse(capability(CapriCapabilityStatus.UNAVAILABLE)
            .mayBeInvokedAfterFreshRuntimeCheck())
        assertFalse(capability(CapriCapabilityStatus.DEGRADED)
            .mayBeInvokedAfterFreshRuntimeCheck())
    }
}
