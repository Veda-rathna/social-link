package io.github.vedarathna.sociallink.ui.more

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.platform.NewFile
import io.github.vedarathna.sociallink.platform.PickedFile
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.time.*
import kotlin.time.Clock
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.ui.auth.Busy
import io.github.vedarathna.sociallink.ui.auth.ErrorLine
import io.github.vedarathna.sociallink.ui.auth.rememberGoogleConnect
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import io.github.vedarathna.sociallink.ui.people.Sheet
import io.github.vedarathna.sociallink.ui.people.SheetTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** Google Drive, and the backup file. */
@Composable
fun YourDataScreen() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val phone = LocalPhone.current
    val sync by app.repo.sync.collectAsState()
    val done = stringResource(Res.string.drive_connected)
    var leaving by rememberSaveable { mutableStateOf(false) }
    var clearing by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val google = rememberGoogleConnect(phone.google.ifEmpty { null }) { nav.say(done) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    ListScreen(stringResource(Res.string.data_screen), onBack = { nav.back() }) {
        item {
            TitledPanel(stringResource(Res.string.drive_title)) {
                Column(CardPadding.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (phone.google.isEmpty()) {
                        Text(stringResource(Res.string.drive_off), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(Res.string.drive_off_text), style = MaterialTheme.typography.bodyLarge, color = muted)
                    } else {
                        Text(phone.google, style = MaterialTheme.typography.titleMedium)
                        Text(
                            when {
                                phone.signInAgain -> stringResource(Res.string.drive_again_text)
                                sync.error != null -> sync.error!!
                                sync.running -> stringResource(Res.string.more_saving)
                                sync.waiting > 0 -> pluralStringResource(Res.plurals.more_waiting, sync.waiting, sync.waiting)
                                else -> stringResource(Res.string.drive_last, localTimeOf(phone.lastSync).let { shortDate(it.date) + ", " + clockTime(it.time) })
                            }, style = MaterialTheme.typography.bodyLarge, color = if (phone.signInAgain || sync.error != null) MaterialTheme.colorScheme.error else muted,
                        )
                    }
                    google.error?.let { ErrorLine(it) }
                    if (google.busy || busy) Busy(stringResource(if (busy) Res.string.auth_working else Res.string.drive_connecting))
                    Buttons {
                        if (phone.google.isEmpty() || phone.signInAgain)
                            MainButton(stringResource(if (phone.signInAgain) Res.string.drive_again else Res.string.drive_connect), google.start, Modifier.buttonWidth(), enabled = !google.busy && !busy)
                        else SoftButton(stringResource(Res.string.drive_now), { app.scope.launch { app.repo.syncNow() } }, Modifier.buttonWidth(), enabled = !sync.running && !busy)
                        if (phone.google.isNotEmpty()) SoftButton(stringResource(Res.string.drive_disconnect), { leaving = true }, Modifier.buttonWidth(), enabled = !google.busy && !busy)
                    }
                }
                if (phone.google.isNotEmpty()) ItemRow(stringResource(Res.string.drive_clear), detail = stringResource(Res.string.drive_clear_detail), onClick = { if (!busy && !google.busy) clearing = true })
            }
        }
        item { BackupPanel() }
        item {
            TitledPanel(stringResource(Res.string.about_private)) {
                Text(stringResource(Res.string.about_private_text), CardPadding.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyLarge, color = muted)
            }
        }
    }
    fun work(block: suspend () -> Unit) { busy = true; app.scope.launch { try { block() } finally { busy = false } } }
    if (leaving) ConfirmDialog(stringResource(Res.string.drive_leave_title), stringResource(Res.string.drive_leave_text), stringResource(Res.string.drive_disconnect), { leaving = false; work { app.repo.disconnect() } }, { leaving = false })
    if (clearing) {
        var text = stringResource(Res.string.drive_clear_text)
        if (sync.waiting > 0) text = pluralStringResource(Res.plurals.drive_lose, sync.waiting, sync.waiting) + " " + text
        ConfirmDialog(stringResource(Res.string.drive_clear_title), text, stringResource(Res.string.drive_clear_yes), { clearing = false; work { app.repo.clearPhone(); nav.tab(Route.Today) } }, { clearing = false })
    }
}

/** Once after the update from 0.10: says where the data is now. */
@Composable
fun MovedSheet() {
    val app = LocalApp.current
    val nav = LocalNav.current
    fun close() { app.scope.launch { app.repo.prefs.update { it.copy(justMoved = false) } } }
    Sheet({ close() }) {
        SheetTitle(stringResource(Res.string.moved_title))
        Text(stringResource(Res.string.moved_text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(Res.string.moved_circles), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MainButton(stringResource(Res.string.moved_drive), { close(); nav.open(Route.YourData) }, Modifier.fillMaxWidth())
        SoftButton(stringResource(Res.string.moved_later), { close() }, Modifier.fillMaxWidth())
    }
}

/** Every record on the phone, as one JSON file. */
fun backupText(s: Snapshot): String {
    val items = listOf(s.contacts, s.interactions, s.events, s.circles, s.relations, s.gifts, s.memories, s.series).flatten().map { it.json } + s.settings.json
    return JsonObject(emptyMap()).edit("app" to "social-link", "exported" to Clock.System.now().toString(), "items" to items).toString()
}

private suspend fun backupFile(file: PickedFile): JsonObject? = runCatching { contentOf(file)?.takeIf { it.size <= MAX_BACKUP }?.let { AppJson.parseToJsonElement(it.decodeToString()).jsonObject } }.getOrNull()

/** The records of a backup file, or null when it is not one. */
private fun readBackup(file: JsonObject): Records? = runCatching {
    recordsOf(file).filterValues { it.str("kind") in KINDS }.ifEmpty { null }
}.getOrNull()

private const val MAX_BACKUP = 40_000_000
private val KINDS = setOf("contact", "inter", "event", "group", "rel", "gift", "memory", "settings", "series")

@Composable
private fun BackupPanel() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val data = LocalData.current
    val today = LocalRules.current.today
    val saved = stringResource(Res.string.backup_saved)
    val failed = stringResource(Res.string.backup_failed)
    val wrong = stringResource(Res.string.backup_wrong)
    val noApp = stringResource(Res.string.no_app)
    var found by remember { mutableStateOf<Records?>(null) }
    // A file that needs its password first.
    var closed by remember { mutableStateOf<JsonObject?>(null) }
    var saving by remember { mutableStateOf(false) }
    val pickers = app.platform.pickers
    val save = pickers.save { ok -> if (ok != null) nav.say(if (ok) saved else failed) }
    // Some file apps give a saved .json another type.
    val pick = pickers.file(listOf("application/json", "text/*", "application/octet-stream"), listOf("json")) { file ->
        if (file != null) app.scope.launch {
            val f = backupFile(file)
            if (f != null && isLocked(f)) closed = f
            else { found = f?.let { withContext(Dispatchers.Default) { readBackup(it) } }; if (found == null) nav.say(wrong) }
        }
    }
    TitledPanel(stringResource(Res.string.backup_title)) {
        Column(CardPadding.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(Res.string.backup_text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Buttons {
                SoftButton(stringResource(Res.string.backup_save), { saving = true }, Modifier.buttonWidth())
                SoftButton(stringResource(Res.string.backup_restore), { if (!pick()) nav.say(noApp) }, Modifier.buttonWidth())
            }
        }
    }
    if (saving) PasswordSheet({ saving = false }) { password ->
        saving = false
        if (!save(NewFile("social-link-backup-$today.json", "application/json") { backupText(data).let { if (password.isEmpty()) it else lockBackup(it, password) }.encodeToByteArray() })) nav.say(noApp)
    }
    closed?.let { f ->
        OpenBackupSheet(f, { closed = null }) { text -> closed = null; found = runCatching { AppJson.parseToJsonElement(text).jsonObject }.getOrNull()?.let(::readBackup); if (found == null) nav.say(wrong) }
    }
    found?.let { f ->
        val people = f.values.count { it.str("kind") == "contact" }
        ConfirmDialog(stringResource(Res.string.backup_restore_title), pluralStringResource(Res.plurals.backup_restore_text, people, people), stringResource(Res.string.backup_restore_yes), { found = null; app.run({ nav.say(it) }) { restore(f) } }, { found = null })
    }
}

/** Asks for the password of a new backup file. The person may also choose to save without one. */
@Composable
private fun PasswordSheet(onClose: () -> Unit, onSave: (String) -> Unit) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val good = first.length >= SHORTEST_PASSWORD && first == second
    Sheet(onClose) {
        SheetTitle(stringResource(Res.string.backup_password_title))
        Text(stringResource(Res.string.backup_password_text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SecretBox(first, { first = it }, stringResource(Res.string.backup_password), helper = stringResource(Res.string.backup_password_length))
        SecretBox(second, { second = it }, stringResource(Res.string.backup_password_again), error = if (second.isNotEmpty() && !first.startsWith(second)) stringResource(Res.string.backup_password_differ) else null, onDone = { if (good) onSave(first) })
        MainButton(stringResource(Res.string.backup_save), { onSave(first) }, Modifier.fillMaxWidth(), enabled = good)
        TextButton({ onSave("") }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(Res.string.backup_without)) }
    }
}

@Composable
private fun OpenBackupSheet(file: JsonObject, onClose: () -> Unit, onOpen: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun open() {
        if (busy || password.isEmpty()) return
        busy = true
        scope.launch { val text = withContext(Dispatchers.Default) { openBackup(file, password) }; busy = false; if (text == null) wrong = true else onOpen(text) }
    }
    Sheet(onClose) {
        SheetTitle(stringResource(Res.string.backup_open_title))
        SecretBox(password, { password = it; wrong = false }, stringResource(Res.string.backup_password), error = if (wrong) stringResource(Res.string.backup_password_wrong) else null, enabled = !busy, onDone = ::open)
        MainButton(stringResource(Res.string.backup_open), ::open, Modifier.fillMaxWidth(), enabled = !busy && password.isNotEmpty())
    }
}

@Composable
fun HelpScreen() {
    val nav = LocalNav.current
    var open by rememberSaveable { mutableStateOf(listOf<Int>()) }
    val f = LocalApp.current.platform.features
    val computer = !f.touch
    val questions = listOfNotNull(
        Res.string.help_q_call to Res.string.help_a_call, Res.string.help_q_remind to Res.string.help_a_remind, Res.string.help_q_reminder to Res.string.help_a_reminder, Res.string.help_q_offline to Res.string.help_a_offline,
        (Res.string.w_help_q_contacts to Res.string.w_help_a_contacts).takeIf { f.contactFile },
        Res.string.help_q_whatsapp to Res.string.help_a_whatsapp, Res.string.help_q_family to Res.string.help_a_family, (Res.string.help_q_widget to Res.string.help_a_widget).takeIf { f.widget },
        // The answer of a computer speaks of the right button and the keys, see Wording.
        Res.string.help_q_quick to Res.string.help_a_quick, (Res.string.help_q_gcal to Res.string.help_a_gcal).takeIf { f.calendar }, (Res.string.help_q_csync to Res.string.help_a_csync).takeIf { f.contacts },
        (Res.string.help_q_share to Res.string.help_a_share).takeIf { f.shareInto }, (Res.string.w_help_q_drop to Res.string.w_help_a_drop).takeIf { computer && !f.shareInto }, Res.string.help_q_private to Res.string.help_a_private,
    )
    val all: LazyListScope.() -> Unit = {
        questions.forEachIndexed { i, (q, a) ->
            item {
                val shown = i in open
                Panel(Modifier.padding(bottom = CardGap), PaddingValues(0.dp)) {
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { open = if (shown) open - i else open + i }.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(q), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.width(12.dp))
                        val turn by animateFloatAsState(if (shown) 180f else 0f, label = "arrow")
                        Icon(Icons.Rounded.ExpandMore, null, Modifier.rotate(turn))
                    }
                    Reveal(shown) { Text(stringResource(a), Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }
    val title = stringResource(Res.string.help_title)
    // The keys stand beside the questions where there is room.
    if (computer && pageColumns > 1) Page(TwoColumns) { Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        ScreenBar(title, onBack = { nav.back() })
        Lists(all, { item { Shortcuts(Modifier) } }, firstShare = 1.3f)
    } } else ListScreen(title, onBack = { nav.back() }) { all(); if (computer) item { Shortcuts(Modifier.padding(top = 12.dp)) } }
}

/** The keys of the desktop program, see shortcut() there. */
@Composable
private fun Shortcuts(modifier: Modifier) {
    val key = stringResource(Res.string.w_key_ctrl)
    val shift = stringResource(Res.string.w_key_shift)
    TitledPanel(stringResource(Res.string.w_keys_title), modifier) {
        listOf(
            stringResource(Res.string.w_keys_pages) to "$key + " + stringResource(Res.string.w_keys_one_to_four), stringResource(Res.string.search_people) to "$key + F",
            stringResource(Res.string.add_person) to "$key + N", stringResource(Res.string.add_note) to "$key + $shift + N", stringResource(Res.string.log_a_talk) to "$key + L", stringResource(Res.string.add_reminder) to "$key + R",
        ).forEach { (what, keys) ->
            Row(CardPadding.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(what, Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge)
                Text(keys, Modifier.clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 4.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun AboutScreen() {
    val nav = LocalNav.current
    val device = LocalApp.current.platform
    ListScreen(stringResource(Res.string.about_title), onBack = { nav.back() }) {
        item { Panel(Modifier.padding(bottom = CardGap), PaddingValues(vertical = 4.dp)) { ItemRow(stringResource(Res.string.app_name), detail = stringResource(Res.string.about_version, LocalApp.current.platform.version)) } }
        item {
            TitledPanel(stringResource(Res.string.about_private)) {
                Text(stringResource(Res.string.about_private_text), CardPadding.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ItemRow(stringResource(Res.string.about_policy), onClick = { if (!device.open(PRIVACY_POLICY)) nav.say(text(Res.string.no_app)) },
                    trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
            }
        }
    }
}

/** PRIVACY.md of this repository. Google Play and Google sign-in name the same address. */
internal const val PRIVACY_POLICY = "https://github.com/Veda-rathna/social-link/blob/main/PRIVACY.md"
