package org.rustygnome.pickelhaube.platform

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

/** The app's own AES-GCM (for iOS) gives what the JDK's gives. */
class AesGcmTest {

    private fun gcm(key: ByteArray) = AesGcm { block ->
        Cipher.getInstance("AES/ECB/NoPadding").apply { init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES")) }.doFinal(block)
    }

    @Test
    fun `encrypts as the JDK does, for all lengths`() {
        val random = Random(42)
        for (length in listOf(0, 1, 15, 16, 17, 31, 32, 33, 100, 1000)) {
            val key = random.nextBytes(32)
            val iv = random.nextBytes(12)
            val aad = random.nextBytes(length % 37)
            val plain = random.nextBytes(length)
            val expected = aesGcmEncrypt(key, iv, aad, plain)
            assertArrayEquals("length $length", expected, gcm(key).encrypt(iv, aad, plain))
            assertArrayEquals("length $length", plain, gcm(key).decrypt(iv, aad, expected))
        }
    }

    @Test
    fun `refuses data changed or decrypted with another key`() {
        val key = ByteArray(32) { it.toByte() }
        val iv = ByteArray(12)
        val data = gcm(key).encrypt(iv, "pickelhaube-settings".encodeToByteArray(), "secret".encodeToByteArray())
        assertThrows(AuthenticationTagException::class.java) { gcm(ByteArray(32)).decrypt(iv, "pickelhaube-settings".encodeToByteArray(), data) }
        data[0] = (data[0] + 1).toByte()
        assertThrows(AuthenticationTagException::class.java) { gcm(key).decrypt(iv, "pickelhaube-settings".encodeToByteArray(), data) }
        assertThrows(AuthenticationTagException::class.java) { aesGcmDecrypt(key, iv, ByteArray(0), data) }
    }
}
