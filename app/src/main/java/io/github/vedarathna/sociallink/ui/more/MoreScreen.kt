package io.github.vedarathna.sociallink.ui.more

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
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
import io.github.vedarathna.sociallink.BuildConfig
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.SyncState
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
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
    val context = LocalContext.current
    val sync by app.repo.sync.collectAsState()
    val noApp = stringResource(R.string.no_app)
    ListScreen(stringResource(R.string.more_title)) {
        item { Text(syncText(sync), Modifier.padding(start = 8.dp, bottom = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (sync.refused > 0) item { Refused(sync.refused) }

        item {
            TitledPanel(stringResource(R.string.more_people)) {
                val n = data.circles.size + data.sharedIn.size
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
                Entry(Icons.Rounded.Label, R.string.more_categories, stringResource(R.string.more_categories_detail)) { nav.open(Route.CategorySettings) }
            }
        }
        item {
            TitledPanel(stringResource(R.string.more_account_help)) {
                Entry(Icons.Rounded.Person, R.string.more_account, phone.email) { nav.open(Route.Account) }
                Entry(Icons.Rounded.Save, R.string.more_backup, stringResource(R.string.more_backup_detail)) { nav.open(Route.Backup) }
                Entry(Icons.AutoMirrored.Rounded.HelpOutline, R.string.more_help, null) { nav.open(Route.Help) }
                Entry(Icons.Rounded.Info, R.string.more_about, null) { nav.open(Route.About) }
                Entry(Icons.Rounded.Language, R.string.more_website, stringResource(R.string.more_website_detail), external = true) {
                    if (!openWeb(context, BuildConfig.SERVER_URL)) nav.say(noApp)
                }
            }
        }
    }
}

@Composable
private fun Entry(icon: ImageVector, title: Int, detail: String?, external: Boolean = false, onClick: () -> Unit) =
    ItemRow(stringResource(title), detail = detail, onClick = onClick, leading = { Icon(icon, null, tint = MaterialTheme.colorScheme.secondary) },
        trailing = { Icon(if (external) Icons.AutoMirrored.Rounded.OpenInNew else Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(if (external) 20.dp else 24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) })

@Composable
private fun syncText(s: SyncState): String = when {
    s.running -> stringResource(R.string.more_saving)
    s.waiting > 0 -> pluralStringResource(R.plurals.more_waiting, s.waiting, s.waiting)
    s.error != null -> stringResource(R.string.more_sync_error, s.error)
    s.refused > 0 -> pluralStringResource(R.plurals.more_refused, s.refused, s.refused)
    else -> stringResource(R.string.more_saved)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Refused(count: Int) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val trying = stringResource(R.string.more_saving)
    val gone = stringResource(R.string.msg_discarded)
    var asking by rememberSaveable { mutableStateOf(false) }
    Panel(Modifier.padding(bottom = CardGap)) {
        Text(pluralStringResource(R.plurals.more_refused, count, count), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MainButton(stringResource(R.string.more_retry), { nav.say(trying); app.scope.launch { app.repo.retryRefused(); app.repo.syncSoon() } })
            TextButton({ asking = true }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.more_discard)) }
        }
    }
    if (asking) ConfirmDialog(stringResource(R.string.more_discard_title), stringResource(R.string.more_discard_text), stringResource(R.string.more_discard),
        { asking = false; app.scope.launch { app.repo.discardRefused(); nav.say(gone) } }, { asking = false })
}

/** False when no app on the phone can open the address. */
internal fun openWeb(context: Context, url: String): Boolean = start(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))

internal fun start(context: Context, intent: Intent): Boolean = try { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (e: ActivityNotFoundException) { false }
