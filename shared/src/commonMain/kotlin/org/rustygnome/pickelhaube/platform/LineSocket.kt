package org.rustygnome.pickelhaube.platform

import kotlinx.io.IOException

/** A plain TCP connection that is read line by line (the box' call monitor). */
interface LineSocket : AutoCloseable {
    /** The next line, without its end; null when the other side closed the connection. Blocks. */
    @Throws(IOException::class)
    fun readLine(): String?

    /** Closes the connection; a [readLine] waiting on it ends. */
    override fun close()
}

/** Connects to [port] at [host], within [timeoutMillis]. */
@Throws(IOException::class)
expect fun openLineSocket(host: String, port: Int, timeoutMillis: Int): LineSocket
