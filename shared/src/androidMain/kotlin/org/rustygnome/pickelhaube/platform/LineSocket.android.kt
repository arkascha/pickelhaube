package org.rustygnome.pickelhaube.platform

import java.net.InetSocketAddress
import java.net.Socket

actual fun openLineSocket(host: String, port: Int, timeoutMillis: Int): LineSocket {
    val socket = Socket()
    try {
        socket.connect(InetSocketAddress(host, port), timeoutMillis)
    } catch (e: Exception) {
        runCatching { socket.close() }
        throw e
    }
    val reader = socket.getInputStream().bufferedReader(Charsets.UTF_8)
    return object : LineSocket {
        override fun readLine(): String? = reader.readLine()
        override fun close() {
            runCatching { socket.close() }
        }
    }
}
