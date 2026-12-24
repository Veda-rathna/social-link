package io.github.vedarathna.sociallink.ui.auth

import io.github.vedarathna.sociallink.ui.more.endButton
import io.github.vedarathna.sociallink.time.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.data.newItem
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.LocalApp
import io.github.vedarathna.sociallink.ui.nav.LocalData
import io.github.vedarathna.sociallink.ui.nav.LocalNav
import io.github.vedarathna.sociallink.ui.nav.LocalPhone
import io.github.vedarathna.sociallink.platform.Answer
import io.github.vedarathna.sociallink.platform.Permission
import kotlinx.coroutines.launch

private const val MAX_PEOPLE = 5

/** A chosen person, kept as "name<tab>number" so it survives rotation. */
private fun entry(name: String, phone: String = "") = name.trim().replace('\t', ' ') + "\t" + phone.trim()

@Composable
internal fun FirstSteps() {
    val data = LocalData.current
    // Which steps to show is decided once: someone whose people came from Google Drive only chooses the reminder.
    val has = rememberSaveable { data.contacts.isNotEmpty() }
    var step by rememberSaveable { mutableIntStateOf(1) }
    var people by rememberSaveable { mutableStateOf(listOf<String>()) }
    var keep by rememberSaveable { mutableStateOf("14") }

    val now = if (has) 3 else step
    val back: (() -> Unit)? = when {
        has || now == 1 -> null
        now == 3 && people.isEmpty() -> { { step = 1 } }
        else -> { { step = now - 1 } }
    }
    BackHandler(back != null) { back?.invoke() }
    AuthPage(back) {
        if (back == null && !roomy) Spacer(Modifier.height(24.dp))
        if (!has) Text(stringResource(Res.string.step_count, now), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
        when (now) {
            1 -> Who(people, { people = it }) { step = if (people.isEmpty()) 3 else 2 }
            2 -> HowOften(keep, { keep = it }) { step = 3 }
            else -> Reminders(if (has) emptyList() else people, keep)
        }
    }
}

/** In a large window the buttons stand at the bottom of the card, at the same place on every step. */
@Composable
private fun ColumnScope.ToBottom() { if (roomy) Spacer(Modifier.weight(1f)) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Who(people: List<String>, onChange: (List<String>) -> Unit, onNext: () -> Unit) {
    val nav = LocalNav.current
    var typed by rememberSaveable { mutableStateOf("") }
    val current by rememberUpdatedState(people)
    fun add(name: String, number: String = "") {
        if (name.isBlank() || current.size >= MAX_PEOPLE || current.any { it.substringBefore('\t').equals(name.trim(), true) }) return
        onChange(current + entry(name, number))
    }
    // The system's own picker hands over one number, so the app never needs access to all contacts.
    val device = LocalApp.current.platform
    val pick = if (device.features.contactPicker) device.pickers.contact { p -> if (p != null) add(p.name, p.phones.firstOrNull().orEmpty()) } else null
    var noApp by remember { mutableStateOf(false) }

    Headline(stringResource(Res.string.step_who), stringResource(Res.string.step_who_text))
    if (people.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        people.forEach { p ->
            val name = p.substringBefore('\t')
            val remove = stringResource(Res.string.step_remove, name)
            InputChip(true, { onChange(people - p) }, { Text(name) }, Modifier.heightIn(min = 40.dp), trailingIcon = { Icon(Icons.Rounded.Close, remove, Modifier.size(18.dp)) })
        }
    }
    if (people.size < MAX_PEOPLE) {
        if (pick != null) SoftButton(stringResource(Res.string.step_from_contacts), { noApp = !pick() }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Contacts)
        if (noApp) ErrorLine(stringResource(Res.string.no_app))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextBox(typed, { typed = it }, stringResource(Res.string.step_type_name), Modifier.weight(1f), capitalize = KeyboardCapitalization.Words, maxLength = 80)
            Spacer(Modifier.width(8.dp))
            FilledTonalIconButton({ add(typed); typed = "" }, Modifier.size(48.dp), enabled = typed.isNotBlank()) { Icon(Icons.Rounded.Add, stringResource(Res.string.step_add)) }
        }
    } else Text(stringResource(Res.string.step_full), style = MaterialTheme.typography.bodyMedium)
    ToBottom()
    Spacer(Modifier.height(8.dp))
    // A name still in the box counts when continuing.
    if (people.isNotEmpty() || typed.isNotBlank()) MainButton(stringResource(Res.string.step_continue), { add(typed); typed = ""; onNext() }, Modifier.endButton())
    else TextButton(onNext, Modifier.endButton(0.dp).heightIn(min = 48.dp)) { Text(stringResource(Res.string.step_skip)) }
}

@Composable
private fun ColumnScope.HowOften(keep: String, onPick: (String) -> Unit, onNext: () -> Unit) {
    Headline(stringResource(Res.string.step_often), stringResource(Res.string.step_often_text))
    Column(Modifier.selectableGroup()) {
        listOf("7" to Res.string.step_weekly, "14" to Res.string.step_fortnight, "30" to Res.string.step_monthly).forEach { (days, label) ->
            Row(Modifier.fillMaxWidth().selectable(keep == days, role = Role.RadioButton) { onPick(days) }.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(keep == days, null)
                Spacer(Modifier.width(16.dp))
                Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
    ToBottom()
    MainButton(stringResource(Res.string.step_continue), onNext, Modifier.endButton())
}

@Composable
private fun ColumnScope.Reminders(people: List<String>, keep: String) {
    val app = LocalApp.current
    val phone = LocalPhone.current
    var minute by rememberSaveable { mutableIntStateOf(phone.summaryMinute) }
    var finishing by remember { mutableStateOf(false) }

    fun finish(on: Boolean) {
        if (finishing) return
        finishing = true
        app.scope.launch {
            val added = nowMillis()
            val items = people.map {
                val (name, number) = it.split('\t', limit = 2)
                newItem("contact", "c", "name" to name, "phone" to number.ifEmpty { null }, "cats" to listOf("close"), "cat" to "close", "keep" to keep, "added" to added)
            }
            if (items.isNotEmpty()) app.actions.save(*items.toTypedArray())
            app.repo.prefs.update { it.copy(welcomeDone = true, remindersOn = on, summaryMinute = minute) }
            app.platform.reminders.settingsChanged()
        }
    }
    val ask = app.platform.pickers.permission(Permission.NOTIFICATIONS) { finish(it == Answer.YES) }

    Headline(stringResource(Res.string.step_remind), stringResource(Res.string.step_remind_text))
    TimeBox(clock(minute / 60, minute % 60), { v ->
        val (h, m) = v.split(':').map { it.toInt() }
        minute = h * 60 + m
    }, stringResource(Res.string.step_time), if (roomy) Modifier.width(240.dp) else Modifier, canClear = false)
    val turnOn: @Composable (Modifier) -> Unit = { m -> MainButton(stringResource(Res.string.step_turn_on), { if (app.platform.allowed(Permission.NOTIFICATIONS)) finish(true) else ask() }, m, enabled = !finishing) }
    val notNow: @Composable (Modifier) -> Unit = { m -> TextButton({ finish(false) }, m.heightIn(min = 48.dp), enabled = !finishing) { Text(stringResource(Res.string.step_not_now)) } }
    ToBottom()
    if (roomy) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End), Alignment.CenterVertically) { notNow(Modifier); turnOn(Modifier) }
    else { turnOn(Modifier.fillMaxWidth()); notNow(Modifier.fillMaxWidth()) }
}
