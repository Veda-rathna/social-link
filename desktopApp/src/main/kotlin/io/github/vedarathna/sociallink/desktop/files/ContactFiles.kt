package io.github.vedarathna.sociallink.desktop.files

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.time.LocalDate
import java.util.Base64

// Contacts from files, because a computer has no phone book for the app.

/** Someone in a contacts file. [birthday] is "yyyy-MM-dd", with the year 1900 when unknown (1896 for 29 February). */
class FileContact(
    val id: String, val key: String, val name: String, val phones: List<String>, val email: String, val birthday: String,
    /** The picture itself (JPEG, PNG, GIF, BMP or WebP), if the file carried it. */
    val photo: ByteArray?,
)

private const val MAX_FILE = 64 * 1024 * 1024
private const val MAX_PEOPLE = 20_000
private const val MAX_PHONES = 20
private const val MAX_PHOTO = 2 * 1024 * 1024
private const val MAX_PHOTOS = 64 * 1024 * 1024

/**
 * Reads a .vcf or .csv file. Only people with a name and a number or email are returned; broken entries are skipped.
 * Nothing is fetched from the internet. A file over 64 MB is refused with [IllegalArgumentException].
 */
fun readContacts(fileName: String, bytes: ByteArray): List<FileContact> {
    require(bytes.size <= MAX_FILE) { "This file is too large (over 64 MB)." }
    val wide = wideCharset(bytes)
    val start = String(bytes, 0, minOf(bytes.size, 400), wide ?: Charsets.ISO_8859_1).trimStart('\uFEFF', 'ï', '»', '¿', ' ', '\r', '\n', '\t')
    val card = fileName.endsWith(".vcf", true) || fileName.endsWith(".vcard", true) || start.startsWith("BEGIN:VCARD", true)
    val people = if (card) {
        // Cards are read byte by byte, because each line may name its own charset.
        val all = if (wide != null) String(bytes, wide).removePrefix("\uFEFF").toByteArray() else bytes
        readCards(String(all, Charsets.ISO_8859_1).removePrefix("ï»¿"))
    } else readCsv(decode(bytes, wide))
    return finish(people)
}

private fun wideCharset(b: ByteArray): Charset? {
    if (b.size < 2) return null
    val a = b[0].toInt() and 0xff; val c = b[1].toInt() and 0xff
    return when {
        a == 0xff && c == 0xfe -> Charsets.UTF_16LE
        a == 0xfe && c == 0xff -> Charsets.UTF_16BE
        a != 0 && c == 0 -> Charsets.UTF_16LE
        a == 0 && c != 0 -> Charsets.UTF_16BE
        else -> null
    }
}

/** UTF-8 if it is valid UTF-8, else the Windows charset that Outlook uses. */
private fun decode(b: ByteArray, wide: Charset?): String {
    val text = if (wide != null) String(b, wide) else runCatching {
        Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString()
    }.getOrElse { String(b, Charset.forName("windows-1252")) }
    return text.removePrefix("\uFEFF")
}

/** A person as read, before ids are given. */
private class Person(var uid: String, val name: String, val phones: MutableList<String>, var email: String, var birthday: String, var photo: ByteArray?)

private fun person(uid: String, name: String, phones: List<String>, email: String, birthday: String, photo: ByteArray?): Person? {
    val clean = name.replace(Regex("[\\p{Cntrl}\\s]+"), " ").trim().take(200)
    val numbers = phones.map { it.trim().take(60) }.filter { n -> n.any { it.isDigit() } }.distinctBy(::digits).take(MAX_PHONES)
    val mail = email.trim().takeIf { '@' in it }?.take(200).orEmpty()
    return if (clean.isEmpty() || numbers.isEmpty() && mail.isEmpty()) null else Person(uid.trim().take(200), clean, numbers.toMutableList(), mail, birthday, photo)
}

/** The end of a number, so that "+91 98765 43210" and "098765 43210" are the same. */
private fun digits(n: String) = n.filter { it.isDigit() }.takeLast(10)

private fun hash(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).take(12).joinToString("") { "%02x".format(it) }

/** Joins entries for the same contact and gives each one its key and id. */
private fun finish(people: List<Person>): List<FileContact> {
    val byKey = LinkedHashMap<String, Person>()
    for (p in people) {
        val key = p.uid.ifEmpty { "sl-" + hash(p.name.lowercase() + "\n" + (p.phones.firstOrNull()?.let(::digits) ?: p.email.lowercase())) }
        val old = byKey[key]
        if (old == null) byKey[key] = p else {
            for (n in p.phones) if (old.phones.size < MAX_PHONES && old.phones.none { digits(it) == digits(n) }) old.phones += n
            if (old.email.isEmpty()) old.email = p.email
            if (old.birthday.isEmpty()) old.birthday = p.birthday
            if (old.photo == null) old.photo = p.photo
        }
    }
    // Without a UID, the id comes from the number alone, so that a renamed contact is still found. A shared number cannot do that.
    fun first(p: Person) = p.phones.firstOrNull()?.let(::digits) ?: p.email.lowercase()
    val shared = byKey.values.filter { it.uid.isEmpty() }.groupingBy(::first).eachCount()
    return byKey.entries.take(MAX_PEOPLE).map { (key, p) ->
        val id = if (p.uid.isEmpty() && shared[first(p)] == 1) "sl-n-" + hash(first(p)) else key
        FileContact(id, key, p.name, p.phones, p.email, p.birthday, p.photo)
    }
}

// vCard

private const val MAX_LINE = 4 * 1024 * 1024

/** Joins folded lines and hands over the lines of one card at a time. */
private fun readCards(text: String): List<Person> {
    val out = ArrayList<Person>()
    var card: ArrayList<String>? = null
    val line = StringBuilder()
    var quotedPrintable = false; var base64 = false; var photos = 0
    fun end() {
        if (line.isEmpty()) return
        val l = line.toString(); line.setLength(0)
        val mark = l.trim()
        if (mark.equals("BEGIN:VCARD", true)) card = ArrayList()
        else if (mark.equals("END:VCARD", true)) {
            card?.let { c -> runCatching { oneCard(c, photos < MAX_PHOTOS) }.getOrNull()?.let { out += it; photos += it.photo?.size ?: 0 } }
            card = null
        } else card?.let { if (it.size < 2000) it += l }
    }
    for (l in text.lineSequence()) {
        val soft = quotedPrintable && line.endsWith("=")
        val folded = l.startsWith(" ") || l.startsWith("\t")
        // Some old files do not indent the lines of a picture.
        val more = base64 && l.isNotEmpty() && ':' !in l
        if (line.isNotEmpty() && (soft || folded || more)) {
            if (soft) line.setLength(line.length - 1)
            if (line.length < MAX_LINE) line.append(l, if (!soft && folded) 1 else 0, l.length)
        } else {
            end()
            line.append(l, 0, minOf(l.length, MAX_LINE))
            val head = l.substringBefore(':').uppercase()
            quotedPrintable = "QUOTED-PRINTABLE" in head
            base64 = "BASE64" in head || "ENCODING=B" in head
        }
        if (out.size >= MAX_PEOPLE * 2) return out
    }
    end()
    return out
}

private fun oneCard(lines: List<String>, keepPhoto: Boolean): Person? {
    val all = lines.mapNotNull(::property)
    /** The value as text: quoted-printable and the charset are undone, escapes stay. */
    fun text(p: Property): String {
        var bytes = p.value.toByteArray(Charsets.ISO_8859_1)
        if (p.param("ENCODING").equals("QUOTED-PRINTABLE", true) || p.has("QUOTED-PRINTABLE")) bytes = unquote(bytes)
        val charset = p.param("CHARSET")?.let { runCatching { Charset.forName(it) }.getOrNull() }
        return (if (charset != null) String(bytes, charset) else decode(bytes, null)).trim()
    }
    fun named(name: String) = all.filter { it.name == name }
    fun first(name: String) = named(name).map(::text).firstOrNull { it.isNotEmpty() }.orEmpty()
    fun parts(s: String) = splitEscaped(s, ';', " ").map { it.trim() }
    fun preferred(p: Property) = p.has("PREF") || p.param("PREF") != null

    val name = unescape(first("FN"), " ").trim()
        .ifEmpty { parts(first("N")).let { n -> listOf(3, 1, 2, 0, 4).mapNotNull { n.getOrNull(it) }.filter { it.isNotEmpty() }.joinToString(" ") } }
        .ifEmpty { unescape(first("NICKNAME"), " ").trim() }
        .ifEmpty { parts(first("ORG")).filter { it.isNotEmpty() }.joinToString(" ") }
    val phones = named("TEL").filter { !it.has("FAX") && !it.has("PAGER") }
        .sortedBy { if (it.has("CELL") || it.has("IPHONE")) 0 else if (preferred(it)) 1 else 2 }
        .map { p -> unescape(text(p)).let { if (it.startsWith("tel:", true)) it.drop(4).substringBefore(';') else it } }
    val email = named("EMAIL").sortedBy { if (preferred(it)) 0 else 1 }.map { unescape(text(it)).trim().removePrefix("mailto:") }.firstOrNull { '@' in it }.orEmpty()
    val born = named("BDAY").firstOrNull()
    var birthday = born?.let { cardDate(text(it)) }.orEmpty()
    // Apple writes a made-up year when it has none.
    val madeUp = born?.param("X-APPLE-OMIT-YEAR") ?: "1604"
    if (birthday.startsWith("$madeUp-")) birthday = birthday(null, birthday.substring(5, 7).toInt(), birthday.substring(8).toInt())
    val photo = if (keepPhoto) named("PHOTO").firstNotNullOfOrNull(::photo) else null
    return person(unescape(first("UID")), name, phones, email, birthday, photo)
}

private fun unquote(s: ByteArray): ByteArray {
    val out = java.io.ByteArrayOutputStream(s.size)
    var i = 0
    while (i < s.size) {
        val hi = if (s[i] == '='.code.toByte() && i + 2 < s.size) Character.digit(s[i + 1].toInt(), 16) else -1
        val lo = if (hi >= 0) Character.digit(s[i + 2].toInt(), 16) else -1
        if (lo >= 0) { out.write(hi * 16 + lo); i += 3 } else { out.write(s[i].toInt()); i++ }
    }
    return out.toByteArray()
}

/** A picture inside the file, as base64 or a data: address. A web address is left alone. */
private fun photo(p: Property): ByteArray? {
    var v = p.value.trim()
    if (v.startsWith("data:", true)) {
        if (";base64" !in v.substringBefore(',').lowercase()) return null
        v = v.substringAfter(',', "")
    } else if (!(p.param("ENCODING")?.uppercase() in listOf("B", "BASE64") || p.has("BASE64"))) return null
    if (v.length > MAX_PHOTO / 3 * 4 + MAX_PHOTO / 8) return null
    val bytes = runCatching { Base64.getDecoder().decode(v.filter { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '+' || it == '/' }) }.getOrNull() ?: return null
    return bytes.takeIf { it.size <= MAX_PHOTO && imageType(it) != null }
}

private fun imageType(b: ByteArray): String? {
    fun at(i: Int, s: String) = b.size >= i + s.length && s.indices.all { (b[i + it].toInt() and 0xff) == s[it].code }
    return when {
        at(0, "\u00ff\u00d8\u00ff") -> "JPEG"
        at(0, "\u0089PNG") -> "PNG"
        at(0, "GIF8") -> "GIF"
        at(0, "BM") -> "BMP"
        at(0, "RIFF") && at(8, "WEBP") -> "WEBP"
        else -> null
    }
}

// Birthdays

/** "1996-01-31" in the app's form; a null [year] is unknown. Empty when there is no such day. */
private fun birthday(year: Int?, month: Int, day: Int): String {
    val y = year ?: if (month == 2 && day == 29) 1896 else 1900
    return if (y !in 1..9999) "" else runCatching { LocalDate.of(y, month, day).toString() }.getOrDefault("")
}

/** "1996-01-31", "19960131", "--01-31", "--0131", with or without a time after it. */
private fun cardDate(s: String): String {
    val m = Regex("""(--|\d{4})[-/]?(\d{2})[-/]?(\d{2})(T.*| .*)?""").matchEntire(s.trim()) ?: return ""
    val (y, month, day) = m.destructured
    return birthday(y.toIntOrNull(), month.toInt(), day.toInt())
}

private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

/** A date as a spreadsheet writes it. [monthFirst] decides "3/4/1990". */
private fun csvDate(s: String, monthFirst: Boolean): String {
    val t = s.trim()
    cardDate(t).let { if (it.isNotEmpty()) return it }
    fun year(y: String): Int? = y.toIntOrNull()?.let { if (y.length > 2) it else if (it <= LocalDate.now().year % 100) 2000 + it else 1900 + it }
    fun month(m: String) = MONTHS.indexOf(m.take(3).lowercase()) + 1
    Regex("""(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})""").matchEntire(t)?.destructured?.let { (y, m, d) -> return birthday(y.toInt(), m.toInt(), d.toInt()) }
    Regex("""(\d{1,2})([-/.])(\d{1,2})(?:\2(\d{4}|\d{2}))?""").matchEntire(t)?.destructured?.let { (a, sep, b, y) ->
        val first = a.toInt(); val second = b.toInt()
        val monthLeads = if (first > 12) false else if (second > 12) true else monthFirst && sep != "."
        return birthday(year(y), if (monthLeads) first else second, if (monthLeads) second else first)
    }
    Regex("""(\d{1,2})(?:st|nd|rd|th)?[ -]([A-Za-z]{3,9})\.?(?:[ ,-]+(\d{4}|\d{2}))?""").matchEntire(t)?.destructured?.let { (d, m, y) -> return birthday(year(y), month(m), d.toInt()) }
    Regex("""([A-Za-z]{3,9})\.? (\d{1,2})(?:st|nd|rd|th)?(?:,? +(\d{4}))?""").matchEntire(t)?.destructured?.let { (m, d, y) -> return birthday(year(y), month(m), d.toInt()) }
    return ""
}

// CSV

private const val MAX_ROWS = 50_000
private const val MAX_COLUMNS = 500

/** Rows of cells. A quote that is never closed is taken as a plain character, so it cannot swallow the file. */
internal fun csvRows(text: String, separator: Char): List<List<String>> {
    val rows = ArrayList<List<String>>()
    var row = ArrayList<String>(); val cell = StringBuilder()
    var i = 0; var quoted = false; var opened = 0; var quotes = true
    fun endCell() { if (row.size < MAX_COLUMNS) row.add(cell.toString()); cell.setLength(0) }
    fun endRow() { endCell(); if (row.any { it.isNotBlank() }) rows.add(row); row = ArrayList() }
    while (rows.size < MAX_ROWS) {
        if (i >= text.length) {
            if (!quoted) break
            quoted = false; quotes = false; i = opened; cell.setLength(0); cell.append('"'); i++
            continue
        }
        val c = text[i]
        if (quoted) {
            val next = text.getOrNull(i + 1)
            if (c != '"') cell.append(c)
            else if (next == '"') { cell.append('"'); i++ }
            else if (next == null || next == separator || next == '\n' || next == '\r') quoted = false
            else cell.append(c)
        } else when {
            c == '"' && quotes && cell.isEmpty() -> { quoted = true; opened = i }
            c == separator -> endCell()
            c == '\n' || c == '\r' -> { if (c == '\r' && text.getOrNull(i + 1) == '\n') i++; endRow() }
            else -> cell.append(c)
        }
        i++
    }
    if (rows.size < MAX_ROWS) endRow()
    return rows
}

private fun readCsv(all: String): List<Person> {
    // Excel may say which separator it used.
    val told = Regex("^\"?sep=(.)\"?\r?\n").find(all)
    val text = if (told == null) all else all.substring(told.value.length)
    val head = text.take(20_000).let { t ->
        var quoted = false
        val end = t.indices.firstOrNull { if (t[it] == '"') quoted = !quoted; !quoted && (t[it] == '\n' || t[it] == '\r') } ?: t.length
        t.substring(0, end)
    }
    val separator = told?.groupValues?.get(1)?.single() ?: listOf(',', ';', '\t').maxBy { s -> head.count { it == s } }
    val rows = csvRows(text, separator)
    val names = rows.firstOrNull()?.map { it.trim().lowercase() } ?: return emptyList()
    fun columns(wanted: (String) -> Boolean) = names.indices.filter { wanted(names[it]) }
    fun column(vararg any: String) = any.firstNotNullOfOrNull { n -> names.indexOf(n).takeIf { it >= 0 } }

    val full = column("name", "full name", "display name", "contact name")
    val pieces = listOfNotNull(column("name prefix"), column("first name", "given name"), column("middle name", "additional name"), column("last name", "family name", "surname"), column("name suffix", "suffix"))
    val other = listOfNotNull(column("nickname"), column("organization name"), column("organization 1 - name"), column("company"))
    val phoneWord = Regex("""\b(phone|mobile|cell|cellphone|telephone|whatsapp)\d?\b|\bcontact (no|number)\b""")
    val notPhone = Regex("""\b(type|label|fax|pager|assistant('s)?|tty|telex)\b""")
    val phones = columns { phoneWord.containsMatchIn(it) && !notPhone.containsMatchIn(it) }
        .sortedBy { if ("mobile" in names[it] || "cell" in names[it]) 0 else if ("primary" in names[it]) 1 else 2 }
    val emails = columns { Regex("""\be-?mail""").containsMatchIn(it) && !Regex("""\b(type|label|display name)\b""").containsMatchIn(it) }
    // Google's current form says what each number is in a column of its own.
    val labels = phones.associateWith { p -> names[p].takeIf { it.endsWith(" - value") }?.removeSuffix("value")?.let { column(it + "label", it + "type") } }
    val born = column("birthday", "date of birth", "birth date", "birthdate", "dob")

    val data = rows.drop(1)
    // One clear date settles the order for the whole file. Without one, Outlook writes the month first.
    val orders = born?.let { b -> data.mapNotNull { Regex("""(\d{1,2})[-/](\d{1,2})([-/]\d+)?""").matchEntire(it.getOrElse(b) { "" }.trim()) } }.orEmpty()
    val monthFirst = if (orders.any { it.groupValues[1].toInt() > 12 }) false else orders.any { it.groupValues[2].toInt() > 12 } || "e-mail address" in names

    return data.mapNotNull { row ->
        runCatching {
            fun cell(i: Int?) = i?.let { row.getOrNull(it) }?.trim().orEmpty()
            fun values(i: Int) = cell(i).take(4000).split(":::").map { it.trim() }.filter { it.isNotEmpty() }
            val name = cell(full)
                .ifEmpty { pieces.map(::cell).filter { it.isNotEmpty() }.joinToString(" ") }
                .ifEmpty { other.map(::cell).firstOrNull { it.isNotEmpty() }.orEmpty() }
            val numbers = phones.sortedBy { if (cell(labels[it]).contains("mobile", true)) 0 else 1 }.flatMap(::values)
            person("", name, numbers, emails.flatMap(::values).firstOrNull { '@' in it }.orEmpty(), born?.let { csvDate(cell(it), monthFirst) }.orEmpty(), null)
        }.getOrNull()
    }
}

// Export

/** The people as one vCard 3.0 file, which Google, Apple and Outlook can import. */
fun writeContacts(people: List<FileContact>): String = buildString {
    for (p in people) {
        folded("BEGIN:VCARD"); folded("VERSION:3.0")
        folded("UID:" + escape(p.key))
        val name = p.name.trim(); val cut = name.lastIndexOf(' ')
        folded("N:" + (if (cut < 0) ";" + escape(name) else escape(name.substring(cut + 1)) + ";" + escape(name.substring(0, cut))) + ";;;")
        folded("FN:" + escape(name))
        p.phones.forEachIndexed { i, n -> folded("TEL;TYPE=" + (if (i == 0) "CELL" else "VOICE") + ":" + escape(n)) }
        if (p.email.isNotEmpty()) folded("EMAIL;TYPE=INTERNET:" + escape(p.email))
        cardDate(p.birthday).takeIf { it.isNotEmpty() }?.let {
            val unknown = it.startsWith("1900-") || it == "1896-02-29"
            folded("BDAY:" + if (unknown) "--" + it.substring(5) else it)
        }
        p.photo?.let { b -> imageType(b)?.let { folded("PHOTO;ENCODING=b;TYPE=$it:" + Base64.getEncoder().encodeToString(b)) } }
        folded("END:VCARD")
    }
}
