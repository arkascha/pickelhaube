package org.rustygnome.pickelhaube.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.CoreCrypto.CC_MD5
import platform.CoreCrypto.CC_MD5_DIGEST_LENGTH
import platform.CoreCrypto.CC_SHA1
import platform.CoreCrypto.CC_SHA1_DIGEST_LENGTH
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterMediumStyle
import platform.Foundation.NSDateFormatterShortStyle
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecSuccess
import platform.Security.kSecRandomDefault
import platform.posix.usleep

@OptIn(ExperimentalForeignApi::class)
private inline fun digest(
    data: ByteArray,
    length: Int,
    function: (kotlinx.cinterop.CPointer<kotlinx.cinterop.ByteVar>?, UInt, kotlinx.cinterop.CPointer<kotlinx.cinterop.UByteVar>?) -> Unit,
): ByteArray {
    val out = UByteArray(length)
    val input = if (data.isEmpty()) ByteArray(1) else data
    input.usePinned { inp ->
        out.usePinned { o -> function(inp.addressOf(0), data.size.convert(), o.addressOf(0)) }
    }
    return out.asByteArray()
}

@OptIn(ExperimentalForeignApi::class)
actual fun md5(data: ByteArray): ByteArray = digest(data, CC_MD5_DIGEST_LENGTH) { d, n, o -> CC_MD5(d, n, o) }

@OptIn(ExperimentalForeignApi::class)
actual fun sha1(data: ByteArray): ByteArray = digest(data, CC_SHA1_DIGEST_LENGTH) { d, n, o -> CC_SHA1(d, n, o) }

@OptIn(ExperimentalForeignApi::class)
actual fun sha256(data: ByteArray): ByteArray = digest(data, CC_SHA256_DIGEST_LENGTH) { d, n, o -> CC_SHA256(d, n, o) }

@OptIn(ExperimentalForeignApi::class)
actual fun secureRandomBytes(size: Int): ByteArray {
    val bytes = ByteArray(size)
    if (size == 0) return bytes
    val status = bytes.usePinned { SecRandomCopyBytes(kSecRandomDefault, size.convert(), it.addressOf(0)) }
    check(status == errSecSuccess) { "No random bytes: $status" }
    return bytes
}

actual fun sleepMillis(millis: Long) {
    var left = millis
    // usleep takes less than a second at a time on some systems.
    while (left > 0) {
        val step = minOf(left, 500L)
        usleep((step * 1000).toUInt())
        left -= step
    }
}

actual fun formatDateTime(epochMillis: Long): String {
    val formatter = NSDateFormatter().apply {
        dateStyle = NSDateFormatterMediumStyle
        timeStyle = NSDateFormatterShortStyle
    }
    return formatter.stringFromDate(NSDate.dateWithTimeIntervalSince1970(epochMillis / 1000.0))
}
