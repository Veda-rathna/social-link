package io.github.vedarathna.sociallink.work

import io.github.vedarathna.sociallink.rules.DateItem
import io.github.vedarathna.sociallink.rules.Rules
import io.github.vedarathna.sociallink.rules.TodayItem
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime

// What the morning notification says and when it comes. No Android code, so it can be tested quickly.

/** What to notify about on one morning. */
class Summary(val lines: List<String>, val birthdays: List<DateItem>, val person: TodayItem.CatchUp?)

/** Null = nothing is due, so send nothing. */
fun buildSummary(rules: Rules): Summary? {
    val lines = rules.morningLines()
    val birthdays = rules.dueDates().map { it.item }.filter { it.daysLeft == 0 && it.isBirthday }
    val person = if (rules.settings.digest) rules.toCatchUp().firstOrNull() else null
    return if (lines.isEmpty() && birthdays.isEmpty() && person == null) null else Summary(lines, birthdays, person)
}

private fun at(now: ZonedDateTime, days: Long, minute: Int): ZonedDateTime =
    ZonedDateTime.of(now.toLocalDate().plusDays(days), LocalTime.of(minute / 60 % 24, minute % 60), now.zone)

/** The next time it is [minute] minutes after midnight, strictly after [now]. */
fun nextSummary(now: ZonedDateTime, minute: Int): ZonedDateTime = at(now, 0, minute).takeIf { it.isAfter(now) } ?: at(now, 1, minute)

/**
 * The time to set the alarm for. [pending] is the time it was last set for and has not fired yet. The alarm is inexact,
 * so it may be a little late; keep that time (for up to three hours) so that opening the app does not skip a day.
 */
fun alarmTime(now: ZonedDateTime, minute: Int, pending: Long?): Long {
    if (pending != null) {
        val late = Duration.between(java.time.Instant.ofEpochMilli(pending), now.toInstant())
        if (!late.isNegative && late < Duration.ofHours(3) && pending == at(now, 0, minute).toInstant().toEpochMilli()) return pending
    }
    return nextSummary(now, minute).toInstant().toEpochMilli()
}
