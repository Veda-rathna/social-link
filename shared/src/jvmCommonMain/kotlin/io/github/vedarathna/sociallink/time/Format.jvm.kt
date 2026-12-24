package io.github.vedarathna.sociallink.time

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toJavaDayOfWeek
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toJavaLocalTime
import kotlinx.datetime.toKotlinDayOfWeek
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

actual fun formatDate(date: LocalDate, pattern: String): String = date.toJavaLocalDate().format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
actual fun formatTime(time: LocalTime, pattern: String): String = time.toJavaLocalTime().format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
actual fun monthNames(short: Boolean): List<String> = Month.entries.map { it.getDisplayName(if (short) TextStyle.SHORT_STANDALONE else TextStyle.FULL_STANDALONE, Locale.getDefault()) }
actual fun dayName(day: DayOfWeek, narrow: Boolean): String = day.toJavaDayOfWeek().getDisplayName(if (narrow) TextStyle.NARROW_STANDALONE else TextStyle.SHORT_STANDALONE, Locale.getDefault())
actual fun firstDayOfWeek(): DayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek.toKotlinDayOfWeek()
