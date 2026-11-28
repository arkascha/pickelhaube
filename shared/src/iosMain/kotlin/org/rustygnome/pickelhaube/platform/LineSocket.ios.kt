@file:OptIn(ExperimentalForeignApi::class)

package org.rustygnome.pickelhaube.platform

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.io.IOException
import platform.posix.AF_UNSPEC
import platform.posix.EINPROGRESS
import platform.posix.EINTR
import platform.posix.F_GETFL
import platform.posix.F_SETFL
import platform.posix.IPPROTO_TCP
import platform.posix.O_NONBLOCK
import platform.posix.POLLOUT
import platform.posix.SHUT_RDWR
import platform.posix.SOCK_STREAM
import platform.posix.SOL_SOCKET
import platform.posix.SO_ERROR
import platform.posix.SO_NOSIGPIPE
import platform.posix.addrinfo
import platform.posix.close
import platform.posix.connect
import platform.posix.errno
import platform.posix.fcntl
import platform.posix.freeaddrinfo
import platform.posix.gai_strerror
import platform.posix.getaddrinfo
import platform.posix.getsockopt
import platform.posix.poll
import platform.posix.pollfd
import platform.posix.read
import platform.posix.setsockopt
import platform.posix.shutdown
import platform.posix.socket
import platform.posix.socklen_tVar
import platform.posix.strerror
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.toKString
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

actual fun openLineSocket(host: String, port: Int, timeoutMillis: Int): LineSocket =
    PosixLineSocket(connectTo(host, port, timeoutMillis))

/** A TCP connection to [host]:[port] (each of its addresses in turn), as a blocking socket. */
private fun connectTo(host: String, port: Int, timeoutMillis: Int): Int = memScoped {
    val hints = alloc<addrinfo>().apply {
        ai_family = AF_UNSPEC
        ai_socktype = SOCK_STREAM
        ai_protocol = IPPROTO_TCP
    }
    val result = alloc<CPointerVar<addrinfo>>()
    val status = getaddrinfo(host, port.toString(), hints.ptr, result.ptr)
    if (status != 0) {
        throw NetworkException(NetworkFailure.UNKNOWN_HOST, "$host: ${gai_strerror(status)?.toKString()}")
    }
    var failure: IOException = IOException("No address for $host")
    try {
        var info = result.value
        while (info != null) {
            val a = info.pointed
            val fd = socket(a.ai_family, a.ai_socktype, a.ai_protocol)
            if (fd >= 0) {
                try {
                    connectWithin(fd, a.ai_addr, a.ai_addrlen, timeoutMillis)
                    return@memScoped fd
                } catch (e: IOException) {
                    close(fd)
                    failure = e
                }
            }
            info = a.ai_next
        }
    } finally {
        freeaddrinfo(result.value)
    }
    throw failure
}

private fun connectWithin(fd: Int, address: CPointer<platform.posix.sockaddr>?, length: UInt, timeoutMillis: Int) = memScoped {
    val one = alloc<IntVar>().apply { value = 1 }
    // A closed connection must not kill the app with SIGPIPE.
    setsockopt(fd, SOL_SOCKET, SO_NOSIGPIPE, one.ptr, sizeOf<IntVar>().convert())
    val flags = fcntl(fd, F_GETFL, 0)
    fcntl(fd, F_SETFL, flags or O_NONBLOCK)
    if (connect(fd, address, length) != 0) {
        if (errno != EINPROGRESS) throw unreachable()
        val poll = alloc<pollfd>().apply {
            this.fd = fd
            events = POLLOUT.toShort()
        }
        val ready = poll(poll.ptr, 1u, timeoutMillis)
        if (ready == 0) throw NetworkException(NetworkFailure.TIMEOUT, "Connection timed out")
        if (ready < 0) throw unreachable()
        val error = alloc<IntVar>()
        val size = alloc<socklen_tVar>().apply { value = sizeOf<IntVar>().convert() }
        getsockopt(fd, SOL_SOCKET, SO_ERROR, error.ptr, size.ptr)
        if (error.value != 0) throw unreachable(error.value)
    }
    fcntl(fd, F_SETFL, flags)
}

private fun unreachable(code: Int = errno) =
    NetworkException(NetworkFailure.UNREACHABLE, strerror(code)?.toKString() ?: "Connection failed ($code)")

private class PosixLineSocket(private val fd: Int) : LineSocket {
    private val lock = SynchronizedObject()
    private var closed = false
    private val buffer = ByteArray(4096)
    private var start = 0
    private var end = 0
    private val line = ArrayList<Byte>()

    override fun readLine(): String? {
        line.clear()
        while (true) {
            while (start < end) {
                val b = buffer[start++]
                if (b == '\n'.code.toByte()) return finish()
                line += b
            }
            val n = buffer.usePinned { read(fd, it.addressOf(0), buffer.size.convert()) }.toInt()
            when {
                n > 0 -> {
                    start = 0
                    end = n
                }
                n == 0 -> return if (line.isEmpty()) null else finish()
                errno == EINTR -> continue
                else -> if (synchronized(lock) { closed }) return null else throw unreachable()
            }
        }
    }

    private fun finish(): String {
        if (line.lastOrNull() == '\r'.code.toByte()) line.removeAt(line.lastIndex)
        return line.toByteArray().decodeToString()
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
        }
        // Wakes a read waiting on it, then lets the descriptor go.
        shutdown(fd, SHUT_RDWR)
        close(fd)
    }
}

