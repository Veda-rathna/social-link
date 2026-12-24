package io.github.vedarathna.sociallink.data

class HttpAnswer(val code: Int, val body: ByteArray)

/** The few things the app needs from the internet. */
interface Http {
    /**
     * Sends one request and returns whatever the server answered, also an error page. Safe to call from any thread.
     * Throws [NetError.offline] when there was no answer. With [once] it must not be repeated by itself after a lost connection,
     * because the server may already have done it.
     */
    suspend fun send(method: String, url: String, headers: Map<String, String> = emptyMap(), body: ByteArray? = null, once: Boolean = false): HttpAnswer
}

/** Makes [s] safe as one part of an address. */
fun urlPart(s: String): String = buildString {
    for (b in s.encodeToByteArray()) {
        val c = b.toInt().toChar()
        if (b >= 0 && (c.isLetterOrDigit() || c in "-_.~")) append(c) else append('%').append((b.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0'))
    }
}
