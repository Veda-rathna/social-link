package io.github.vedarathna.sociallink.ui.today

import android.content.Context
import android.text.format.DateFormat
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.Contact
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.rules.DateItem
import io.github.vedarathna.sociallink.rules.TodayItem
import io.github.vedarathna.sociallink.rules.daysBetween
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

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

fun summaryText(context: Context, c: Counts): String = listOf(
    R.plurals.sum_birthdays to c.birthdays, R.plurals.sum_anniversaries to c.anniversaries, R.plurals.sum_days to c.days,
    R.plurals.sum_reminders to c.reminders, R.plurals.sum_events to c.events, R.plurals.sum_missed to c.missed, R.plurals.sum_call to c.toCall,
).filter { it.second > 0 }.joinToString(", ") { context.resources.getQuantityString(it.first, it.second, it.second) }

/** The person a card is about, when it is about one. */
fun personOf(data: Snapshot, item: TodayItem): Contact? = when (item) {
    is TodayItem.Date -> item.item.contact
    is TodayItem.CatchUp -> item.contact
    is TodayItem.Reminder -> item.event.people.singleOrNull()?.let { data.contact(it) }
    is TodayItem.MissedCall -> item.interaction.people.firstNotNullOfOrNull { data.contact(it) }
    else -> null
}

fun itemTitle(context: Context, data: Snapshot, item: TodayItem): String = when (item) {
    is TodayItem.Date -> item.item.contact.name
    is TodayItem.Upcoming -> item.event.title
    is TodayItem.Reminder -> item.event.title
    is TodayItem.MissedEvent -> item.event.title
    is TodayItem.MissedCall -> data.names(item.interaction.people).ifEmpty { context.getString(R.string.someone) }
    is TodayItem.CatchUp -> item.contact.name
}

/** "today", "yesterday", "in 5 days", "3 days ago": used inside a sentence. */
fun dayWords(context: Context, today: LocalDate, d: LocalDate): String {
    val n = daysBetween(today, d)
    val r = context.resources
    return when (n) {
        0 -> context.getString(R.string.today_word).lowercase()
        1 -> context.getString(R.string.tomorrow).lowercase()
        -1 -> context.getString(R.string.yesterday).lowercase()
        else -> if (n > 0) r.getQuantityString(R.plurals.in_days, n, n).replaceFirstChar { it.lowercase() } else r.getQuantityString(R.plurals.days_ago, -n, -n)
    }
}

fun dayMonth(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))

fun timeText(context: Context, saved: String): String = runCatching {
    LocalTime.parse(saved).format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a", Locale.getDefault()))
}.getOrDefault(saved)

private fun dateLine(context: Context, today: LocalDate, d: DateItem): String {
    val r = context.resources
    val head = if (d.daysLeft == 0) context.getString(R.string.date_today, d.date.label)
    else context.getString(R.string.date_later, d.date.label, dayWords(context, today, d.on), dayMonth(d.on))
    val years = d.years ?: return head
    return head + ", " + r.getQuantityString(if (d.isBirthday) R.plurals.turns else R.plurals.years, years, years)
}

/** The one line under the title. */
fun itemDetail(context: Context, today: LocalDate, item: TodayItem): String = when (item) {
    is TodayItem.Date -> dateLine(context, today, item.item)
    is TodayItem.Upcoming -> listOf(
        dayWords(context, today, item.event.date!!).replaceFirstChar { it.uppercase() },
        if (item.event.time.isEmpty()) "" else timeText(context, item.event.time), item.event.place,
    ).filter { it.isNotEmpty() }.joinToString(", ")
    is TodayItem.Reminder -> listOf(context.getString(R.string.reminder_when, dayWords(context, today, item.event.date!!)), if (item.event.time.isEmpty()) "" else timeText(context, item.event.time))
        .filter { it.isNotEmpty() }.joinToString(", ")
    is TodayItem.MissedEvent -> context.getString(R.string.did_it_happen, dayWords(context, today, item.event.date!!))
    is TodayItem.MissedCall -> context.getString(R.string.no_answer, dayWords(context, today, item.interaction.date!!))
    is TodayItem.CatchUp -> when (val n = item.daysSince) {
        null -> context.getString(R.string.no_talk)
        0 -> context.getString(R.string.last_talked_today)
        else -> context.resources.getQuantityString(R.plurals.last_talked, n, n)
    }
}

/** A second line: who a reminder is about, gift ideas for a date, or the note of a missed call. Empty when there is none. */
fun itemExtra(context: Context, data: Snapshot, item: TodayItem): String = when (item) {
    is TodayItem.Reminder -> data.names(item.event.people)
    is TodayItem.Date -> if (item.gifts.isEmpty()) "" else context.getString(R.string.gift_ideas, item.gifts.joinToString(", "))
    is TodayItem.MissedCall -> item.interaction.note
    else -> ""
}

/** The ready-written WhatsApp message for a birthday, anniversary or other day. */
fun wishText(context: Context, dateKey: String, first: String): String =
    context.getString(when (dateKey) { "bday" -> R.string.wish_birthday; "anniv" -> R.string.wish_anniversary; else -> R.string.wish_day }, first)
