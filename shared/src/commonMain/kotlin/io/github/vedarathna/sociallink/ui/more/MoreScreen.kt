package io.github.vedarathna.sociallink.ui.more

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.*
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.data.PhoneSettings
import io.github.vedarathna.sociallink.data.SyncState
import io.github.vedarathna.sociallink.data.hasSample
import io.github.vedarathna.sociallink.rules.Family
import io.github.vedarathna.sociallink.rules.findTwins
import kotlinx.datetime.number
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import io.github.vedarathna.sociallink.ui.people.Sheet
import io.github.vedarathna.sociallink.ui.people.SheetTitle
import io.github.vedarathna.sociallink.ui.theme.Look
import kotlinx.datetime.LocalTime
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import androidx.compose.ui.graphics.Color
import io.github.vedarathna.sociallink.data.Cat
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role

/** The colour of the icons in a part of the menu. */
private val LocalTile = compositionLocalOf<Color?> { null }

@Composable
private fun Section(title: StringResource, color: Color, content: @Composable () -> Unit) =
    TitledPanel(stringResource(title)) { CompositionLocalProvider(LocalTile provides color, content = content) }

@Composable
fun MoreScreen() {
    val app = LocalApp.current
    val features = app.platform.features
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
    val people: @Composable () -> Unit = {
        Section(Res.string.more_people, Cat.FRIEND.color) {
            val n = data.circles.size
            val family = remember(data) { Family.of(data).members.size - 1 }
            Entry(Icons.Rounded.AccountTree, Res.string.family_title, if (family == 0) stringResource(Res.string.family_detail) else pluralStringResource(Res.plurals.people_count_plain, family, family)) { nav.open(Route.FamilyTree()) }
            Entry(Icons.Rounded.Groups, Res.string.more_circles, pluralStringResource(Res.plurals.more_circle_count, n, n), open = Route.Circles)
            Entry(Icons.Rounded.History, Res.string.more_history, data.interactions.size.let { pluralStringResource(Res.plurals.more_talk_count, it, it) }, open = Route.History)
            val twins = remember(data) { findTwins(data).size }
            if (twins > 0) Entry(Icons.Rounded.MergeType, Res.string.twin_title, pluralStringResource(Res.plurals.twin_count, twins, twins), open = Route.Duplicates)
            val year = LocalRules.current.today.let { if (it.month.number == 1 && it.day <= 15) it.year - 1 else it.year }
            if (data.interactions.isNotEmpty()) Entry(Icons.Rounded.Insights, Res.string.year_title, year.toString(), open = Route.YearReview(year))
            if (features.contacts) Entry(Icons.Rounded.Contacts, Res.string.import_title, stringResource(Res.string.import_detail), open = Route.ImportContacts)
            Entry(Icons.Rounded.UploadFile, Res.string.list_title, stringResource(Res.string.list_detail), open = Route.ImportFile)
        }
    }
    val settings: @Composable () -> Unit = {
        Section(Res.string.more_settings, Cat.COLLEGE.color) {
            val value = if (phone.remindersOn) clockTime(LocalTime(phone.summaryMinute / 60, phone.summaryMinute % 60)) else stringResource(Res.string.more_off)
            Entry(Icons.Rounded.Notifications, Res.string.more_reminders, value, open = Route.ReminderSettings)
            Entry(Icons.Rounded.Palette, Res.string.look_title, stringResource(Look.of(phone.look).label) + ", " + stringResource((modes.find { it.first == phone.theme } ?: modes[0]).second).lowercase(), open = Route.Appearance)
            if (features.calendar) Entry(Icons.Rounded.CalendarMonth, Res.string.gcal_title, stringResource(when { phone.calendarShown && phone.calendarTo.isNotEmpty() -> Res.string.gcal_both; phone.calendarShown -> Res.string.gcal_shown; phone.calendarTo.isNotEmpty() -> Res.string.gcal_added; else -> Res.string.more_off }), open = Route.CalendarSettings)
            if (features.contacts) Entry(Icons.Rounded.Sync, Res.string.csync_title, stringResource(if (phone.contactSync) Res.string.csync_on else Res.string.more_off), open = Route.ContactSettings)
            app.together?.let { Entry(Icons.Rounded.Link, Res.string.tie_title, togetherText(it, data), open = Route.Together()) }
            Entry(Icons.Rounded.Label, Res.string.more_categories, stringResource(Res.string.more_categories_detail), open = Route.CategorySettings)
            Entry(Icons.Rounded.Lock, Res.string.lock_title, stringResource(if (phone.lock.isEmpty()) Res.string.more_off else Res.string.lock_on), open = Route.Lock)
            Entry(Icons.Rounded.Phone, Res.string.acc_code, if (phone.countryCode.isEmpty()) stringResource(Res.string.acc_code_none) else "+" + phone.countryCode) { code = true }
        }
    }
    val yours: @Composable () -> Unit = {
        Section(Res.string.data_title, Cat.SCHOOL.color) {
            Entry(Icons.Rounded.CloudDone.takeIf { phone.google.isNotEmpty() && !phone.signInAgain } ?: Icons.Rounded.CloudOff, Res.string.data_screen, if (phone.signInAgain) stringResource(Res.string.drive_again) else phone.google.ifEmpty { stringResource(Res.string.drive_off) }, open = Route.YourData)
            val loaded = data.hasSample
            Entry(if (loaded) Icons.Rounded.CleaningServices else Icons.Rounded.AutoAwesome, if (loaded) Res.string.sample_remove else Res.string.sample_add, stringResource(if (loaded) Res.string.sample_remove_detail else Res.string.sample_off)) { sample = true }
            if (data.contacts.isNotEmpty() || data.interactions.isNotEmpty() || data.events.isNotEmpty() || data.circles.isNotEmpty())
                ItemRow(stringResource(Res.string.wipe_title), detail = stringResource(Res.string.wipe_detail), onClick = { wiping = true }, leading = { IconTile(Icons.Rounded.DeleteForever, MaterialTheme.colorScheme.error) })
        }
    }
    val help: @Composable () -> Unit = {
        Section(Res.string.more_help_title, Cat.CLOSE.color) {
            Entry(Icons.AutoMirrored.Rounded.HelpOutline, Res.string.more_help, null, open = Route.Help)
            Entry(Icons.Rounded.SupportAgent, Res.string.support_title, stringResource(Res.string.support_detail)) { if (!contactSupport(app.platform)) nav.say(text(Res.string.no_app)) }
            Entry(Icons.Rounded.Info, Res.string.more_about, null, open = Route.About)
        }
    }
    val title = stringResource(Res.string.more_title)
    val large = roomy
    // Alone the menu uses the width of the window. Beside a page that was opened from it, it is one list.
    val wide = large && !LocalBeside.current && pageRoom >= 840
    val three = pageRoom >= 1240
    if (wide) Page(if (three) ThreeColumns else TwoColumns) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            ScreenBar(title)
            if (three) Lists({ item { people() } }, { item { settings() } }, { item { yours() }; item { help() } }, topOnTap = true)
            else Lists({ item { people() }; item { yours() } }, { item { settings() }; item { help() } }, topOnTap = true)
        }
    } else ListScreen(title) {
        if (!large) item { Text(syncText(sync, phone), Modifier.padding(start = 8.dp, bottom = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item { people() }
        item { settings() }
        item { yours() }
        item { help() }
    }
}

/** Asks before the sample people are added or taken out. */
@Composable
fun SampleDialog(onClose: () -> Unit) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val loaded = LocalData.current.hasSample
    ConfirmDialog(stringResource(if (loaded) Res.string.sample_remove_title else Res.string.sample_add_title), stringResource(if (loaded) Res.string.sample_remove_text else Res.string.sample_add_text), stringResource(if (loaded) Res.string.sample_remove else Res.string.sample_add), {
        onClose()
        app.run({ nav.say(it) }) {
            if (loaded) removeSample() else addSample { name -> photoText(Res.readBytes("files/sample/$name.webp")) }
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
    val counts = stringResource(Res.string.wipe_counts, pluralStringResource(Res.plurals.people_count_plain, people, people), pluralStringResource(Res.plurals.wipe_talks, talks, talks))
    Sheet(onClose) {
        SheetTitle(stringResource(Res.string.wipe_ask))
        Text(stringResource(Res.string.wipe_text, counts), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SoftButton(stringResource(Res.string.wipe_backup), { onClose(); nav.open(Route.YourData) }, Modifier.buttonWidth(), icon = Icons.Rounded.Save)
        TextBox(typed, { typed = it }, stringResource(Res.string.wipe_type), Modifier.padding(top = 8.dp), capitalize = KeyboardCapitalization.None, maxLength = 20)
        SoftButton(stringResource(Res.string.wipe_title), { onClose(); app.run({ nav.say(it) }) { removeEverything() } }, Modifier.endButton(), danger = true, enabled = typed.trim().equals(stringResource(Res.string.wipe_word), true))
    }
}

/** A line of the menu: opens the page [open], or does [onClick]. The page that is open beside the menu is marked. */
@Composable
private fun Entry(icon: ImageVector, title: StringResource, detail: String?, open: Route? = null, onClick: () -> Unit = {}) {
    val nav = LocalNav.current
    val on = open != null && LocalBeside.current && nav.isOpen(open)
    val fill by animateColorAsState(if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0f), tween(180), label = "chosen")
    ItemRow(stringResource(title), Modifier.drawBehind { val side = 8.dp.toPx(); drawRoundRect(fill, Offset(side, 0f), Size(size.width - side * 2, size.height), CornerRadius(12.dp.toPx())) }.semantics { if (on) selected = true }, detail = detail, onClick = { if (open != null) nav.openFrom(Route.More, open) else onClick() }, leading = { IconTile(icon, color = LocalTile.current) },
        trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
}

@Composable
internal fun syncText(s: SyncState, phone: PhoneSettings): String = when {
    phone.google.isEmpty() -> stringResource(Res.string.more_saved_phone)
    phone.signInAgain -> stringResource(Res.string.drive_again_text)
    s.running -> stringResource(Res.string.more_saving)
    s.error != null -> stringResource(Res.string.more_sync_error, s.error)
    s.waiting > 0 -> pluralStringResource(Res.plurals.more_waiting, s.waiting, s.waiting)
    else -> stringResource(Res.string.more_saved)
}

/** The country code for WhatsApp numbers saved without one. */
@Composable
private fun CodeSheet(onClose: () -> Unit) {
    val app = LocalApp.current
    val phone = LocalPhone.current
    var typed by rememberSaveable { mutableStateOf(phone.countryCode) }
    Sheet(onClose) {
        SheetTitle(stringResource(Res.string.acc_code))
        TextBox(typed, { v -> typed = v.filter { it.isDigit() } }, stringResource(Res.string.acc_code), helper = stringResource(Res.string.acc_code_helper), keyboard = KeyboardType.Number, maxLength = 4)
        MainButton(stringResource(Res.string.save), { val saved = typed; app.scope.launch { app.repo.prefs.update { it.copy(countryCode = saved) } }; onClose() }, Modifier.endButton())
    }
}
