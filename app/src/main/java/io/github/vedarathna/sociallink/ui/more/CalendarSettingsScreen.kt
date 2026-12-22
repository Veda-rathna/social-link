package io.github.vedarathna.sociallink.ui.more

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.vedarathna.sociallink.R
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
    val context = LocalContext.current.applicationContext
    val ask = rememberAsk(PhoneCalendar.PERMISSIONS, R.string.gcal_refused)
    var allowed by remember { mutableStateOf(PhoneCalendar.allowed(context)) }
    var turn by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { allowed = PhoneCalendar.allowed(context); turn++; onPauseOrDispose {} }
    val calendars by produceState<List<CalendarInfo>?>(null, allowed, turn) { if (allowed) value = calendarsOf(context) }

    fun change(f: (PhoneSettings) -> PhoneSettings) { app.scope.launch { app.repo.prefs.update(f); CalendarSync.run(context, app) } }
    /** Asks for access first, then changes the settings with the calendars at hand. */
    fun turnOn(f: (PhoneSettings, List<CalendarInfo>) -> PhoneSettings) = ask { allowed = true; app.scope.launch { val all = calendarsOf(context); change { f(it, all) } } }

    val shown = phone.calendarShown && allowed
    val adding = phone.calendarTo.isNotEmpty() && allowed
    val writable = calendars.orEmpty().filter { it.canWrite }
    ListScreen(stringResource(R.string.gcal_title), onBack = { nav.back() }) {
        if (allowed && calendars?.isEmpty() == true) item {
            Panel(Modifier.padding(bottom = CardGap)) {
                Text(stringResource(R.string.gcal_none), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.gcal_none_text), Modifier.padding(top = 4.dp, bottom = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val noApp = stringResource(R.string.no_app)
                SoftButton(stringResource(R.string.gcal_accounts), { if (!start(context, Intent(Settings.ACTION_SYNC_SETTINGS))) nav.say(noApp) })
            }
        }
        item {
            Panel(Modifier.padding(bottom = CardGap), PaddingValues(vertical = 8.dp)) {
                Box(CardPadding) { SwitchRow(stringResource(R.string.gcal_show), shown, { on ->
                    if (!on) change { it.copy(calendarShown = false) }
                    // Holidays and Google's own list of birthdays start hidden, because they repeat what is here.
                    else turnOn { p, all -> p.copy(calendarShown = true, calendarHidden = p.calendarHidden + if (p.calendarHidden.isEmpty()) all.filter { it.feed || !it.visible }.map { it.id.toString() } else emptyList()) }
                }, stringResource(R.string.gcal_show_detail)) }
                Reveal(shown && !calendars.isNullOrEmpty(), gap = 0.dp) {
                    calendars.orEmpty().forEach { c ->
                        val id = c.id.toString(); val on = id !in phone.calendarHidden
                        CalendarLine(c, Modifier.toggleable(on, role = Role.Checkbox) { v -> change { it.copy(calendarHidden = if (v) it.calendarHidden - id else it.calendarHidden + id) } }) { Checkbox(on, null) }
                    }
                }
            }
        }
        item {
            Panel(Modifier.padding(bottom = CardGap), PaddingValues(vertical = 8.dp)) {
                val none = stringResource(R.string.gcal_no_writable)
                Box(CardPadding) { SwitchRow(stringResource(R.string.gcal_add), adding, { on ->
                    if (!on) change { it.copy(calendarTo = "") }
                    else turnOn { p, all ->
                        val best = all.filter { it.canWrite }.let { w -> w.firstOrNull { it.google && it.main } ?: w.firstOrNull { it.google } ?: w.firstOrNull() }
                        if (best == null) nav.say(none)
                        p.copy(calendarTo = best?.id?.toString().orEmpty())
                    }
                }, stringResource(R.string.gcal_add_detail)) }
                Reveal(adding && calendars != null, gap = 0.dp) {
                    if (writable.none { it.id.toString() == phone.calendarTo }) Text(stringResource(R.string.gcal_gone), CardPadding.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    writable.forEach { c ->
                        val on = c.id.toString() == phone.calendarTo
                        CalendarLine(c, Modifier.selectable(on, role = Role.RadioButton) { change { it.copy(calendarTo = c.id.toString()) } }) { RadioButton(on, null) }
                    }
                    rowDivider(CardPadding.padding(vertical = 4.dp))
                    Column(CardPadding) {
                        SwitchRow(stringResource(R.string.gcal_dates), phone.calendarDates, { on -> change { it.copy(calendarDates = on) } }, stringResource(R.string.gcal_dates_detail))
                        SwitchRow(stringResource(R.string.gcal_events), phone.calendarEvents, { on -> change { it.copy(calendarEvents = on) } }, stringResource(R.string.gcal_events_detail))
                    }
                }
            }
        }
        item { Text(stringResource(R.string.gcal_note), Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

private suspend fun calendarsOf(context: android.content.Context) = withContext(Dispatchers.IO) { runCatching { PhoneCalendar.source(context).calendars() }.getOrDefault(emptyList()) }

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
