package io.github.vedarathna.sociallink.ui.calendar

import io.github.vedarathna.sociallink.rules.meetingsAhead
import io.github.vedarathna.sociallink.time.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.vedarathna.sociallink.res.*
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
import kotlinx.datetime.LocalDate

/** Events of the phone's calendar in these days, kept up to date. Empty while the user has not turned it on. */
@Composable
fun rememberPhoneEvents(from: LocalDate, to: LocalDate): List<PhoneEvent> {
    val phone = LocalPhone.current
    val device = LocalApp.current.platform
    if (!phone.calendarShown || !device.features.calendar) return emptyList()
    var turn by remember { mutableIntStateOf(0) }
    var allowed by remember { mutableStateOf(device.calendar.allowed()) }
    LifecycleResumeEffect(Unit) { allowed = device.calendar.allowed(); turn++; onPauseOrDispose {} }
    if (!allowed) return emptyList()
    LaunchedEffect(Unit) { device.calendar.changes().collect { turn++ } }
    val list by produceState(emptyList<PhoneEvent>(), from, to, phone.calendarHidden, turn) {
        // A sync of the calendar reports many changes in a row.
        if (value.isNotEmpty()) delay(200)
        value = withContext(Dispatchers.Default) { runCatching { device.calendar.events(from, to, phone.calendarHidden) }.getOrDefault(emptyList()) }
    }
    return list
}

/** When an event is, without the day it is shown under. */
@Composable
internal fun phoneTime(e: PhoneEvent): String = when {
    e.start != e.end -> shortDate(e.start) + " – " + shortDate(e.end)
    e.allDay -> stringResource(Res.string.gcal_all_day)
    e.endTime.isEmpty() || e.endTime == e.time -> clockTime(e.time)
    else -> clockTime(e.time) + " – " + clockTime(e.endTime)
}
@Composable
internal fun phoneTitle(e: PhoneEvent) = e.title.ifEmpty { stringResource(Res.string.gcal_no_title) }

/** An event of the phone's calendar. The mark at the end has the colour of its calendar. */
@Composable
internal fun PhoneEventRow(e: PhoneEvent, onOpen: () -> Unit) {
    val data = LocalData.current
    val who = remember(data, e) { EventPeople(data).of(e) }.joinToString(", ") { it.name }
    ItemRow(phoneTitle(e), detail = listOf(phoneTime(e), e.place).filter { it.isNotEmpty() }.joinToString(" · "), more = who, onClick = onOpen, trailing = { CalendarMark(e.color, stringResource(Res.string.gcal_from)) })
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
    val today = LocalRules.current.today
    val people = remember(data, e) { EventPeople(data).of(e) }
    val begun = e.start < today || (e.start == today && (e.allDay || e.time <= app.actions.clock()))
    Sheet(onClose) {
        SheetTitle(phoneTitle(e))
        Text((if (e.start == e.end) dayName(e.start) + "\n" else "") + phoneTime(e) + if (e.place.isEmpty()) "" else "\n" + e.place, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (people.isNotEmpty()) Column { people.forEach { c -> ItemRow(c.name, detail = stringResource(Res.string.open_profile), onClick = { onClose(); nav.open(Route.Person(c.id)) }, trailing = photoOf(c)) } }
        val open = { onClose(); if (!app.platform.calendar.show(e)) nav.say(text(Res.string.no_app)) }
        if (begun) MainButton(stringResource(Res.string.gcal_log), { onClose(); nav.log(LogRequest(people.map { it.id }, "meeting", date = e.start, time = e.time, note = e.title)) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Check)
        SoftButton(stringResource(Res.string.gcal_open), open, Modifier.fillMaxWidth(), icon = Icons.Rounded.CalendarMonth)
        if (onDismissMeeting != null) TextButton({ onClose(); onDismissMeeting() }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(Res.string.gcal_skip)) }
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
    val log = stringResource(Res.string.gcal_log_with, names)
    ItemRow(phoneTitle(m.event), detail = names, more = relativeDay(m.event.start) + ", " + clockTime(m.event.time), onClick = { open = true }, trailing = {
        ActionTile(Icons.Rounded.Check, log) { app.run({ nav.say(it) }) { log(m.people.map { it.id }, "meeting", m.event.start, m.event.title, time = m.event.time) } }
    })
    if (open) PhoneEventSheet(m.event, { open = false }) { app.run({ nav.say(it) }) { meetingDismiss(m.event.key) } }
}

/** Meetings of the phone's calendar later today with someone in the app. */
@Composable
fun rememberMeetingsAhead(): List<ToLog> {
    val today = LocalRules.current.today
    val data = LocalData.current
    val clock = LocalApp.current.actions.clock()
    val events = rememberPhoneEvents(today, today)
    return remember(events, data, clock) { if (events.isEmpty()) emptyList() else meetingsAhead(events, data, today, clock) }
}

/** A meeting that is still to come. It opens what is good to know about the people. */
@Composable
fun SoonRow(m: ToLog) {
    val nav = LocalNav.current
    ItemRow(phoneTitle(m.event), detail = clockTime(m.event.time) + " · " + m.people.joinToString(", ") { it.name }, onClick = { nav.brief = m.people.map { it.id } },
        trailing = { Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
}
