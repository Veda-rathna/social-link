package io.github.vedarathna.sociallink.rules

import kotlinx.datetime.daysUntil
import kotlinx.datetime.number
import io.github.vedarathna.sociallink.time.*
import io.github.vedarathna.sociallink.data.Cat
import io.github.vedarathna.sociallink.data.Contact
import io.github.vedarathna.sociallink.data.Event
import io.github.vedarathna.sociallink.data.Interaction
import io.github.vedarathna.sociallink.data.Settings
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.data.SpecialDate
import kotlinx.datetime.LocalDate

/** Days between two dates. Negative when [to] is earlier. */
fun daysBetween(from: LocalDate, to: LocalDate): Int = from.daysUntil(to)

/** The next time a yearly date comes round, today included. 29 February becomes 1 March in other years. */
fun nextOccurrence(date: LocalDate, today: LocalDate): LocalDate {
    fun inYear(y: Int) = if (date.month.number == 2 && date.day == 29 && !isLeapYear(y)) LocalDate(y, 3, 1) else LocalDate(y, date.month.number, date.day)
    val n = inYear(today.year)
    return if (n < today) inYear(today.year + 1) else n
}

/** A birthday, anniversary or special day that is coming up. */
class DateItem(val contact: Contact, val date: SpecialDate, val on: LocalDate, val daysLeft: Int) {
    /** The age or number of years on that day, or null when the year is not known (saved as 1900). */
    val years: Int? = (on.year - date.date.year).takeIf { date.date.year > 1900 && it > 0 }
    val isBirthday get() = date.key == "bday"
    val key = contact.id + "|" + date.key + "|" + on.year
}

/** Something on Today that needs an answer. */
sealed interface TodayItem {
    val key: String
    class Date(val item: DateItem, val gifts: List<String>) : TodayItem { override val key = item.key }
    class Upcoming(val event: Event, val daysLeft: Int) : TodayItem { override val key = "ev|" + event.id }
    /** [daysLeft] is negative when the reminder is overdue. */
    class Reminder(val event: Event, val daysLeft: Int) : TodayItem { override val key = "re|" + event.id }
    class MissedEvent(val event: Event) : TodayItem { override val key = "me|" + event.id }
    class MissedCall(val interaction: Interaction) : TodayItem { override val key = "mi|" + interaction.id }
    /** [daysSince] is null when no talk was ever logged. */
    class CatchUp(val contact: Contact, val daysSince: Int?, val goal: Int) : TodayItem { override val key = "kt|" + contact.id }
}

/** What the Today screen can be limited to. */
enum class TodayFilter { ALL, BIRTHDAYS, EVENTS, RECONNECT, REMINDERS }

/** All decisions about who and what is due. No Android code, so it can be tested quickly. */
class Rules(val s: Snapshot, val today: LocalDate) {
    val settings: Settings = s.settings

    /** A person's categories, most important first (the user can change the order). */
    fun ranked(c: Contact): List<Cat> = c.cats.sortedBy { settings.catOrder.indexOf(it) }
    fun topCat(c: Contact): Cat = ranked(c).firstOrNull() ?: Cat.FRIEND

    /** Goal in days between talks. 0 = no reminders for this person. */
    fun keepDays(c: Contact): Int {
        val own = c.keep.toDoubleOrNull()?.toInt()
        return if (own != null && own >= 0 && c.keep.isNotBlank()) own else settings.keepDays(topCat(c))
    }

    /** Days since the last logged talk, counted from when the person was added if there is none. Null = nothing known. */
    fun daysSince(c: Contact): Int? {
        val last = s.lastTalked(c.id) ?: c.added?.let { localTimeOf(it).date }
        return last?.let { daysBetween(it, today).coerceAtLeast(0) }
    }
    /** The days that count towards the goal: not those of a pause, and until the first talk also [Contact.wait]. */
    private fun since(c: Contact): Int {
        val last = s.lastTalked(c.id)
        val days = daysSince(c) ?: return 999
        val from = last ?: c.added!!.let { localTimeOf(it).date }
        return (days - pausedSince(from) - if (last == null) c.wait else 0).coerceAtLeast(0)
    }
    /** Today is in a pause: nobody is late. */
    val paused: Boolean = settings.pauseFrom != null && settings.pauseTo != null && today >= settings.pauseFrom && today <= settings.pauseTo
    /** Days of the pause after [from], up to today. */
    private fun pausedSince(from: LocalDate): Int {
        val a = settings.pauseFrom ?: return 0
        val b = settings.pauseTo ?: return 0
        return (daysBetween(maxOf(a, from.plusDays(1)), minOf(b, today)) + 1).coerceAtLeast(0)
    }
    fun isLate(c: Contact): Boolean = !paused && keepDays(c).let { it > 0 && since(c) > it }

    /** How full a person's bar is: 0 just after a talk, 1 when the goal is reached. Always 0 without a goal. */
    fun fill(c: Contact): Float = keepDays(c).let { if (it > 0) (since(c).toFloat() / it).coerceAtMost(1f) else 0f }

    /** People whose time comes next: at least halfway to their goal and not over it, closest first. */
    fun nextInLine(): List<Contact> = if (paused) emptyList() else s.contacts.filter { !it.archived && !isLate(it) && fill(it) >= 0.5f }.sortedWith(compareByDescending<Contact> { fill(it) }.thenBy { it.name.lowercase() })

    /** How many different people were talked to in the last seven days. */
    fun talkedThisWeek(): Int = s.interactions.filter { !it.missed && it.date != null && daysBetween(it.date, today) in 0..6 }.flatMap { it.people }.distinct().count { s.contact(it) != null }

    /** Birthdays and other dates in the next [days] days, soonest first. */
    fun upcomingDates(days: Int): List<DateItem> = s.contacts.flatMap { c ->
        c.dates.mapNotNull { d -> nextOccurrence(d.date, today).let { on -> daysBetween(today, on).takeIf { it <= days }?.let { DateItem(c, d, on, it) } } }
    }.sortedBy { it.daysLeft }

    fun nextDate(c: Contact): DateItem? = c.dates.map { d -> nextOccurrence(d.date, today).let { DateItem(c, d, it, daysBetween(today, it)) } }.minByOrNull { it.daysLeft }

    private fun hidden(key: String): Boolean = s.reminderState(key)?.let { it.done || (it.snooze != null && it.snooze > today) } ?: false

    /** Dates inside their reminder window that are not done or snoozed. */
    fun dueDates(): List<TodayItem.Date> {
        val far = (settings.offsets + s.contacts.flatMap { it.offsets }).maxOrNull() ?: 0
        return upcomingDates(maxOf(far, 14)).filter { d ->
            val offs = d.contact.offsets.ifEmpty { settings.offsets }
            val giftTime = d.date.key in listOf("bday", "anniv") && d.daysLeft <= 14 && !hidden("gift|" + d.key) && s.giftsFor(d.contact.id).any { it.given.isEmpty() }
            !hidden(d.key) && (d.daysLeft <= (offs.maxOrNull() ?: 0) || giftTime)
        }.map { d -> TodayItem.Date(d, s.giftsFor(d.contact.id).filter { it.given.isEmpty() }.take(3).map { it.text }) }
    }

    fun dueEvents(): List<TodayItem.Upcoming> = s.events.filter { !it.reminder }.mapNotNull { e ->
        val left = e.date?.let { daysBetween(today, it) } ?: return@mapNotNull null
        val far = e.remind ?: (settings.eventOffsets.maxOrNull() ?: 0)
        if (left < 0 || e.status.isNotEmpty() || left > far || hidden("ev|" + e.id)) null else TodayItem.Upcoming(e, left)
    }.sortedBy { it.daysLeft }

    /** Reminders for today and overdue ones, oldest first. They stay until they are marked as done. */
    fun dueReminders(): List<TodayItem.Reminder> = s.events.filter { it.reminder && it.status.isEmpty() && it.date != null && it.date <= today && !hidden("ev|" + it.id) }
        .map { TodayItem.Reminder(it, daysBetween(today, it.date!!)) }

    /** Past events nobody confirmed (last 120 days) and missed calls not followed up, newest first. */
    fun missed(): List<TodayItem> {
        val ev = s.events.filter { e -> !e.reminder && e.date != null && e.date < today && daysBetween(e.date, today) <= 120 && e.status != "met" && e.status != "skipped" }.map { it.date!! to TodayItem.MissedEvent(it) }
        val calls = s.interactions.filter { it.missed && !it.resolved }.map { it.date!! to TodayItem.MissedCall(it) }
        return (ev + calls).sortedByDescending { it.first }.map { it.second }
    }

    /** People past their keep-in-touch goal, most overdue first. */
    fun toCatchUp(): List<TodayItem.CatchUp> = s.contacts.filter { !it.archived && isLate(it) }
        .filter { c -> s.catchUpState(c.id)?.snooze?.let { it > today } != true }
        .sortedByDescending { since(it).toDouble() / keepDays(it) }
        .map { TodayItem.CatchUp(it, s.lastTalked(it.id)?.let { d -> daysBetween(d, today) }, keepDays(it)) }

    /** The Today list: what is today, then missed items, then at most [people] people to call. Later dates are under "Coming up". */
    fun todayList(people: Int = 3): List<TodayItem> {
        val dates = dueDates().filter { it.item.daysLeft == 0 }
        val missed = missed().take(3)
        return dates + dueReminders() + dueEvents().filter { it.daysLeft == 0 } + missed + catchUpBesides(dates + missed).take(people)
    }

    /** Everything of one kind that needs an answer now. ALL has every person to call, not only the first few. */
    fun dueNow(filter: TodayFilter): List<TodayItem> {
        val dates = dueDates().filter { it.item.daysLeft == 0 }
        val events = dueEvents().filter { it.daysLeft == 0 }
        val (calls, open) = missed().partition { it is TodayItem.MissedCall }
        return when (filter) {
            TodayFilter.ALL -> dates + dueReminders() + events + calls + open + toCatchUp()
            TodayFilter.BIRTHDAYS -> dates
            TodayFilter.EVENTS -> events + open
            TodayFilter.RECONNECT -> calls + catchUpBesides(calls)
            TodayFilter.REMINDERS -> dueReminders()
        }
    }

    /** What is ahead for one kind. A filter looks further than the short list under ALL. */
    fun ahead(filter: TodayFilter): List<TodayItem> = when (filter) {
        TodayFilter.ALL -> comingUp()
        TodayFilter.BIRTHDAYS -> comingUp(60).filterIsInstance<TodayItem.Date>()
        TodayFilter.EVENTS -> comingUp(60).filterIsInstance<TodayItem.Upcoming>()
        TodayFilter.RECONNECT -> emptyList()
        TodayFilter.REMINDERS -> comingUp(366).filterIsInstance<TodayItem.Reminder>()
    }

    /** People to name in the morning notification: not those whose birthday today it already mentions. */
    fun toCall(): List<TodayItem.CatchUp> = catchUpBesides(dueDates())

    /** Everyone to call, besides those a card for today or a missed call already asks for. */
    fun callList(): List<TodayItem.CatchUp> = catchUpBesides(dueDates() + missed())

    /** How many things are waiting in total, more than [todayList] shows. */
    fun waiting(): Int {
        val others = dueDates() + dueReminders() + dueEvents() + missed()
        return others.size + catchUpBesides(others).size
    }

    /** One card for each person: a birthday today or a missed call already asks to call them. */
    private fun catchUpBesides(others: List<TodayItem>): List<TodayItem.CatchUp> {
        val shown = others.flatMap {
            when (it) {
                is TodayItem.Date -> if (it.item.daysLeft == 0) listOf(it.item.contact.id) else emptyList()
                is TodayItem.MissedCall -> it.interaction.people
                else -> emptyList()
            }
        }
        return toCatchUp().filter { it.contact.id !in shown }
    }

    /** Everything in the next [days] days after today: dates and events, soonest first. */
    fun comingUp(days: Int = 14): List<TodayItem> {
        val d = upcomingDates(days).filter { it.daysLeft > 0 }.map { it.daysLeft to TodayItem.Date(it, s.giftsFor(it.contact.id).filter { g -> g.given.isEmpty() }.take(3).map { g -> g.text }) }
        val e = s.events.filter { it.date != null && it.status.isEmpty() }.mapNotNull { ev -> daysBetween(today, ev.date!!).takeIf { it in 1..days }?.let { it to if (ev.reminder) TodayItem.Reminder(ev, it) else TodayItem.Upcoming(ev, it) } }
        return (d + e).sortedBy { it.first }.map { it.second }
    }

    /** What falls on one calendar day. */
    fun datesOn(day: LocalDate): List<DateItem> = s.contacts.flatMap { c -> c.dates.filter { nextOccurrence(it.date, day) == day }.map { DateItem(c, it, day, daysBetween(today, day)) } }
    fun eventsOn(day: LocalDate): List<Event> = s.events.filter { it.date == day }

    /** Lines of the morning notification. Empty = send nothing. */
    fun morningLines(): List<String> = buildList {
        for (d in dueDates()) {
            val offs = d.item.contact.offsets.ifEmpty { settings.offsets }
            val what = d.item.date.label.lowercase()
            if (d.item.daysLeft in offs) add(if (d.item.daysLeft == 0) "Today is ${d.item.contact.name}'s $what" else "${d.item.contact.name}'s $what is in ${d.item.daysLeft} " + if (d.item.daysLeft == 1) "day" else "days")
            if (d.item.daysLeft in listOf(7, 2) && d.gifts.isNotEmpty()) add("Gift idea for ${d.item.contact.first}: ${d.gifts.take(2).joinToString(", ")}")
        }
        for (x in dueReminders()) add("Reminder: " + x.event.title + if (x.event.time.isEmpty() || x.daysLeft < 0) "" else " at " + x.event.time)
        for (e in dueEvents()) {
            val at = if (e.event.time.isEmpty()) "" else " at " + e.event.time
            val offs = e.event.remind?.let { listOf(it, 0) } ?: settings.eventOffsets
            if (e.daysLeft in offs) add(when (e.daysLeft) { 0 -> "Today: "; 1 -> "Tomorrow: "; else -> "In ${e.daysLeft} days: " } + e.event.title + at)
        }
        s.events.filter { !it.reminder && it.date == today.minusDays(1) && it.status.isEmpty() }.forEach { add("Did \"${it.title}\" happen yesterday?") }
        val calls = toCall().take(3)
        if (calls.isNotEmpty() && settings.digest) add("Good to call: " + calls.joinToString(", ") { it.contact.first })
    }
}

/**
 * The number to use in a WhatsApp link: digits only, with country code.
 * [countryCode] such as "91" is added when the number has none. Null = the number is unclear and the user should check it.
 */
fun whatsAppNumber(phone: String, countryCode: String): String? {
    val t = phone.trim()
    var d = t.filter { it.isDigit() }
    if (t.startsWith("+")) return d.takeIf { it.length in 8..15 }
    if (d.startsWith("00")) return d.drop(2).takeIf { it.length in 8..15 }
    val cc = countryCode.filter { it.isDigit() }
    if (cc.isNotEmpty() && d.startsWith(cc) && d.length - cc.length >= 10) return d.takeIf { it.length <= 15 }
    d = d.trimStart('0')
    return if (cc.isEmpty() || d.length !in 6..12) null else (cc + d).takeIf { it.length in 8..15 }
}

/** The same phone number written in different ways ends in the same digits. */
fun samePhone(a: String, b: String): Boolean {
    val x = a.filter { it.isDigit() }.takeLast(9); val y = b.filter { it.isDigit() }.takeLast(9)
    return x.length >= 7 && x == y
}
