package io.github.vedarathna.sociallink.desktop.platform

import io.github.vedarathna.sociallink.desktop.Edition
import io.github.vedarathna.sociallink.desktop.Os
import java.awt.Desktop
import java.net.URI
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

private val SCHEMES = setOfNotNull("https", "tel", "mailto", "whatsapp", Edition.current.tie?.lifora)

/**
 * Opens a link in the program the computer uses for it. False when the link is not allowed or nothing opened it.
 * The work runs on its own thread; this waits for the answer for a few seconds at most.
 */
fun openUri(uri: String): Boolean = openUri(uri, ::launch)

internal fun openUri(uri: String, open: (URI) -> Boolean): Boolean {
    val u = allowed(uri) ?: return false
    val done = CompletableFuture<Boolean>()
    Thread({ done.complete(runCatching { open(u) }.getOrDefault(false)) }, "open-link").apply { isDaemon = true }.start()
    return try { done.get(5, TimeUnit.SECONDS) } catch (e: TimeoutException) { true } catch (e: Exception) { false }
}

/** Only plain ASCII links with a known start: everything else must already be percent-encoded. */
internal fun allowed(uri: String): URI? {
    if (uri.length > 30_000 || uri.any { it <= ' ' || it >= '\u007f' }) return null
    val u = runCatching { URI(uri) }.getOrNull() ?: return null
    val scheme = u.scheme?.lowercase() ?: return null
    if (scheme !in SCHEMES || u.rawSchemeSpecificPart.isNullOrEmpty()) return null
    if (scheme == "https" && (u.host.isNullOrEmpty() || u.rawUserInfo != null)) return null
    return u
}

private fun launch(u: URI): Boolean {
    val viaDesktop = runCatching {
        val d = Desktop.getDesktop()
        if (u.scheme.equals("mailto", true) && d.isSupported(Desktop.Action.MAIL)) d.mail(u) else d.browse(u)
    }.isSuccess
    if (viaDesktop || Os.current != Os.LINUX) return viaDesktop
    val tool = onPath("xdg-open") ?: return false
    val p = ProcessBuilder(tool, u.toString()).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start()
    // It may stay while the program it started runs.
    return !p.waitFor(3, TimeUnit.SECONDS) || p.exitValue() == 0
}

/** Percent-encodes the UTF-8 bytes of everything but letters, digits, "-._~" and [keep]. */
private fun encode(s: String, keep: String = ""): String = buildString {
    for (b in s.toByteArray(Charsets.UTF_8)) {
        val c = (b.toInt() and 0xff).toChar()
        if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "-._~" || c in keep) append(c)
        else append('%').append("%02X".format(b.toInt() and 0xff))
    }
}

/** A link that fills in the dialler. Null when [number] has no digit. */
fun telUri(number: String): String? {
    val t = number.trim()
    val d = t.mapNotNull { c -> Character.digit(c, 10).takeIf { it >= 0 }?.digitToChar() ?: c.takeIf { it == '*' || it == '#' } }.joinToString("")
    if (d.none { it.isDigit() }) return null
    return "tel:" + (if (t.startsWith("+")) "+" else "") + d.replace("#", "%23")
}

/** A WhatsApp chat with [text] ready to edit. [number] has its country code (see whatsAppNumber). Null when it has no digit. */
fun whatsAppUri(number: String, text: String = ""): String? {
    val d = number.filter { it in '0'..'9' }
    if (d.isEmpty()) return null
    return "https://wa.me/$d" + if (text.isEmpty()) "" else "?text=" + encode(text)
}

/** A new mail to [address]. Null when it is not one plain address, so that no second receiver or subject can slip in. */
fun mailUri(address: String): String? {
    val a = address.trim()
    val at = a.indexOf('@')
    if (at <= 0 || at != a.lastIndexOf('@') || at == a.length - 1 || a.length > 320) return null
    if (a.any { it.isWhitespace() || it.isISOControl() || it in ",;<>()\"\\:[]" }) return null
    return "mailto:" + encode(a.substring(0, at)) + "@" + encode(a.substring(at + 1))
}
