@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package org.rustygnome.pickelhaube.platform

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.usePinned
import kotlinx.io.IOException
import org.rustygnome.pickelhaube.tr064.CertificateInfo
import org.rustygnome.pickelhaube.tr064.UntrustedCertificateException
import platform.CoreFoundation.CFDataGetBytePtr
import platform.CoreFoundation.CFDataGetLength
import platform.CoreFoundation.CFRelease
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSURL
import platform.Foundation.NSURLAuthenticationChallenge
import platform.Foundation.NSURLAuthenticationMethodServerTrust
import platform.Foundation.NSURLCredential
import platform.Foundation.NSURLErrorCannotConnectToHost
import platform.Foundation.NSURLErrorCannotFindHost
import platform.Foundation.NSURLErrorDNSLookupFailed
import platform.Foundation.NSURLErrorDomain
import platform.Foundation.NSURLErrorNetworkConnectionLost
import platform.Foundation.NSURLErrorNotConnectedToInternet
import platform.Foundation.NSURLErrorSecureConnectionFailed
import platform.Foundation.NSURLErrorServerCertificateHasBadDate
import platform.Foundation.NSURLErrorServerCertificateHasUnknownRoot
import platform.Foundation.NSURLErrorServerCertificateNotYetValid
import platform.Foundation.NSURLErrorServerCertificateUntrusted
import platform.Foundation.NSURLErrorTimedOut
import platform.Foundation.NSURLResponse
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionAuthChallengeCancelAuthenticationChallenge
import platform.Foundation.NSURLSessionAuthChallengeDisposition
import platform.Foundation.NSURLSessionAuthChallengePerformDefaultHandling
import platform.Foundation.NSURLSessionAuthChallengeUseCredential
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.NSURLSessionTask
import platform.Foundation.NSURLSessionTaskDelegateProtocol
import platform.Foundation.create
import platform.Foundation.credentialForTrust
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.serverTrust
import platform.Foundation.setValue
import platform.Security.SecCertificateCopyData
import platform.Security.SecTrustGetCertificateAtIndex
import platform.Security.SecTrustRef
import platform.darwin.DISPATCH_TIME_FOREVER
import platform.darwin.NSObject
import platform.darwin.dispatch_semaphore_create
import platform.darwin.dispatch_semaphore_signal
import platform.darwin.dispatch_semaphore_wait

actual fun newHttpTransport(timeouts: HttpTimeouts, pinning: CertificatePinning?, pooled: Boolean): HttpTransport =
    UrlSessionTransport(timeouts, pinning)

/**
 * What a request is to accept: the pinned certificate (none, without [CertificatePinning]), and the
 * one the box presented instead, if it was rejected.
 */
private class TaskPin(val pinnedDer: ByteArray?) {
    var rejectedDer: ByteArray? = null
}

/**
 * Answers the server trust challenges of all requests: only the pinned certificate of the request
 * is accepted (see [CertificatePinning]). Other challenges – the box' digest – get the default
 * handling, which without stored credentials hands the 401 to the app.
 */
private class SessionDelegate : NSObject(), NSURLSessionTaskDelegateProtocol {
    private val lock = SynchronizedObject()
    private val pins = HashMap<ULong, TaskPin>()

    fun register(task: NSURLSessionTask, pin: TaskPin) = synchronized(lock) { pins[task.taskIdentifier] = pin }

    fun unregister(task: NSURLSessionTask) = synchronized(lock) { pins.remove(task.taskIdentifier) }

    override fun URLSession(
        session: NSURLSession,
        task: NSURLSessionTask,
        didReceiveChallenge: NSURLAuthenticationChallenge,
        completionHandler: (NSURLSessionAuthChallengeDisposition, NSURLCredential?) -> Unit,
    ) {
        val space = didReceiveChallenge.protectionSpace
        if (space.authenticationMethod != NSURLAuthenticationMethodServerTrust) {
            completionHandler(NSURLSessionAuthChallengePerformDefaultHandling, null)
            return
        }
        val trust = space.serverTrust
        val pin = synchronized(lock) { pins[task.taskIdentifier] }
        val leaf = trust?.let(::leafCertificate)
        if (trust != null && pin?.pinnedDer != null && leaf != null && leaf.contentEquals(pin.pinnedDer)) {
            completionHandler(NSURLSessionAuthChallengeUseCredential, NSURLCredential.credentialForTrust(trust))
        } else {
            pin?.rejectedDer = leaf
            completionHandler(NSURLSessionAuthChallengeCancelAuthenticationChallenge, null)
        }
    }

    @Suppress("DEPRECATION") // SecTrustCopyCertificateChain needs a CFArray cast; the leaf is all that counts.
    private fun leafCertificate(trust: SecTrustRef): ByteArray? {
        val cert = SecTrustGetCertificateAtIndex(trust, 0) ?: return null
        val data = SecCertificateCopyData(cert) ?: return null
        return try {
            val length = CFDataGetLength(data).toInt()
            CFDataGetBytePtr(data)?.readBytes(length)
        } finally {
            CFRelease(data)
        }
    }
}

/**
 * The sessions, one per kind of timeout, shared by all transports: like a pool of connections,
 * they keep the connections to the box open for the next requests.
 */
private object Sessions {
    private val lock = SynchronizedObject()
    val delegate = SessionDelegate()
    private val sessions = HashMap<Triple<Long, Long, Long?>, NSURLSession>()

    fun get(timeouts: HttpTimeouts): NSURLSession = synchronized(lock) {
        sessions.getOrPut(Triple(timeouts.connectMillis, timeouts.readMillis, timeouts.callMillis)) {
            val configuration = NSURLSessionConfiguration.ephemeralSessionConfiguration.apply {
                // There is no timeout for connecting alone: the one for each read covers it.
                timeoutIntervalForRequest = maxOf(timeouts.connectMillis, timeouts.readMillis) / 1000.0
                timeouts.callMillis?.let { timeoutIntervalForResource = it / 1000.0 }
                // Credentials and answers are never kept; the box' digest is answered by the app.
                URLCredentialStorage = null
                URLCache = null
                HTTPMaximumConnectionsPerHost = 2
            }
            NSURLSession.sessionWithConfiguration(configuration, delegate, delegateQueue = null)
        }
    }
}

private class UrlSessionTransport(private val timeouts: HttpTimeouts, private val pinning: CertificatePinning?) : HttpTransport {

    private class Result {
        var data: NSData? = null
        var response: NSURLResponse? = null
        var error: NSError? = null
    }

    override fun execute(request: HttpRequest): HttpResponse {
        val url = NSURL.URLWithString(request.url) ?: throw IOException("Invalid URL: ${request.url}")
        val r = NSMutableURLRequest.requestWithURL(url)
        r.setHTTPMethod(request.method)
        request.headers.forEach { (name, value) -> r.setValue(value, forHTTPHeaderField = name) }
        request.body?.let { body ->
            r.setValue("text/xml; charset=utf-8", forHTTPHeaderField = "Content-Type")
            r.setHTTPBody(body.encodeToByteArray().toNSData())
        }
        val session = Sessions.get(timeouts)
        val result = Result()
        val done = dispatch_semaphore_create(0)
        val task = session.dataTaskWithRequest(r) { data, response, error ->
            result.data = data
            result.response = response
            result.error = error
            dispatch_semaphore_signal(done)
        }
        val pin = TaskPin(pinning?.pinnedDer)
        Sessions.delegate.register(task, pin)
        try {
            task.resume()
            dispatch_semaphore_wait(done, DISPATCH_TIME_FOREVER)
        } finally {
            Sessions.delegate.unregister(task)
        }
        result.error?.let { error ->
            pin.rejectedDer?.let { der ->
                val info = CertificateInfo.fromDer(der) ?: throw NetworkException(NetworkFailure.TLS, "Unreadable certificate")
                throw UntrustedCertificateException(info, previouslyTrusted = pinning?.pinnedDer != null)
            }
            throw failure(error)
        }
        val http = result.response as? NSHTTPURLResponse ?: throw IOException("No HTTP response from ${request.url}")
        val headers = http.allHeaderFields.entries.map { (name, value) -> name.toString() to value.toString() }
        val body = result.data?.toByteArray()?.decodeToString().orEmpty()
        return HttpResponse(http.statusCode.toInt(), headers, body)
    }

    private fun failure(error: NSError): IOException {
        val message = error.localizedDescription
        if (error.domain != NSURLErrorDomain) return IOException(message)
        val kind = when (error.code) {
            NSURLErrorCannotFindHost, NSURLErrorDNSLookupFailed -> NetworkFailure.UNKNOWN_HOST
            NSURLErrorCannotConnectToHost, NSURLErrorNetworkConnectionLost, NSURLErrorNotConnectedToInternet -> NetworkFailure.UNREACHABLE
            NSURLErrorTimedOut -> NetworkFailure.TIMEOUT
            NSURLErrorSecureConnectionFailed, NSURLErrorServerCertificateHasBadDate, NSURLErrorServerCertificateUntrusted,
            NSURLErrorServerCertificateHasUnknownRoot, NSURLErrorServerCertificateNotYetValid -> NetworkFailure.TLS
            else -> return IOException(message)
        }
        return NetworkException(kind, message)
    }
}

internal actual fun platformNetworkFailure(e: Throwable): NetworkFailure? = null

internal fun ByteArray.toNSData(): NSData = if (isEmpty()) NSData() else usePinned {
    NSData.create(bytes = it.addressOf(0), length = size.toULong())
}

internal fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    if (size == 0) return ByteArray(0)
    return bytes!!.readBytes(size)
}
