package io.github.vedarathna.sociallink.desktop.files

// What vCard and iCalendar have in common: folded lines, "NAME;PARAM=x:value" and escaped text.

/** One "group.NAME;PARAMS:value" line. [params] have upper-case names; a bare "CELL" counts as a TYPE. */
internal class Property(val name: String, val params: List<Pair<String, String>>, val value: String) {
    fun param(name: String) = params.firstOrNull { it.first == name }?.second
    fun has(word: String) = params.any { p -> p.second.split(',').any { it.equals(word, true) } }
}

internal fun property(line: CharSequence): Property? {
    var quoted = false; var from = 0; var colon = -1
    val head = ArrayList<String>()
    for (i in line.indices) {
        val c = line[i]
        if (c == '"') quoted = !quoted
        else if (!quoted && (c == ';' || c == ':')) {
            if (head.size < 100) head += line.substring(from, i)
            from = i + 1
            if (c == ':') { colon = i; break }
        }
    }
    if (colon < 0) return null
    val name = head[0].substringAfterLast('.').trim().uppercase()
    val params = head.drop(1).map {
        val eq = it.indexOf('=')
        if (eq < 0) "TYPE" to it.trim() else it.substring(0, eq).trim().uppercase() to it.substring(eq + 1).trim().removeSurrounding("\"")
    }
    return Property(name, params, line.substring(colon + 1))
}

/** Splits at each [at] that has no "\" before it, and takes the escapes away. "\n" becomes [newline]. */
internal fun splitEscaped(s: String, at: Char?, newline: String = "\n"): List<String> {
    val out = ArrayList<String>(); val part = StringBuilder()
    var i = 0
    while (i < s.length) {
        val c = s[i]
        if (c == '\\' && i + 1 < s.length) {
            val n = s[++i]
            if (n == 'n' || n == 'N') part.append(newline) else if (n in "\\;,:\"") part.append(n) else part.append(c).append(n)
        } else if (c == at) { out += part.toString(); part.setLength(0) }
        else part.append(c)
        i++
    }
    out += part.toString()
    return out
}

internal fun unescape(s: String, newline: String = "\n") = splitEscaped(s, null, newline)[0]

internal fun escape(s: String): String = buildString {
    for (c in s.replace("\r\n", "\n").replace('\r', '\n')) when {
        c == '\n' -> append("\\n")
        c == '\\' || c == ';' || c == ',' -> append('\\').append(c)
        c >= ' ' && c != '\u007f' || c == '\t' -> append(c)
    }
}

/** Adds [line] with CRLF, folded so that no line is longer than 75 bytes and no character is cut. */
internal fun StringBuilder.folded(line: String) {
    var used = 0; var i = 0
    while (i < line.length) {
        val c = line.codePointAt(i)
        val size = if (c < 0x80) 1 else if (c < 0x800) 2 else if (c < 0x10000) 3 else 4
        if (used + size > 75) { append("\r\n "); used = 1 }
        appendCodePoint(c); used += size; i += Character.charCount(c)
    }
    append("\r\n")
}
