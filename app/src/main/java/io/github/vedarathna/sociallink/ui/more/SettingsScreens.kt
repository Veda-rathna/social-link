package io.github.vedarathna.sociallink.ui.more

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
import android.provider.Settings.EXTRA_APP_PACKAGE
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.Cat
import io.github.vedarathna.sociallink.data.PhoneSettings
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import io.github.vedarathna.sociallink.work.Background
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

@Composable
fun ReminderSettingsScreen() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val phone = LocalPhone.current
    val settings = LocalData.current.settings
    val context = LocalContext.current
    val noApp = stringResource(R.string.no_app)
    val testSent = stringResource(R.string.set_test_sent)

    var allowed by remember { mutableStateOf(true) }
    var denied by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        allowed = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
        if (allowed) denied = false
        onPauseOrDispose {}
    }

    fun change(f: (PhoneSettings) -> PhoneSettings) { app.scope.launch { app.repo.prefs.update(f); Background.settingsChanged(context.applicationContext) } }
    // Settings shared with the website are saved quietly: the control itself shows the new value.
    fun share(vararg fields: Pair<String, Any?>) = app.run { save(settings.with(*fields)) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        denied = !ok
        allowed = ok
        change { it.copy(remindersOn = ok) }
    }

    ListScreen(stringResource(R.string.more_reminders), onBack = { nav.back() }) {
        item {
            Panel(Modifier.padding(bottom = CardGap), PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                SwitchRow(stringResource(R.string.set_summary), phone.remindersOn, { on ->
                    if (on && Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else change { it.copy(remindersOn = on) }
                }, stringResource(R.string.set_summary_detail))
                Reveal(phone.remindersOn) { TimeBox("%02d:%02d".format(java.util.Locale.ROOT, phone.summaryMinute / 60, phone.summaryMinute % 60), { v ->
                    val (h, m) = v.split(':').map { it.toInt() }
                    change { it.copy(summaryMinute = h * 60 + m) }
                }, stringResource(R.string.set_time), Modifier.padding(vertical = 8.dp), canClear = false) }
                SwitchRow(stringResource(R.string.set_names), phone.namesOnLockScreen, { on -> change { it.copy(namesOnLockScreen = on) } }, stringResource(R.string.set_names_detail))
                SwitchRow(stringResource(R.string.set_digest), settings.digest, { share("digest" to it) }, stringResource(R.string.set_digest_detail))
            }
        }
        if (denied || (phone.remindersOn && !allowed)) item {
            Panel(Modifier.padding(bottom = CardGap)) {
                Text(stringResource(R.string.set_blocked), style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                SoftButton(stringResource(R.string.set_open_notifications), {
                    if (!start(context, Intent(ACTION_APP_NOTIFICATION_SETTINGS).putExtra(EXTRA_APP_PACKAGE, context.packageName))) nav.say(noApp)
                })
            }
        }
        item { TitledPanel(stringResource(R.string.set_birthdays)) { DayChips(listOf(0, 1, 3, 7, 14, 30), settings.offsets) { share("offsets" to it) } } }
        item { TitledPanel(stringResource(R.string.set_events)) { DayChips(listOf(0, 1, 3, 7), settings.eventOffsets) { share("eventOffsets" to it) } } }

        item { SoftButton(stringResource(R.string.set_test), { Background.sendTest(context.applicationContext); nav.say(testSent) }, Modifier.padding(top = 4.dp).fillMaxWidth()) }
        item {
            Panel(Modifier.padding(top = 16.dp)) {
                Text(stringResource(R.string.set_battery_title), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.set_battery_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                SoftButton(stringResource(R.string.set_battery_open), {
                    if (!start(context, Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))) nav.say(noApp)
                })
            }
        }
    }
}

/** Several days out of a few, as chips. At least one stays chosen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayChips(options: List<Int>, chosen: List<Int>, onChange: (List<Int>) -> Unit) {
    val nav = LocalNav.current
    val keepOne = stringResource(R.string.set_keep_one)
    FlowRow(CardPadding, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Days set elsewhere (on the website) stay visible so they can be removed.
        (options + chosen).distinct().sorted().forEach { d ->
            val on = d in chosen
            PickChip(on, if (d == 0) stringResource(R.string.set_same_day) else pluralStringResource(R.plurals.set_days, d, d)) {
                val next = if (on) chosen - d else chosen + d
                if (next.isNotEmpty()) onChange(next.distinct().sortedDescending()) else nav.say(keepOne)
            }
        }
    }
}

@Composable
private fun keepText(days: Int): String = if (days <= 0) stringResource(R.string.cat_off) else pluralStringResource(R.plurals.cat_every, days, days)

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

    ListScreen(stringResource(R.string.cat_title), onBack = { nav.back() }) {
        item { Text(stringResource(R.string.cat_explain), Modifier.padding(horizontal = 8.dp).padding(bottom = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        cardItems("cat", order, { it.key }) { c ->
            val i = order.indexOf(c)
            ItemRow(c.label, detail = keepText(settings.keepDays(c)), onClick = { editing = c.key },
                trailing = {
                    Row {
                        IconButton({ move(i, i - 1) }, enabled = i > 0) { Icon(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.cat_up, c.label)) }
                        IconButton({ move(i, i + 1) }, enabled = i < order.lastIndex) { Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.cat_down, c.label)) }
                    }
                })
        }
        item {
            TextButton({ app.run({ nav.say(it) }) { save(settings.with("catOrder" to Cat.entries.map { it.key }, "keepDays" to keepWith(Cat.entries.associate { it.key to it.defaultKeep }))) } }, Modifier.padding(top = 8.dp).heightIn(min = 48.dp)) {
                Text(stringResource(R.string.cat_reset))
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
            TextBox(custom, { v -> custom = v.filter { it.isDigit() } }, stringResource(R.string.cat_custom), helper = stringResource(R.string.cat_custom_helper), keyboard = KeyboardType.Number, maxLength = 3)
            MainButton(stringResource(R.string.cat_custom_use), { typed?.let(onPick) }, Modifier.fillMaxWidth(), enabled = typed != null)
        }
    }
}
