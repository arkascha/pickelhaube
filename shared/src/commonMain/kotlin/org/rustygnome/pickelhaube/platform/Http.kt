package org.rustygnome.pickelhaube.platform

import kotlinx.io.IOException

/** A request to the box: [body] (for POST) is sent as `text/xml; charset=utf-8`. */
class HttpRequest(
    val method: String,
    val url: String,
    val headers: List<Pair<String, String>> = emptyList(),
    val body: String? = null,
) {
    fun header(name: String): String? = headers.lastOrNull { it.first.equals(name, ignoreCase = true) }?.second

    /** The same request with header [name] set to [value] (replacing it, if it was there). */
    fun withHeader(name: String, value: String) =
        HttpRequest(method, url, headers.filterNot { it.first.equals(name, ignoreCase = true) } + (name to value), body)
}

class HttpResponse(val code: Int, val headers: List<Pair<String, String>>, val body: String) {
    val isSuccessful: Boolean get() = code in 200..299

    fun headers(name: String): List<String> = headers.filter { it.first.equals(name, ignoreCase = true) }.map { it.second }
}

/** How long to wait: for the connection, for each read, and – if set – for the whole call. */
class HttpTimeouts(val connectMillis: Long, val readMillis: Long, val callMillis: Long? = null)

/**
 * Talks HTTP(S) to one box: one request, one response (after redirects) – no authentication (see
 * [org.rustygnome.pickelhaube.tr064.Tr064Client] for the digest). Blocks the calling thread.
 */
interface HttpTransport {
    @Throws(IOException::class)
    fun execute(request: HttpRequest): HttpResponse
}

/**
 * The platform's HTTP client. With [pinning], HTTPS accepts no certificate but the pinned one, and a
 * rejected one ends the request with an
 * [org.rustygnome.pickelhaube.tr064.UntrustedCertificateException]; [pooled]: connections are kept
 * open for the next requests, shared with all transports that are.
 */
expect fun newHttpTransport(timeouts: HttpTimeouts, pinning: CertificatePinning? = null, pooled: Boolean = true): HttpTransport

/**
 * Trust-on-first-use for the box' self-signed certificate: only the certificate [pinnedDer] (DER),
 * that the user explicitly trusted, is accepted; none if it is null.
 */
class CertificatePinning(val pinnedDer: ByteArray?)

/** What kept a connection from working, for the error message. */
enum class NetworkFailure { UNKNOWN_HOST, UNREACHABLE, TIMEOUT, TLS }

/** A connection that failed for [kind] (on platforms whose own exceptions do not tell). */
class NetworkException(val kind: NetworkFailure, message: String) : IOException(message)

/** Why [e] kept the connection from working, if it is a network failure. */
fun networkFailureOf(e: Throwable): NetworkFailure? = (e as? NetworkException)?.kind ?: platformNetworkFailure(e)

internal expect fun platformNetworkFailure(e: Throwable): NetworkFailure?
