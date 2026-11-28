@file:OptIn(ExperimentalForeignApi::class)

package org.rustygnome.pickelhaube.data

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import org.rustygnome.pickelhaube.platform.Base64
import org.rustygnome.pickelhaube.platform.secureRandomBytes
import org.rustygnome.pickelhaube.platform.toByteArray
import org.rustygnome.pickelhaube.platform.toNSData
import platform.CoreCrypto.CCCrypt
import platform.CoreCrypto.CCHmac
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.CoreCrypto.kCCAlgorithmAES
import platform.CoreCrypto.kCCDecrypt
import platform.CoreCrypto.kCCEncrypt
import platform.CoreCrypto.kCCHmacAlgSHA256
import platform.CoreCrypto.kCCOptionPKCS7Padding
import platform.CoreCrypto.kCCSuccess
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData
import platform.posix.size_tVar

/**
 * On iOS: AES-256-CBC, authenticated with HMAC-SHA256 (encrypt-then-MAC), with a key of 64 random
 * bytes (32 to encrypt, 32 to authenticate) kept in the Keychain, on this device only. Stored as
 * Base64 of IV (16 bytes), cipher text, MAC (32 bytes).
 */
internal actual object SecretCipher {
    private const val SERVICE = "org.rustygnome.pickelhaube"
    private const val ACCOUNT = "settings_key"

    actual fun encrypt(plain: String): String {
        val key = key()
        val iv = secureRandomBytes(16)
        val cipher = aes(kCCEncrypt, key.copyOfRange(0, 32), iv, plain.encodeToByteArray())
        return Base64.encode(iv + cipher + mac(key.copyOfRange(32, 64), iv + cipher))
    }

    actual fun decrypt(encoded: String): String? = runCatching {
        val bytes = Base64.decode(encoded)
        if (bytes.size < 16 + 16 + 32) return null
        val key = key()
        val signed = bytes.copyOfRange(0, bytes.size - 32)
        val expected = mac(key.copyOfRange(32, 64), signed)
        var diff = 0
        for (i in 0 until 32) diff = diff or (expected[i].toInt() xor bytes[signed.size + i].toInt())
        if (diff != 0) return null
        aes(kCCDecrypt, key.copyOfRange(0, 32), signed.copyOfRange(0, 16), signed.copyOfRange(16, signed.size)).decodeToString()
    }.getOrNull()

    private fun aes(operation: UInt, key: ByteArray, iv: ByteArray, input: ByteArray): ByteArray = memScoped {
        val out = ByteArray(input.size + 16)
        val moved = alloc<size_tVar>()
        val status = key.usePinned { k ->
            iv.usePinned { v ->
                out.usePinned { o ->
                    (if (input.isEmpty()) ByteArray(1) else input).usePinned { i ->
                        CCCrypt(
                            operation, kCCAlgorithmAES, kCCOptionPKCS7Padding,
                            k.addressOf(0), key.size.convert(), v.addressOf(0),
                            i.addressOf(0), input.size.convert(),
                            o.addressOf(0), out.size.convert(), moved.ptr,
                        )
                    }
                }
            }
        }
        check(status == kCCSuccess) { "AES failed: $status" }
        out.copyOf(moved.value.toInt())
    }

    private fun mac(key: ByteArray, data: ByteArray): ByteArray {
        val out = ByteArray(CC_SHA256_DIGEST_LENGTH)
        key.usePinned { k ->
            (if (data.isEmpty()) ByteArray(1) else data).usePinned { d ->
                out.usePinned { o -> CCHmac(kCCHmacAlgSHA256, k.addressOf(0), key.size.convert(), d.addressOf(0), data.size.convert(), o.addressOf(0)) }
            }
        }
        return out
    }

    /** The key from the Keychain; made (and stored there) the first time. */
    private fun key(): ByteArray {
        stored()?.let { if (it.size == 64) return it }
        val key = secureRandomBytes(64)
        val add = query()
        val data = CFBridgingRetain(key.toNSData())
        CFDictionaryAddValue(add, kSecValueData, data)
        CFDictionaryAddValue(add, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
        val status = SecItemAdd(add, null)
        CFRelease(data)
        CFRelease(add)
        // Another thread may have stored one meanwhile: that one counts.
        if (status != errSecSuccess) return stored() ?: error("Keychain refused the key: $status")
        return key
    }

    private fun stored(): ByteArray? = memScoped {
        val find = query()
        CFDictionaryAddValue(find, kSecReturnData, kCFBooleanTrue)
        CFDictionaryAddValue(find, kSecMatchLimit, kSecMatchLimitOne)
        val result = alloc<CFTypeRefVar>()
        val status = SecItemCopyMatching(find, result.ptr)
        CFRelease(find)
        if (status != errSecSuccess) return@memScoped null
        (CFBridgingRelease(result.value) as? NSData)?.toByteArray()
    }

    private fun query(): CFMutableDictionaryRef {
        val dict = CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)!!
        CFDictionaryAddValue(dict, kSecClass, kSecClassGenericPassword)
        val service = CFBridgingRetain(SERVICE)
        val account = CFBridgingRetain(ACCOUNT)
        CFDictionaryAddValue(dict, kSecAttrService, service)
        CFDictionaryAddValue(dict, kSecAttrAccount, account)
        CFRelease(service)
        CFRelease(account)
        return dict
    }
}
