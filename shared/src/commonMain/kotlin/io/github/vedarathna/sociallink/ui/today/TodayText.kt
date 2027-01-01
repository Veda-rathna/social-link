package io.github.vedarathna.sociallink.ui.today

import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.data.Contact
import io.github.vedarathna.sociallink.data.Event
import io.github.vedarathna.sociallink.data.PhoneSettings
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.rules.draftMessage
import io.github.vedarathna.sociallink.rules.toneOf
import io.github.vedarathna.sociallink.rules.tongueOf
import io.github.vedarathna.sociallink.rules.DateItem
import io.github.vedarathna.sociallink.rules.TodayItem
import io.github.vedarathna.sociallink.rules.daysBetween
import kotlinx.datetime.LocalDate
import io.github.vedarathna.sociallink.time.*

// The words for a Today item. Plain functions, so the screens and the widget say the same thing.

/** How many of each kind are in a list, for "1 birthday, 3 people to call". */
data class Counts(val birthdays: Int, val anniversaries: Int, val days: Int, val events: Int, val missed: Int, val toCall: Int, val reminders: Int = 0)

fun counts(list: List<TodayItem>): Counts {
    val dates = list.filterIsInstance<TodayItem.Date>().map { it.item.date.key }
    return Counts(
        dates.count { it == "bday" }, dates.count { it == "anniv" }, dates.count { it != "bday" && it != "anniv" },
        list.count { it is TodayItem.Upcoming }, list.count { it is TodayItem.MissedEvent || it is TodayItem.MissedCall }, list.count { it is TodayItem.CatchUp }, list.count { it is TodayItem.Reminder },
    )
}

fun summaryText(c: Counts): String = listOf(
    Res.plurals.sum_birthdays to c.birthdays, Res.plurals.sum_anniversaries to c.anniversaries, Res.plurals.sum_days to c.days,
    Res.plurals.sum_reminders to c.reminders, Res.plurals.sum_events to c.events, Res.plurals.sum_missed to c.missed, Res.plurals.sum_call to c.toCall,
).filter { it.second > 0 }.joinToString(", ") { text(it.first, it.second, it.second) }

/** The person a card is about, when it is about one. */
fun personOf(data: Snapshot, item: TodayItem): Contact? = when (item) {
    is TodayItem.Date -> item.item.contact
    is TodayItem.CatchUp -> item.contact
    is TodayItem.Reminder -> item.event.people.singleOrNull()?.let { data.contact(it) }
    is TodayItem.MissedCall -> item.interaction.people.firstNotNullOfOrNull { data.contact(it) }
    else -> null
}

fun itemTitle(data: Snapshot, item: TodayItem): String = when (item) {
    is TodayItem.Date -> item.item.contact.name
    is TodayItem.Upcoming -> item.event.title
    is TodayItem.Reminder -> item.event.title
    is TodayItem.MissedEvent -> item.event.title
    is TodayItem.MissedCall -> data.names(item.interaction.people).ifEmpty { text(Res.string.someone) }
    is TodayItem.CatchUp -> item.contact.name
}

/** "today", "yesterday", "in 5 days", "3 days ago": used inside a sentence. */
fun dayWords(today: LocalDate, d: LocalDate): String {
    val n = daysBetween(today, d)
    return when (n) {
        0 -> text(Res.string.today_word).lowercase()
        1 -> text(Res.string.tomorrow).lowercase()
        -1 -> text(Res.string.yesterday).lowercase()
        else -> if (n > 0) text(Res.plurals.in_days, n, n).replaceFirstChar { it.lowercase() } else text(Res.plurals.days_ago, -n, -n)
    }
}

fun dayMonth(d: LocalDate): String = formatDate(d, "d MMM")

fun timeText(saved: String): String = parseTime(saved)?.let { formatTime(it, if (uses24Hours()) "HH:mm" else "h:mm a") } ?: saved

private fun dateLine(today: LocalDate, d: DateItem): String {
    val head = if (d.daysLeft == 0) text(Res.string.date_today, d.date.label)
    else text(Res.string.date_later, d.date.label, dayWords(today, d.on), dayMonth(d.on))
    val years = d.years ?: return head
    return head + ", " + text(if (d.isBirthday) Res.plurals.turns else Res.plurals.years, years, years)
}

/** The one line under the title. */
fun itemDetail(today: LocalDate, item: TodayItem): String = when (item) {
    is TodayItem.Date -> dateLine(today, item.item)
    is TodayItem.Upcoming -> listOf(
        dayWords(today, item.event.date!!).replaceFirstChar { it.uppercase() },
        if (item.event.time.isEmpty()) "" else timeText(item.event.time), item.event.place,
    ).filter { it.isNotEmpty() }.joinToString(", ")
    is TodayItem.Reminder -> listOf(text(Res.string.reminder_when, dayWords(today, item.event.date!!)), if (item.event.time.isEmpty()) "" else timeText(item.event.time))
        .filter { it.isNotEmpty() }.joinToString(", ")
    is TodayItem.MissedEvent -> text(Res.string.did_it_happen, dayWords(today, item.event.date!!))
    is TodayItem.MissedCall -> text(Res.string.no_answer, dayWords(today, item.interaction.date!!))
    is TodayItem.CatchUp -> when (val n = item.daysSince) {
        null -> text(Res.string.no_talk)
        0 -> text(Res.string.last_talked_today)
        else -> text(Res.plurals.last_talked, n, n)
    }
}

/** A second line: who a reminder is about, gift ideas for a date, or the note of a missed call. Empty when there is none. */
fun itemExtra(data: Snapshot, item: TodayItem): String = when (item) {
    is TodayItem.Reminder -> listOf(data.names(item.event.people), promiseText(item.event)).filter { it.isNotEmpty() }.joinToString(" · ")
    is TodayItem.Date -> if (item.gifts.isEmpty()) "" else text(Res.string.gift_ideas, item.gifts.joinToString(", "))
    is TodayItem.MissedCall -> item.interaction.note
    else -> ""
}

/** The ready-written message for a birthday, anniversary or other day, as the person last chose it to sound. */
fun wishText(dateKey: String, first: String, phone: PhoneSettings = PhoneSettings()): String =
    draftMessage(dateKey, first, toneOf(phone.tone), tongueOf(phone.tongue))

/** "You promised this", when a reminder is about a promise. */
fun promiseText(e: Event): String = when (e.promise) { "me" -> text(Res.string.promise_me); "them" -> text(Res.string.promise_them); else -> "" }
