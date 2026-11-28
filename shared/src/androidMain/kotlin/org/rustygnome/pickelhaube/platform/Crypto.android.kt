package org.rustygnome.pickelhaube.platform

import android.util.Log
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

actual fun pbkdf2HmacSha256(password: CharArray, salt: ByteArray, iterations: Int, keyBytes: Int): ByteArray {
    val spec = PBEKeySpec(password, salt, iterations, keyBytes * 8)
    try {
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    } finally {
        spec.clearPassword()
    }
}

private fun gcm(mode: Int, key: ByteArray, iv: ByteArray, aad: ByteArray): Cipher =
    Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        updateAAD(aad)
    }

actual fun aesGcmEncrypt(key: ByteArray, iv: ByteArray, aad: ByteArray, plain: ByteArray): ByteArray =
    gcm(Cipher.ENCRYPT_MODE, key, iv, aad).doFinal(plain)

actual fun aesGcmDecrypt(key: ByteArray, iv: ByteArray, aad: ByteArray, data: ByteArray): ByteArray = try {
    gcm(Cipher.DECRYPT_MODE, key, iv, aad).doFinal(data)
} catch (_: AEADBadTagException) {
    throw AuthenticationTagException()
}

actual fun logWarning(tag: String, message: String, error: Throwable?) {
    // Log is a stub in the unit tests on the JVM.
    runCatching { Log.w(tag, message, error) }
}
