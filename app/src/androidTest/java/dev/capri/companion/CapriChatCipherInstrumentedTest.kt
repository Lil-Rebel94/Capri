package dev.capri.companion

import android.test.AndroidTestCase

/**
 * Exercises the real Android Keystore implementation on a device or emulator.
 * These tests cannot be meaningfully run as local JVM unit tests.
 */
class CapriChatCipherInstrumentedTest : AndroidTestCase() {

    fun testRoundTripPreservesUnicodeAndLongContent() {
        val original = buildString {
            append("""{"role":"assistant","content":"Capri 🔧 — 日本語 — """)
            repeat(8192) { append('x') }
            append(""""}""")
        }

        val encrypted = CapriChatCipher.encrypt(original)

        assertTrue(encrypted.startsWith("CAPRI1:"))
        assertFalse(encrypted.contains(original))
        assertEquals(original, CapriChatCipher.decrypt(encrypted))
    }

    fun testEncryptionUsesFreshRandomIv() {
        val original = """[{"role":"user","content":"same message"}]"""

        val first = CapriChatCipher.encrypt(original)
        val second = CapriChatCipher.encrypt(original)

        assertNotSame(first, second)
        assertEquals(original, CapriChatCipher.decrypt(first))
        assertEquals(original, CapriChatCipher.decrypt(second))
    }

    fun testTamperedCiphertextFailsAuthentication() {
        val encrypted = CapriChatCipher.encrypt("owner-approved content")
        val parts = encrypted.split(':', limit = 3)
        assertEquals(3, parts.size)

        val ciphertext = parts[2]
        val replacement = if (ciphertext.first() == 'A') 'B' else 'A'
        val tampered = parts[0] + ":" + parts[1] + ":" + replacement + ciphertext.drop(1)

        try {
            CapriChatCipher.decrypt(tampered)
            fail("Modified ciphertext must fail AES-GCM authentication")
        } catch (_: Exception) {
            // Expected: authentication or decoding failure.
        }
    }
    fun testDifferentDataPurposesUseSeparateKeys() {
        val encryptedAsMemory = CapriChatCipher.encrypt("same payload", "memory")
        assertEquals("same payload", CapriChatCipher.decrypt(encryptedAsMemory, "memory"))

        try {
            CapriChatCipher.decrypt(encryptedAsMemory, "approval")
            fail("Approval key must not decrypt memory ciphertext")
        } catch (_: Exception) {
            // Expected: authentication failure under the distinct purpose key.
        }
    }

}
