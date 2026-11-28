package org.rustygnome.pickelhaube.platform

import kotlin.time.Clock
import kotlin.io.encoding.Base64 as KotlinBase64

/** MD5 of [data] (for HTTP digest authentication only, which prescribes it). */
expect fun md5(data: ByteArray): ByteArray

expect fun sha1(data: ByteArray): ByteArray

expect fun sha256(data: ByteArray): ByteArray

/** [size] bytes from the system's cryptographically secure random source. */
expect fun secureRandomBytes(size: Int): ByteArray

/** Blocks the calling thread for [millis] (never on the main thread). */
expect fun sleepMillis(millis: Long)

/** Now, in milliseconds since the epoch. */
fun currentTimeMillis(): Long = Clock.System.now().toEpochMilliseconds()

private const val HEX = "0123456789abcdef"

/** Lower case hex digits, two per byte. */
fun ByteArray.toHex(): String = buildString(size * 2) {
    for (b in this@toHex) {
        val v = b.toInt() and 0xff
        append(HEX[v shr 4]).append(HEX[v and 0x0f])
    }
}

/** Upper case hex digits, two per byte, with [separator] between the bytes ("AB:CD:…"). */
fun ByteArray.toHexUpper(separator: String = ""): String =
    joinToString(separator) { b -> (b.toInt() and 0xff).let { "${HEX[it shr 4]}${HEX[it and 0x0f]}" }.uppercase() }

/** [epochMillis] as a date (medium length) and time (short) in the user's language and time zone. */
expect fun formatDateTime(epochMillis: Long): String

/** Base64 as java.util.Base64's basic encoder writes it, and its decoder reads it (padding optional). */
val Base64: KotlinBase64 = KotlinBase64.Default.withPadding(KotlinBase64.PaddingOption.PRESENT_OPTIONAL)

private val processStart = kotlin.time.TimeSource.Monotonic.markNow()

/**
 * Milliseconds on a clock that only moves forward (not the wall clock), for durations within the app's
 * run. As Android's elapsedRealtime (time since boot) it is never small: a "last time" of 0 lies far
 * enough back for any "not again within so long".
 */
fun monotonicMillis(): Long = MONOTONIC_START + processStart.elapsedNow().inWholeMilliseconds

private const val MONOTONIC_START = 24 * 60 * 60 * 1000L
