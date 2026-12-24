package io.github.vedarathna.sociallink.work

import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.data.Event
import kotlinx.datetime.toInstant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.LocalDateTime
import io.github.vedarathna.sociallink.time.*
import io.github.vedarathna.sociallink.rules.DateItem
import io.github.vedarathna.sociallink.rules.Rules
import io.github.vedarathna.sociallink.rules.TodayItem
import kotlinx.datetime.LocalTime

// What the morning notification says and when it comes. No Android code, so it can be tested quickly.

/** What to notify about on one morning. */
class Summary(val lines: List<String>, val birthdays: List<DateItem>, val person: TodayItem.CatchUp?)

/** Null = nothing is due, so send nothing. */
fun buildSummary(rules: Rules): Summary? {
    val lines = rules.morningLines()
    val birthdays = rules.dueDates().map { it.item }.filter { it.daysLeft == 0 && it.isBirthday }
    val person = if (rules.settings.digest) rules.toCall().firstOrNull() else null
    return if (lines.isEmpty() && birthdays.isEmpty() && person == null) null else Summary(lines, birthdays, person)
}

private fun at(now: LocalDateTime, days: Int, minute: Int): LocalDateTime = LocalDateTime(now.date.plusDays(days), LocalTime(minute / 60 % 24, minute % 60))

/** The next time it is [minute] minutes after midnight, strictly after [now]. */
fun nextSummary(now: LocalDateTime, minute: Int): LocalDateTime = at(now, 0, minute).takeIf { it > now } ?: at(now, 1, minute)

/**
 * The moment to set the alarm for, in milliseconds. [pending] is the time it was last set for and has not fired yet. The alarm is inexact,
 * so it may be a little late; keep that time (for up to three hours) so that opening the app does not skip a day.
 */
fun alarmTime(now: LocalDateTime, minute: Int, pending: Long?, zone: TimeZone = TimeZone.currentSystemDefault()): Long {
    if (pending != null) {
        val late = now.toInstant(zone).toEpochMilliseconds() - pending
        if (late in 0 until 3 * 3600_000L && pending == at(now, 0, minute).toInstant(zone).toEpochMilliseconds()) return pending
    }
    return nextSummary(now, minute).toInstant(zone).toEpochMilliseconds()
}

/** When a reminder with a time is due. Null when it has no time, is done, or is not a reminder. */
fun reminderTime(e: Event, zone: TimeZone = TimeZone.currentSystemDefault()): Long? {
    if (!e.reminder || e.status.isNotEmpty() || e.date == null || e.time.isEmpty()) return null
    return parseTime(e.time)?.let { e.date.millisAt(it, zone) }
}

/** What to show now, and when to look again. */
class ReminderPlan(val now: List<Event>, val next: Long?)

/** [shownUntil] is the last moment that was already handled. */
fun reminderPlan(data: Snapshot, zone: TimeZone, shownUntil: Long, now: Long): ReminderPlan {
    val timed = data.events.mapNotNull { e -> reminderTime(e, zone)?.let { it to e } }
    // After a day without power, older ones are left to Today and the morning summary.
    val from = maxOf(shownUntil, now - 12 * 3600_000L)
    return ReminderPlan(timed.filter { it.first > from && it.first <= now }.map { it.second }, timed.map { it.first }.filter { it > now }.minOrNull())
}
