package io.github.vedarathna.sociallink.rules

import io.github.vedarathna.sociallink.data.*
import kotlinx.datetime.LocalDate

/** What is good to know before talking to [person], from what is already in the app. */
class Brief(
    val person: Contact,
    /** The latest talks, newest first. */
    val talks: List<Interaction>,
    /** Open reminders and promises, soonest first. */
    val open: List<Event>,
    /** Birthdays and other days in the next month. */
    val dates: List<DateItem>,
    val gifts: List<String>,
    val partners: List<String>,
    val children: List<String>,
    /** The last lines of the notes, newest first. */
    val notes: List<String>,
) {
    val isEmpty get() = talks.isEmpty() && open.isEmpty() && dates.isEmpty() && gifts.isEmpty() && partners.isEmpty() && children.isEmpty() && notes.isEmpty() && person.likes.isBlank()
}

fun briefOf(s: Snapshot, rules: Rules, family: Family, c: Contact): Brief {
    val you = ME
    fun names(ids: Collection<String>) = ids.filter { it != you }.mapNotNull { s.contact(it)?.first }
    return Brief(
        c, s.interactionsWith(c.id).filter { !it.missed }.take(3),
        s.eventsWith(c.id).filter { it.reminder && it.status.isEmpty() && it.date != null },
        rules.upcomingDates(31).filter { it.contact.id == c.id },
        s.giftsFor(c.id).filter { it.given.isEmpty() }.map { it.text }.take(3),
        names(family.partnersOf(c.id)), names(family.childrenOf(c.id)),
        c.notes.lines().map { it.trim() }.filter { it.isNotEmpty() }.takeLast(3).reversed(),
    )
}

/** Meetings of the phone's calendar that are today, not over yet, and with someone in the app. */
fun meetingsAhead(events: List<PhoneEvent>, s: Snapshot, today: LocalDate, clock: String): List<ToLog> {
    val who = EventPeople(s)
    return events.filter { !it.allDay && it.start == today && it.time > clock }.sortedBy { it.time }.mapNotNull { e -> who.of(e).ifEmpty { null }?.let { ToLog(e, it) } }
}
