package io.github.vedarathna.sociallink.rules

import kotlinx.serialization.Serializable
import java.io.ByteArrayOutputStream

/** A person someone sent as a contact card (vCard). [birthday] is "1990-01-15", with the year 1900 when the card has none. */
@Serializable data class ContactCard(val name: String, val phone: String = "", val email: String = "", val work: String = "", val birthday: String = "")

/** Reads the people in a .vcf file, versions 2.1 to 4. Parts this app has no place for are skipped. */
fun readContactCards(text: String): List<ContactCard> =
    Regex("(?is)BEGIN:VCARD(.*?)END:VCARD").findAll(text).mapNotNull { oneCard(it.groupValues[1]) }.toList()

private class CardLine(val name: String, val params: String, val value: String)

private fun oneCard(text: String): ContactCard? {
    // A line that starts with a space goes on from the one before. In quoted-printable text, "=" at the end does the same.
    val lines = ArrayList<String>()
    for (l in text.lines()) when {
        lines.isNotEmpty() && (l.startsWith(" ") || l.startsWith("\t")) -> lines[lines.lastIndex] += l.drop(1)
        lines.isNotEmpty() && lines.last().endsWith("=") && "QUOTED-PRINTABLE" in lines.last().substringBefore(':').uppercase() -> lines[lines.lastIndex] = lines.last().dropLast(1) + l
        else -> lines += l
    }
    val all = lines.mapNotNull { l ->
        val head = l.substringBefore(':', "").ifEmpty { return@mapNotNull null }.uppercase()
        val value = l.substringAfter(':').let { if ("QUOTED-PRINTABLE" in head) unquote(it) else it }
        CardLine(head.substringBefore(';').substringAfterLast('.'), head.substringAfter(';', ""), value.trim())
    }
    fun get(name: String) = all.firstOrNull { it.name == name && it.value.isNotEmpty() }?.value ?: ""
    val name = plain(get("FN")).ifEmpty { parts(get("N")).let { n -> listOf(3, 1, 2, 0, 4).mapNotNull { n.getOrNull(it) }.filter { it.isNotBlank() }.joinToString(" ") } }.ifEmpty { plain(get("ORG").replace(';', ' ')).trim() }
    val phones = all.filter { it.name == "TEL" && it.value.isNotEmpty() }
    val phone = (phones.firstOrNull { "CELL" in it.params } ?: phones.firstOrNull())?.value?.removePrefix("tel:") ?: ""
    if (name.isEmpty() && phone.isEmpty()) return null
    val work = listOf(plain(get("TITLE")), parts(get("ORG")).filter { it.isNotBlank() }.joinToString(", ")).filter { it.isNotBlank() }.joinToString(", ")
    return ContactCard(name.take(200), phone.take(60), plain(get("EMAIL")).take(200), work.take(200), birthday(get("BDAY")))
}

/** Splits "family;given" at each ";" that is not escaped. */
private fun parts(s: String) = s.split(Regex("(?<!\\\\);")).map(::plain)
private fun plain(s: String) = s.replace(Regex("\\\\[nN]"), " ").replace(Regex("\\\\(.)"), "$1").trim()

private fun birthday(s: String): String {
    val (y, m, d) = Regex("^(\\d{4}|--)-?(\\d{2})-?(\\d{2})").find(s)?.destructured ?: return ""
    val year = if (y == "--") if (m == "02" && d == "29") "1896" else "1900" else y
    return "$year-$m-$d".takeIf { runCatching { java.time.LocalDate.parse(it) }.isSuccess } ?: ""
}

private fun unquote(s: String): String {
    val out = ByteArrayOutputStream()
    var i = 0
    while (i < s.length) {
        val hex = if (s[i] == '=' && i + 2 < s.length) s.substring(i + 1, i + 3).toIntOrNull(16) else null
        if (hex != null) { out.write(hex); i += 3 } else { out.write(s[i].toString().toByteArray()); i++ }
    }
    return out.toString("UTF-8")
}
