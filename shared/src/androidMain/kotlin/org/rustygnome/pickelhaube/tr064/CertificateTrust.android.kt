package org.rustygnome.pickelhaube.tr064

import android.annotation.SuppressLint
import java.io.ByteArrayInputStream
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.text.DateFormat
import javax.net.ssl.X509TrustManager

/**
 * Trust-on-first-use pinning for the FRITZ!Box' self-signed certificate.
 *
 * A server certificate is accepted only if it is byte-identical to the one the user
 * explicitly trusted ([pinnedDer]). Anything else is rejected, and the presented chain
 * is remembered in [rejectedChain] so the UI can show it and ask the user.
 *
 * A trust manager of its own on purpose (lint's CustomX509TrustManager): the box' certificate is
 * self-signed, so the system's would reject it; this one is stricter, it trusts nothing but the pin.
 */
@SuppressLint("CustomX509TrustManager")
class PinningTrustManager(private val pinnedDer: ByteArray?) : X509TrustManager {

    @Volatile
    var rejectedChain: List<X509Certificate>? = null
        private set

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        val leaf = chain?.firstOrNull() ?: throw CertificateException("Empty certificate chain")
        if (pinnedDer != null && leaf.encoded.contentEquals(pinnedDer)) return
        rejectedChain = chain.toList()
        throw CertificateException("Certificate not trusted: ${CertificateInfo.from(leaf).sha256}")
    }

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        throw CertificateException("Client certificates are not supported")
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

/** [cert] described, as Android reads it. */
fun CertificateInfo.Companion.from(cert: X509Certificate): CertificateInfo {
    val der = cert.encoded
    val fmt = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    val now = System.currentTimeMillis()
    val (sha256, sha1, b64) = encodingFields(der)
    return CertificateInfo(
        subject = cert.subjectX500Principal.name,
        issuer = cert.issuerX500Principal.name,
        serialNumber = cert.serialNumber.toString(16).uppercase(),
        validFrom = fmt.format(cert.notBefore),
        validUntil = fmt.format(cert.notAfter),
        expired = now > cert.notAfter.time || now < cert.notBefore.time,
        selfSigned = cert.subjectX500Principal == cert.issuerX500Principal,
        subjectAltNames = runCatching {
            cert.subjectAlternativeNames?.mapNotNull { it.getOrNull(1)?.toString() }
        }.getOrNull().orEmpty(),
        signatureAlgorithm = cert.sigAlgName,
        publicKey = describeKey(cert),
        sha256 = sha256,
        sha1 = sha1,
        pem = toPem(b64),
        derBase64 = b64,
    )
}

internal actual fun describeCertificate(der: ByteArray): CertificateInfo? = runCatching {
    val cert = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(der)) as X509Certificate
    CertificateInfo.from(cert)
}.getOrNull()

private fun describeKey(cert: X509Certificate): String {
    val key = cert.publicKey
    val bits = when (key) {
        is java.security.interfaces.RSAPublicKey -> key.modulus.bitLength()
        is java.security.interfaces.ECPublicKey -> key.params.order.bitLength()
        else -> null
    }
    return if (bits != null) "${key.algorithm} $bits bit" else key.algorithm
}
