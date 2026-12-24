package io.github.vedarathna.sociallink.time

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.yearMonth
import kotlin.time.Clock
import kotlin.time.Instant

/*
 * Short names for what the app does with days and times. The types are those of kotlinx-datetime, because java.time does not exist on an iPhone.
 */

fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()
fun dateToday(zone: TimeZone = TimeZone.currentSystemDefault()): LocalDate = Clock.System.now().toLocalDateTime(zone).date
fun timeNow(zone: TimeZone = TimeZone.currentSystemDefault()): LocalTime = Clock.System.now().toLocalDateTime(zone).time

fun LocalDate.plusDays(n: Int): LocalDate = plus(n, DateTimeUnit.DAY)
fun LocalDate.minusDays(n: Int): LocalDate = minus(n, DateTimeUnit.DAY)
fun LocalDate.plusWeeks(n: Int): LocalDate = plus(n, DateTimeUnit.WEEK)
fun LocalDate.plusMonths(n: Int): LocalDate = plus(n, DateTimeUnit.MONTH)
fun LocalDate.plusYears(n: Int): LocalDate = plus(n, DateTimeUnit.YEAR)
fun LocalDate.minusYears(n: Int): LocalDate = minus(n, DateTimeUnit.YEAR)

/** This day, or the next one that is a [day]. */
fun LocalDate.nextOrSame(day: DayOfWeek): LocalDate = plusDays((day.isoDayNumber - dayOfWeek.isoDayNumber + 7) % 7)
/** The first [day] after this one. */
fun LocalDate.next(day: DayOfWeek): LocalDate = plusDays(1).nextOrSame(day)
/** This day, or the last one before it that was a [day]. */
fun LocalDate.previousOrSame(day: DayOfWeek): LocalDate = minusDays((dayOfWeek.isoDayNumber - day.isoDayNumber + 7) % 7)

/** The first moment of the day. */
fun LocalDate.startMillis(zone: TimeZone = TimeZone.currentSystemDefault()): Long = atStartOfDayIn(zone).toEpochMilliseconds()
fun LocalDate.millisAt(time: LocalTime, zone: TimeZone = TimeZone.currentSystemDefault()): Long = LocalDateTime(this, time).toInstant(zone).toEpochMilliseconds()
fun localTimeOf(millis: Long, zone: TimeZone = TimeZone.currentSystemDefault()): LocalDateTime = Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone)

val LocalDate.inMonth: YearMonth get() = yearMonth
fun isLeapYear(year: Int): Boolean = year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)

/** "18:05", the way records keep a time. */
fun clock(hour: Int, minute: Int): String = hour.toString().padStart(2, '0') + ":" + minute.toString().padStart(2, '0')
fun LocalTime.clock(): String = clock(hour, minute)
fun parseTime(s: String): LocalTime? = runCatching { LocalTime.parse(s) }.getOrNull()

/** The same day in another year. 29 February becomes 28 February when that year has none. */
fun LocalDate.withYear(year: Int): LocalDate = plusYears(year - this.year)
/** "22 Dec 2026" in English, for lines that become part of a record. */
fun LocalDate.english(): String = "$day " + month.name.take(3).lowercase().replaceFirstChar { it.uppercase() } + " $year"
