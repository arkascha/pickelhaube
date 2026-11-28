package org.rustygnome.pickelhaube.tr064

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.rustygnome.pickelhaube.platform.toHex
import org.rustygnome.pickelhaube.platform.toHexUpper

/**
 * Reads an X.509 certificate from its DER encoding, for the platforms without a certificate parser
 * at hand (iOS shows only a summary): the fields of [CertificateInfo], written as Android (the JDK)
 * writes them – names as in RFC 2253, the algorithms by their JCA names.
 */
internal object X509 {

    /** [der] described, its times written with [formatTime], [now] telling whether it expired; null if it is no certificate. */
    fun describe(der: ByteArray, now: Long, formatTime: (Long) -> String): CertificateInfo? = runCatching {
        val cert = Der(der).read().expect(SEQUENCE)
        val parts = cert.children()
        val tbs = parts[0].expect(SEQUENCE).children().toMutableList()
        if (tbs.first().tag == 0xA0) tbs.removeAt(0) // version
        val serial = tbs[0].expect(INTEGER)
        val issuer = tbs[2].expect(SEQUENCE)
        val validity = tbs[3].expect(SEQUENCE).children()
        val subject = tbs[4].expect(SEQUENCE)
        val publicKeyInfo = tbs[5].expect(SEQUENCE)
        val extensions = tbs.drop(6).firstOrNull { it.tag == 0xA3 }?.children()?.firstOrNull()?.children().orEmpty()
        val notBefore = time(validity[0])
        val notAfter = time(validity[1])
        val signatureOid = oid(parts[1].children()[0])
        val (sha256, sha1, b64) = CertificateInfo.encodingFields(der)
        CertificateInfo(
            subject = rfc2253(subject),
            issuer = rfc2253(issuer),
            serialNumber = serial.content.toHexUpper().trimStart('0').ifEmpty { "0" },
            validFrom = formatTime(notBefore),
            validUntil = formatTime(notAfter),
            expired = now > notAfter || now < notBefore,
            selfSigned = subject.encoded.contentEquals(issuer.encoded),
            subjectAltNames = subjectAltNames(extensions),
            signatureAlgorithm = SIGNATURE_ALGORITHMS[signatureOid] ?: signatureOid,
            publicKey = describeKey(publicKeyInfo),
            sha256 = sha256,
            sha1 = sha1,
            pem = CertificateInfo.toPem(b64),
            derBase64 = b64,
        )
    }.getOrNull()

    private const val INTEGER = 0x02
    private const val BIT_STRING = 0x03
    private const val OCTET_STRING = 0x04
    private const val OID = 0x06
    private const val SEQUENCE = 0x30
    private const val SET = 0x31
    private const val UTC_TIME = 0x17
    private const val GENERALIZED_TIME = 0x18

    /** A DER element: its [tag], its [content], and all of it [encoded]. */
    class Element(val tag: Int, val content: ByteArray, val encoded: ByteArray) {
        fun children(): List<Element> = Der(content).let { r -> buildList { while (!r.atEnd) add(r.read()) } }
        fun expect(tag: Int): Element = also { require(this.tag == tag) { "Expected tag $tag, found ${this.tag}" } }
    }

    class Der(private val bytes: ByteArray) {
        private var pos = 0
        val atEnd: Boolean get() = pos >= bytes.size

        fun read(): Element {
            val start = pos
            val tag = byte()
            require(tag and 0x1f != 0x1f) { "High tag numbers are not supported" }
            var length = byte()
            if (length and 0x80 != 0) {
                val count = length and 0x7f
                require(count in 1..4) { "Bad length" }
                length = 0
                repeat(count) { length = (length shl 8) or byte() }
            }
            require(length >= 0 && pos + length <= bytes.size) { "Truncated" }
            val content = bytes.copyOfRange(pos, pos + length)
            pos += length
            return Element(tag, content, bytes.copyOfRange(start, pos))
        }

        private fun byte(): Int {
            require(pos < bytes.size) { "Truncated" }
            return bytes[pos++].toInt() and 0xff
        }
    }

    fun oid(element: Element): String {
        val c = element.expect(OID).content
        val parts = mutableListOf<Long>()
        var value = 0L
        for (b in c) {
            value = (value shl 7) or (b.toLong() and 0x7f)
            if (b.toInt() and 0x80 == 0) {
                parts += value
                value = 0
            }
        }
        val first = parts.first()
        val head = when {
            first < 40 -> listOf(0L, first)
            first < 80 -> listOf(1L, first - 40)
            else -> listOf(2L, first - 80)
        }
        return (head + parts.drop(1)).joinToString(".")
    }

    /** UTCTime (years 1950–2049) or GeneralizedTime, in UTC, as milliseconds since the epoch. */
    private fun time(element: Element): Long {
        val text = element.content.decodeToString().removeSuffix("Z")
        val (year, rest) = when (element.tag) {
            UTC_TIME -> text.substring(0, 2).toInt().let { if (it >= 50) 1900 + it else 2000 + it } to text.substring(2)
            GENERALIZED_TIME -> text.substring(0, 4).toInt() to text.substring(4)
            else -> throw IllegalArgumentException("No time")
        }
        fun field(i: Int) = rest.substring(i, i + 2).toInt()
        val seconds = if (rest.length >= 10) field(8) else 0
        return LocalDateTime(year, field(0), field(2), field(4), field(6), seconds)
            .toInstant(TimeZone.UTC).toEpochMilliseconds()
    }

    /** Short names as the JDK writes them in RFC 2253; others as their OID. */
    private val NAME_KEYWORDS = mapOf(
        "2.5.4.3" to "CN", "2.5.4.6" to "C", "2.5.4.7" to "L", "2.5.4.8" to "ST", "2.5.4.10" to "O",
        "2.5.4.11" to "OU", "2.5.4.9" to "STREET", "0.9.2342.19200300.100.1.25" to "DC",
        "0.9.2342.19200300.100.1.1" to "UID",
    )

    private val STRING_TAGS = setOf(0x0C, 0x12, 0x13, 0x14, 0x16, 0x1A, 0x1C, 0x1E)

    /** A name as in RFC 2253 (as `X500Principal.getName()` gives it): the last RDN first. */
    fun rfc2253(name: Element): String = name.children().reversed().joinToString(",") { rdn ->
        rdn.expect(SET).children().joinToString("+") { attribute ->
            val (type, value) = attribute.expect(SEQUENCE).children()
            val oid = oid(type)
            val keyword = NAME_KEYWORDS[oid]
            if (keyword != null && value.tag in STRING_TAGS) "$keyword=${escape(text(value))}"
            else "${keyword ?: oid}=#${value.encoded.toHex()}"
        }
    }

    private fun text(value: Element): String = when (value.tag) {
        // BMPString: UTF-16BE; UniversalString: UTF-32BE.
        0x1E -> value.content.toList().chunked(2).map { (hi, lo) -> (((hi.toInt() and 0xff) shl 8) or (lo.toInt() and 0xff)).toChar() }
            .joinToString("")
        0x1C -> value.content.toList().chunked(4).joinToString("") { b ->
            val cp = b.fold(0) { acc, x -> (acc shl 8) or (x.toInt() and 0xff) }
            if (cp < 0x10000) cp.toChar().toString() else (cp - 0x10000).let { v ->
                charArrayOf((0xD800 + (v shr 10)).toChar(), (0xDC00 + (v and 0x3FF)).toChar()).concatToString()
            }
        }
        else -> value.content.decodeToString()
    }

    private fun escape(value: String): String = buildString {
        value.forEachIndexed { i, c ->
            // As the JDK does: its special characters everywhere (also '#' and '='), spaces at the ends.
            val special = c in ",=+<>#;\\\"" ||
                (i == 0 && c == ' ') ||
                (i == value.lastIndex && c == ' ')
            if (special) append('\\')
            append(c)
        }
    }

    private const val SUBJECT_ALT_NAME = "2.5.29.17"

    /** The subject's alternative names: DNS names, e-mail addresses, URIs, IP addresses and directory names. */
    private fun subjectAltNames(extensions: List<Element>): List<String> {
        val san = extensions.firstOrNull { oid(it.children()[0]) == SUBJECT_ALT_NAME } ?: return emptyList()
        val value = san.children().last().expect(OCTET_STRING)
        return Der(value.content).read().expect(SEQUENCE).children().mapNotNull { name ->
            when (name.tag) {
                0x81, 0x82, 0x86 -> name.content.decodeToString()
                0x87 -> ipAddress(name.content)
                0xA4 -> rfc2253(Der(name.content).read())
                else -> null
            }
        }
    }

    /** As the JDK writes it: IPv4 dotted, IPv6 as eight hex groups without leading zeros. */
    private fun ipAddress(bytes: ByteArray): String? = when (bytes.size) {
        4 -> bytes.joinToString(".") { (it.toInt() and 0xff).toString() }
        16 -> bytes.toList().chunked(2).joinToString(":") { (hi, lo) ->
            (((hi.toInt() and 0xff) shl 8) or (lo.toInt() and 0xff)).toString(16)
        }
        else -> null
    }

    private val SIGNATURE_ALGORITHMS = mapOf(
        "1.2.840.113549.1.1.4" to "MD5withRSA",
        "1.2.840.113549.1.1.5" to "SHA1withRSA",
        "1.2.840.113549.1.1.11" to "SHA256withRSA",
        "1.2.840.113549.1.1.12" to "SHA384withRSA",
        "1.2.840.113549.1.1.13" to "SHA512withRSA",
        "1.2.840.113549.1.1.10" to "RSASSA-PSS",
        "1.2.840.10045.4.1" to "SHA1withECDSA",
        "1.2.840.10045.4.3.2" to "SHA256withECDSA",
        "1.2.840.10045.4.3.3" to "SHA384withECDSA",
        "1.2.840.10045.4.3.4" to "SHA512withECDSA",
        "1.3.101.112" to "Ed25519",
    )

    private val CURVE_BITS = mapOf(
        "1.2.840.10045.3.1.7" to 256,
        "1.3.132.0.34" to 384,
        "1.3.132.0.35" to 521,
        "1.3.132.0.10" to 256,
    )

    /** "RSA 2048 bit", "EC 256 bit", … */
    private fun describeKey(info: Element): String {
        val (algorithm, key) = info.children()
        val ids = algorithm.children()
        return when (val oid = oid(ids[0])) {
            "1.2.840.113549.1.1.1" -> {
                // The BIT STRING's first byte counts the unused bits; then RSAPublicKey { modulus, exponent }.
                val rsa = Der(key.expect(BIT_STRING).content.copyOfRange(1, key.content.size)).read()
                "RSA ${bitLength(rsa.children()[0].content)} bit"
            }
            "1.2.840.10045.2.1" -> CURVE_BITS[ids.getOrNull(1)?.takeIf { it.tag == OID }?.let(::oid)]
                ?.let { "EC $it bit" } ?: "EC"
            "1.3.101.112" -> "Ed25519"
            else -> oid
        }
    }

    private fun bitLength(magnitude: ByteArray): Int {
        val i = magnitude.indexOfFirst { it.toInt() != 0 }
        if (i < 0) return 0
        val first = magnitude[i].toInt() and 0xff
        return (magnitude.size - i - 1) * 8 + (32 - first.countLeadingZeroBits())
    }
}
