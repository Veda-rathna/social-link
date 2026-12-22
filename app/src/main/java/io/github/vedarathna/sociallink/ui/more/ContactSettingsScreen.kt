package io.github.vedarathna.sociallink.ui.more

import android.Manifest
import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.rules.ContactLink
import io.github.vedarathna.sociallink.rules.matchContacts
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import io.github.vedarathna.sociallink.ui.people.Sheet
import io.github.vedarathna.sociallink.ui.people.SheetTitle
import io.github.vedarathna.sociallink.work.ContactSync
import kotlinx.coroutines.launch

/** Keeps people up to date from the phone's contacts, and shows who belongs to which contact. */
@Composable
fun ContactSettingsScreen() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val data = LocalData.current
    val phone = LocalPhone.current
    val context = LocalContext.current.applicationContext
    val ask = rememberAsk(arrayOf(Manifest.permission.READ_CONTACTS), R.string.import_refused)
    var allowed by remember { mutableStateOf(PhoneBook.allowed(context)) }
    var turn by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { allowed = PhoneBook.allowed(context); turn++; onPauseOrDispose {} }
    val on = phone.contactSync && allowed
    val book by produceState<List<PhoneContact>?>(null, allowed, turn) { if (allowed) value = PhoneBook.read(context) }
    val links by remember { ContactSync.links(app) }.collectAsState(emptyMap())
    var busy by remember { mutableStateOf(false) }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val same = stringResource(R.string.csync_same)

    /** [quiet] = say nothing when nothing changed. */
    fun check(quiet: Boolean = false, before: suspend () -> Unit = {}) {
        busy = true
        app.scope.launch { try { before(); val done = ContactSync.run(context, app); if (done != null) nav.say(done) else if (!quiet) nav.say(same) } finally { busy = false } }
    }
    val people = remember(data) { data.contacts.filter { !it.id.startsWith(SAMPLE) } }
    val matched = remember(people, book, links) { if (book == null) emptyMap() else matchContacts(people, book!!, links) }
    // Those without a contact come first, because only they may need the user.
    val rows = remember(people, matched) { people.sortedBy { it.id in matched } }

    ListScreen(stringResource(R.string.csync_title), onBack = { nav.back() }) {
        item {
            Panel(Modifier.padding(bottom = CardGap), PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                SwitchRow(stringResource(R.string.csync_switch), on, { v ->
                    if (v) ask { allowed = true; check(true) { app.repo.prefs.update { it.copy(contactSync = true) } } }
                    else app.scope.launch { app.repo.prefs.update { it.copy(contactSync = false) } }
                }, stringResource(R.string.csync_detail))
                Reveal(on) {
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
                    else if (phone.contactsAt > 0) {
                        val now = System.currentTimeMillis()
                        fun ago(t: Long) = if (now - t < 60_000) null else DateUtils.getRelativeTimeSpanString(t, now, DateUtils.MINUTE_IN_MILLIS).toString()
                        Text(
                            (ago(phone.contactsAt)?.let { stringResource(R.string.csync_checked, it) } ?: stringResource(R.string.csync_checked_now)) +
                                if (phone.contactsChanged == 0) "" else "\n" + pluralStringResource(R.plurals.csync_changed, phone.contactsChanged, phone.contactsChanged, ago(phone.contactsChangedAt) ?: stringResource(R.string.csync_now)),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SoftButton(stringResource(R.string.csync_check), { check() }, Modifier.fillMaxWidth().padding(bottom = 8.dp), icon = Icons.Rounded.Sync, enabled = !busy)
                }
            }
        }
        item { Text(stringResource(R.string.csync_note), Modifier.padding(horizontal = 8.dp).padding(top = 4.dp, bottom = 16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (on && book != null && rows.isNotEmpty()) cardItems("people", rows, { it.id }, title = { CardTitle(stringResource(R.string.csync_people), stringResource(R.string.csync_linked, matched.size, rows.size)) }) { c ->
            val p = matched[c.id]
            ItemRow(c.name, detail = when { links[c.id]?.off == true -> stringResource(R.string.csync_off); p == null -> stringResource(R.string.csync_missing); p.name.equals(c.name, true) -> p.phones.firstOrNull() ?: p.email; else -> stringResource(R.string.csync_as, p.name) },
                onClick = { chosen = c.id }, trailing = { if (p != null) Icon(Icons.Rounded.Link, null, tint = MaterialTheme.colorScheme.primary) else Icon(Icons.Rounded.LinkOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
        }
    }
    chosen?.let { id -> data.contact(id)?.let { c -> LinkSheet(c, matched[id], links[id], book.orEmpty(), { chosen = null }) { change -> chosen = null; check(true) { change() } } } }
}

/** Changes which contact a person belongs to. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LinkSheet(c: Contact, now: PhoneContact?, link: ContactLink?, book: List<PhoneContact>, onClose: () -> Unit, onChange: (suspend () -> Unit) -> Unit) {
    val app = LocalApp.current
    var picking by rememberSaveable { mutableStateOf(false) }
    var q by rememberSaveable { mutableStateOf("") }
    if (!picking) Sheet(onClose) {
        SheetTitle(c.name)
        Text(if (now != null) stringResource(R.string.csync_as, now.name) + now.phones.firstOrNull()?.let { "\n" + it }.orEmpty() else stringResource(if (link?.off == true) R.string.csync_off else R.string.csync_missing_text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MainButton(stringResource(if (now == null) R.string.csync_choose else R.string.csync_other), { picking = true }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Contacts)
        if (link?.off != true) SoftButton(stringResource(R.string.csync_stop), { onChange { ContactSync.choose(app, c.id, null) } }, Modifier.fillMaxWidth(), icon = Icons.Rounded.LinkOff)
        else SoftButton(stringResource(R.string.csync_auto), { onChange { ContactSync.reset(app, c.id) } }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Sync)
    } else ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        val list = remember(q, book) { book.filter { q.isBlank() || it.name.contains(q.trim(), true) || it.phones.any { n -> n.filter(Char::isDigit).contains(q.filter(Char::isDigit).ifEmpty { "-" }) } } }
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f).padding(horizontal = 16.dp).imePadding()) {
            TextBox(q, { q = it }, stringResource(R.string.csync_search))
            LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
                items(list, key = { it.id }) { p -> ItemRow(p.name, detail = p.phones.firstOrNull() ?: p.email, onClick = { onChange { ContactSync.choose(app, c.id, p) } }) }
                item { Spacer(Modifier.navigationBarsPadding().height(16.dp)) }
            }
        }
    }
}
