package dev.capri.companion

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec

class CapriBiometricProofVaultTest {
    private val request = CapriOwnerApprovalRequest(
        requestId = "proof_test_0001",
        resource = "Test resource",
        operation = CapriOwnerOperation.READ,
        rationale = "Verify proof binding",
        scope = "Read one test value",
        riskSummary = "No external side effects",
        createdAtEpochMillis = 1L
    )

    @After fun clearProof() {
        CapriBiometricProofVault.discard(request.requestId)
    }

    private fun issueProof(forRequest: CapriOwnerApprovalRequest = request, issuedAt: Long = 1_000L) {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"))
        val pair = generator.generateKeyPair()
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(pair.private)
        signer.update(CapriActionDigest.sha256(forRequest))
        CapriBiometricProofVault.issue(
            forRequest,
            signer.sign(),
            pair.public.encoded,
            issuedAt
        )
    }

    @Test fun validSignatureIsAcceptedExactlyOnce() {
        issueProof()
        val now = 1_001L
        assertTrue(CapriBiometricProofVault.consume(request, now))
        assertFalse(CapriBiometricProofVault.consume(request, now))
    }

    @Test fun changedRequestCannotReuseProof() {
        issueProof()
        val changed = request.copy(scope = "Read and modify test value")
        assertFalse(CapriBiometricProofVault.consume(changed, 1_001L))
        assertFalse(CapriBiometricProofVault.consume(request, 1_001L))
    }

    @Test fun invalidSignatureIsRejectedAndConsumed() {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"))
        val pair = generator.generateKeyPair()
        val other = KeyPairGenerator.getInstance("EC").run {
            initialize(ECGenParameterSpec("secp256r1"))
            generateKeyPair()
        }
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(other.private)
        signer.update(CapriActionDigest.sha256(request))
        CapriBiometricProofVault.issue(request, signer.sign(), pair.public.encoded, 1_000L)
        val now = 1_001L
        assertFalse(CapriBiometricProofVault.consume(request, now))
        assertFalse(CapriBiometricProofVault.consume(request, now))
    }

    @Test fun duplicateProofIssueIsRejected() {
        issueProof()
        try {
            issueProof()
            fail("Duplicate proof issue must be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected: a request cannot acquire a second live proof.
        }
    }

    @Test fun timestampBeforeIssuanceIsRejectedAndConsumed() {
        issueProof()
        assertFalse(CapriBiometricProofVault.consume(request, 999L))
        assertFalse(CapriBiometricProofVault.consume(request, 1_001L))
    }

    @Test fun expiredProofIsRejectedAndConsumed() {
        issueProof()
        assertFalse(CapriBiometricProofVault.consume(request, 61_001L))
        assertFalse(CapriBiometricProofVault.consume(request, 1_001L))
    }
}
