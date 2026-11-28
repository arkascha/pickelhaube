package org.rustygnome.pickelhaube.platform

/**
 * An http(s) URL in its parts, as the box hands them out (e.g. a phone book download): scheme, host
 * (an IPv6 address without brackets), port and the path and query as written (encoded).
 */
data class HttpUrl(
    val scheme: String,
    val host: String,
    val port: Int,
    val encodedPath: String,
    val encodedQuery: String?,
) {
    /** The same URL with query parameter [name] set to [value] – in place of the ones it had. */
    fun withQueryParameter(name: String, value: String): HttpUrl {
        val kept = encodedQuery?.split('&')?.filter { it.isNotEmpty() && decode(it.substringBefore('=')) != name }.orEmpty()
        return copy(encodedQuery = (kept + "${encode(name)}=${encode(value)}").joinToString("&"))
    }

    override fun toString(): String = buildString {
        append(scheme).append("://")
        append(if (':' in host) "[$host]" else host)
        if (port != defaultPort(scheme)) append(':').append(port)
        append(encodedPath)
        encodedQuery?.let { append('?').append(it) }
    }

    companion object {
        private val URL = Regex("""^(https?)://(\[[^\]]+]|[^/:?#]+)(?::(\d+))?([^?#]*)(?:\?([^#]*))?(?:#.*)?$""", RegexOption.IGNORE_CASE)

        /** [url] in its parts, or null if it is no http(s) URL. */
        fun parse(url: String): HttpUrl? {
            val m = URL.matchEntire(url.trim()) ?: return null
            val scheme = m.groupValues[1].lowercase()
            val port = m.groupValues[3].takeIf { it.isNotEmpty() }?.let { it.toIntOrNull()?.takeIf { p -> p in 1..65535 } ?: return null }
                ?: defaultPort(scheme)
            return HttpUrl(
                scheme = scheme,
                host = m.groupValues[2].removePrefix("[").removeSuffix("]").lowercase(),
                port = port,
                encodedPath = m.groupValues[4].ifEmpty { "/" },
                encodedQuery = m.groups[5]?.value,
            )
        }

        private fun defaultPort(scheme: String) = if (scheme == "https") 443 else 80

        private const val UNRESERVED = "-._~"

        private fun encode(value: String): String = buildString {
            for (b in value.encodeToByteArray()) {
                val c = (b.toInt() and 0xff).toChar()
                if (c.isLetterOrDigit() && c.code < 128 || c in UNRESERVED) append(c)
                else append('%').append(byteArrayOf(b).toHexUpper())
            }
        }

        private fun decode(value: String): String {
            val bytes = ArrayList<Byte>()
            var i = 0
            while (i < value.length) {
                val hex = if (value[i] == '%' && i + 2 < value.length) value.substring(i + 1, i + 3).toIntOrNull(16) else null
                if (hex != null) {
                    bytes += hex.toByte()
                    i += 3
                } else {
                    bytes += (if (value[i] == '+') " " else value[i].toString()).encodeToByteArray().toList()
                    i++
                }
            }
            return bytes.toByteArray().decodeToString()
        }
    }
}
