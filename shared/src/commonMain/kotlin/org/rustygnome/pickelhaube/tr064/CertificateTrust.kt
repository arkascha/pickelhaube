package org.rustygnome.pickelhaube.tr064

import kotlinx.io.IOException
import org.rustygnome.pickelhaube.platform.sha1
import org.rustygnome.pickelhaube.platform.sha256
import org.rustygnome.pickelhaube.platform.toHexUpper
import org.rustygnome.pickelhaube.platform.Base64

/**
 * Thrown when the box presents a certificate the user has not (yet) trusted.
 * [previouslyTrusted] is true when a *different* certificate had been trusted before,
 * i.e. the certificate changed – which deserves a stronger warning.
 */
class UntrustedCertificateException(
    val certificate: CertificateInfo,
    val previouslyTrusted: Boolean,
) : IOException("The router presented an untrusted certificate")

/** Human readable view of an X.509 certificate, plus its DER encoding for pinning. */
data class CertificateInfo(
    val subject: String,
    val issuer: String,
    val serialNumber: String,
    val validFrom: String,
    val validUntil: String,
    val expired: Boolean,
    val selfSigned: Boolean,
    val subjectAltNames: List<String>,
    val signatureAlgorithm: String,
    val publicKey: String,
    val sha256: String,
    val sha1: String,
    val pem: String,
    val derBase64: String,
) {
    companion object {
        /** The certificate [der] (its DER encoding) described; null if it is none. */
        fun fromDer(der: ByteArray): CertificateInfo? = describeCertificate(der)

        fun fromDerBase64(derBase64: String): CertificateInfo? =
            runCatching { Base64.decode(derBase64) }.getOrNull()?.let(::fromDer)

        /** "AB:CD:…" of [der] with [algorithm] "SHA-256" or "SHA-1". */
        fun fingerprint(der: ByteArray, algorithm: String): String = when (algorithm) {
            "SHA-256" -> sha256(der)
            "SHA-1" -> sha1(der)
            else -> throw IllegalArgumentException("Unknown digest $algorithm")
        }.toHexUpper(":")

        /** The fields that depend on the encoding only. */
        internal fun encodingFields(der: ByteArray): Triple<String, String, String> {
            val b64 = Base64.encode(der)
            return Triple(fingerprint(der, "SHA-256"), fingerprint(der, "SHA-1"), b64)
        }

        internal fun toPem(b64: String): String = buildString {
            append("-----BEGIN CERTIFICATE-----\n")
            b64.chunked(64).forEach { append(it).append('\n') }
            append("-----END CERTIFICATE-----")
        }
    }
}

/** The platform's reading of certificate [der]; null if it is none. */
internal expect fun describeCertificate(der: ByteArray): CertificateInfo?
