package org.rustygnome.pickelhaube.platform

import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.rustygnome.pickelhaube.tr064.CertificateInfo
import org.rustygnome.pickelhaube.tr064.PinningTrustManager
import org.rustygnome.pickelhaube.tr064.UntrustedCertificateException
import org.rustygnome.pickelhaube.tr064.from
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException

private val XML = "text/xml; charset=utf-8".toMediaType()

/**
 * The connections to the boxes, shared by all pooled transports: each client used to keep its own
 * connections open for minutes, and with a client per request the box' HTTPS port ran out of them
 * and stopped answering (seen on a 7530 AX with 15 idle connections from the app). At most
 * [MAX_IDLE_CONNECTIONS] are kept open between requests, each for [KEEP_ALIVE_SECONDS] at most.
 */
private const val MAX_IDLE_CONNECTIONS = 2
private const val KEEP_ALIVE_SECONDS = 20L
private val SHARED_POOL = ConnectionPool(MAX_IDLE_CONNECTIONS, KEEP_ALIVE_SECONDS, TimeUnit.SECONDS)

actual fun newHttpTransport(timeouts: HttpTimeouts, pinning: CertificatePinning?, pooled: Boolean): HttpTransport =
    OkHttpTransport(timeouts, pinning, pooled)

/** OkHttp; with [pinning], see [PinningTrustManager]. */
private class OkHttpTransport(timeouts: HttpTimeouts, private val pinning: CertificatePinning?, pooled: Boolean) : HttpTransport {

    private val trustManager: PinningTrustManager? = pinning?.let { PinningTrustManager(it.pinnedDer) }

    private val http: OkHttpClient = OkHttpClient.Builder()
        .apply { if (pooled) connectionPool(SHARED_POOL) }
        .connectTimeout(timeouts.connectMillis, TimeUnit.MILLISECONDS)
        .readTimeout(timeouts.readMillis, TimeUnit.MILLISECONDS)
        .apply { timeouts.callMillis?.let { callTimeout(it, TimeUnit.MILLISECONDS) } }
        .apply {
            trustManager?.let { tm ->
                val ssl = SSLContext.getInstance("TLS").apply { init(null, arrayOf(tm), null) }
                sslSocketFactory(ssl.socketFactory, tm)
                // The box' certificate rarely matches the name/IP used to reach it. Since only the
                // exact pinned certificate is accepted, a host name check adds no security here.
                hostnameVerifier { _, _ -> true }
            }
        }
        .build()

    override fun execute(request: HttpRequest): HttpResponse {
        val builder = Request.Builder().url(request.url)
        request.headers.forEach { (name, value) -> builder.addHeader(name, value) }
        when (request.method) {
            "GET" -> builder.get()
            else -> builder.method(request.method, request.body.orEmpty().toRequestBody(XML))
        }
        val response = try {
            http.newCall(builder.build()).execute()
        } catch (e: SSLException) {
            val chain = trustManager?.rejectedChain
            if (chain != null) {
                throw UntrustedCertificateException(
                    certificate = CertificateInfo.from(chain.first()),
                    previouslyTrusted = pinning?.pinnedDer != null,
                )
            }
            throw e
        }
        return response.use {
            HttpResponse(it.code, it.headers.map { (name, value) -> name to value }, it.body.string())
        }
    }
}

internal actual fun platformNetworkFailure(e: Throwable): NetworkFailure? = when (e) {
    is java.net.UnknownHostException -> NetworkFailure.UNKNOWN_HOST
    is java.net.ConnectException, is java.net.NoRouteToHostException -> NetworkFailure.UNREACHABLE
    is java.net.SocketTimeoutException -> NetworkFailure.TIMEOUT
    is SSLException -> NetworkFailure.TLS
    else -> null
}
