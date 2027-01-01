package io.github.vedarathna.sociallink.ui.more

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.vedarathna.sociallink.platform.Answer
import io.github.vedarathna.sociallink.platform.NewFile
import io.github.vedarathna.sociallink.platform.Permission
import io.github.vedarathna.sociallink.rules.calendarEntries
import androidx.compose.runtime.saveable.rememberSaveable
import io.github.vedarathna.sociallink.platform.SettingsPage
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.data.CalendarInfo
import io.github.vedarathna.sociallink.data.PhoneCalendar
import io.github.vedarathna.sociallink.data.PhoneSettings
import io.github.vedarathna.sociallink.ui.calendar.CalendarMark
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import io.github.vedarathna.sociallink.work.CalendarSync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Google Calendar, through the calendars Android already keeps on the phone. No second sign-in is needed. */
@Composable
fun CalendarSettingsScreen() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val phone = LocalPhone.current
    val source = app.platform.calendar
    val ask = rememberAsk(Permission.CALENDAR, Res.string.gcal_refused)
    var allowed by remember { mutableStateOf(source.allowed()) }
    var turn by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { allowed = source.allowed(); turn++; onPauseOrDispose {} }
    val calendars by produceState<List<CalendarInfo>?>(null, allowed, turn) { if (allowed) value = calendarsOf(source) }

    fun change(f: (PhoneSettings) -> PhoneSettings) { app.scope.launch { app.repo.prefs.update(f); CalendarSync.run(app) } }
    /** Asks for access first, then changes the settings with the calendars at hand. */
    fun turnOn(f: (PhoneSettings, List<CalendarInfo>) -> PhoneSettings) = ask { allowed = true; app.scope.launch { val all = calendarsOf(source); change { f(it, all) } } }

    val shown = phone.calendarShown && allowed
    val adding = phone.calendarTo.isNotEmpty() && allowed
    val writable = calendars.orEmpty().filter { it.canWrite }
    val fromFile = app.platform.features.calendarFile
    val sources = app.platform.pickers.permission(Permission.CALENDAR) { if (it == Answer.YES) { allowed = source.allowed(); turn++ } }
    ListScreen(stringResource(Res.string.gcal_title), onBack = { nav.back() }) {
        if (allowed && calendars?.isEmpty() == true) item {
            Panel(Modifier.padding(bottom = CardGap)) {
                Text(stringResource(Res.string.gcal_none), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(Res.string.gcal_none_text), Modifier.padding(top = 4.dp, bottom = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (app.platform.features.accountSettings) SoftButton(stringResource(Res.string.gcal_accounts), { if (!app.platform.openSettings(SettingsPage.ACCOUNTS)) nav.say(text(Res.string.no_app)) })
            }
        }
        item {
            Panel(Modifier.padding(bottom = CardGap), PaddingValues(vertical = 8.dp)) {
                Box(CardPadding) { SwitchRow(stringResource(Res.string.gcal_show), shown, { on ->
                    if (!on) change { it.copy(calendarShown = false) }
                    // Holidays and Google's own list of birthdays start hidden, because they repeat what is here.
                    else turnOn { p, all -> p.copy(calendarShown = true, calendarHidden = p.calendarHidden + if (p.calendarHidden.isEmpty()) all.filter { it.feed || !it.visible }.map { it.id } else emptyList()) }
                }, stringResource(Res.string.gcal_show_detail)) }
                Reveal(shown && !calendars.isNullOrEmpty(), gap = 0.dp) {
                    calendars.orEmpty().forEach { c ->
                        val id = c.id; val on = id !in phone.calendarHidden
                        CalendarLine(c, Modifier.toggleable(on, role = Role.Checkbox) { v -> change { it.copy(calendarHidden = if (v) it.calendarHidden - id else it.calendarHidden + id) } }) { Checkbox(on, null) }
                    }
                    if (fromFile) SoftButton(stringResource(Res.string.gcal_sources), { sources() }, CardPadding.padding(vertical = 8.dp).buttonWidth())
                }
            }
        }
        if (fromFile) item { SaveCalendarPanel() }
        else item {
            Panel(Modifier.padding(bottom = CardGap), PaddingValues(vertical = 8.dp)) {
                val none = stringResource(Res.string.gcal_no_writable)
                Box(CardPadding) { SwitchRow(stringResource(Res.string.gcal_add), adding, { on ->
                    if (!on) change { it.copy(calendarTo = "") }
                    else turnOn { p, all ->
                        val best = all.filter { it.canWrite }.let { w -> w.firstOrNull { it.google && it.main } ?: w.firstOrNull { it.google } ?: w.firstOrNull() }
                        if (best == null) nav.say(none)
                        p.copy(calendarTo = best?.id.orEmpty())
                    }
                }, stringResource(Res.string.gcal_add_detail)) }
                Reveal(adding && calendars != null, gap = 0.dp) {
                    if (writable.none { it.id == phone.calendarTo }) Text(stringResource(Res.string.gcal_gone), CardPadding.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    writable.forEach { c ->
                        val on = c.id == phone.calendarTo
                        CalendarLine(c, Modifier.selectable(on, role = Role.RadioButton) { change { it.copy(calendarTo = c.id) } }) { RadioButton(on, null) }
                    }
                    rowDivider(CardPadding.padding(vertical = 4.dp))
                    Column(CardPadding) {
                        SwitchRow(stringResource(Res.string.gcal_dates), phone.calendarDates, { on -> change { it.copy(calendarDates = on) } }, stringResource(Res.string.gcal_dates_detail))
                        SwitchRow(stringResource(Res.string.gcal_events), phone.calendarEvents, { on -> change { it.copy(calendarEvents = on) } }, stringResource(Res.string.gcal_events_detail))
                    }
                }
            }
        }
        item { Text(stringResource(Res.string.gcal_note), Modifier.padding(horizontal = textEdge, vertical = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** Birthdays and events as a file, for a calendar that this device cannot write to. */
@Composable
private fun SaveCalendarPanel() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val phone = LocalPhone.current
    val data = LocalData.current
    val today = LocalRules.current.today
    var dates by rememberSaveable { mutableStateOf(phone.calendarDates) }
    var events by rememberSaveable { mutableStateOf(phone.calendarEvents) }
    val save = app.platform.pickers.save { done -> if (done != null) nav.say(text(if (done) Res.string.gcal_file_saved else Res.string.backup_failed)) }
    TitledPanel(stringResource(Res.string.gcal_file)) {
        Column(CardPadding.padding(bottom = 8.dp)) {
            Text(stringResource(Res.string.gcal_file_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SwitchRow(stringResource(Res.string.gcal_dates), dates, { dates = it }, stringResource(Res.string.gcal_dates_detail))
            SwitchRow(stringResource(Res.string.gcal_events), events, { events = it }, stringResource(Res.string.gcal_events_detail))
            SoftButton(stringResource(Res.string.gcal_file_save), { save(NewFile("social-link.ics", "text/calendar") { app.platform.calendar.asFile(calendarEntries(data, today, dates, events)).encodeToByteArray() }) }, Modifier.padding(top = if (roomy) 8.dp else 0.dp).buttonWidth(), enabled = dates || events)
        }
    }
}

private suspend fun calendarsOf(source: PhoneCalendar) = withContext(Dispatchers.Default) { runCatching { source.calendars() }.getOrDefault(emptyList()) }

@Composable
private fun CalendarLine(c: CalendarInfo, tap: Modifier, control: @Composable () -> Unit) =
    Row(tap.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        control()
        Column(Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(c.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (c.account.isNotEmpty() && c.account != c.name) Text(c.account, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        CalendarMark(c.color)
    }
