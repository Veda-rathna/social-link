package io.github.vedarathna.sociallink.ui.kit

import android.text.format.DateFormat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.PhoneMissed
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.rules.daysBetween
import io.github.vedarathna.sociallink.ui.nav.LocalRules
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "22 Dec", with the year only when it is not this year. */
@Composable
fun shortDate(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern(if (d.year == LocalRules.current.today.year) "d MMM" else "d MMM yyyy", Locale.getDefault()))
/** "22 December 1990", or "22 December" when the year was never known. */
fun longDate(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern(if (d.year <= 1900) "d MMMM" else "d MMMM yyyy", Locale.getDefault()))
/** "Tuesday, 22 December" */
fun dayName(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()))
@Composable
fun clockTime(t: LocalTime): String = t.format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(LocalContext.current)) "HH:mm" else "h:mm a", Locale.getDefault()))
/** Turns a saved "18:30" into the phone's own time style. */
@Composable
fun clockTime(saved: String): String = runCatching { LocalTime.parse(saved) }.getOrNull()?.let { clockTime(it) } ?: saved

/** "22 Dec, 6:40 PM", or only the day when the time is not known. */
@Composable
fun dayAndTime(d: LocalDate, time: String): String = if (time.isEmpty()) shortDate(d) else shortDate(d) + ", " + clockTime(time)

/** The picture for a kind of talk. */
fun talkIcon(type: String, missed: Boolean = false) = when {
    missed -> Icons.AutoMirrored.Rounded.PhoneMissed
    else -> when (type) { "meeting" -> Icons.Rounded.Groups; "message" -> Icons.AutoMirrored.Rounded.Chat; "visit" -> Icons.Rounded.Home; "video call" -> Icons.Rounded.Videocam; else -> Icons.Rounded.Call }
}

/** "Today", "Yesterday", "Tomorrow", "In 5 days", "34 days ago" */
@Composable
fun relativeDay(d: LocalDate): String = when (val n = daysBetween(LocalRules.current.today, d)) {
    0 -> stringResource(R.string.today_word)
    1 -> stringResource(R.string.tomorrow)
    -1 -> stringResource(R.string.yesterday)
    else -> if (n > 0) pluralStringResource(R.plurals.in_days, n, n) else pluralStringResource(R.plurals.days_ago, -n, -n)
}

@Composable
fun typeName(type: String): String = when (type) {
    "call" -> stringResource(R.string.type_call); "meeting" -> stringResource(R.string.type_meeting); "message" -> stringResource(R.string.type_message)
    "visit" -> stringResource(R.string.type_visit); "video call" -> stringResource(R.string.type_video); else -> type.replaceFirstChar { it.uppercase() }
}
