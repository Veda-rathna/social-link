package io.github.vedarathna.sociallink.time

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import platform.Foundation.NSCalendar
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSTimeZone
import platform.Foundation.currentLocale
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.timeZoneForSecondsFromGMT

/** Days and times are formatted as if they were in Greenwich, so no time zone can move them. */
private fun format(pattern: String, seconds: Long): String = NSDateFormatter().run {
    locale = NSLocale.currentLocale
    timeZone = NSTimeZone.timeZoneForSecondsFromGMT(0)
    dateFormat = pattern
    stringFromDate(NSDate.dateWithTimeIntervalSince1970(seconds.toDouble()))
}

actual fun formatDate(date: LocalDate, pattern: String): String = format(pattern, date.toEpochDays() * 86_400L)
actual fun formatTime(time: LocalTime, pattern: String): String = format(pattern, time.toSecondOfDay().toLong())
actual fun uses24Hours(): Boolean = NSDateFormatter.dateFormatFromTemplate("j", 0u, NSLocale.currentLocale)?.contains('a') != true
actual fun monthNames(short: Boolean): List<String> = NSDateFormatter().run { locale = NSLocale.currentLocale; if (short) shortStandaloneMonthSymbols else standaloneMonthSymbols }.map { it as String }
/** Apple counts days from Sunday = 1. */
actual fun dayName(day: DayOfWeek, narrow: Boolean): String = NSDateFormatter().run { locale = NSLocale.currentLocale; if (narrow) veryShortStandaloneWeekdaySymbols else shortStandaloneWeekdaySymbols }[day.isoDayNumber % 7] as String
actual fun firstDayOfWeek(): DayOfWeek = DayOfWeek((NSCalendar.currentCalendar.firstWeekday.toInt() + 5) % 7 + 1)
