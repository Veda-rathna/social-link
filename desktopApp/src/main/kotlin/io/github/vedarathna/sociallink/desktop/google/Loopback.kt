package io.github.vedarathna.sociallink.desktop.google

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Waits on this computer for the browser to come back from Google. Other computers cannot reach it, and it ends with [close].
 * Only a request with the right [state] counts, so another page cannot slip in a different answer or end the waiting.
 */
internal class Loopback(private val state: String) : Closeable {
    /** What Google said. The browser waits until [reply] gives it a page. */
    class Answer(val query: Map<String, String>, private val socket: Socket) {
        suspend fun reply(title: String, text: String) = withContext(NonCancellable + Dispatchers.IO) { send(socket, "200 OK", title, text) }
    }

    private val server = ServerSocket(0, 50, InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)))
    private val host = "127.0.0.1:${server.localPort}"
    private val open = ConcurrentHashMap.newKeySet<Socket>()
    val address = "http://$host"
    val answer = CompletableDeferred<Answer>()

    init {
        Thread.ofVirtual().start {
            while (!server.isClosed) {
                val s = try { server.accept() } catch (_: IOException) { Thread.sleep(20); continue }
                open += s
                if (server.isClosed) s.close()
                // Each on its own: browsers open connections ahead and say nothing on them.
                Thread.ofVirtual().start { if (!runCatching { handle(s) }.getOrDefault(false)) { open -= s; quietly { s.close() } } }
            }
        }
    }

    /** Returns true when the connection stays open for [Answer.reply]. */
    private fun handle(s: Socket): Boolean {
        s.soTimeout = 10_000
        val lines = head(s.getInputStream()) ?: return false
        val (method, target) = lines[0].split(' ').also { if (it.size != 3) return false }
        val path = target.substringBefore('?')
        val hosts = lines.drop(1).filter { it.startsWith("host:", ignoreCase = true) }.map { it.substringAfter(':').trim() }
        if (hosts != listOf(host) || method != "GET" || path != "/") { send(s, "404 Not Found", "Nothing here", "This page belongs to Social Link."); return false }
        val query = query(target.substringAfter('?', ""))
        if (query["state"] == state && answer.complete(Answer(query, s))) return true
        send(s, "400 Bad Request", "Not connected", "This page is from an earlier try. Go back to Social Link and start again.")
        return false
    }

    override fun close() {
        quietly { server.close() }
        for (s in open) quietly { s.close() }
        answer.cancel()
    }

    companion object {
        private inline fun quietly(work: () -> Unit) { try { work() } catch (_: IOException) { } }

        /** The lines of a request up to the empty one, or null when it is no proper request. */
        private fun head(input: InputStream): List<String>? {
            val b = StringBuilder()
            while (!b.endsWith("\r\n\r\n")) { val c = input.read(); if (c < 0 || b.length > 32_768) return null; b.append(c.toChar()) }
            return b.trimEnd().lines()
        }

        private fun query(text: String): Map<String, String> = text.split('&').filter { it.isNotEmpty() }
            .associate { URLDecoder.decode(it.substringBefore('='), Charsets.UTF_8) to URLDecoder.decode(it.substringAfter('=', ""), Charsets.UTF_8) }

        internal fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;")

        /** A small page. The browser may be gone already, which does no harm. */
        private fun send(s: Socket, status: String, title: String, text: String) {
            val page = """<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>Social Link</title>
<style>:root{color-scheme:light dark}body{font:18px/1.5 system-ui,sans-serif;max-width:28em;margin:20vh auto 0;padding:0 1em}h1{font-size:1.5em}</style></head>
<body><h1>${escape(title)}</h1><p>${escape(text)}</p></body></html>""".toByteArray()
            val head = "HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${page.size}\r\nConnection: close\r\nCache-Control: no-store\r\n" +
                "Referrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\nContent-Security-Policy: default-src 'none'; style-src 'unsafe-inline'\r\n\r\n"
            quietly { s.use { it.getOutputStream().run { write(head.toByteArray() + page); flush() } } }
        }
    }
}
