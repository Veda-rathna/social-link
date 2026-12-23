package io.github.vedarathna.sociallink.ui.more

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.BuildConfig
import io.github.vedarathna.sociallink.R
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
import java.time.Instant
import java.time.ZoneId

/** Google Drive, and the backup file. */
@Composable
fun YourDataScreen() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val phone = LocalPhone.current
    val sync by app.repo.sync.collectAsState()
    val done = stringResource(R.string.drive_connected)
    var leaving by rememberSaveable { mutableStateOf(false) }
    var clearing by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val google = rememberGoogleConnect(phone.google.ifEmpty { null }) { nav.say(done) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    ListScreen(stringResource(R.string.data_screen), onBack = { nav.back() }) {
        item {
            TitledPanel(stringResource(R.string.drive_title)) {
                Column(CardPadding.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (phone.google.isEmpty()) {
                        Text(stringResource(R.string.drive_off), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.drive_off_text), style = MaterialTheme.typography.bodyLarge, color = muted)
                    } else {
                        Text(phone.google, style = MaterialTheme.typography.titleMedium)
                        Text(
                            when {
                                phone.signInAgain -> stringResource(R.string.drive_again_text)
                                sync.error != null -> sync.error!!
                                sync.running -> stringResource(R.string.more_saving)
                                sync.waiting > 0 -> pluralStringResource(R.plurals.more_waiting, sync.waiting, sync.waiting)
                                else -> stringResource(R.string.drive_last, Instant.ofEpochMilli(phone.lastSync).atZone(ZoneId.systemDefault()).let { shortDate(it.toLocalDate()) + ", " + clockTime(it.toLocalTime()) })
                            }, style = MaterialTheme.typography.bodyLarge, color = if (phone.signInAgain || sync.error != null) MaterialTheme.colorScheme.error else muted,
                        )
                    }
                    google.error?.let { ErrorLine(it) }
                    if (google.busy || busy) Busy(stringResource(if (busy) R.string.auth_working else R.string.drive_connecting))
                    if (phone.google.isEmpty() || phone.signInAgain)
                        MainButton(stringResource(if (phone.signInAgain) R.string.drive_again else R.string.drive_connect), google.start, Modifier.fillMaxWidth(), enabled = !google.busy && !busy)
                    else SoftButton(stringResource(R.string.drive_now), { app.scope.launch { app.repo.syncNow() } }, Modifier.fillMaxWidth(), enabled = !sync.running && !busy)
                    if (phone.google.isNotEmpty()) SoftButton(stringResource(R.string.drive_disconnect), { leaving = true }, Modifier.fillMaxWidth(), enabled = !google.busy && !busy)
                }
                if (phone.google.isNotEmpty()) ItemRow(stringResource(R.string.drive_clear), detail = stringResource(R.string.drive_clear_detail), onClick = { if (!busy && !google.busy) clearing = true })
            }
        }
        item { BackupPanel() }
        item {
            TitledPanel(stringResource(R.string.about_private)) {
                Text(stringResource(R.string.about_private_text), CardPadding.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyLarge, color = muted)
            }
        }
    }
    fun work(block: suspend () -> Unit) { busy = true; app.scope.launch { try { block() } finally { busy = false } } }
    if (leaving) ConfirmDialog(stringResource(R.string.drive_leave_title), stringResource(R.string.drive_leave_text), stringResource(R.string.drive_disconnect), { leaving = false; work { app.repo.disconnect() } }, { leaving = false })
    if (clearing) {
        var text = stringResource(R.string.drive_clear_text)
        if (sync.waiting > 0) text = pluralStringResource(R.plurals.drive_lose, sync.waiting, sync.waiting) + " " + text
        ConfirmDialog(stringResource(R.string.drive_clear_title), text, stringResource(R.string.drive_clear_yes), { clearing = false; work { app.repo.clearPhone(); nav.tab(Route.Today) } }, { clearing = false })
    }
}

/** Once after the update from 0.10: says where the data is now. */
@Composable
fun MovedSheet() {
    val app = LocalApp.current
    val nav = LocalNav.current
    fun close() { app.scope.launch { app.repo.prefs.update { it.copy(justMoved = false) } } }
    Sheet({ close() }) {
        SheetTitle(stringResource(R.string.moved_title))
        Text(stringResource(R.string.moved_text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.moved_circles), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MainButton(stringResource(R.string.moved_drive), { close(); nav.open(Route.YourData) }, Modifier.fillMaxWidth())
        SoftButton(stringResource(R.string.moved_later), { close() }, Modifier.fillMaxWidth())
    }
}

/** Every record on the phone, as one JSON file. */
internal fun backupText(s: Snapshot): String {
    val items = listOf(s.contacts, s.interactions, s.events, s.circles, s.relations, s.gifts, s.memories).flatten().map { it.json } + s.settings.json
    return JsonObject(emptyMap()).edit("app" to "social-link", "exported" to Instant.now().toString(), "items" to items).toString()
}

private fun write(context: Context, uri: Uri, text: String): Boolean = runCatching {
    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
}.isSuccess

/** The records of a backup file, or null when it is not one. */
private fun readBackup(context: Context, uri: Uri): Records? = runCatching {
    val text = context.contentResolver.openInputStream(uri)!!.use { it.readNBytesUpTo(MAX_BACKUP) } ?: return null
    recordsOf(AppJson.parseToJsonElement(text.decodeToString()).jsonObject).filterValues { it.str("kind") in KINDS }.ifEmpty { null }
}.getOrNull()

private const val MAX_BACKUP = 40_000_000
private val KINDS = setOf("contact", "inter", "event", "group", "rel", "gift", "memory", "settings")
/** Null when there is more than [max]. */
private fun java.io.InputStream.readNBytesUpTo(max: Int): ByteArray? {
    val out = java.io.ByteArrayOutputStream(); val part = ByteArray(64 * 1024)
    while (true) { val n = read(part); if (n < 0) return out.toByteArray(); out.write(part, 0, n); if (out.size() > max) return null }
}

@Composable
private fun BackupPanel() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val data = LocalData.current
    val context = LocalContext.current.applicationContext
    val today = LocalRules.current.today
    val saved = stringResource(R.string.backup_saved)
    val failed = stringResource(R.string.backup_failed)
    val wrong = stringResource(R.string.backup_wrong)
    val noApp = stringResource(R.string.no_app)
    var found by remember { mutableStateOf<Records?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) app.scope.launch {
            val ok = withContext(Dispatchers.IO) { write(context, uri, backupText(data)) }
            nav.say(if (ok) saved else failed)
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) app.scope.launch { found = withContext(Dispatchers.IO) { readBackup(context, uri) }; if (found == null) nav.say(wrong) }
    }
    fun open(launch: () -> Unit) = try { launch() } catch (e: android.content.ActivityNotFoundException) { nav.say(noApp) }
    TitledPanel(stringResource(R.string.backup_title)) {
        Column(CardPadding.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.backup_text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SoftButton(stringResource(R.string.backup_save), { open { save.launch("social-link-backup-$today.json") } }, Modifier.fillMaxWidth())
            // Some file apps give a saved .json another type.
            SoftButton(stringResource(R.string.backup_restore), { open { pick.launch(arrayOf("application/json", "text/*", "application/octet-stream")) } }, Modifier.fillMaxWidth())
        }
    }
    found?.let { f ->
        val people = f.values.count { it.str("kind") == "contact" }
        ConfirmDialog(stringResource(R.string.backup_restore_title), pluralStringResource(R.plurals.backup_restore_text, people, people), stringResource(R.string.backup_restore_yes), { found = null; app.run({ nav.say(it) }) { restore(f) } }, { found = null })
    }
}

@Composable
fun HelpScreen() {
    val nav = LocalNav.current
    var open by rememberSaveable { mutableStateOf(listOf<Int>()) }
    val questions = listOf(
        R.string.help_q_call to R.string.help_a_call, R.string.help_q_remind to R.string.help_a_remind, R.string.help_q_reminder to R.string.help_a_reminder, R.string.help_q_offline to R.string.help_a_offline,
        R.string.help_q_whatsapp to R.string.help_a_whatsapp, R.string.help_q_family to R.string.help_a_family, R.string.help_q_widget to R.string.help_a_widget,
        R.string.help_q_quick to R.string.help_a_quick, R.string.help_q_gcal to R.string.help_a_gcal, R.string.help_q_csync to R.string.help_a_csync, R.string.help_q_share to R.string.help_a_share, R.string.help_q_private to R.string.help_a_private,
    )
    ListScreen(stringResource(R.string.help_title), onBack = { nav.back() }) {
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
}

@Composable
fun AboutScreen() {
    val nav = LocalNav.current
    ListScreen(stringResource(R.string.about_title), onBack = { nav.back() }) {
        item { Panel(Modifier.padding(bottom = CardGap), PaddingValues(vertical = 4.dp)) { ItemRow(stringResource(R.string.app_name), detail = stringResource(R.string.about_version, BuildConfig.VERSION_NAME)) } }
        item {
            TitledPanel(stringResource(R.string.about_private)) {
                Text(stringResource(R.string.about_private_text), CardPadding.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
