@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.vedarathna.sociallink.ios

import io.github.vedarathna.sociallink.data.HttpAnswer
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSError
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSURL
import platform.Foundation.NSURLErrorNetworkConnectionLost
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.setValue
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** No answer came: offline, timed out, or the line broke. [code] is the NSURLError number. */
class NoConnection(val code: Long, message: String) : Exception(message)

object UrlSession {
    /** Keeps connections open for reuse, and no cookies or cache. */
    private val shared by lazy { session() }

    private fun session(): NSURLSession {
        val c = NSURLSessionConfiguration.ephemeralSessionConfiguration
        c.HTTPCookieStorage = null
        c.HTTPShouldSetCookies = false
        c.URLCache = null
        c.requestCachePolicy = NSURLRequestReloadIgnoringLocalCacheData
        // The longest silence allowed, while connecting too. iOS has no separate connect limit.
        c.timeoutIntervalForRequest = 60.0
        return NSURLSession.sessionWithConfiguration(c)
    }

    /**
     * Any status is an answer; only [NoConnection] is thrown. With [retry] a dropped connection is tried once more.
     * Without it the request gets a connection of its own: iOS can silently resend when a reused one turns out to be dead,
     * and a file added twice must not happen.
     */
    suspend fun request(method: String, url: String, headers: Map<String, String> = emptyMap(), body: ByteArray? = null, retry: Boolean): HttpAnswer {
        val request = NSMutableURLRequest(uRL = requireNotNull(NSURL.URLWithString(url)) { "Not an address: $url" })
        request.setHTTPMethod(method)
        for ((name, value) in headers) request.setValue(value, forHTTPHeaderField = name)
        if (body != null) request.setHTTPBody(body.toNSData())
        if (!retry) {
            val own = session()
            return try { send(own, request) } finally { own.finishTasksAndInvalidate() }
        }
        return try {
            send(shared, request)
        } catch (e: NoConnection) {
            if (e.code != NSURLErrorNetworkConnectionLost) throw e
            send(shared, request)
        }
    }

    private suspend fun send(by: NSURLSession, request: NSMutableURLRequest): HttpAnswer = suspendCancellableCoroutine { c ->
        // Resuming after a cancel does nothing, so the handler need not check.
        val task = by.dataTaskWithRequest(request) { data, response, error: NSError? ->
            val http = response as? NSHTTPURLResponse
            if (error != null || http == null) c.resumeWithException(NoConnection(error?.code ?: 0, error?.localizedDescription ?: "No answer"))
            else c.resume(HttpAnswer(http.statusCode.toInt(), data?.toByteArray() ?: ByteArray(0)))
        }
        c.invokeOnCancellation { task.cancel() }
        task.resume()
    }
}
