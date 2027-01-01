package io.github.vedarathna.sociallink.rules

import io.github.vedarathna.sociallink.data.Contact
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.time.*
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlin.math.abs

/**
 * What one sentence about a talk seems to say. [unclear] holds the people for each name that several have, so the app can ask.
 * [next] is the day of something to do later, or null. It is only a guess: the person sees it and can change everything before it is saved.
 */
class Sentence(val people: List<String>, val unclear: List<List<String>>, val type: String, val missed: Boolean, val date: LocalDate, val next: LocalDate?)

private val Days = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")
private val Numbers = mapOf("a" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6)
/** From here on, the sentence is about later. */
private val Later = Regex("\\b(remind me|(call|ring|text|message|ping|get|ask) (him|her|them|back)\\b|need to|have to|i should|i must|promised|told .* i'?d|check on|follow up|give (it|on)\\b|tomorrow|next (week|month)|by (mon|tues|wednes|thurs|fri|satur|sun)day)")
private val Missed = Regex("\\b(no answer|no reply|not pick|n't pick|didnt pick|missed a call|not reachable|n't reach|busy tone)")
private val Kinds = listOf(
    "video call" to Regex("\\b(video|zoom|facetime|google meet)"),
    "message" to Regex("\\b(text(ed|s)?\\b|messag|whatsapp|e-?mail|voice note|wrote|dm\\b|sent me)"),
    "visit" to Regex("\\b(visited|dropped by|came over|(his|her|their) (place|house|home)|place on|went to see)"),
    "call" to Regex("\\b(call|phon|spoke|talk|rang|ring\\b|chat|pick)"),
    "meeting" to Regex("\\b(met|meet|saw|coffee|tea|lunch|dinner|breakfast|ran into|bumped|party|went)\\b"),
)
private val Word = Regex("[\\p{L}\\p{M}\\p{N}]+")

/** At most one letter is different, missing or added. */
private fun near(a: String, b: String): Boolean {
    if (abs(a.length - b.length) > 1) return false
    val same = a.commonPrefixWith(b).length
    return a.drop(same + 1) == b.drop(same + 1) || a.drop(same) == b.drop(same + 1) || a.drop(same + 1) == b.drop(same)
}

/** Reads a sentence such as "Had coffee with Meena yesterday, call her back on Friday". By fixed rules on the device: nothing is sent anywhere. */
fun readSentence(text: String, s: Snapshot, today: LocalDate): Sentence {
    val all = s.contacts.filter { !it.archived }
    val low = text.lowercase().replace('’', '\'').replace(Regex("'s\\b"), "")
    val (sure, unclear) = whoIsIn(low, all)
    val cut = Later.find(low)?.range?.first ?: low.length
    val past = low.substring(0, cut); val later = low.substring(cut)
    val type = Kinds.firstOrNull { it.second.containsMatchIn(past) }?.first ?: "call"
    return Sentence(sure, unclear, type, Missed.containsMatchIn(low), dayBefore(past, today), if (later.isEmpty()) null else dayAfter(later, today))
}

private fun whoIsIn(low: String, all: List<Contact>): Pair<List<String>, List<List<String>>> {
    val words = Word.findAll(low).map { it.value }.toList()
    val line = " " + words.joinToString(" ") + " "
    fun parts(c: Contact) = Word.findAll(c.name.lowercase()).map { it.value }.toList()
    val found = ArrayList<Pair<Int, String>>(); val unclear = ArrayList<List<String>>(); val used = HashSet<Int>()
    // A full name is clear, also when others share the first name.
    for ((c, name) in all.map { it to parts(it) }.filter { it.second.size > 1 }.sortedByDescending { it.second.size }) {
        val at = words.indices.firstOrNull { i -> i + name.size <= words.size && (i until i + name.size).none { it in used } && words.subList(i, i + name.size) == name } ?: continue
        found += at to c.id; used += at until at + name.size
    }
    val names = all.map { Triple(it, parts(it), it.nick.trim().lowercase()) }
    words.forEachIndexed { i, w ->
        if (i in used || w.length < 3) return@forEachIndexed
        val hits = names.filter { it.third == w }.ifEmpty { names.filter { it.second.firstOrNull() == w } }
            .ifEmpty { if (w.length > 3) names.filter { w in it.second } else emptyList() }
            .ifEmpty { if (w.length > 4) names.filter { n -> n.second.firstOrNull()?.let { it.length > 3 && near(it, w) } == true } else emptyList() }
            .map { it.first.id }
        if (hits.size == 1) found += i to hits[0] else if (hits.size > 1 && hits !in unclear) unclear += hits
    }
    // A nickname of two words, such as "big brother".
    for ((c, _, nick) in names) if (' ' in nick && " $nick " in line) found += 0 to c.id
    val sure = found.sortedBy { it.first }.map { it.second }.distinct()
    return sure to unclear.filter { u -> u.none { it in sure } }
}

private fun number(s: String) = s.toIntOrNull() ?: Numbers[s]
private fun weekday(t: String): Int? = Days.indices.firstOrNull { Regex("\\b${Days[it]}\\b").containsMatchIn(t) }?.plus(1)

private fun dayBefore(t: String, today: LocalDate): LocalDate {
    if ("day before yesterday" in t) return today.minusDays(2)
    if (Regex("\\b(yesterday|last night)\\b").containsMatchIn(t)) return today.minusDays(1)
    Regex("\\b(\\w+) (day|week)s? (ago|back)\\b").find(t)?.let { m -> number(m.groupValues[1])?.takeIf { it in 1..60 }?.let { return today.minusDays(it * if (m.groupValues[2] == "week") 7 else 1) } }
    if (Regex("\\blast week\\b").containsMatchIn(t)) return today.minusDays(7)
    if ("weekend" in t) return today.minusDays((today.dayOfWeek.isoDayNumber).let { if (it == 7) 7 else it })
    Regex("\\bon the (\\d{1,2})(st|nd|rd|th)?\\b").find(t)?.let { m ->
        val day = m.groupValues[1].toInt()
        (0..61).map { today.minusDays(it) }.firstOrNull { it.day == day }?.let { return it }
    }
    weekday(t)?.let { d -> return today.minusDays((today.dayOfWeek.isoDayNumber - d).mod(7).let { if (it == 0) 7 else it }) }
    return today
}

private fun dayAfter(t: String, today: LocalDate): LocalDate {
    if ("day after tomorrow" in t) return today.plusDays(2)
    if ("tomorrow" in t) return today.plusDays(1)
    if (Regex("\\b(today|tonight)\\b").containsMatchIn(t)) return today
    Regex("\\bin (\\w+) (day|week|month)s?\\b").find(t)?.let { m -> number(m.groupValues[1])?.takeIf { it in 1..60 }?.let { return today.plusDays(it * when (m.groupValues[2]) { "week" -> 7; "month" -> 30; else -> 1 }) } }
    if ("next week" in t) return today.plusDays(7)
    if ("next month" in t) return today.plusDays(30)
    if ("weekend" in t) return today.plusDays((6 - today.dayOfWeek.isoDayNumber).mod(7).let { if (it == 0) 7 else it })
    Regex("\\b(on|by) the (\\d{1,2})(st|nd|rd|th)?\\b").find(t)?.let { m ->
        val day = m.groupValues[2].toInt()
        (1..62).map { today.plusDays(it) }.firstOrNull { it.day == day }?.let { return it }
    }
    weekday(t)?.let { d -> return today.plusDays((d - today.dayOfWeek.isoDayNumber).mod(7).let { if (it == 0) 7 else it }) }
    // Something is to be done, but no day was said.
    return today.plusDays(1)
}
