package io.github.vedarathna.sociallink.time

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * [date] in the language of the device. [pattern] uses the letters that Java and Apple share: "d MMM yyyy", "EEEE, d MMMM".
 */
expect fun formatDate(date: LocalDate, pattern: String): String

/** [time] in the language of the device, for the patterns "HH:mm" and "h:mm a". */
expect fun formatTime(time: LocalTime, pattern: String): String

/** True when the device shows 18:30 and not 6:30 PM. */
expect fun uses24Hours(): Boolean

/** The names of the twelve months on their own, whole or [short]. */
expect fun monthNames(short: Boolean): List<String>

/** The name of a day in a calendar's header: [narrow] is one letter. */
expect fun dayName(day: DayOfWeek, narrow: Boolean): String

/** The day a week begins with where the person lives. */
expect fun firstDayOfWeek(): DayOfWeek
