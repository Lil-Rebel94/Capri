package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature

class CapriPairingProofTest {
    @Test fun verifiesSignatureOverCanonicalPairingTranscript() {
        val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val peer = CapriPairingProof.peerIdForPublicKey(pair.public.encoded)
        val nonce = "fresh-random-challenge"
        val capabilities = setOf("device.info.read", "runtime.status.read")
        val transcript = CapriEndpointPairingCore.pairingTranscript(peer, nonce, capabilities)
        val signature = Signature.getInstance(CapriPairingProof.SIGNATURE_ALGORITHM).run {
            initSign(pair.private)
            update(transcript)
            sign()
        }
        assertTrue(CapriPairingProof.verify(pair.public.encoded, peer, nonce, capabilities, signature))
        assertEquals(peer, CapriPairingProof.peerIdForPublicKey(pair.public.encoded))
        assertFalse(CapriPairingProof.verify(pair.public.encoded, peer, nonce, setOf("device.info.read"), signature))
        assertFalse(CapriPairingProof.verify(pair.public.encoded, "other-peer-identity", nonce, capabilities, signature))
    }

    @Test fun rejectsMalformedPublicKeysAndSignatures() {
        assertFalse(CapriPairingProof.verify(byteArrayOf(1), "android-peer-identity-02", "nonce", setOf("device.info.read"), byteArrayOf(2)))
    }
}
