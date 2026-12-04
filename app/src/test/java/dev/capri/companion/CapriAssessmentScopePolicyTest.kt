package dev.capri.companion

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriAssessmentScopePolicyTest {
    private val scope = CapriAssessmentScope(
        id = "owner-scope-01",
        hosts = setOf("192.168.1.50", "device.local"),
        ports = setOf(80, 443, 8080),
        allowedTests = setOf(
            CapriAssessmentTestClass.PASSIVE_DISCOVERY,
            CapriAssessmentTestClass.ACTIVE_SERVICE_CHECK,
            CapriAssessmentTestClass.NETWORK_BOUNDARY_PROBE,
            CapriAssessmentTestClass.AUTHORIZED_EXPLOIT_VALIDATION
        ),
        startsAtEpochMillis = 100,
        expiresAtEpochMillis = 1_000,
        explicitlyAuthorizedForAdversarialTesting = true
    )

    @Test fun permitsExactInScopeServiceCheck() {
        assertTrue(CapriAssessmentScopePolicy.authorize(
            scope, "192.168.1.50", 443,
            CapriAssessmentTestClass.ACTIVE_SERVICE_CHECK, 500
        ).allowed)
    }

    @Test fun rejectsHostPortAndTimeOutsideScope() {
        assertFalse(CapriAssessmentScopePolicy.authorize(
            scope, "192.168.1.51", 443,
            CapriAssessmentTestClass.ACTIVE_SERVICE_CHECK, 500
        ).allowed)
        assertFalse(CapriAssessmentScopePolicy.authorize(
            scope, "192.168.1.50", 22,
            CapriAssessmentTestClass.ACTIVE_SERVICE_CHECK, 500
        ).allowed)
        assertFalse(CapriAssessmentScopePolicy.authorize(
            scope, "192.168.1.50", 443,
            CapriAssessmentTestClass.ACTIVE_SERVICE_CHECK, 1_000
        ).allowed)
    }

    @Test fun exploitValidationNeedsExplicitAuthorizationAndPerRunConfirmation() {
        assertFalse(CapriAssessmentScopePolicy.authorize(
            scope, "device.local", 8080,
            CapriAssessmentTestClass.AUTHORIZED_EXPLOIT_VALIDATION, 500
        ).allowed)
        assertTrue(CapriAssessmentScopePolicy.authorize(
            scope, "device.local", 8080,
            CapriAssessmentTestClass.AUTHORIZED_EXPLOIT_VALIDATION, 500,
            explicitRunConfirmation = true
        ).allowed)
        assertFalse(CapriAssessmentScopePolicy.authorize(
            scope.copy(explicitlyAuthorizedForAdversarialTesting = false), "device.local", 8080,
            CapriAssessmentTestClass.AUTHORIZED_EXPLOIT_VALIDATION, 500,
            explicitRunConfirmation = true
        ).allowed)
    }

    @Test fun boundaryProbeNeedsExplicitAuthorizationAndPerRunConfirmation() {
        assertFalse(CapriAssessmentScopePolicy.authorize(
            scope, "192.168.1.50", 443,
            CapriAssessmentTestClass.NETWORK_BOUNDARY_PROBE, 500
        ).allowed)
        assertTrue(CapriAssessmentScopePolicy.authorize(
            scope, "192.168.1.50", 443,
            CapriAssessmentTestClass.NETWORK_BOUNDARY_PROBE, 500,
            explicitRunConfirmation = true
        ).allowed)
        assertFalse(CapriAssessmentScopePolicy.authorize(
            scope.copy(explicitlyAuthorizedForAdversarialTesting = false), "192.168.1.50", 443,
            CapriAssessmentTestClass.NETWORK_BOUNDARY_PROBE, 500,
            explicitRunConfirmation = true
        ).allowed)
    }

    @Test fun rejectsWildcardCidrAndMalformedHosts() {
        assertTrue(CapriAssessmentScopePolicy.validate(scope.copy(hosts = setOf("*"))).isNotEmpty())
        assertTrue(CapriAssessmentScopePolicy.validate(scope.copy(hosts = setOf("192.168.1.0/24"))).isNotEmpty())
        assertTrue(CapriAssessmentScopePolicy.validate(scope.copy(hosts = setOf("999.1.1.1"))).isNotEmpty())
    }
}
