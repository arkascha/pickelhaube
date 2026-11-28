package org.rustygnome.pickelhaube.tr064

import org.rustygnome.pickelhaube.platform.currentTimeMillis
import org.rustygnome.pickelhaube.platform.formatDateTime

/** iOS tells little more than a summary of a certificate: it is read here (see [X509]). */
internal actual fun describeCertificate(der: ByteArray): CertificateInfo? =
    X509.describe(der, currentTimeMillis(), ::formatDateTime)
