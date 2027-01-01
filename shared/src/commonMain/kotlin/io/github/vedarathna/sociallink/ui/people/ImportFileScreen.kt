package io.github.vedarathna.sociallink.ui.people

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.rules.AlreadyHere
import io.github.vedarathna.sociallink.rules.FilePerson
import io.github.vedarathna.sociallink.rules.readPeopleFile
import io.github.vedarathna.sociallink.rules.spread
import io.github.vedarathna.sociallink.time.*
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Adds people from a list that LinkedIn or another app exported. The file is read on the device. Nobody is chosen at first, because such lists are long. */
@Composable
fun ImportFileScreen() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val data = LocalData.current
    val rules = LocalRules.current
    val buzz = rememberBuzz()
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<FilePerson>?>(null) }
    var chosen by remember { mutableStateOf(setOf<FilePerson>()) }
    var query by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf(Cat.KNOWN.key) }
    var busy by remember { mutableStateOf(false) }

    val open = app.platform.pickers.file(listOf("text/csv", "text/comma-separated-values", "application/csv", "application/vnd.ms-excel", "text/plain"), listOf("csv")) { f ->
        if (f != null) scope.launch {
            val people = withContext(Dispatchers.Default) { f.read()?.let { readPeopleFile(it.decodeToString()) }.orEmpty() }
            if (people.isEmpty()) nav.say(text(Res.string.list_empty)) else { list = people; chosen = emptySet(); query = "" }
        }
    }
    fun choose() { if (!open()) nav.say(text(Res.string.no_app)) }
    val fresh = remember(list, data) { AlreadyHere(data.contacts).let { here -> list.orEmpty().filterNot(here::has) } }
    val places = remember(fresh) { fresh.withIndex().associate { (i, p) -> p to i } }
    val shown = remember(fresh, query) { query.trim().let { q -> fresh.filter { q.isEmpty() || it.name.contains(q, true) || it.company.contains(q, true) || it.job.contains(q, true) } } }

    fun add() {
        val people = fresh.filter { it in chosen }
        if (people.isEmpty() || busy) return
        busy = true
        val now = nowMillis()
        // Everyone at once would all be due on the same morning.
        val waits = spread(people.size, rules.settings.keepDays(rules.settings.cat(cat)!!))
        app.run({ nav.say(it); if (nav.top == Route.ImportFile) nav.back() }) {
            saveAll(Message.IMPORTED, people.mapIndexed { i, p ->
                newItem("contact", "c", "name" to p.name, "phone" to p.phone, "email" to p.email, "company" to p.company, "job" to p.job, "city" to p.city, "notes" to p.notes, "birthday" to p.birthday, "met" to p.since,
                    "links" to labelledJson(listOf(Labelled(if ("linkedin.com" in p.link) "LinkedIn" else "", p.link))).ifEmpty { null },
                    "cats" to listOf(cat), "cat" to cat, "added" to now, "wait" to waits[i].takeIf { it != 0 })
            })
        }
    }

    ListScreen(stringResource(Res.string.list_title), onBack = { nav.back() }) {
        if (list == null) { item { EmptyState(Icons.Rounded.UploadFile, stringResource(Res.string.list_ask), stringResource(Res.string.list_ask_text), action = stringResource(Res.string.list_choose)) { choose() } }; return@ListScreen }
        if (fresh.isEmpty()) { item { EmptyState(Icons.Rounded.CheckCircle, stringResource(Res.string.import_none), stringResource(Res.string.list_none_text), action = stringResource(Res.string.import_other_file)) { choose() } }; return@ListScreen }
        item("as") {
            TitledPanel(stringResource(Res.string.import_as)) {
                Choices(rules.settings.catOrder, rules.settings.cat(cat), { it.label }, { cat = it.key }, CardPadding)
                MainButton(if (chosen.isEmpty()) stringResource(Res.string.add) else stringResource(Res.string.import_add, chosen.size), ::add, CardPadding.padding(top = 8.dp, bottom = 8.dp).fillMaxWidth(), enabled = chosen.isNotEmpty() && !busy)
            }
        }
        item("search") { TextBox(query, { query = it }, stringResource(Res.string.search_people), Modifier.padding(bottom = CardGap)) }
        val all = shown.isNotEmpty() && chosen.containsAll(shown)
        cardItems("list", shown, { places[it].toString() }, title = {
            CardTitle(pluralStringResource(Res.plurals.people_count, shown.size, shown.size), action = if (shown.isEmpty()) null else stringResource(if (all) Res.string.import_clear else Res.string.import_all),
                onAction = { buzz.tick(); chosen = if (all) chosen - shown.toSet() else chosen + shown })
        }) { p ->
            val on = p in chosen
            Row(Modifier.fillMaxWidth().toggleable(on, enabled = !busy, role = Role.Checkbox) { buzz.tick(); chosen = if (it) chosen + p else chosen - p }.padding(horizontal = 16.dp).heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(on, null)
                Column(Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val about = listOf(p.job, p.company).filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { p.phone.ifEmpty { p.email } }
                    if (about.isNotEmpty()) Text(about, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
