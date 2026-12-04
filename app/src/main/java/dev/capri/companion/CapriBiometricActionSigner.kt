package dev.capri.companion

import android.os.Build
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricPrompt
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.concurrent.ConcurrentHashMap
import java.security.MessageDigest

/**
 * Per-request signing key. The private key never leaves Android Keystore and
 * its use is gated by the system biometric prompt's CryptoObject.
 */
class CapriBiometricActionSigner {
    data class PendingSignature internal constructor(
        val request: CapriOwnerApprovalRequest,
        val alias: String,
        val signature: Signature
    )

    fun prepare(request: CapriOwnerApprovalRequest): PendingSignature {
        val alias = aliasFor(request.requestId)
        delete(alias)
        val generator = KeyPairGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore"
        )
        val builder = KeyGenParameterSpec.Builder(
            alias, KeyProperties.PURPOSE_SIGN
        )
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(
                0, KeyProperties.AUTH_BIOMETRIC_STRONG
            )
        } else {
            // Android 8–10: -1 means authentication is required for every use.
            builder.setUserAuthenticationValidityDurationSeconds(-1)
        }
        generator.initialize(builder.build())
        val keyPair = generator.generateKeyPair()
        val signature = Signature.getInstance("SHA256withECDSA")
        signature.initSign(keyPair.private)
        signature.update(CapriActionDigest.sha256(request))
        return PendingSignature(request, alias, signature)
    }

    fun cryptoObject(pending: PendingSignature): BiometricPrompt.CryptoObject =
        BiometricPrompt.CryptoObject(pending.signature)

    /**
     * Called only from BiometricPrompt's successful CryptoObject callback.
     * Signing consumes the authentication-authorized private-key operation.
     */
    fun finish(pending: PendingSignature, authenticatedSignature: Signature?): Boolean = runCatching {
        require(authenticatedSignature === pending.signature) {
            "The signature returned by the biometric callback must match the pending request."
        }
        val signatureBytes = authenticatedSignature.sign()
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val certificate = keyStore.getCertificate(pending.alias)
            ?: error("Keystore certificate missing")
        CapriBiometricProofVault.issue(
            pending.request,
            signatureBytes,
            certificate.publicKey.encoded
        )
        delete(pending.alias)
    }.isSuccess.also { success ->
        if (!success) delete(pending.alias)
    }

    fun discard(requestId: String) = delete(aliasFor(requestId))

    private fun delete(alias: String) {
        runCatching {
            KeyStore.getInstance("AndroidKeyStore").apply {
                load(null)
                if (containsAlias(alias)) deleteEntry(alias)
            }
        }
    }

    private fun aliasFor(requestId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(requestId.toByteArray(Charsets.UTF_8))
        return "capri.approval.sign.v1." + digest.joinToString("") {
            "%02x".format(it)
        }
    }
}

/**
 * Process-local, expiring, one-use authorization proofs. Nothing in this vault
 * is persisted; process death therefore invalidates every outstanding proof.
 */
object CapriBiometricProofVault {
    private data class Proof(
        val digest: ByteArray,
        val signature: ByteArray,
        val publicKey: ByteArray,
        val issuedAt: Long,
        val expiresAt: Long
    )

    private val proofs = ConcurrentHashMap<String, Proof>()
    private const val TTL_MILLIS = 60_000L

    @Synchronized
    fun issue(
        request: CapriOwnerApprovalRequest,
        signature: ByteArray,
        publicKey: ByteArray,
        issuedAtElapsedRealtimeMillis: Long = SystemClock.elapsedRealtime()
    ) {
        require(signature.isNotEmpty() && publicKey.isNotEmpty())
        require(issuedAtElapsedRealtimeMillis >= 0 && issuedAtElapsedRealtimeMillis <= Long.MAX_VALUE - TTL_MILLIS)
        require(!proofs.containsKey(request.requestId)) {
            "A proof already exists for this request"
        }
        proofs[request.requestId] = Proof(
            CapriActionDigest.sha256(request),
            signature.copyOf(),
            publicKey.copyOf(),
            issuedAtElapsedRealtimeMillis,
            issuedAtElapsedRealtimeMillis + TTL_MILLIS
        )
    }

    /** Removes the proof before verification so every attempt is one-shot. */
    @Synchronized
    fun consume(
        request: CapriOwnerApprovalRequest,
        nowElapsedRealtimeMillis: Long
    ): Boolean {
        val proof = proofs.remove(request.requestId) ?: return false
        if (nowElapsedRealtimeMillis < proof.issuedAt || nowElapsedRealtimeMillis >= proof.expiresAt ||
            !MessageDigest.isEqual(proof.digest, CapriActionDigest.sha256(request))
        ) return false

        return runCatching {
            val publicKey = KeyFactory.getInstance("EC")
                .generatePublic(X509EncodedKeySpec(proof.publicKey))
            val verifier = Signature.getInstance("SHA256withECDSA")
            verifier.initVerify(publicKey)
            verifier.update(CapriActionDigest.sha256(request))
            verifier.verify(proof.signature)
        }.getOrDefault(false)
    }

    @Synchronized
    fun discard(requestId: String) {
        proofs.remove(requestId)
    }
}
