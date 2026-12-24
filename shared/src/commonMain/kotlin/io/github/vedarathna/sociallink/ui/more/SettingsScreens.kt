package io.github.vedarathna.sociallink.ui.more

import io.github.vedarathna.sociallink.time.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.vedarathna.sociallink.platform.Answer
import io.github.vedarathna.sociallink.platform.Permission
import io.github.vedarathna.sociallink.platform.SettingsPage
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.data.Cat
import io.github.vedarathna.sociallink.data.PhoneSettings
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

@Composable
fun ReminderSettingsScreen() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val phone = LocalPhone.current
    val settings = LocalData.current.settings
    val device = app.platform
    val noApp = stringResource(Res.string.no_app)
    val testSent = stringResource(Res.string.set_test_sent)

    var allowed by remember { mutableStateOf(true) }
    var denied by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        allowed = device.allowed(Permission.NOTIFICATIONS)
        if (allowed) denied = false
        onPauseOrDispose {}
    }

    fun change(f: (PhoneSettings) -> PhoneSettings) { app.scope.launch { app.repo.prefs.update(f); device.reminders.settingsChanged() } }
    // Settings that go along to another phone are saved quietly: the control itself shows the new value.
    fun share(vararg fields: Pair<String, Any?>) = app.run { save(settings.with(*fields)) }

    val permission = device.pickers.permission(Permission.NOTIFICATIONS) { answer ->
        val ok = answer == Answer.YES
        denied = !ok
        allowed = device.allowed(Permission.NOTIFICATIONS)
        change { it.copy(remindersOn = ok) }
    }

    ListScreen(stringResource(Res.string.more_reminders), onBack = { nav.back() }) {
        item {
            Panel(Modifier.padding(bottom = CardGap), PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                SwitchRow(stringResource(Res.string.set_summary), phone.remindersOn, { on ->
                    if (on && !device.allowed(Permission.NOTIFICATIONS)) permission()
                    else change { it.copy(remindersOn = on) }
                }, stringResource(Res.string.set_summary_detail))
                Reveal(phone.remindersOn) { TimeBox(clock(phone.summaryMinute / 60, phone.summaryMinute % 60), { v ->
                    val (h, m) = v.split(':').map { it.toInt() }
                    change { it.copy(summaryMinute = h * 60 + m) }
                }, stringResource(Res.string.set_time), Modifier.padding(vertical = 8.dp), canClear = false) }
                if (device.features.lockScreen) SwitchRow(stringResource(Res.string.set_names), phone.namesOnLockScreen, { on -> change { it.copy(namesOnLockScreen = on) } }, stringResource(Res.string.set_names_detail))
                SwitchRow(stringResource(Res.string.set_digest), settings.digest, { share("digest" to it) }, stringResource(Res.string.set_digest_detail))
            }
        }
        if (device.switches.isNotEmpty()) item {
            Panel(Modifier.padding(bottom = CardGap), PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                device.switches.forEach { s ->
                    var on by remember(s.title) { mutableStateOf(s.get()) }
                    SwitchRow(stringResource(s.title), on, { v -> if (s.set(v)) on = v else nav.say(text(Res.string.switch_failed)) }, stringResource(s.detail))
                }
            }
        }
        if (denied || (phone.remindersOn && !allowed)) item {
            Panel(Modifier.padding(bottom = CardGap)) {
                Text(stringResource(Res.string.set_blocked), style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                SoftButton(stringResource(Res.string.set_open_notifications), { if (!device.openSettings(SettingsPage.NOTIFICATIONS)) nav.say(noApp) })
            }
        }
        item { TitledPanel(stringResource(Res.string.set_birthdays)) { DayChips(listOf(0, 1, 3, 7, 14, 30), settings.offsets) { share("offsets" to it) } } }
        item { TitledPanel(stringResource(Res.string.set_events)) { DayChips(listOf(0, 1, 3, 7), settings.eventOffsets) { share("eventOffsets" to it) } } }

        item { SoftButton(stringResource(Res.string.set_test), { device.reminders.test(); nav.say(testSent) }, Modifier.padding(top = 4.dp).fillMaxWidth()) }
        if (device.features.batterySettings) item {
            Panel(Modifier.padding(top = 16.dp)) {
                Text(stringResource(Res.string.set_battery_title), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(Res.string.set_battery_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                SoftButton(stringResource(Res.string.set_battery_open), { if (!device.openSettings(SettingsPage.APP)) nav.say(noApp) })
            }
        }
    }
}

/** Several days out of a few, as chips. At least one stays chosen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayChips(options: List<Int>, chosen: List<Int>, onChange: (List<Int>) -> Unit) {
    val nav = LocalNav.current
    val keepOne = stringResource(Res.string.set_keep_one)
    FlowRow(CardPadding, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Days set elsewhere stay visible so they can be removed.
        (options + chosen).distinct().sorted().forEach { d ->
            val on = d in chosen
            PickChip(on, if (d == 0) stringResource(Res.string.set_same_day) else pluralStringResource(Res.plurals.set_days, d, d)) {
                val next = if (on) chosen - d else chosen + d
                if (next.isNotEmpty()) onChange(next.distinct().sortedDescending()) else nav.say(keepOne)
            }
        }
    }
}

@Composable
private fun keepText(days: Int): String = if (days <= 0) stringResource(Res.string.cat_off) else pluralStringResource(Res.plurals.cat_every, days, days)

@Composable
fun CategorySettingsScreen() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val settings = LocalData.current.settings
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val order = settings.catOrder
    val buzz = rememberBuzz()

    fun keepWith(changes: Map<String, Int>): Map<String, Any?> = (settings.json["keepDays"] as? JsonObject).orEmpty() + changes
    fun move(from: Int, to: Int) {
        buzz.tick()
        val next = order.toMutableList().apply { add(to, removeAt(from)) }
        app.run { save(settings.with("catOrder" to next.map { it.key })) }
    }

    ListScreen(stringResource(Res.string.cat_title), onBack = { nav.back() }) {
        item { Text(stringResource(Res.string.cat_explain), Modifier.padding(horizontal = 8.dp).padding(bottom = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        cardItems("cat", order, { it.key }) { c ->
            val i = order.indexOf(c)
            ItemRow(c.label, detail = keepText(settings.keepDays(c)), onClick = { editing = c.key },
                trailing = {
                    Row {
                        IconButton({ move(i, i - 1) }, enabled = i > 0) { Icon(Icons.Rounded.KeyboardArrowUp, stringResource(Res.string.cat_up, c.label)) }
                        IconButton({ move(i, i + 1) }, enabled = i < order.lastIndex) { Icon(Icons.Rounded.KeyboardArrowDown, stringResource(Res.string.cat_down, c.label)) }
                    }
                })
        }
        item {
            TextButton({ app.run({ nav.say(it) }) { save(settings.with("catOrder" to Cat.entries.map { it.key }, "keepDays" to keepWith(Cat.entries.associate { it.key to it.defaultKeep }))) } }, Modifier.padding(top = 8.dp).heightIn(min = 48.dp)) {
                Text(stringResource(Res.string.cat_reset))
            }
        }
    }
    Cat.of(editing)?.let { c ->
        DaysSheet(c, settings.keepDays(c), { editing = null }) { days ->
            app.run({ nav.say(it) }) { save(settings.with("keepDays" to keepWith(mapOf(c.key to days)))) }
            editing = null
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DaysSheet(c: Cat, current: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val presets = listOf(0, 7, 14, 30)
    var custom by rememberSaveable { mutableStateOf(if (current in presets) "" else current.toString()) }
    val typed = custom.toIntOrNull()?.takeIf { it in 1..365 }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(c.label, style = MaterialTheme.typography.titleLarge)
            Choices(presets, current, { keepText(it) }, onPick)
            TextBox(custom, { v -> custom = v.filter { it.isDigit() } }, stringResource(Res.string.cat_custom), helper = stringResource(Res.string.cat_custom_helper), keyboard = KeyboardType.Number, maxLength = 3)
            MainButton(stringResource(Res.string.cat_custom_use), { typed?.let(onPick) }, Modifier.fillMaxWidth(), enabled = typed != null)
        }
    }
}
