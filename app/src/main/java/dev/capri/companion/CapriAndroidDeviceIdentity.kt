package dev.capri.companion

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Signature
import java.security.MessageDigest
import java.util.Base64

data class CapriDevicePublicIdentity(
    val peerId: String,
    val keyAlias: String,
    val publicKeyBase64: String,
    val fingerprintSha256: String
)

/**
 * Device signing identity backed by Android Keystore.
 * The private key is non-exportable; only the public identity leaves this device.
 */
class CapriAndroidDeviceIdentity(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) {
    fun publicIdentity(): CapriDevicePublicIdentity {
        val publicKey = loadOrCreateKeyPair().public.encoded
        val fingerprint = MessageDigest.getInstance("SHA-256")
            .digest(publicKey)
            .joinToString("") { "%02X".format(it) }
        return CapriDevicePublicIdentity(
            peerId = "sha256:$fingerprint",
            keyAlias = keyAlias,
            publicKeyBase64 = Base64.getEncoder().encodeToString(publicKey),
            fingerprintSha256 = fingerprint
        )
    }

    fun signPairingRequest(
        peerId: String,
        nonce: String,
        requestedCapabilities: Set<String>
    ): ByteArray {
        require(peerId == publicIdentity().peerId) {
            "Pairing proof peer ID must match this device's public-key fingerprint."
        }
        val privateKey = loadOrCreateKeyPair().private
        return Signature.getInstance(CapriPairingProof.SIGNATURE_ALGORITHM).run {
            initSign(privateKey)
            update(CapriEndpointPairingCore.pairingTranscript(peerId, nonce, requestedCapabilities))
            sign()
        }
    }

    fun deleteIdentity(): Boolean {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (!store.containsAlias(keyAlias)) return false
        store.deleteEntry(keyAlias)
        return true
    }

    private fun loadOrCreateKeyPair(): KeyPair {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = store.getKey(keyAlias, null)
        if (existing != null) {
            val certificate = store.getCertificate(keyAlias)
                ?: error("Capri device identity certificate is missing.")
            return KeyPair(certificate.publicKey, existing as java.security.PrivateKey)
        }

        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, ANDROID_KEYSTORE)
        generator.initialize(
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_SIGN
            )
                .setKeySize(2048)
                .setDigests(KeyProperties.DIGEST_SHA256)
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                .setUserAuthenticationRequired(false)
                .build()
        )
        return generator.generateKeyPair()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val DEFAULT_KEY_ALIAS = "capri.endpoint.identity.v1"
    }
}
