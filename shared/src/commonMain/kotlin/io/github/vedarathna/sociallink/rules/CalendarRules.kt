package io.github.vedarathna.sociallink.rules

import kotlinx.datetime.number
import io.github.vedarathna.sociallink.time.*
import io.github.vedarathna.sociallink.data.*
import kotlinx.datetime.LocalDate

// What goes from the app into the phone's calendar, and which people an event of that calendar is about.

/** Marks an entry as this app's own, so that a new phone or a new installation finds it again and does not add it twice. */
private const val MARK = "sociallink:"
fun entryKey(description: String?): String? = description?.substringAfterLast(MARK, "")?.takeWhile { !it.isWhitespace() }?.ifEmpty { null }

/** One thing the app adds to the phone's calendar. [rule] is how it repeats, or empty. */
class CalendarEntry(val key: String, val title: String, val day: LocalDate, val time: String = "", val place: String = "", val notes: String = "", val rule: String = "") {
    val description get() = listOf(notes, "Added by Social Link", MARK + key).filter { it.isNotEmpty() }.joinToString("\n")
    /** Changes when the entry has to be written again. A yearly day starts in the current year, which alone is no change. */
    val hash: String get() = listOf(title, if (rule.isEmpty()) day.toString() else day.toString().substring(5), time, place, notes, rule).joinToString("\u0001").hashCode().toString(36)
}

/** Every birthday and other yearly day, and the user's own events and reminders. Sample people stay out of the real calendar. */
fun calendarEntries(s: Snapshot, today: LocalDate, dates: Boolean, events: Boolean): List<CalendarEntry> = buildList {
    if (dates) for (c in s.contacts) if (!c.archived && SAMPLE !in c.id) for (d in c.dates) {
        val leap = d.date.month.number == 2 && d.date.day == 29
        val day = if (leap) LocalDate(today.year, 3, 1).minusDays(1) else d.date.withYear(today.year)
        val title = when (d.key) { "bday" -> c.name + "'s birthday"; "anniv" -> c.name + "'s anniversary"; else -> c.name + ": " + d.label }
        // Below 1900 the year is not known.
        val since = d.date.year.takeIf { it > 1900 }?.let { (if (d.key == "bday") "Born in " else "Since ") + it }.orEmpty()
        add(CalendarEntry(c.id + ":" + d.key, title, day, notes = since, rule = if (leap) "FREQ=YEARLY;BYMONTH=2;BYMONTHDAY=-1" else "FREQ=YEARLY"))
    }
    if (events) for (e in s.events) {
        val day = e.date ?: continue
        if (SAMPLE in e.id || e.status == "skipped" || e.title.isBlank()) continue
        val with = s.names(e.people)
        add(CalendarEntry(e.id, e.title, day, e.time.takeIf { t -> runCatching { kotlinx.datetime.LocalTime.parse(t) }.isSuccess }.orEmpty(), e.place, listOf(if (with.isEmpty()) "" else "With $with", e.notes).filter { it.isNotEmpty() }.joinToString("\n")))
    }
}

/** An entry this phone has added: the event it became, and what was written. */
data class Added(val event: String, val hash: String)
class CalendarPlan(val add: List<CalendarEntry>, val change: List<Pair<String, CalendarEntry>>, val remove: List<String>, val known: Map<String, Added>)

/**
 * Compares what should be in the calendar with what is there. [inside] is every event the calendar still has.
 * Something the user deleted in the calendar stays deleted until it changes here, and events of others are never touched.
 */
fun planCalendar(want: List<CalendarEntry>, known: Map<String, Added>, inside: Map<String, String?>, today: LocalDate): CalendarPlan {
    val marked = HashMap<String, String>(); inside.forEach { (id, key) -> if (key != null) marked[key] = marked[key]?.let { minOf(it, id) } ?: id }
    val add = ArrayList<CalendarEntry>(); val change = ArrayList<Pair<String, CalendarEntry>>(); val next = HashMap<String, Added>()
    for (e in want) {
        val old = known[e.key]
        val there = old?.event?.takeIf { it in inside } ?: marked[e.key]
        val past = e.rule.isEmpty() && e.day < today
        when {
            there != null -> { if (old?.hash != e.hash) change += there to e; next[e.key] = Added(there, e.hash) }
            old != null && (past || old.hash == e.hash) -> next[e.key] = old
            !past -> add += e
        }
    }
    val wanted = want.mapTo(HashSet()) { it.key }
    return CalendarPlan(add, change, known.filter { it.key !in wanted && it.value.event in inside }.map { it.value.event }, next)
}

private fun String.hasWord(word: String): Boolean = Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(word) + "(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE).containsMatchIn(this)

/** Who an event of the phone's calendar is with: by the email of a guest, the full name in the title, or a first name or nickname that only one person has. */
class EventPeople(s: Snapshot) {
    private val people = s.contacts.filter { !it.archived }
    private val byEmail = people.flatMap { c -> c.emails.map { it.trim().lowercase() }.distinct().map { it to c } }.groupBy({ it.first }, { it.second })
    private val short = people.flatMap { c -> setOf(c.first.lowercase(), c.nick.trim().lowercase()).filter { it.length >= 3 }.map { it to c } }.groupBy({ it.first }, { it.second }).filterValues { it.size == 1 }.mapValues { it.value[0] }
    fun of(e: PhoneEvent): List<Contact> {
        val guests = e.emails.flatMap { byEmail[it.trim().lowercase()].orEmpty() }
        val full = people.filter { it.name.trim().contains(' ') && e.title.hasWord(it.name.trim()) }
        // "Lunch with Arun Kumar" is not about another Arun.
        val rest = full.fold(e.title) { t, c -> t.replace(c.name.trim(), " ", ignoreCase = true) }
        return (guests + full + short.filterKeys { rest.contains(it, true) && rest.hasWord(it) }.values).distinctBy { it.id }
    }
}

/** A meeting from the calendar that is over but not logged yet. */
class ToLog(val event: PhoneEvent, val people: List<Contact>)
fun meetingsToLog(events: List<PhoneEvent>, s: Snapshot, today: LocalDate, clock: String, skip: Set<String>): List<ToLog> {
    val who = EventPeople(s)
    return events.filter { !it.allDay && it.key !in skip && it.start in today.minusDays(2)..today && (it.start < today || it.time <= clock) }.mapNotNull { e ->
        val people = who.of(e).filter { c -> s.interactionsWith(c.id).none { it.date == e.start && !it.missed } }
        if (people.isEmpty()) null else ToLog(e, people)
    }.sortedWith(compareByDescending<ToLog> { it.event.start }.thenByDescending { it.event.time })
}
