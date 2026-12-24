package io.github.vedarathna.sociallink.ui.kit

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.PhoneMissed
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.runtime.Composable
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.time.*
import io.github.vedarathna.sociallink.rules.daysBetween
import io.github.vedarathna.sociallink.ui.nav.LocalRules
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** "22 Dec", with the year only when it is not this year. */
@Composable
fun shortDate(d: LocalDate): String = formatDate(d, if (d.year == LocalRules.current.today.year) "d MMM" else "d MMM yyyy")
/** "22 December 1990", or "22 December" when the year was never known. */
fun longDate(d: LocalDate): String = formatDate(d, if (d.year <= 1900) "d MMMM" else "d MMMM yyyy")
/** "Tuesday, 22 December" */
fun dayName(d: LocalDate): String = formatDate(d, "EEEE, d MMMM")
fun clockTime(t: LocalTime): String = formatTime(t, if (uses24Hours()) "HH:mm" else "h:mm a")
/** Turns a saved "18:30" into the phone's own time style. */
fun clockTime(saved: String): String = parseTime(saved)?.let { clockTime(it) } ?: saved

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
    0 -> stringResource(Res.string.today_word)
    1 -> stringResource(Res.string.tomorrow)
    -1 -> stringResource(Res.string.yesterday)
    else -> if (n > 0) pluralStringResource(Res.plurals.in_days, n, n) else pluralStringResource(Res.plurals.days_ago, -n, -n)
}

@Composable
fun typeName(type: String): String = when (type) {
    "call" -> stringResource(Res.string.type_call); "meeting" -> stringResource(Res.string.type_meeting); "message" -> stringResource(Res.string.type_message)
    "visit" -> stringResource(Res.string.type_visit); "video call" -> stringResource(Res.string.type_video); else -> type.replaceFirstChar { it.uppercase() }
}
