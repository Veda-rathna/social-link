package io.github.vedarathna.sociallink.ui.people

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.Cat
import io.github.vedarathna.sociallink.data.Contact
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.rules.Rules
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.launch

private enum class Sort(val label: Int) { NAME(R.string.people_sort_name), LONGEST(R.string.people_sort_longest), DATE(R.string.people_sort_date) }

private const val BDAY = "bday"
private const val QUIET = "quiet"
private const val NOBDAY = "nobday"
private const val CITY = "city:"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PeopleScreen() {
    val data = LocalData.current
    val rules = LocalRules.current
    val nav = LocalNav.current
    val app = LocalApp.current
    val phone = LocalPhone.current
    val focus = LocalFocusManager.current

    var query by rememberSaveable { mutableStateOf("") }
    var ready by rememberSaveable { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    var cats by rememberSaveable { mutableStateOf(listOf<String>()) }
    var lateOnly by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableStateOf(Sort.NAME) }
    var filterOpen by rememberSaveable { mutableStateOf(false) }
    var citiesOpen by rememberSaveable { mutableStateOf(false) }

    fun leaveSearch() { query = ""; ready = ""; focus.clearFocus() }
    BackHandler(focused || query.isNotEmpty() || ready.isNotEmpty()) { leaveSearch() }

    val suggesting = focused && query.isBlank() && ready.isEmpty()
    val results = remember(data, rules, query, ready, cats, lateOnly, sort) {
        val list = data.contacts.filter { c ->
            matches(data, c, query) && readyMatches(rules, c, ready) &&
                (cats.isEmpty() || c.cats.any { it.key in cats }) && (!lateOnly || rules.isLate(c))
        }
        when (sort) {
            Sort.NAME -> list
            Sort.LONGEST -> list.sortedByDescending { rules.daysSince(it) ?: Int.MAX_VALUE }
            Sort.DATE -> list.sortedBy { rules.nextDate(it)?.daysLeft ?: Int.MAX_VALUE }
        }
    }
    fun openPerson(c: Contact) {
        val q = query.trim()
        if (q.isNotEmpty()) app.scope.launch { app.repo.prefs.update { p -> p.copy(recentSearches = (listOf(q) + p.recentSearches.filterNot { it.equals(q, true) }).take(6)) } }
        focus.clearFocus()
        nav.open(Route.Person(c.id), "people|" + c.id)
    }

    Column(Modifier.fillMaxSize()) {
        val count = data.contacts.size
        ScreenBar(stringResource(R.string.tab_people), if (count > 0) pluralStringResource(R.plurals.people_count, count, count) else null) {
            if (count > 0) IconButton({ focus.clearFocus(); filterOpen = true }) { Icon(Icons.Rounded.Tune, stringResource(R.string.people_filter)) }
        }
        if (count == 0) {
            Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                EmptyState(Icons.Rounded.People, stringResource(R.string.people_empty_title), stringResource(R.string.people_empty_text), Modifier.widthIn(max = MaxContentWidth), stringResource(R.string.people_add)) { nav.open(Route.EditPerson()) }
            }
            return@Column
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            TextField(
                query, { query = it.take(100) },
                Modifier.widthIn(max = MaxContentWidth).fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).onFocusChanged { focused = it.isFocused }.testTag("search"),
                placeholder = { Text(stringResource(R.string.people_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = if (query.isEmpty()) null else { { IconButton({ query = "" }) { Icon(Icons.Rounded.Close, stringResource(R.string.people_search_clear)) } } },
                singleLine = true, shape = Slant(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                ),
            )
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(Modifier.widthIn(max = MaxContentWidth).fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = FabSpace)) {
                if (suggesting) {
                    item("ready") {
                        SectionTitle(stringResource(R.string.people_ready))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(BDAY, QUIET, NOBDAY).forEach { r -> SuggestionChip({ ready = r; focus.clearFocus() }, { Text(readyLabel(r)) }, Modifier.heightIn(min = 40.dp)) }
                            SuggestionChip({ citiesOpen = true }, { Text(stringResource(R.string.people_ready_city)) }, Modifier.heightIn(min = 40.dp))
                        }
                    }
                    if (phone.recentSearches.isNotEmpty()) {
                        item("recentTitle") {
                            SectionTitle(stringResource(R.string.people_recent), action = stringResource(R.string.people_clear)) {
                                app.scope.launch { app.repo.prefs.update { it.copy(recentSearches = emptyList()) } }
                            }
                        }
                        items(phone.recentSearches, key = { "r:$it" }) { r ->
                            ItemRow(r, onClick = { query = r }, leading = { Icon(Icons.Rounded.History, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
                        }
                    }
                } else {
                    if (ready.isNotEmpty() || cats.isNotEmpty() || lateOnly || sort != Sort.NAME) item("filters") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (ready.isNotEmpty()) RemovableChip(readyLabel(ready)) { ready = "" }
                            cats.mapNotNull(Cat::of).forEach { c -> RemovableChip(c.label) { cats = cats - c.key } }
                            if (lateOnly) RemovableChip(stringResource(R.string.people_late_only)) { lateOnly = false }
                            if (sort != Sort.NAME) RemovableChip(stringResource(R.string.people_sort_chip, stringResource(sort.label))) { sort = Sort.NAME }
                        }
                    }
                    items(results, key = { it.id }) { c -> PersonRow(c) { openPerson(c) } }
                    if (results.isEmpty()) item("none") {
                        Column(Modifier.fillMaxWidth().padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(R.string.people_none_found), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton({ leaveSearch(); cats = emptyList(); lateOnly = false }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.people_clear_search)) }
                        }
                    }
                }
            }
        }
    }

    if (filterOpen) ModalBottomSheet({ filterOpen = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            SectionTitle(stringResource(R.string.people_category))
            val used = rules.settings.catOrder.filter { cat -> data.contacts.any { cat in it.cats } }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                used.forEach { c ->
                    val on = c.key in cats
                    FilterChip(on, { cats = if (on) cats - c.key else cats + c.key }, { Text(c.label) }, Modifier.heightIn(min = 40.dp), colors = chipColors(), leadingIcon = if (on) { { Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)) } } else null)
                }
            }
            SwitchRow(stringResource(R.string.people_late_only), lateOnly, { lateOnly = it })
            SectionTitle(stringResource(R.string.people_sort))
            Choices(Sort.entries, sort, { stringResource(it.label) }, { sort = it })
            Spacer(Modifier.height(16.dp))
            MainButton(stringResource(R.string.people_show), { filterOpen = false }, Modifier.fillMaxWidth())
        }
    }

    if (citiesOpen) ModalBottomSheet({ citiesOpen = false }) {
        val cities = data.contacts.map { it.city.trim() }.filter { it.isNotEmpty() }.groupBy { it.lowercase() }.values.sortedBy { it.first().lowercase() }
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            item { SectionTitle(stringResource(R.string.people_ready_city)) }
            if (cities.isEmpty()) item { Text(stringResource(R.string.people_no_cities), style = MaterialTheme.typography.bodyLarge) }
            items(cities, key = { it.first() }) { same ->
                Row(Modifier.fillMaxWidth().clickable { ready = CITY + same.first(); citiesOpen = false; focus.clearFocus() }.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(same.first(), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(pluralStringResource(R.plurals.people_count, same.size, same.size), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun readyLabel(r: String): String = when (r) {
    BDAY -> stringResource(R.string.people_ready_bday)
    QUIET -> stringResource(R.string.people_ready_quiet)
    NOBDAY -> stringResource(R.string.people_ready_nobday)
    else -> stringResource(R.string.people_ready_city_named, r.removePrefix(CITY))
}

private fun readyMatches(rules: Rules, c: Contact, r: String): Boolean = when {
    r == BDAY -> c.birthday?.monthValue == rules.today.monthValue
    r == QUIET -> (rules.daysSince(c) ?: Int.MAX_VALUE) > 90
    r == NOBDAY -> c.birthday == null
    r.startsWith(CITY) -> c.city.trim().equals(r.removePrefix(CITY), true)
    else -> true
}

private fun matches(data: Snapshot, c: Contact, query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    if (listOf(c.name, c.nick, c.phone, c.city, c.home, c.work, c.edu, c.tags, c.notes).any { it.contains(q, true) }) return true
    // "9840022222" also finds "+91 98400 22222".
    val digits = q.filter { it.isDigit() }
    if (digits.length >= 4 && q.all { it.isDigit() || it in " +-()" } && c.phone.filter { it.isDigit() }.contains(digits)) return true
    return data.circlesOf(c.id).any { it.name.contains(q, true) }
}

@Composable
private fun RemovableChip(label: String, onRemove: () -> Unit) {
    val remove = stringResource(R.string.people_remove_filter, label)
    InputChip(true, onRemove, { Text(label) }, Modifier.heightIn(min = 40.dp), trailingIcon = { Icon(Icons.Rounded.Close, remove, Modifier.size(18.dp)) })
}

@Composable
private fun PersonRow(c: Contact, onClick: () -> Unit) {
    val data = LocalData.current
    val rules = LocalRules.current
    val last = data.lastTalked(c.id)
    val since = if (last == null) stringResource(R.string.people_not_logged) else relativeDay(last).lowercaseFirst()
    var detail = stringResource(R.string.people_detail, rules.topCat(c).label, since)
    val late = rules.isLate(c)
    if (late) detail = stringResource(R.string.people_overdue, detail)
    ItemRow(c.name, detail = detail, detailColor = if (late) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, onClick = onClick, edge = rules.topCat(c).color, leading = { Avatar(c, flight = "people|" + c.id) })
}

/** "Yesterday" to "yesterday", for use in the middle of a sentence. */
internal fun String.lowercaseFirst() = replaceFirstChar { it.lowercase() }
