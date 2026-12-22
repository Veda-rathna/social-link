package io.github.vedarathna.sociallink.ui.calendar

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.rules.EventPeople
import io.github.vedarathna.sociallink.rules.ToLog
import io.github.vedarathna.sociallink.rules.meetingsToLog
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import io.github.vedarathna.sociallink.ui.people.Sheet
import io.github.vedarathna.sociallink.ui.people.SheetTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Events of the phone's calendar in these days, kept up to date. Empty while the user has not turned it on. */
@Composable
fun rememberPhoneEvents(from: LocalDate, to: LocalDate): List<PhoneEvent> {
    val phone = LocalPhone.current
    if (!phone.calendarShown) return emptyList()
    val context = LocalContext.current.applicationContext
    var turn by remember { mutableIntStateOf(0) }
    var allowed by remember { mutableStateOf(PhoneCalendar.allowed(context)) }
    LifecycleResumeEffect(Unit) { allowed = PhoneCalendar.allowed(context); turn++; onPauseOrDispose {} }
    if (!allowed) return emptyList()
    DisposableEffect(Unit) {
        val watch = object : ContentObserver(Handler(Looper.getMainLooper())) { override fun onChange(self: Boolean) { turn++ } }
        val on = runCatching { context.contentResolver.registerContentObserver(CalendarContract.CONTENT_URI, true, watch) }.isSuccess
        onDispose { if (on) context.contentResolver.unregisterContentObserver(watch) }
    }
    val list by produceState(emptyList<PhoneEvent>(), from, to, phone.calendarHidden, turn) {
        // A sync of the calendar reports many changes in a row.
        if (value.isNotEmpty()) delay(200)
        value = withContext(Dispatchers.IO) { runCatching { PhoneCalendar.source(context).events(from, to, phone.calendarHidden) }.getOrDefault(emptyList()) }
    }
    return list
}

/** When an event is, without the day it is shown under. */
@Composable
internal fun phoneTime(e: PhoneEvent): String = when {
    e.start != e.end -> shortDate(e.start) + " – " + shortDate(e.end)
    e.allDay -> stringResource(R.string.gcal_all_day)
    e.endTime.isEmpty() || e.endTime == e.time -> clockTime(e.time)
    else -> clockTime(e.time) + " – " + clockTime(e.endTime)
}
@Composable
internal fun phoneTitle(e: PhoneEvent) = e.title.ifEmpty { stringResource(R.string.gcal_no_title) }

/** An event of the phone's calendar. The mark at the end has the colour of its calendar. */
@Composable
internal fun PhoneEventRow(e: PhoneEvent, onOpen: () -> Unit) {
    val data = LocalData.current
    val who = remember(data, e) { EventPeople(data).of(e) }.joinToString(", ") { it.name }
    ItemRow(phoneTitle(e), detail = listOf(phoneTime(e), e.place).filter { it.isNotEmpty() }.joinToString(" · "), more = who, onClick = onOpen, trailing = { CalendarMark(e.color, stringResource(R.string.gcal_from)) })
}

@Composable
internal fun CalendarMark(color: Int, label: String? = null) {
    val base = Color(color or (0xFF shl 24))
    // Any colour of a calendar has to stand out from the card.
    val ink = MaterialTheme.colorScheme.onSurface
    Icon(Icons.Rounded.CalendarMonth, label, Modifier.size(24.dp), tint = if (color == 0) MaterialTheme.colorScheme.onSurfaceVariant else androidx.compose.ui.graphics.lerp(base, ink, 0.25f))
}

/** Details of an event of the phone's calendar, and logging it as a meeting once it has begun. */
@Composable
internal fun PhoneEventSheet(e: PhoneEvent, onClose: () -> Unit, onDismissMeeting: (() -> Unit)? = null) {
    val data = LocalData.current
    val nav = LocalNav.current
    val app = LocalApp.current
    val context = LocalContext.current
    val today = LocalRules.current.today
    val people = remember(data, e) { EventPeople(data).of(e) }
    val begun = e.start < today || (e.start == today && (e.allDay || e.time <= app.actions.clock()))
    Sheet(onClose) {
        SheetTitle(phoneTitle(e))
        Text((if (e.start == e.end) dayName(e.start) + "\n" else "") + phoneTime(e) + if (e.place.isEmpty()) "" else "\n" + e.place, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (people.isNotEmpty()) Column { people.forEach { c -> ItemRow(c.name, detail = stringResource(R.string.open_profile), onClick = { onClose(); nav.open(Route.Person(c.id)) }, trailing = photoOf(c)) } }
        val open = { onClose(); if (!runCatching { context.startActivity(viewEvent(e)) }.isSuccess) nav.say(context.getString(R.string.no_app)) }
        if (begun) MainButton(stringResource(R.string.gcal_log), { onClose(); nav.log(LogRequest(people.map { it.id }, "meeting", date = e.start, time = e.time, note = e.title)) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Check)
        SoftButton(stringResource(R.string.gcal_open), open, Modifier.fillMaxWidth(), icon = Icons.Rounded.CalendarMonth)
        if (onDismissMeeting != null) TextButton({ onClose(); onDismissMeeting() }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.gcal_skip)) }
    }
}

/** Meetings of the last days with people in the app that are not logged yet. */
@Composable
fun rememberMeetingsToLog(): List<ToLog> {
    val rules = LocalRules.current
    val data = LocalData.current
    val app = LocalApp.current
    val skip = LocalPhone.current.calendarSkip
    val events = rememberPhoneEvents(rules.today.minusDays(2), rules.today)
    return remember(events, data, rules.today, skip) { if (events.isEmpty()) emptyList() else meetingsToLog(events, data, rules.today, app.actions.clock(), skip) }
}

/** A meeting to log, with one button that does it. */
@Composable
fun MeetingRow(m: ToLog) {
    val app = LocalApp.current
    val nav = LocalNav.current
    var open by remember { mutableStateOf(false) }
    val names = m.people.joinToString(", ") { it.name }
    val log = stringResource(R.string.gcal_log_with, names)
    ItemRow(phoneTitle(m.event), detail = names, more = relativeDay(m.event.start) + ", " + clockTime(m.event.time), onClick = { open = true }, trailing = {
        ActionTile(Icons.Rounded.Check, log) { app.run({ nav.say(it) }) { log(m.people.map { it.id }, "meeting", m.event.start, m.event.title, time = m.event.time) } }
    })
    if (open) PhoneEventSheet(m.event, { open = false }) { app.run({ nav.say(it) }) { meetingDismiss(m.event.key) } }
}
