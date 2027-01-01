package io.github.vedarathna.sociallink.rules

import io.github.vedarathna.sociallink.data.Contact
import io.github.vedarathna.sociallink.time.*
import kotlinx.datetime.LocalDate

/** Someone in a list exported from another service. [link] is a profile there, and [since] is when they connected. */
data class FilePerson(val name: String, val phone: String, val email: String, val company: String, val job: String, val link: String, val city: String, val birthday: LocalDate?, val since: LocalDate?, val notes: String)

private const val MOST = 20_000
private val Months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

/**
 * Reads a table with a heading for each column, as LinkedIn ("Connections.csv") and other contact apps export it.
 * LinkedIn writes a few lines of its own above the headings. Rows without a name are left out, and the same person is taken once.
 */
fun readPeopleFile(text: String): List<FilePerson> {
    val clean = text.removePrefix("\uFEFF")
    for (separator in listOf(',', ';', '\t')) {
        val rows = tableRows(clean, separator)
        val at = rows.take(20).indexOfFirst { r -> r.map { it.trim().lowercase() }.let { h -> h.size > 1 && ("first name" in h || "given name" in h || "name" in h || "full name" in h) } }
        if (at < 0) continue
        val heads = rows[at].map { it.trim().lowercase() }
        return rows.drop(at + 1).mapNotNull { person(heads, it) }.distinctBy { p -> p.link.ifEmpty { p.email.ifEmpty { p.phone.ifEmpty { p.company } } }.lowercase() + "\n" + p.name.lowercase() }.take(MOST)
    }
    return emptyList()
}

private fun person(heads: List<String>, row: List<String>): FilePerson? {
    fun cell(vararg names: String) = names.firstNotNullOfOrNull { n -> heads.indexOf(n).takeIf { it >= 0 }?.let { row.getOrNull(it) }?.trim()?.ifEmpty { null } }.orEmpty().take(2000)
    val name = cell("full name", "name").ifEmpty { listOf(cell("first name", "given name"), cell("middle name"), cell("last name", "family name", "surname")).filter { it.isNotEmpty() }.joinToString(" ") }.replace(Regex("\\s+"), " ").take(200)
    if (name.isEmpty()) return null
    return FilePerson(
        name, cell("phone", "phone number", "mobile", "mobile phone", "phone 1 - value").take(60), cell("email address", "email", "e-mail", "e-mail address", "e-mail 1 - value").takeIf { '@' in it }.orEmpty().take(200),
        cell("company", "organization", "organisation", "organization name").take(200), cell("position", "job title", "title", "organization title").take(200),
        cell("url", "profile url", "linkedin", "linkedin url").takeIf { it.startsWith("https://") || it.startsWith("http://") }.orEmpty().take(500),
        cell("city", "location").take(200), day(cell("birthday", "date of birth")), day(cell("connected on")), cell("notes", "note"),
    )
}

/** "05 Mar 2024" or "2024-03-05". Other ways to write a day can mean two things, so they are left out. */
private fun day(s: String): LocalDate? {
    Regex("(\\d{4})-(\\d{2})-(\\d{2})").matchEntire(s)?.destructured?.let { (y, m, d) -> return runCatching { LocalDate(y.toInt(), m.toInt(), d.toInt()) }.getOrNull() }
    val (d, m, y) = Regex("(\\d{1,2}) ([A-Za-z]{3})[a-z]* (\\d{4})").matchEntire(s)?.destructured ?: return null
    return runCatching { LocalDate(y.toInt(), Months.indexOf(m.lowercase()) + 1, d.toInt()) }.getOrNull()
}

/** The rows of a table in a text file. Text in quotes may hold separators and new lines. */
private fun tableRows(text: String, separator: Char): List<List<String>> {
    val rows = ArrayList<List<String>>(); var row = ArrayList<String>(); val cell = StringBuilder(); var quoted = false; var i = 0
    fun endRow() { row.add(cell.toString()); cell.clear(); if (row.any { it.isNotBlank() }) rows.add(row); row = ArrayList() }
    while (i < text.length && rows.size < MOST + 20) {
        val c = text[i]
        if (quoted) { if (c != '"') cell.append(c) else if (text.getOrNull(i + 1) == '"') { cell.append('"'); i++ } else quoted = false }
        else when (c) { '"' -> if (cell.isBlank()) { cell.clear(); quoted = true } else cell.append(c); separator -> { row.add(cell.toString()); cell.clear() }; '\n' -> endRow(); '\r' -> {}; else -> cell.append(c) }
        i++
    }
    endRow()
    return rows
}

/** Finds who is in the app already: by profile, number or email, or by the name when the company is the same or one of them has none. */
class AlreadyHere(people: List<Contact>) {
    private val links = people.flatMap { c -> c.links.map { plain(it.value) } }.toSet()
    private val emails = people.flatMap { c -> c.emails.map { it.trim().lowercase() } }.toSet()
    private val phones = people.flatMap { it.phones }.groupBy(::tail)
    private val names = people.groupBy { it.name.trim().lowercase() }
    private fun tail(n: String) = n.filter { it.isDigit() }.takeLast(7)
    private fun plain(link: String) = link.trim().lowercase().substringAfter("://").removePrefix("www.").substringBefore('?').trimEnd('/')
    fun has(p: FilePerson) = (p.link.isNotEmpty() && plain(p.link) in links) || (p.email.isNotEmpty() && p.email.lowercase() in emails) || (p.phone.isNotEmpty() && phones[tail(p.phone)].orEmpty().any { samePhone(it, p.phone) }) ||
        names[p.name.lowercase()].orEmpty().any { it.company.isBlank() || p.company.isBlank() || it.company.trim().equals(p.company, true) }
}
