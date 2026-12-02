package dev.capri.companion

import android.test.AndroidTestCase

/** Exercises Android Keystore-backed endpoint grant persistence on-device. */
class CapriEncryptedGrantStoreInstrumentedTest : AndroidTestCase() {
    private val preferencesName = "capri_endpoint_secure_grants"
    private val grantsKey = "encrypted_grants"

    override fun setUp() {
        super.setUp()
        context.getSharedPreferences(preferencesName, 0).edit().clear().commit()
    }

    override fun tearDown() {
        context.getSharedPreferences(preferencesName, 0).edit().clear().commit()
        super.tearDown()
    }

    fun testEncryptedGrantsSurviveStoreRecreation() {
        val expected = listOf(
            CapriPairedDeviceGrant(
                grantId = "grant-device-0001",
                peerId = "sha256:0123456789ABCDEF",
                capabilities = setOf(
                    CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO,
                    CapriEndpointPairingCore.CAPABILITY_RUNTIME_STATUS
                ),
                createdAtEpochMillis = 1_000L,
                expiresAtEpochMillis = 86_401_000L
            )
        )
        CapriEncryptedGrantStore(context).save(expected)

        val stored = context.getSharedPreferences(preferencesName, 0)
            .getString(grantsKey, null)
        assertNotNull(stored)
        assertFalse(stored!!.contains("grant-device-0001"))
        assertEquals(expected, CapriEncryptedGrantStore(context).load())
    }

    fun testTamperedGrantCiphertextFailsClosed() {
        CapriEncryptedGrantStore(context).save(
            listOf(
                CapriPairedDeviceGrant(
                    "grant-device-0002",
                    "sha256:ABCDEF0123456789",
                    setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO),
                    1_000L,
                    86_401_000L
                )
            )
        )
        val preferences = context.getSharedPreferences(preferencesName, 0)
        val encoded = preferences.getString(grantsKey, null)!!
        val tampered = if (encoded.first() == 'A') "B" + encoded.drop(1) else "A" + encoded.drop(1)
        preferences.edit().putString(grantsKey, tampered).commit()

        assertFalse(runCatching { CapriEncryptedGrantStore(context).load() }.isSuccess)
    }
}
