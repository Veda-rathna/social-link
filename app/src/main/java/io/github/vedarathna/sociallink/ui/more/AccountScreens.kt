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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.BuildConfig
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.data.edit
import io.github.vedarathna.sociallink.ui.auth.Busy
import io.github.vedarathna.sociallink.ui.auth.ErrorLine
import io.github.vedarathna.sociallink.ui.auth.PasswordBox
import io.github.vedarathna.sociallink.ui.auth.SignOutDialog
import io.github.vedarathna.sociallink.ui.auth.errorText
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import java.time.Instant
import java.time.ZoneId

@Composable
fun AccountScreen() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val phone = LocalPhone.current
    var code by rememberSaveable { mutableStateOf(phone.countryCode) }
    var current by rememberSaveable { mutableStateOf("") }
    var next by rememberSaveable { mutableStateOf("") }
    var tried by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Exception?>(null) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    val changed = stringResource(R.string.acc_changed)

    fun changePassword() {
        tried = true
        if (busy || current.isEmpty() || next.length < 8) return
        busy = true; error = null
        app.scope.launch {
            try { app.repo.changePassword(current, next); current = ""; next = ""; tried = false; nav.say(changed) } catch (e: Exception) { error = e }
            busy = false
        }
    }

    ListScreen(stringResource(R.string.acc_title), onBack = { nav.back() }) {
        item {
            Panel(Modifier.padding(bottom = CardGap), PaddingValues(vertical = 4.dp)) {
                ItemRow(phone.userName.ifEmpty { phone.email }, detail = phone.email)
                SoftButton(stringResource(R.string.acc_sign_out), { leaving = true }, CardPadding.padding(bottom = 12.dp).fillMaxWidth())
            }
        }
        item {
            TitledPanel(stringResource(R.string.whatsapp)) {
                TextBox(code, { v ->
                    code = v.filter { it.isDigit() }
                    val saved = code
                    app.scope.launch { app.repo.prefs.update { it.copy(countryCode = saved) } }
                }, stringResource(R.string.acc_code), CardPadding.padding(bottom = 8.dp), helper = stringResource(R.string.acc_code_helper), keyboard = KeyboardType.Number, maxLength = 4)
            }
        }
        item {
            TitledPanel(stringResource(R.string.acc_password)) {
                Column(CardPadding.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PasswordBox(current, { current = it }, stringResource(R.string.acc_current), false, null)
                    PasswordBox(next, { next = it }, stringResource(R.string.acc_new), true, { changePassword() }, helper = stringResource(R.string.auth_password_rule),
                        error = if (tried && next.length < 8) stringResource(R.string.auth_password_rule) else null)
                    errorText(error)?.let { ErrorLine(it) }
                    if (busy) Busy(stringResource(R.string.auth_working))
                    MainButton(stringResource(R.string.acc_password), { changePassword() }, Modifier.fillMaxWidth(), enabled = !busy && current.isNotEmpty() && next.isNotEmpty())
                }
            }
        }
        item { TitledPanel(stringResource(R.string.acc_delete)) { Text(stringResource(R.string.acc_delete_text), CardPadding.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
    }
    if (leaving) SignOutDialog { leaving = false }
}

/** Every record on the phone, as one JSON file. */
private fun backupText(s: Snapshot): String {
    val items = listOf(s.contacts, s.interactions, s.events, s.circles, s.relations, s.gifts, s.memories).flatten().map { it.json } + s.settings.json
    return JsonObject(emptyMap()).edit("app" to "social-link", "exported" to Instant.now().toString(), "items" to items).toString()
}

private fun write(context: Context, uri: Uri, text: String): Boolean = runCatching {
    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
}.isSuccess

@Composable
fun BackupScreen() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val data = LocalData.current
    val phone = LocalPhone.current
    val context = LocalContext.current.applicationContext
    val today = LocalRules.current.today
    val saved = stringResource(R.string.backup_saved)
    val failed = stringResource(R.string.backup_failed)
    val noApp = stringResource(R.string.no_app)
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) app.scope.launch {
            val ok = withContext(Dispatchers.IO) { write(context, uri, backupText(data)) }
            nav.say(if (ok) saved else failed)
        }
    }
    ListScreen(stringResource(R.string.backup_title), onBack = { nav.back() }) {
        item {
            Panel {
                Text(stringResource(R.string.backup_text), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.backup_warning), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                MainButton(stringResource(R.string.backup_save), {
                    try { save.launch("social-link-backup-$today.json") } catch (e: android.content.ActivityNotFoundException) { nav.say(noApp) }
                }, Modifier.padding(top = 16.dp).fillMaxWidth())
            }
        }
        item {
            val text = if (phone.lastSync == 0L) stringResource(R.string.backup_never) else {
                val at = Instant.ofEpochMilli(phone.lastSync).atZone(ZoneId.systemDefault())
                stringResource(R.string.backup_last_sync, shortDate(at.toLocalDate()) + ", " + clockTime(at.toLocalTime()))
            }
            Text(text, Modifier.padding(start = 8.dp, top = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun HelpScreen() {
    val nav = LocalNav.current
    var open by rememberSaveable { mutableStateOf(listOf<Int>()) }
    val questions = listOf(
        R.string.help_q_call to R.string.help_a_call, R.string.help_q_remind to R.string.help_a_remind, R.string.help_q_reminder to R.string.help_a_reminder, R.string.help_q_offline to R.string.help_a_offline,
        R.string.help_q_whatsapp to R.string.help_a_whatsapp, R.string.help_q_web to R.string.help_a_web, R.string.help_q_widget to R.string.help_a_widget,
        R.string.help_q_private to R.string.help_a_private,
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
    val context = LocalContext.current
    val noApp = stringResource(R.string.no_app)
    ListScreen(stringResource(R.string.about_title), onBack = { nav.back() }) {
        item { Panel(Modifier.padding(bottom = CardGap), PaddingValues(vertical = 4.dp)) { ItemRow(stringResource(R.string.app_name), detail = stringResource(R.string.about_version, BuildConfig.VERSION_NAME)) } }
        item {
            TitledPanel(stringResource(R.string.about_server)) {
                Text(stringResource(R.string.about_server_text), CardPadding, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SoftButton(stringResource(R.string.about_source), { if (!openWeb(context, "https://github.com/Veda-rathna/social-link")) nav.say(noApp) }, CardPadding.padding(top = 16.dp, bottom = 8.dp).fillMaxWidth())
            }
        }
    }
}
