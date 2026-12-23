package io.github.vedarathna.sociallink.ui.more

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Base64
import androidx.compose.foundation.layout.*
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.PhoneSettings
import io.github.vedarathna.sociallink.data.SyncState
import io.github.vedarathna.sociallink.data.hasSample
import io.github.vedarathna.sociallink.rules.Family
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import io.github.vedarathna.sociallink.ui.people.Sheet
import io.github.vedarathna.sociallink.ui.people.SheetTitle
import io.github.vedarathna.sociallink.ui.theme.Look
import java.time.LocalTime
import kotlinx.coroutines.launch
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role

@Composable
fun MoreScreen() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val data = LocalData.current
    val phone = LocalPhone.current
    val sync by app.repo.sync.collectAsState()
    var sample by rememberSaveable { mutableStateOf(false) }
    var code by rememberSaveable { mutableStateOf(false) }
    var wiping by rememberSaveable { mutableStateOf(false) }
    if (sample) SampleDialog { sample = false }
    if (wiping) WipeSheet { wiping = false }
    if (code) CodeSheet { code = false }
    ListScreen(stringResource(R.string.more_title)) {
        item { Text(syncText(sync, phone), Modifier.padding(start = 8.dp, bottom = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }

        item {
            TitledPanel(stringResource(R.string.more_people)) {
                val n = data.circles.size
                val family = remember(data) { Family.of(data).members.size - 1 }
                Entry(Icons.Rounded.AccountTree, R.string.family_title, if (family == 0) stringResource(R.string.family_detail) else pluralStringResource(R.plurals.people_count_plain, family, family)) { nav.open(Route.FamilyTree()) }
                Entry(Icons.Rounded.Groups, R.string.more_circles, pluralStringResource(R.plurals.more_circle_count, n, n)) { nav.open(Route.Circles) }
                Entry(Icons.Rounded.History, R.string.more_history, data.interactions.size.let { pluralStringResource(R.plurals.more_talk_count, it, it) }) { nav.open(Route.History) }
                Entry(Icons.Rounded.Contacts, R.string.import_title, stringResource(R.string.import_detail)) { nav.open(Route.ImportContacts) }
            }
        }
        item {
            TitledPanel(stringResource(R.string.more_settings)) {
                val value = if (phone.remindersOn) clockTime(LocalTime.of(phone.summaryMinute / 60, phone.summaryMinute % 60)) else stringResource(R.string.more_off)
                Entry(Icons.Rounded.Notifications, R.string.more_reminders, value) { nav.open(Route.ReminderSettings) }
                Entry(Icons.Rounded.Palette, R.string.look_title, stringResource(Look.of(phone.look).label) + ", " + stringResource((modes.find { it.first == phone.theme } ?: modes[0]).second).lowercase()) { nav.open(Route.Appearance) }
                Entry(Icons.Rounded.CalendarMonth, R.string.gcal_title, stringResource(when { phone.calendarShown && phone.calendarTo.isNotEmpty() -> R.string.gcal_both; phone.calendarShown -> R.string.gcal_shown; phone.calendarTo.isNotEmpty() -> R.string.gcal_added; else -> R.string.more_off })) { nav.open(Route.CalendarSettings) }
                Entry(Icons.Rounded.Sync, R.string.csync_title, stringResource(if (phone.contactSync) R.string.csync_on else R.string.more_off)) { nav.open(Route.ContactSettings) }
                Entry(Icons.Rounded.Label, R.string.more_categories, stringResource(R.string.more_categories_detail)) { nav.open(Route.CategorySettings) }
                Entry(Icons.Rounded.Phone, R.string.acc_code, if (phone.countryCode.isEmpty()) stringResource(R.string.acc_code_none) else "+" + phone.countryCode) { code = true }
            }
        }
        item {
            TitledPanel(stringResource(R.string.data_title)) {
                Entry(Icons.Rounded.CloudDone.takeIf { phone.google.isNotEmpty() && !phone.signInAgain } ?: Icons.Rounded.CloudOff, R.string.data_screen, if (phone.signInAgain) stringResource(R.string.drive_again) else phone.google.ifEmpty { stringResource(R.string.drive_off) }) { nav.open(Route.YourData) }
                val loaded = data.hasSample
                Entry(if (loaded) Icons.Rounded.CleaningServices else Icons.Rounded.AutoAwesome, if (loaded) R.string.sample_remove else R.string.sample_add, stringResource(if (loaded) R.string.sample_remove_detail else R.string.sample_off)) { sample = true }
                if (data.contacts.isNotEmpty() || data.interactions.isNotEmpty() || data.events.isNotEmpty() || data.circles.isNotEmpty())
                    ItemRow(stringResource(R.string.wipe_title), detail = stringResource(R.string.wipe_detail), onClick = { wiping = true }, leading = { IconTile(Icons.Rounded.DeleteForever, MaterialTheme.colorScheme.error) })
            }
        }
        item {
            TitledPanel(stringResource(R.string.more_help_title)) {
                Entry(Icons.AutoMirrored.Rounded.HelpOutline, R.string.more_help, null) { nav.open(Route.Help) }
                Entry(Icons.Rounded.Info, R.string.more_about, null) { nav.open(Route.About) }
            }
        }
    }
}

/** Asks before the sample people are added or taken out. */
@Composable
fun SampleDialog(onClose: () -> Unit) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val context = LocalContext.current.applicationContext
    val loaded = LocalData.current.hasSample
    ConfirmDialog(stringResource(if (loaded) R.string.sample_remove_title else R.string.sample_add_title), stringResource(if (loaded) R.string.sample_remove_text else R.string.sample_add_text), stringResource(if (loaded) R.string.sample_remove else R.string.sample_add), {
        onClose()
        app.run({ nav.say(it) }) {
            if (loaded) removeSample() else addSample { name -> "data:image/webp;base64," + Base64.encodeToString(context.assets.open("sample/$name.webp").use { it.readBytes() }, Base64.NO_WRAP) }
        }
    }, onClose)
}

/** Asks before everything is deleted. The word has to be typed, so it cannot happen by a slip of the finger. */
@Composable
private fun WipeSheet(onClose: () -> Unit) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val data = LocalData.current
    var typed by rememberSaveable { mutableStateOf("") }
    val people = data.contacts.size
    val talks = data.interactions.size
    val counts = stringResource(R.string.wipe_counts, pluralStringResource(R.plurals.people_count_plain, people, people), pluralStringResource(R.plurals.wipe_talks, talks, talks))
    Sheet(onClose) {
        SheetTitle(stringResource(R.string.wipe_ask))
        Text(stringResource(R.string.wipe_text, counts), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SoftButton(stringResource(R.string.wipe_backup), { onClose(); nav.open(Route.YourData) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Save)
        TextBox(typed, { typed = it }, stringResource(R.string.wipe_type), Modifier.padding(top = 8.dp), capitalize = KeyboardCapitalization.None, maxLength = 20)
        SoftButton(stringResource(R.string.wipe_title), { onClose(); app.run({ nav.say(it) }) { removeEverything() } }, Modifier.fillMaxWidth(), danger = true, enabled = typed.trim().equals(stringResource(R.string.wipe_word), true))
    }
}

@Composable
private fun Entry(icon: ImageVector, title: Int, detail: String?, onClick: () -> Unit) =
    ItemRow(stringResource(title), detail = detail, onClick = onClick, leading = { IconTile(icon) },
        trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })

@Composable
private fun syncText(s: SyncState, phone: PhoneSettings): String = when {
    phone.google.isEmpty() -> stringResource(R.string.more_saved_phone)
    phone.signInAgain -> stringResource(R.string.drive_again_text)
    s.running -> stringResource(R.string.more_saving)
    s.error != null -> stringResource(R.string.more_sync_error, s.error)
    s.waiting > 0 -> pluralStringResource(R.plurals.more_waiting, s.waiting, s.waiting)
    else -> stringResource(R.string.more_saved)
}

/** The country code for WhatsApp numbers saved without one. */
@Composable
private fun CodeSheet(onClose: () -> Unit) {
    val app = LocalApp.current
    val phone = LocalPhone.current
    var typed by rememberSaveable { mutableStateOf(phone.countryCode) }
    Sheet(onClose) {
        SheetTitle(stringResource(R.string.acc_code))
        TextBox(typed, { v -> typed = v.filter { it.isDigit() } }, stringResource(R.string.acc_code), helper = stringResource(R.string.acc_code_helper), keyboard = KeyboardType.Number, maxLength = 4)
        MainButton(stringResource(R.string.save), { val saved = typed; app.scope.launch { app.repo.prefs.update { it.copy(countryCode = saved) } }; onClose() }, Modifier.fillMaxWidth())
    }
}

/** False when no app on the phone can do it. */
internal fun start(context: Context, intent: Intent): Boolean = try { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (e: ActivityNotFoundException) { false }
