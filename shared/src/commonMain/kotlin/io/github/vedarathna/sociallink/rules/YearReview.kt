package io.github.vedarathna.sociallink.rules

import io.github.vedarathna.sociallink.data.*
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number

/** One year of keeping in touch. */
class YearReview(
    val year: Int, val talks: Int, val people: Int,
    /** The people talked to most, with the number of talks. */
    val most: List<Pair<Contact, Int>>,
    /** Talked to at least three times in the first half of the year, and not at all in its last 90 days. */
    val drifted: List<Contact>,
    /** Talked to again after half a year or more without a talk. */
    val back: List<Contact>,
    val added: Int, val gifts: Int, val memories: Int,
    /** 1 to 12, or null without a talk. */
    val busiest: Int?,
)

fun yearReview(s: Snapshot, year: Int, today: LocalDate): YearReview {
    val end = minOf(LocalDate(year, 12, 31), today)
    val talks = s.interactions.filter { !it.missed && it.date!!.year == year && it.date <= end }
    val counts = HashMap<String, Int>()
    for (x in talks) for (p in x.people.distinct()) if (s.contact(p) != null) counts[p] = (counts[p] ?: 0) + 1
    val drifted = ArrayList<Pair<Contact, Int>>(); val back = ArrayList<Contact>()
    for (id in counts.keys) {
        val c = s.contact(id)!!
        val days = s.interactionsWith(id).filter { !it.missed && it.date!! <= end }.map { it.date!! }.distinct().sorted()
        val early = days.count { it.year == year && it.month.number <= 6 }
        if (!c.archived && early >= 3 && daysBetween(days.last(), end) > 90) drifted += c to early
        if (days.zipWithNext().any { (a, b) -> b.year == year && daysBetween(a, b) >= 182 }) back += c
    }
    return YearReview(
        year, talks.size, counts.size,
        counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { s.contact(it.key)!!.name }).take(5).map { s.contact(it.key)!! to it.value },
        drifted.sortedByDescending { it.second }.take(5).map { it.first }, back.sortedBy { it.name }.take(5),
        s.contacts.count { c -> c.added?.let { io.github.vedarathna.sociallink.time.localTimeOf(it).date.year == year } == true },
        s.gifts.count { parseDate(it.given)?.year == year }, s.memories.count { it.date?.year == year },
        talks.groupingBy { it.date!!.month.number }.eachCount().maxByOrNull { it.value }?.key,
    )
}

/** The year Today offers to look back on, in the last days of December and the first of January. */
fun reviewYear(today: LocalDate): Int? = when {
    today.month.number == 12 && today.day >= 20 -> today.year
    today.month.number == 1 && today.day <= 15 -> today.year - 1
    else -> null
}
