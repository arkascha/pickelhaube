package org.rustygnome.pickelhaube.tr064

import kotlinx.io.IOException
import org.rustygnome.pickelhaube.platform.CertificatePinning
import org.rustygnome.pickelhaube.platform.HttpRequest
import org.rustygnome.pickelhaube.platform.HttpResponse
import org.rustygnome.pickelhaube.platform.HttpTimeouts
import org.rustygnome.pickelhaube.platform.HttpTransport
import org.rustygnome.pickelhaube.platform.HttpUrl
import org.rustygnome.pickelhaube.platform.XmlPullParser
import org.rustygnome.pickelhaube.platform.newHttpTransport
import org.rustygnome.pickelhaube.platform.newXmlPullParser
import org.rustygnome.pickelhaube.platform.Base64

/** Connection parameters for the FRITZ!Box TR-064 interface. */
data class FritzConfig(
    val host: String = "fritz.box",
    val port: Int = HTTP_PORT,
    val username: String = "",
    val password: String = "",
    /** Talk TLS to the box (TR-064 "security port", usually 49443). */
    val useHttps: Boolean = false,
    /** Base64 DER of the certificate the user explicitly trusted, or null. */
    val trustedCertDer: String? = null,
) {
    val baseUrl: String get() = "${if (useHttps) "https" else "http"}://$host:$port"

    companion object {
        const val HTTP_PORT = 49000
        const val HTTPS_PORT = 49443
    }
}

/** The box rejected the credentials (HTTP 401 after the digest challenge was answered). */
class AuthenticationException : IOException("Authentication failed – check user name and password")

/** The box answered with an unexpected HTTP status and no SOAP fault (e.g. 503 while it blocks logins). */
class HttpStatusException(val code: Int) : IOException("Unexpected HTTP status $code from the router")

/** A SOAP fault returned by the box, e.g. 401 "Invalid Action" or 713 "SpecifiedArrayIndexInvalid". */
class Tr064Exception(
    val errorCode: Int?,
    val errorDescription: String?,
    message: String,
) : IOException(message) {
    /** 866: the action is protected and must be confirmed on the box itself (two-factor). */
    val secondFactorRequired: Boolean get() = errorCode == SECOND_FACTOR_REQUIRED

    companion object {
        /** The user is logged in but lacks the right for the action. */
        const val NOT_AUTHORIZED = 606
        const val SECOND_FACTOR_REQUIRED = 866
        const val SECOND_FACTOR_BLOCKED = 867
        const val SECOND_FACTOR_BUSY = 868
    }
}

/**
 * A request to the box that failed, attached to its exception (as a suppressed one, so the
 * exception keeps its type): where it went, which [action] of which [service] with which
 * [arguments], and the HTTP [status] of the answer, if one came. For the technical details of an
 * error message – it holds nothing secret: the credentials are no arguments.
 */
class Tr064Call(
    val target: String,
    val service: String,
    val action: String,
    val arguments: Map<String, String>,
    val status: Int?,
) : Throwable("$action at $target")

/**
 * Very small generic TR-064 SOAP client.
 *
 * TR-064 is plain SOAP 1.1 over HTTP(S) with digest authentication.
 * With HTTP (port 49000) credentials still never travel in clear text thanks to
 * digest auth. With HTTPS (port 49443) the box' self-signed certificate is pinned:
 * only the exact certificate the user trusted is accepted (see [CertificatePinning]).
 */
class Tr064Client(
    private val config: FritzConfig,
    /**
     * Token of a confirmed second-factor authentication (see [FritzDialer.startSecondFactor]).
     * When set, it is sent in the SOAP header so the box accepts a protected action (error 866).
     */
    private val authToken: String? = null,
) {

    private val pinnedDer: ByteArray? =
        config.trustedCertDer?.let { runCatching { Base64.decode(it) }.getOrNull() }

    private val http: HttpTransport =
        // The demo box answers in the app itself, in place of the network.
        if (DemoBox.isDemo(config.host)) DemoBox.Transport(config)
        else newHttpTransport(
            HttpTimeouts(connectMillis = 5_000, readMillis = 15_000),
            pinning = if (config.useHttps) CertificatePinning(pinnedDer) else null,
        )

    /** Without credentials a 401 is final: answering it would only count as a failed login. */
    private val digest: DigestAuthenticator? =
        if (config.username.isNotEmpty() || config.password.isNotEmpty()) DigestAuthenticator(config.username, config.password)
        else null

    /** [request], with the box' digest challenge answered (see [DigestAuthenticator.authenticate]). */
    private fun execute(request: HttpRequest): HttpResponse {
        var sent = request
        var response = http.execute(sent)
        var count = 1
        while (response.code == 401 && digest != null) {
            sent = digest.authenticate(sent, response, count) ?: break
            response = http.execute(sent)
            count++
        }
        return response
    }

    /**
     * Invokes [action] of [serviceType] at [controlUrl] and returns the response
     * arguments as a name -> value map (e.g. "NewX_AVM-DE_PhoneName" -> "DECT: Mobilteil 1").
     */
    @Throws(IOException::class)
    fun call(
        serviceType: String,
        controlUrl: String,
        action: String,
        arguments: Map<String, String> = emptyMap(),
    ): Map<String, String> {
        // The HTTP status of the answer, for the details of a failure.
        var status: Int? = null
        try {
            val envelope = buildEnvelope(serviceType, action, arguments, authToken)
            val request = HttpRequest(
                method = "POST",
                url = config.baseUrl + controlUrl,
                headers = listOf("SOAPACTION" to "\"$serviceType#$action\""),
                body = envelope,
            )
            val response = execute(request)
            status = response.code
            val body = response.body
            if (response.code == 401) throw AuthenticationException()
            if (!response.isSuccessful) {
                val fault = parseFault(body)
                if (fault != null) throw fault
                throw HttpStatusException(response.code)
            }
            return parseResponseArguments(body, "${action}Response")
        } catch (e: IOException) {
            // Which request it was: shown with the error on request (see [Tr064Call]).
            e.addSuppressed(Tr064Call(config.baseUrl, serviceType, action, arguments, status))
            throw e
        }
    }

    /**
     * Downloads a file the box handed out via TR-064 (e.g. a phone book URL with a session id).
     * Scheme, host and port are replaced by the configured ones, so the same connection
     * settings – and the pinned certificate for HTTPS – apply as for the SOAP calls.
     */
    @Throws(IOException::class)
    fun download(url: String): String {
        val given = HttpUrl.parse(url) ?: throw IOException("Invalid URL from the router: $url")
        val base = HttpUrl.parse(config.baseUrl) ?: throw IOException("Invalid router address: ${config.baseUrl}")
        val target = given.copy(scheme = base.scheme, host = base.host, port = base.port)
        var status: Int? = null
        try {
            val response = execute(HttpRequest("GET", target.toString()))
            status = response.code
            if (response.code == 401) throw AuthenticationException()
            if (!response.isSuccessful) throw HttpStatusException(response.code)
            return response.body
        } catch (e: IOException) {
            // The path only: the query holds the session id.
            e.addSuppressed(Tr064Call(config.baseUrl, "download", "GET", mapOf("path" to target.encodedPath), status))
            throw e
        }
    }

    companion object {
        internal fun buildEnvelope(
            serviceType: String,
            action: String,
            arguments: Map<String, String>,
            authToken: String? = null,
        ): String = buildString {
            append("<?xml version=\"1.0\" encoding=\"utf-8\"?>")
            append("<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" ")
            append("s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">")
            if (authToken != null) {
                // Second-factor token, as described in AVM's X_AVM-DE_Auth documentation.
                append("<s:Header>")
                append("<avm:token xmlns:avm=\"avm.de\" mustUnderstand=\"1\">")
                append(escapeXml(authToken))
                append("</avm:token>")
                append("</s:Header>")
            }
            append("<s:Body>")
            append("<u:").append(action).append(" xmlns:u=\"").append(serviceType).append("\">")
            for ((name, value) in arguments) {
                append('<').append(name).append('>')
                append(escapeXml(value))
                append("</").append(name).append('>')
            }
            append("</u:").append(action).append('>')
            append("</s:Body></s:Envelope>")
        }

        internal fun escapeXml(value: String): String = value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

        /** Collects the direct child elements of the `<u:ActionResponse>` element. */
        internal fun parseResponseArguments(xml: String, responseElement: String): Map<String, String> {
            val parser = newParser(xml)
            val result = LinkedHashMap<String, String>()
            var inResponse = false
            var depthOfResponse = -1
            var currentName: String? = null
            val text = StringBuilder()

            while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                when (parser.eventType) {
                    XmlPullParser.START_TAG -> {
                        if (!inResponse && parser.name == responseElement) {
                            inResponse = true
                            depthOfResponse = parser.depth
                        } else if (inResponse && parser.depth == depthOfResponse + 1) {
                            currentName = parser.name
                            text.setLength(0)
                        }
                    }
                    XmlPullParser.TEXT -> if (currentName != null) text.append(parser.text)
                    XmlPullParser.END_TAG -> {
                        if (inResponse && parser.depth == depthOfResponse + 1 && currentName != null) {
                            result[currentName] = text.toString().trim()
                            currentName = null
                        } else if (inResponse && parser.depth == depthOfResponse) {
                            inResponse = false
                        }
                    }
                }
                parser.next()
            }
            return result
        }

        /** Extracts `<UPnPError><errorCode/><errorDescription/></UPnPError>` from a SOAP fault. */
        internal fun parseFault(xml: String): Tr064Exception? {
            if (!xml.contains("UPnPError")) return null
            val parser = newParser(xml)
            var code: String? = null
            var description: String? = null
            var current: String? = null
            while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                when (parser.eventType) {
                    XmlPullParser.START_TAG -> current = parser.name
                    XmlPullParser.TEXT -> when (current) {
                        "errorCode" -> code = parser.text.trim()
                        "errorDescription" -> description = parser.text.trim()
                    }
                    XmlPullParser.END_TAG -> current = null
                }
                parser.next()
            }
            val numeric = code?.toIntOrNull()
            return Tr064Exception(
                numeric,
                description,
                "FRITZ!Box error ${code ?: "?"}: ${description ?: "unknown"}",
            )
        }

        private fun newParser(xml: String): XmlPullParser = newXmlPullParser(xml, namespaceAware = true)
    }
}
