package io.github.vedarathna.sociallink.ui.more

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.data.SAMPLE
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.rules.*
import io.github.vedarathna.sociallink.time.localTimeOf
import io.github.vedarathna.sociallink.ui.auth.Busy
import io.github.vedarathna.sociallink.ui.auth.ErrorLine
import io.github.vedarathna.sociallink.ui.auth.rememberGoogleConnect
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import io.github.vedarathna.sociallink.ui.people.Sheet
import io.github.vedarathna.sociallink.ui.people.SheetRow
import io.github.vedarathna.sociallink.ui.people.SheetTitle
import io.github.vedarathna.sociallink.work.TieProblem
import io.github.vedarathna.sociallink.work.Together
import kotlinx.coroutines.launch
import kotlin.time.Instant

/** One line for the menu about the connection with Lifora. */
@Composable
internal fun togetherText(t: Together, data: Snapshot): String {
    val state by t.state.collectAsState()
    val file by t.file.collectAsState()
    return stringResource(when {
        data.together?.on != true -> Res.string.tie_entry_off
        state.problem != null && state.problem != TieProblem.LATER -> Res.string.tie_entry_problem
        file?.state == TieState.ON -> Res.string.tie_entry_on
        else -> Res.string.tie_entry_wait
    })
}

/** Connects Social Link with Lifora, and says what is shared. [files] came with a link from Lifora: the two files it has made. */
@Composable
fun TogetherScreen(files: List<String>) {
    val app = LocalApp.current
    val t = app.together ?: return
    val nav = LocalNav.current
    val data = LocalData.current
    val phone = LocalPhone.current
    val state by t.state.collectAsState()
    val file by t.file.collectAsState()
    val c = data.together
    val on = c?.on == true
    // A link to a connection that is already there asks for nothing.
    val asked = files.takeIf { it.isNotEmpty() && !(on && it.toSet() == setOf(c!!.mine, c.theirs)) }.orEmpty()
    val google = rememberGoogleConnect(phone.google.ifEmpty { null }) { t.connect(asked) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val busy = state.busy || google.busy
    val noDrive = phone.google.isEmpty() || phone.signInAgain
    val missing = stringResource(Res.string.tie_missing)
    val connected = on && file?.state == TieState.ON

    ListScreen(stringResource(Res.string.tie_title), onBack = { nav.back() }) {
        item("state") {
            Panel(Modifier.padding(bottom = CardGap)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!on || asked.isNotEmpty()) {
                        if (asked.isNotEmpty()) Text(stringResource(Res.string.tie_asks), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(if (asked.isNotEmpty()) Res.string.tie_asks_text else Res.string.tie_what), style = MaterialTheme.typography.bodyLarge, color = muted)
                        if (noDrive) Text(stringResource(Res.string.tie_google_first), style = MaterialTheme.typography.bodyLarge, color = muted)
                        (google.error ?: state.error)?.let { ErrorLine(it) }
                        if (busy) Busy(stringResource(Res.string.tie_connecting))
                        MainButton(stringResource(Res.string.tie_connect), { if (noDrive) google.start() else t.connect(asked) }, Modifier.buttonWidth(), icon = Icons.Rounded.Link, enabled = !busy)
                        if (asked.isEmpty()) Text(stringResource(Res.string.tie_started), style = MaterialTheme.typography.bodyMedium, color = muted)
                    } else {
                        Text(stringResource(if (connected) Res.string.tie_on_title else Res.string.tie_wait_title), style = MaterialTheme.typography.titleMedium)
                        val problem = if (noDrive) Res.string.tie_offline else when (state.problem) {
                            TieProblem.SIGN_IN -> Res.string.tie_problem_sign_in; TieProblem.GONE -> Res.string.tie_problem_gone; TieProblem.BAD -> Res.string.tie_problem_bad
                            TieProblem.UPDATE -> Res.string.tie_problem_update; TieProblem.LATER -> Res.string.tie_problem_later; null -> null
                        }
                        if (problem != null) ErrorLine(stringResource(problem))
                        else if (!connected) Text(stringResource(Res.string.tie_wait_text), style = MaterialTheme.typography.bodyLarge, color = muted)
                        else remember(file) { runCatching { Instant.parse(file!!.written).toEpochMilliseconds() }.getOrNull() }?.let { at ->
                            val w = localTimeOf(at)
                            Text(stringResource(Res.string.tie_heard, relativeDay(w.date).lowercase() + ", " + clockTime(w.time)), style = MaterialTheme.typography.bodyLarge, color = muted)
                        }
                        state.error?.let { ErrorLine(it) }
                        if (busy) Busy(stringResource(Res.string.auth_working))
                        Buttons {
                            if (noDrive) MainButton(stringResource(Res.string.drive_connect), { nav.open(Route.YourData) }, Modifier.buttonWidth())
                            else if (state.problem == TieProblem.SIGN_IN) MainButton(stringResource(Res.string.tie_allow), { t.allowAgain() }, Modifier.buttonWidth(), enabled = !busy)
                            if (!connected && !noDrive) MainButton(stringResource(Res.string.tie_open), { if (!t.openConnect()) nav.say(missing) }, Modifier.buttonWidth(), icon = Icons.AutoMirrored.Rounded.OpenInNew, enabled = !busy)
                            SoftButton(stringResource(Res.string.drive_now), { app.scope.launch { app.repo.syncNow() } }, Modifier.buttonWidth(), icon = Icons.Rounded.Sync, enabled = !busy && !noDrive)
                        }
                    }
                }
            }
        }
        if (on && connected) {
            val open = LiforaView(file!!, data).open.size
            item("people") {
                TitledPanel(stringResource(Res.string.tie_match)) {
                    ItemRow(if (open == 0) text(Res.string.tie_match_none) else text(Res.plurals.tie_match_count, open, open), onClick = if (open == 0) null else { { nav.open(Route.TogetherPeople) } }, leading = { IconTile(Icons.Rounded.People) },
                        trailing = if (open == 0) null else { { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = muted) } })
                }
            }
        }
        if (on) item("share") {
            TitledPanel(stringResource(Res.string.tie_share)) {
                Column(CardPadding) {
                    SwitchRow(stringResource(Res.string.tie_birthdays), c!!.birthdays, { t.share("birthdays", it) })
                    SwitchRow(stringResource(Res.string.tie_reminders), c.reminders, { t.share("reminders", it) })
                    SwitchRow(stringResource(Res.string.tie_events), c.events, { t.share("events", it) })
                    Text(stringResource(Res.string.tie_share_names), Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = muted)
                }
            }
        }
        item("private") {
            TitledPanel(stringResource(Res.string.tie_private_title)) { Text(stringResource(Res.string.tie_private), CardPadding.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyLarge, color = muted) }
        }
        if (on) item("leave") { SoftButton(stringResource(Res.string.tie_disconnect), { leaving = true }, Modifier.padding(top = 4.dp).buttonWidth(), icon = Icons.Rounded.LinkOff, danger = true, enabled = !busy) }
    }
    if (leaving) ConfirmDialog(stringResource(Res.string.tie_disconnect_title), stringResource(Res.string.tie_disconnect_text), stringResource(Res.string.tie_disconnect), { leaving = false; t.disconnect() }, { leaving = false })
}

private const val NEW = "new"

/** Says who the people in Lifora are here. Nobody is linked or added until the button at the bottom is tapped. */
@Composable
fun TogetherPeopleScreen() {
    val app = LocalApp.current
    val t = app.together ?: return
    val nav = LocalNav.current
    val data = LocalData.current
    val file by t.file.collectAsState()
    val names = remember(file, data) { file?.let { LiforaView(it, data).open }.orEmpty() }
    // Sample people never go to Lifora, so nobody there can be one of them.
    val samples = remember(data) { if (t.tie.test) emptySet() else data.contacts.mapNotNullTo(HashSet()) { p -> p.id.takeIf { it.startsWith(SAMPLE) } } }
    val real = remember(data) { data.contacts.filter { it.id !in samples } }
    val same = remember(names, data) { sameNames(names, real) }
    /** Key in Lifora to a person, to [NEW], or to "" for not now. What is not in here is as [same] says. */
    var chosen by rememberSaveable { mutableStateOf(emptyMap<String, String>()) }
    fun of(key: String): String = chosen[key]?.takeIf { it == NEW || it.isEmpty() || data.contact(it) != null } ?: same[key]?.id.orEmpty()
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val ready = names.count { of(it.key).isNotEmpty() }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            ListScreen(stringResource(Res.string.tie_match), onBack = { nav.back() }) {
                if (names.isEmpty()) { item { EmptyState(Icons.Rounded.CheckCircle, stringResource(Res.string.tie_match_none), "") }; return@ListScreen }
                item("text") { Text(stringResource(Res.string.tie_match_text), Modifier.padding(horizontal = textEdge).padding(bottom = 16.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                cardItems("names", names, { it.key }, title = {
                    CardTitle(pluralStringResource(Res.plurals.people_count, names.size, names.size), action = if (ready == names.size) null else stringResource(Res.string.tie_match_add_all),
                        onAction = { chosen = chosen + names.filter { of(it.key).isEmpty() }.associate { it.key to NEW } })
                }) { n ->
                    val who = of(n.key)
                    ItemRow(n.name, detail = when (who) { "" -> stringResource(Res.string.tie_match_skip); NEW -> stringResource(Res.string.tie_match_new); else -> stringResource(Res.string.tie_match_is, data.contact(who)!!.name) }, onClick = { asking = n.key },
                        trailing = { if (who.isEmpty()) Icon(Icons.Rounded.RadioButtonUnchecked, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) else Icon(if (who == NEW) Icons.Rounded.PersonAdd else Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary) })
                }
            }
        }
        if (names.isNotEmpty()) BottomButton(stringResource(Res.string.save), {
            busy = true
            val links = names.associate { it.key to of(it.key) }
            app.run({ busy = false; nav.say(it); if (nav.top == Route.TogetherPeople) nav.back() }) { t.match(links.filterValues { it.isNotEmpty() && it != NEW }, names.filter { links[it.key] == NEW }) }
        }, enabled = ready > 0 && !busy)
    }
    asking?.let { key ->
        fun choose(v: String) { chosen = chosen + (key to v); asking = null }
        Sheet({ asking = null }) {
            SheetTitle(names.find { it.key == key }?.name.orEmpty())
            Column {
                same[key]?.let { p -> SheetRow(Icons.Rounded.CheckCircle, stringResource(Res.string.tie_match_is, p.name)) { choose(p.id) } }
                if (real.isNotEmpty()) SheetRow(Icons.Rounded.People, stringResource(Res.string.tie_match_choose)) { asking = null; picking = key }
                SheetRow(Icons.Rounded.PersonAdd, stringResource(Res.string.tie_match_new)) { choose(NEW) }
                SheetRow(Icons.Rounded.RadioButtonUnchecked, stringResource(Res.string.tie_match_skip)) { choose("") }
            }
        }
    }
    picking?.let { key -> PeoplePicker(emptyList(), single = true, exclude = samples, onDismiss = { picking = null }) { ids -> ids.firstOrNull()?.let { chosen = chosen + (key to it) }; picking = null } }
}
