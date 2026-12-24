package io.github.vedarathna.sociallink.work

import io.github.vedarathna.sociallink.data.PhoneSettings
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.rules.Rules
import io.github.vedarathna.sociallink.rules.TodayItem
import io.github.vedarathna.sociallink.time.*
import io.github.vedarathna.sociallink.ui.kit.text
import io.github.vedarathna.sociallink.ui.today.*
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

// For a system that does not run the app when something is due, such as an iPhone: everything is worked out ahead,
// and again whenever the data changes.

/** Which buttons a notification has. */
enum class NotificationCategory { SUMMARY, BIRTHDAY, CATCH_UP, REMINDER }

/**
 * One notification to show later. [at] is in local time, so the hour stays right after a time zone change.
 * [target] is "today", "person/<id>" or "event/<id>". [hidden] is what may be shown instead of the names; null when names may be on
 * the lock screen. Without [canContact] there is no "Send wish" or "Call". [dateKey] is for the wish and [doneKey] for "Done" on a birthday.
 */
data class PlannedNotification(
    val id: String, val at: LocalDateTime, val title: String, val body: String, val category: NotificationCategory, val target: String,
    val hidden: String? = null, val canContact: Boolean = true, val dateKey: String = "", val doneKey: String = "",
)

/**
 * The notifications of the coming [days], after [now], at most [limit] because an iPhone drops the rest.
 * Reminders with a time come from any day ahead and may take half the room, so that a long row of mornings cannot push them out.
 */
fun notificationsAhead(data: Snapshot, phone: PhoneSettings, now: LocalDateTime, days: Int = 30, limit: Int = 64): List<PlannedNotification> {
    if (!phone.welcomeDone || !phone.remindersOn) return emptyList()
    fun hidden(count: Int) = if (phone.namesOnLockScreen) null else text(Res.plurals.private_count, count, count)

    val timed = data.events.mapNotNull { e ->
        if (reminderTime(e) == null) return@mapNotNull null
        PlannedNotification("event:" + e.id, LocalDateTime(e.date!!, parseTime(e.time)!!), e.title, data.names(e.people), NotificationCategory.REMINDER, "event/" + e.id, hidden(1))
    }.filter { it.at > now }.sortedBy { it.at }.take(limit / 2)

    val mornings = ArrayList<PlannedNotification>()
    val first = nextSummary(now, phone.summaryMinute)
    for (n in 0 until days) {
        if (mornings.size + timed.size >= limit) break
        val day = first.date.plusDays(n)
        val at = LocalDateTime(day, first.time)
        val s = buildSummary(Rules(data, day)) ?: continue
        for (d in s.birthdays) mornings += PlannedNotification(
            "$day:birthday:" + d.contact.id, at, text(Res.string.notify_birthday, d.contact.name), "", NotificationCategory.BIRTHDAY, "person/" + d.contact.id, hidden(1),
            d.contact.phone.isNotBlank(), d.date.key, d.key,
        )
        s.person?.let { p ->
            mornings += PlannedNotification(
                "$day:person", at, text(Res.string.notify_catchup, p.contact.name), itemDetail(day, p), NotificationCategory.CATCH_UP, "person/" + p.contact.id, hidden(1), p.contact.phone.isNotBlank(),
            )
        }
        // The list is left out when the ones above already say all of it.
        val count = s.lines.size
        if (count > s.birthdays.size + (if (s.person == null) 0 else 1) || Rules(data, day).toCall().size > 1) mornings += PlannedNotification(
            "$day:summary", at, s.lines.singleOrNull() ?: text(Res.plurals.things_today, count, count), if (count == 1) "" else s.lines.joinToString("\n"), NotificationCategory.SUMMARY, "today", hidden(count),
        )
    }
    return (timed + mornings.take(limit - timed.size)).sortedBy { it.at }
}

/** What the widget of an iPhone shows today and on the coming days, as the text it reads. Its form is described in SocialLinkWidget.swift. */
fun widgetAhead(data: Snapshot, phone: PhoneSettings, today: LocalDate, days: Int = 14): String = buildJsonObject {
    put("empty", text(if (phone.welcomeDone) Res.string.nothing_title else Res.string.widget_start))
    putJsonArray("days") {
        if (phone.welcomeDone) for (n in 0 until days) addJsonObject {
            val day = today.plusDays(n)
            put("date", day.toString())
            when (val m = widgetModel(data, day, started = true, maxRows = 3)) {
                WidgetModel.NotStarted -> {}
                is WidgetModel.Clear -> put("title", nextWords(m.next))
                is WidgetModel.Due -> {
                    put("title", summaryText(m.counts)); put("more", m.more)
                    putJsonArray("lines") {
                        for (r in m.rows) addJsonObject {
                            put("text", itemTitle(data, r.item)); put("detail", itemDetail(day, r.item))
                            put("target", r.contact?.let { "person/" + it.id } ?: "today"); put("late", r.item is TodayItem.CatchUp)
                        }
                    }
                }
            }
        }
    }
}.toString()

private fun nextWords(next: TodayItem?): String = when (next) {
    is TodayItem.Date -> text(Res.string.nothing_next, next.item.contact.name, next.item.date.label.lowercase(), dayMonth(next.item.on))
    is TodayItem.Reminder -> text(Res.string.nothing_next_event, next.event.title, dayMonth(next.event.date!!))
    is TodayItem.Upcoming -> text(Res.string.nothing_next_event, next.event.title, dayMonth(next.event.date!!))
    else -> text(Res.string.nothing_ever)
}
