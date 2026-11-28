package org.rustygnome.pickelhaube.platform

import java.security.MessageDigest
import java.security.SecureRandom

actual fun md5(data: ByteArray): ByteArray = MessageDigest.getInstance("MD5").digest(data)

actual fun sha1(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-1").digest(data)

actual fun sha256(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

private val random = SecureRandom()

actual fun secureRandomBytes(size: Int): ByteArray = ByteArray(size).also(random::nextBytes)

actual fun sleepMillis(millis: Long) = Thread.sleep(millis)

actual fun formatDateTime(epochMillis: Long): String =
    java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
        .format(java.util.Date(epochMillis))
