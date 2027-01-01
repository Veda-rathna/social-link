package io.github.vedarathna.sociallink.ui.people

import androidx.compose.foundation.focusable
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import io.github.vedarathna.sociallink.time.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PhoneMissed
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.data.FollowUp
import io.github.vedarathna.sociallink.data.Interaction
import io.github.vedarathna.sociallink.data.PhoneSettings
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * A sheet that opens fully and scrolls when the text is large. In a large window it is a window of [width],
 * and Ctrl or Command with Enter does [onSave]. [takeKeys] is false when a text box in it takes the keyboard itself.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Sheet(onClose: () -> Unit, width: Dp = 520.dp, onSave: (() -> Unit)? = null, takeKeys: Boolean = true, content: @Composable ColumnScope.() -> Unit) =
    Overlay(onClose, width) {
        var keys: Modifier = Modifier
        if (onSave != null && roomy) {
            val here = remember { FocusRequester() }
            LaunchedEffect(Unit) { if (takeKeys) runCatching { here.requestFocus() } }
            keys = Modifier.onPreviewKeyEvent { e ->
                (e.type == KeyEventType.KeyDown && (e.isCtrlPressed || e.isMetaPressed) && (e.key == Key.Enter || e.key == Key.NumPadEnter)).also { if (it) onSave() }
            }.focusRequester(here).focusable()
        }
        Column(keys.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    }

@Composable
internal fun SheetTitle(text: String) = Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)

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
    var date by rememberSaveable { mutableStateOf<LocalDate>(old?.date ?: request.date ?: today) }
    var note by rememberSaveable { mutableStateOf(old?.note ?: request.note) }
    // A new entry for today happened now. For another day the time is asked.
    var time by rememberSaveable { mutableStateOf(old?.time ?: request.time ?: if (request.date == null || request.date == today) app.actions.clock() else "") }
    var timed by rememberSaveable { mutableStateOf(old != null || request.time != null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val next = rememberFollowUp(today, request.next)
    fun day(d: LocalDate) {
        if (!timed) time = if (d == today) app.actions.clock() else ""
        date = d
    }

    fun save() {
        if (people.isEmpty()) return
        val who = people.toList()
        if (old == null) app.run({ nav.say(it) }) { log(who, type, date, note.trim(), missed, time, next.result(who.mapNotNull { data.contact(it)?.first })) }
        else {
            val record = old.with("people" to who, "type" to type, "date" to date, "time" to time, "note" to note.trim(), "status" to if (missed) "missed" else null)
            app.run({ nav.say(it) }) { save(record) }
        }
        onClose()
    }
    fun remove() { old?.let { app.run({ nav.say(it) }) { delete(old) } }; onClose() }

    Sheet(onClose, onSave = ::save) {
        SheetTitle(stringResource(if (old == null) Res.string.sheet_log_title else Res.string.sheet_log_edit))
        PeopleBox(people, { people = ArrayList(it) }, stringResource(Res.string.sheet_who))
        Choices(Interaction.TYPES, type, { typeName(it) }, { type = it })
        SwitchRow(stringResource(Res.string.sheet_no_answer), missed, { missed = it })
        val yesterday = today.minusDays(1)
        val other = date != today && date != yesterday
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PickChip(date == today, stringResource(Res.string.today_word)) { day(today) }
            PickChip(date == yesterday, stringResource(Res.string.yesterday)) { day(yesterday) }
            PickChip(other, if (other) shortDate(date) else stringResource(Res.string.sheet_other_date)) { picking = true }
        }
        TimeBox(time, { time = it; timed = true }, stringResource(Res.string.sheet_time))
        TextBox(note, { note = it }, stringResource(Res.string.sheet_note), lines = 2, maxLength = 2000)
        if (old == null) FollowUpPart(next)
        // With a mouse the buttons stand at the end, at their own width.
        if (roomy) Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (old != null) SoftButton(stringResource(Res.string.delete), ::remove, icon = Icons.Rounded.Delete, danger = true)
            Spacer(Modifier.weight(1f))
            MainButton(stringResource(Res.string.save), ::save, Modifier.widthIn(min = 120.dp), enabled = people.isNotEmpty())
        } else {
            MainButton(stringResource(Res.string.save), ::save, Modifier.fillMaxWidth(), enabled = people.isNotEmpty())
            if (old != null) SoftButton(stringResource(Res.string.delete), ::remove, Modifier.fillMaxWidth(), icon = Icons.Rounded.Delete, danger = true)
        }
    }

    if (picking) DayDialog(date, { picking = false }) { day(it); picking = false }
}

private fun dayOf(millis: Long) = localTimeOf(millis).date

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
            val now = nowMillis()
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
    // The call began when the app opened the dialler, not when this question is answered.
    val calledAt = localTimeOf(phone.askAt).time.clock()
    fun answer(note: String?, missed: Boolean = false, next: FollowUp? = null) {
        show = false
        if (note != null) app.run({ nav.say(it) }) { log(listOf(c.id), type, note = note.trim(), missed = missed, time = calledAt, next = next) }
        clear()
    }
    DidYouTalkSheet(c.first, type == "message", onYes = { note, next -> answer(note, next = next) }, onMissed = { note, next -> answer(note, missed = true, next = next) }, onSkip = { answer(null) })
}

@Composable
fun DidYouTalkSheet(name: String, message: Boolean, onYes: (String, FollowUp?) -> Unit, onMissed: (String, FollowUp?) -> Unit, onSkip: () -> Unit) {
    var note by rememberSaveable { mutableStateOf("") }
    val next = rememberFollowUp(LocalRules.current.today)
    Sheet(onSkip) {
        SheetTitle(stringResource(if (message) Res.string.ask_message else Res.string.ask_talk, name))
        TextBox(note, { note = it }, stringResource(Res.string.ask_note), maxLength = 2000)
        FollowUpPart(next)
        MainButton(stringResource(Res.string.ask_yes), { onYes(note, next.result(listOf(name))) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Check)
        if (!message) SoftButton(stringResource(Res.string.ask_missed), { onMissed(note, next.result(listOf(name))) }, Modifier.fillMaxWidth(), icon = Icons.AutoMirrored.Rounded.PhoneMissed)
        TextButton(onSkip, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(Res.string.ask_skip)) }
    }
}

/** What the + button offers. On a person's page the talk and the event are filled in with them. */
@Composable
fun AddMenu(personId: String?, onClose: () -> Unit) {
    val nav = LocalNav.current
    val person = personId?.let { LocalData.current.contact(it) }
    val people = listOfNotNull(person?.id)
    val features = LocalApp.current.platform.features
    Sheet(onClose, width = 440.dp) {
        Column {
            SheetRow(Icons.Rounded.Call, if (person == null) stringResource(Res.string.add_log) else stringResource(Res.string.add_log_with, person.first)) { onClose(); nav.log(LogRequest(people)) }
            SheetRow(Icons.Rounded.ShortText, stringResource(Res.string.say_title)) { onClose(); nav.sentence = person?.id.orEmpty() }
            SheetRow(Icons.Rounded.EditNote, if (person == null) stringResource(Res.string.add_note) else stringResource(Res.string.add_note_with, person.first)) { onClose(); nav.note(person?.id) }
            SheetRow(Icons.Rounded.Alarm, if (person == null) stringResource(Res.string.add_reminder) else stringResource(Res.string.add_reminder_with, person.first)) { onClose(); nav.open(Route.EditReminder(people)) }
            SheetRow(Icons.Rounded.Event, if (person == null) stringResource(Res.string.add_event) else stringResource(Res.string.add_event_with, person.first)) { onClose(); nav.open(Route.EditEvent(people = people)) }
            SheetRow(Icons.Rounded.PersonAdd, stringResource(Res.string.add_person)) { onClose(); nav.open(Route.EditPerson()) }
            if (features.contacts) SheetRow(Icons.Rounded.Contacts, stringResource(Res.string.import_title)) { onClose(); nav.open(Route.ImportContacts) }
            if (features.cardScan) SheetRow(Icons.Rounded.DocumentScanner, stringResource(Res.string.add_scan)) { onClose(); nav.open(Route.EditPerson(scan = true)) }
        }
    }
}

@Composable
internal fun SheetRow(icon: ImageVector, text: String, danger: Boolean = false, onClick: () -> Unit) = ItemRow(text, onClick = onClick, leading = { IconTile(icon, if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) })
