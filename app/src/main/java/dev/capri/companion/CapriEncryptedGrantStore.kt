package dev.capri.companion

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypted-at-rest capability grants. The AES key never leaves Android Keystore.
 * Decryption or integrity failures are surfaced to the caller; they are never
 * interpreted as an empty trusted-device database.
 */
class CapriEncryptedGrantStore(context: Context) : CapriEndpointGrantPersistence {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    @Synchronized
    override fun load(): List<CapriPairedDeviceGrant> {
        val encoded = preferences.getString(KEY_GRANTS, null) ?: return emptyList()
        val packed = Base64.decode(encoded, Base64.NO_WRAP)
        require(packed.size > GCM_IV_LENGTH_BYTES) { "Encrypted grant store is truncated." }
        val iv = packed.copyOfRange(0, GCM_IV_LENGTH_BYTES)
        val ciphertext = packed.copyOfRange(GCM_IV_LENGTH_BYTES, packed.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        val plaintext = cipher.doFinal(ciphertext)
        return decodeGrants(plaintext)
    }

    @Synchronized
    override fun save(grants: List<CapriPairedDeviceGrant>) {
        require(grants.size <= MAX_GRANTS) { "Too many capability grants." }
        val plaintext = encodeGrants(grants)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.iv + cipher.doFinal(plaintext)
        val committed = preferences.edit()
            .putString(KEY_GRANTS, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .commit()
        check(committed) { "Could not commit encrypted capability grants." }
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = store.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun encodeGrants(grants: List<CapriPairedDeviceGrant>): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { output ->
            output.writeInt(FORMAT_VERSION)
            output.writeInt(grants.size)
            grants.sortedBy { it.grantId }.forEach { grant ->
                output.writeUTF(grant.grantId)
                output.writeUTF(grant.peerId)
                output.writeLong(grant.createdAtEpochMillis)
                output.writeLong(grant.expiresAtEpochMillis)
                val capabilities = grant.capabilities.sorted()
                require(capabilities.size in 1..MAX_CAPABILITIES_PER_GRANT)
                output.writeInt(capabilities.size)
                capabilities.forEach(output::writeUTF)
            }
        }
        return bytes.toByteArray()
    }

    private fun decodeGrants(plaintext: ByteArray): List<CapriPairedDeviceGrant> {
        DataInputStream(ByteArrayInputStream(plaintext)).use { input ->
            require(input.readInt() == FORMAT_VERSION) { "Unsupported grant-store format." }
            val count = input.readInt()
            require(count in 0..MAX_GRANTS) { "Invalid grant count." }
            val grants = ArrayList<CapriPairedDeviceGrant>(count)
            repeat(count) {
                val grantId = input.readUTF()
                val peerId = input.readUTF()
                val createdAt = input.readLong()
                val expiresAt = input.readLong()
                val capabilityCount = input.readInt()
                require(capabilityCount in 1..MAX_CAPABILITIES_PER_GRANT)
                val capabilities = buildSet {
                    repeat(capabilityCount) { add(input.readUTF()) }
                }
                require(grantId.isNotBlank() && peerId.isNotBlank())
                require(capabilities.all { it in CapriEndpointPairingCore.ALLOWED_CAPABILITIES })
                require(expiresAt > createdAt)
                grants += CapriPairedDeviceGrant(grantId, peerId, capabilities, createdAt, expiresAt)
            }
            require(input.available() == 0) { "Unexpected trailing grant-store data." }
            return grants
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "capri.endpoint.grants.aes.v1"
        private const val PREFS_NAME = "capri_endpoint_secure_grants"
        private const val KEY_GRANTS = "encrypted_grants"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH_BYTES = 12
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val FORMAT_VERSION = 1
        private const val MAX_GRANTS = 256
        private const val MAX_CAPABILITIES_PER_GRANT = 32
    }
}
