package io.github.vedarathna.sociallink.ui.people

import io.github.vedarathna.sociallink.ui.theme.Water
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PhoneMissed
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.Interaction
import io.github.vedarathna.sociallink.data.PhoneSettings
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** A sheet that opens fully and scrolls when the text is large. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Sheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { Stage { content() } }
    }

@Composable
internal fun SheetTitle(text: String) = Text(text, Modifier.entrance().semantics { heading() }, style = MaterialTheme.typography.headlineMedium)

/** Records a call, meeting or message. With one person given, saving takes one tap. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LogSheet(request: LogRequest, onClose: () -> Unit) {
    val data = LocalData.current
    val app = LocalApp.current
    val nav = LocalNav.current
    val today = LocalRules.current.today
    val old = request.editId?.let { data.interaction(it) }
    if (request.editId != null && old == null) { LaunchedEffect(Unit) { onClose() }; return }

    var people by rememberSaveable { mutableStateOf(ArrayList(old?.people ?: request.people)) }
    var type by rememberSaveable { mutableStateOf(old?.type ?: request.type) }
    var missed by rememberSaveable { mutableStateOf(old?.missed ?: request.missed) }
    var date by rememberSaveable { mutableStateOf<LocalDate>(old?.date ?: today) }
    var note by rememberSaveable { mutableStateOf(old?.note ?: "") }
    var picking by rememberSaveable { mutableStateOf(false) }

    Sheet(onClose) {
        SheetTitle(stringResource(if (old == null) R.string.sheet_log_title else R.string.sheet_log_edit))
        PeopleBox(people, { people = ArrayList(it) }, stringResource(R.string.sheet_who))
        Choices(Interaction.TYPES, type, { typeName(it) }, { type = it })
        SwitchRow(stringResource(R.string.sheet_no_answer), missed, { missed = it })
        val yesterday = today.minusDays(1)
        val other = date != today && date != yesterday
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            @Composable fun chip(on: Boolean, text: String, pick: () -> Unit) =
                FilterChip(on, pick, { Text(text) }, Modifier.heightIn(min = 40.dp), colors = chipColors(), leadingIcon = if (on) { { Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)) } } else null)
            chip(date == today, stringResource(R.string.today_word)) { date = today }
            chip(date == yesterday, stringResource(R.string.yesterday)) { date = yesterday }
            chip(other, if (other) shortDate(date) else stringResource(R.string.sheet_other_date)) { picking = true }
        }
        TextBox(note, { note = it }, stringResource(R.string.sheet_note), lines = 2, maxLength = 2000)
        MainButton(stringResource(R.string.save), {
            val who = people.toList()
            if (old == null) app.run({ nav.say(it) }) { log(who, type, date, note.trim(), missed) }
            else {
                val record = old.with("people" to who, "type" to type, "date" to date, "note" to note.trim(), "status" to if (missed) "missed" else null)
                app.run({ nav.say(it) }) { save(record) }
            }
            onClose()
        }, Modifier.fillMaxWidth(), enabled = people.isNotEmpty())
        if (old != null) SoftButton(stringResource(R.string.delete), { app.run({ nav.say(it) }) { delete(old) }; onClose() }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Delete, danger = true)
    }

    if (picking) {
        val state = rememberDatePickerState(date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog({ picking = false },
            confirmButton = { TextButton({ state.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }; picking = false }) { Text(stringResource(R.string.ok)) } },
            dismissButton = { TextButton({ picking = false }) { Text(stringResource(R.string.cancel)) } }) { DatePicker(state) }
    }
}

private fun dayOf(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

/** Asks about a call or message started from the app, when the person comes back to it. */
@Composable
fun DidYouTalk(phone: PhoneSettings) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val data = LocalData.current
    var show by remember(phone.askAbout, phone.askAt) { mutableStateOf(false) }
    fun clear() { app.scope.launch { app.repo.prefs.update { it.copy(askAbout = "", askAt = 0) } } }

    LifecycleResumeEffect(phone.askAbout, phone.askAt) {
        if (phone.askAbout.isNotEmpty()) {
            val now = System.currentTimeMillis()
            when {
                dayOf(now) != dayOf(phone.askAt) -> clear()
                now - phone.askAt >= 4000 -> show = true
            }
        }
        onPauseOrDispose {}
    }

    val c = data.contact(phone.askAbout)
    if (!show || c == null) return
    val type = phone.askType
    fun answer(note: String?, missed: Boolean = false) {
        show = false
        if (note != null) app.run({ nav.say(it) }) { log(listOf(c.id), type, note = note.trim(), missed = missed) }
        clear()
    }
    DidYouTalkSheet(c.first, type == "message", onYes = { answer(it) }, onMissed = { answer(it, missed = true) }, onSkip = { answer(null) })
}

@Composable
fun DidYouTalkSheet(name: String, message: Boolean, onYes: (String) -> Unit, onMissed: (String) -> Unit, onSkip: () -> Unit) {
    var note by rememberSaveable { mutableStateOf("") }
    Sheet(onSkip) {
        SheetTitle(stringResource(if (message) R.string.ask_message else R.string.ask_talk, name))
        TextBox(note, { note = it }, stringResource(R.string.ask_note), maxLength = 2000)
        MainButton(stringResource(R.string.ask_yes), { onYes(note) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Check)
        if (!message) SoftButton(stringResource(R.string.ask_missed), { onMissed(note) }, Modifier.fillMaxWidth(), icon = Icons.AutoMirrored.Rounded.PhoneMissed)
        TextButton(onSkip, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.ask_skip)) }
    }
}

/** What the + button offers. On a person's page the talk and the event are filled in with them. */
@Composable
fun AddMenu(personId: String?, onClose: () -> Unit) {
    val nav = LocalNav.current
    val person = personId?.let { LocalData.current.contact(it) }
    val people = listOfNotNull(person?.id)
    Sheet(onClose) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AddRow(Icons.Rounded.Call, if (person == null) stringResource(R.string.add_log) else stringResource(R.string.add_log_with, person.first)) { onClose(); nav.log(LogRequest(people)) }
            AddRow(Icons.Rounded.EditNote, if (person == null) stringResource(R.string.add_note) else stringResource(R.string.add_note_with, person.first)) { onClose(); nav.note(person?.id) }
            AddRow(Icons.Rounded.Alarm, if (person == null) stringResource(R.string.add_reminder) else stringResource(R.string.add_reminder_with, person.first)) { onClose(); nav.open(Route.EditReminder(people)) }
            AddRow(Icons.Rounded.Event, if (person == null) stringResource(R.string.add_event) else stringResource(R.string.add_event_with, person.first)) { onClose(); nav.open(Route.EditEvent(people = people)) }
            AddRow(Icons.Rounded.PersonAdd, stringResource(R.string.add_person)) { onClose(); nav.open(Route.EditPerson()) }
            AddRow(Icons.Rounded.DocumentScanner, stringResource(R.string.add_scan)) { onClose(); nav.open(Route.EditPerson(scan = true)) }
        }
    }
}

@Composable
private fun AddRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().entrance(60.dp).press(source, 0.96f).clip(Slant(16.dp)).background(Water.Ink).edge(MaterialTheme.colorScheme.primary, 16.dp).clickable(source, ripple(), role = Role.Button, onClick = onClick).heightIn(min = 58.dp).padding(start = 30.dp, end = 20.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(18.dp))
        Text(text, style = MaterialTheme.typography.titleLarge)
    }
}
