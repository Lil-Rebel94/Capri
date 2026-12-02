package dev.capri.companion

import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

/**
 * Portable verification for the signed pairing transcript.
 * Public keys are X.509 SubjectPublicKeyInfo encoded bytes.
 */
object CapriPairingProof {
    const val SIGNATURE_ALGORITHM = "SHA256withRSA"

    fun verify(
        encodedPublicKey: ByteArray,
        peerId: String,
        nonce: String,
        requestedCapabilities: Set<String>,
        signatureBytes: ByteArray
    ): Boolean = runCatching {
        require(encodedPublicKey.isNotEmpty() && signatureBytes.isNotEmpty())
        val key = KeyFactory.getInstance("RSA")
            .generatePublic(X509EncodedKeySpec(encodedPublicKey))
        Signature.getInstance(SIGNATURE_ALGORITHM).run {
            initVerify(key)
            update(CapriEndpointPairingCore.pairingTranscript(peerId, nonce, requestedCapabilities))
            verify(signatureBytes)
        }
    }.getOrDefault(false)
}
