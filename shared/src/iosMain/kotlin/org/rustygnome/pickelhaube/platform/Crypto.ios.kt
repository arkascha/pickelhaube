@file:OptIn(ExperimentalForeignApi::class)

package org.rustygnome.pickelhaube.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.CoreCrypto.CCCrypt
import platform.CoreCrypto.CCKeyDerivationPBKDF
import platform.CoreCrypto.kCCAlgorithmAES
import platform.CoreCrypto.kCCEncrypt
import platform.CoreCrypto.kCCOptionECBMode
import platform.CoreCrypto.kCCPBKDF2
import platform.CoreCrypto.kCCPRFHmacAlgSHA256
import platform.CoreCrypto.kCCSuccess
import platform.Foundation.NSLog
import platform.posix.size_tVar

actual fun pbkdf2HmacSha256(password: CharArray, salt: ByteArray, iterations: Int, keyBytes: Int): ByteArray {
    val pass = password.concatToString().encodeToByteArray()
    val key = ByteArray(keyBytes)
    val status = pass.usePinned { p ->
        salt.usePinned { s ->
            key.usePinned { k ->
                CCKeyDerivationPBKDF(
                    kCCPBKDF2, p.addressOfOrNull(pass), pass.size.convert(),
                    s.addressOf(0).reinterpretUBytes(), salt.size.convert(),
                    kCCPRFHmacAlgSHA256, iterations.convert(),
                    k.addressOf(0).reinterpretUBytes(), keyBytes.convert(),
                )
            }
        }
    }
    pass.fill(0)
    check(status == kCCSuccess) { "PBKDF2 failed: $status" }
    return key
}

private fun kotlinx.cinterop.Pinned<ByteArray>.addressOfOrNull(array: ByteArray) =
    if (array.isEmpty()) null else addressOf(0)

private fun kotlinx.cinterop.CPointer<kotlinx.cinterop.ByteVar>.reinterpretUBytes() =
    reinterpret<kotlinx.cinterop.UByteVar>()

/** AES of one block with [key] (CommonCrypto, ECB): the building block of [AesGcm]. */
internal fun aesEncryptBlock(key: ByteArray, block: ByteArray): ByteArray = memScoped {
    val out = ByteArray(16)
    val moved = alloc<size_tVar>()
    val status = key.usePinned { k ->
        block.usePinned { b ->
            out.usePinned { o ->
                CCCrypt(
                    kCCEncrypt, kCCAlgorithmAES, kCCOptionECBMode,
                    k.addressOf(0), key.size.convert(), null,
                    b.addressOf(0), 16u, o.addressOf(0), 16u, moved.ptr,
                )
            }
        }
    }
    check(status == kCCSuccess && moved.value.toInt() == 16) { "AES failed: $status" }
    out
}

actual fun aesGcmEncrypt(key: ByteArray, iv: ByteArray, aad: ByteArray, plain: ByteArray): ByteArray =
    AesGcm { aesEncryptBlock(key, it) }.encrypt(iv, aad, plain)

actual fun aesGcmDecrypt(key: ByteArray, iv: ByteArray, aad: ByteArray, data: ByteArray): ByteArray =
    AesGcm { aesEncryptBlock(key, it) }.decrypt(iv, aad, data)

actual fun logWarning(tag: String, message: String, error: Throwable?) {
    NSLog("%@", "W/$tag: $message${error?.let { " – $it" }.orEmpty()}")
}
