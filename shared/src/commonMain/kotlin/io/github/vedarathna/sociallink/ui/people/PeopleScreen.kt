package io.github.vedarathna.sociallink.ui.people

import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import kotlinx.datetime.number
import androidx.compose.animation.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.StringResource
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.data.Cat
import io.github.vedarathna.sociallink.data.Contact
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.rules.Rules
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.launch

private enum class Sort(val label: StringResource) { GROUP(Res.string.people_sort_group), NAME(Res.string.people_sort_name), LONGEST(Res.string.people_sort_longest), DATE(Res.string.people_sort_date) }

private const val BDAY = "bday"
private const val QUIET = "quiet"
private const val NOBDAY = "nobday"
private const val CITY = "city:"

/** How many people a group shows before it is opened. */
private const val FIRST = 5

private class Group(val cat: Cat, val people: List<Contact>, val late: Int)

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
    var searching by rememberSaveable { mutableStateOf(false) }
    var openGroups by rememberSaveable { mutableStateOf(listOf<String>()) }
    var cats by rememberSaveable { mutableStateOf(listOf<String>()) }
    var lateOnly by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableStateOf(Sort.GROUP) }
    var filterOpen by rememberSaveable { mutableStateOf(false) }
    var citiesOpen by rememberSaveable { mutableStateOf(false) }

    // A large window has the search field all the time. There [searching] means that it is in use.
    val large = roomy
    val beside = LocalBeside.current
    // With nobody open the groups are cards next to each other, over the whole window.
    val overview = large && !beside
    val columns = pageColumns
    val field = remember { FocusRequester() }
    val start = pageStart
    val end = pageEnd
    val chosen = if (beside) (nav.top as? Route.Person)?.id else null

    fun leaveSearch() { query = ""; ready = ""; searching = false; focus.clearFocus() }
    BackHandler(searching || query.isNotEmpty() || ready.isNotEmpty()) { leaveSearch() }

    LaunchedEffect(nav.searches) { if (nav.searches > 0) { searching = true; if (large) runCatching { field.requestFocus() }; nav.searches = 0 } }

    val suggesting = searching && query.isBlank() && ready.isEmpty()
    val results = remember(data, rules, query, ready, cats, lateOnly, sort) {
        val list = data.contacts.filter { c ->
            matches(data, c, query) && readyMatches(rules, c, ready) &&
                (cats.isEmpty() || c.cats.any { it.key in cats }) && (!lateOnly || rules.isLate(c))
        }
        when (sort) {
            Sort.GROUP, Sort.NAME -> list
            Sort.LONGEST -> list.sortedByDescending { rules.daysSince(it) ?: Int.MAX_VALUE }
            Sort.DATE -> list.sortedBy { rules.nextDate(it)?.daysLeft ?: Int.MAX_VALUE }
        }
    }
    val groups = remember(results, sort, query, ready) {
        if (sort != Sort.GROUP || query.isNotBlank() || ready.isNotEmpty()) emptyList()
        else {
            // The fullest bars come first: whoever is over their goal by the most, then whoever is closest to it.
            fun late(c: Contact) = rules.isLate(c) && !c.archived
            val fullness = results.associateWith { c -> if (late(c)) (rules.daysSince(c) ?: 999).toFloat() / rules.keepDays(c) else rules.fill(c).coerceAtMost(1f) }
            val byCat = results.sortedWith(compareByDescending<Contact> { late(it) }.thenByDescending { fullness.getValue(it) }).groupBy { rules.topCat(it) }
            rules.settings.catOrder.mapNotNull { cat -> byCat[cat]?.let { Group(cat, it, it.count(::late)) } }
        }
    }
    // They are in their own group too, so the numbers beside the groups stay right.
    val starred = if (groups.isEmpty()) emptyList() else results.filter { it.star }
    fun openPerson(c: Contact) {
        val q = query.trim()
        if (q.isNotEmpty()) app.scope.launch { app.repo.prefs.update { p -> p.copy(recentSearches = (listOf(q) + p.recentSearches.filterNot { it.equals(q, true) }).take(6)) } }
        focus.clearFocus()
        if (large) searching = false
        // Beside the list the next person takes the place of the one who was open.
        nav.openFrom(Route.People, Route.Person(c.id))
    }

    Page(if (overview) ThreeColumns else OneColumn) { Column(Modifier.fillMaxSize()) {
        val count = data.contacts.size
        // A window hands the keyboard to the first thing that can take it. That must not be the search field, which would cover the list with suggestions.
        // It has a size, or it would be passed over, and takes no room.
        if (large) Box(Modifier.layout { m, _ -> val p = m.measure(Constraints.fixed(1, 1)); layout(0, 0) { p.place(0, 0) } }.focusable())
        ScreenBar(if (count > 0) pluralStringResource(Res.plurals.people_count, count, count) else stringResource(Res.string.tab_people), margins = start to end) {
            if (count > 0) {
                if (!searching && !large) IconButton({ searching = true }) { Icon(Icons.Rounded.Search, stringResource(Res.string.people_search)) }
                IconButton({ focus.clearFocus(); filterOpen = true }) { Icon(Icons.Rounded.Tune, stringResource(Res.string.people_filter)) }
            }
        }
        if (count == 0) {
            Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                if (app.together != null) Column(Modifier.widthIn(max = MaxContentWidth), horizontalAlignment = Alignment.CenterHorizontally) {
                    EmptyState(Icons.Rounded.People, stringResource(Res.string.people_empty_title), stringResource(Res.string.people_empty_text), action = stringResource(Res.string.people_add), more = stringResource(Res.string.import_title), onMore = { nav.open(Route.ImportContacts) }) { nav.open(Route.EditPerson()) }
                    TextButton({ nav.open(Route.Together()) }) { Text(stringResource(Res.string.tie_offer)) }
                } else EmptyState(Icons.Rounded.People, stringResource(Res.string.people_empty_title), stringResource(Res.string.people_empty_text), Modifier.widthIn(max = MaxContentWidth), stringResource(Res.string.people_add), more = stringResource(Res.string.import_title), onMore = { nav.open(Route.ImportContacts) }) { nav.open(Route.EditPerson()) }
            }
            return@Page
        }
        if (large) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            SearchField(query, { query = it }, searching || query.isNotEmpty(), ::leaveSearch,
                Modifier.pageWidth().fillMaxWidth().padding(start = start, end = end, bottom = 4.dp).wrapContentWidth(Alignment.Start).widthIn(max = SearchWidth).fillMaxWidth().focusRequester(field)
                    .onFocusChanged { if (it.isFocused) searching = true }
                    .onPreviewKeyEvent { e -> (e.key == Key.Escape && e.type == KeyEventType.KeyDown && (searching || query.isNotEmpty())).also { if (it) leaveSearch() } })
        }
        else AnimatedVisibility(searching, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            LaunchedEffect(Unit) { if (query.isEmpty() && ready.isEmpty()) field.requestFocus() }
            SearchField(query, { query = it }, true, ::leaveSearch,
                Modifier.widthIn(max = MaxContentWidth).fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp).focusRequester(field))
        } }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            if (overview && !suggesting && groups.isNotEmpty()) { Groups(groups, starred) { openPerson(it) }; return@Box }
            val scroll = rememberLazyListState()
            TopOnTabTap(scroll)
            // The one who was just opened may be further down in the list than in the cards.
            LaunchedEffect(beside) { if (beside && chosen != null) placeOf(chosen, groups, starred, openGroups)?.let { at -> if (scroll.layoutInfo.visibleItemsInfo.none { it.index == at }) scroll.scrollToItem((at - 2).coerceAtLeast(0)) } }
            // The first star makes a new card above the list. Someone at the top should see it.
            LaunchedEffect(starred.isEmpty()) { if (starred.isNotEmpty() && scroll.firstVisibleItemIndex in 1..3) scroll.animateScrollToItem(0) }
            val room = if (large) PaddingValues(start = start, end = end, top = 8.dp, bottom = 32.dp) else PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = EndSpace)
            LazyColumn((if (large) Modifier.pageWidth() else Modifier.widthIn(max = MaxContentWidth)).fillMaxSize().rise(), scroll, contentPadding = room) {
                if (suggesting) {
                    item("ready") {
                        TitledPanel(stringResource(Res.string.people_ready)) {
                            FlowRow(CardPadding, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(BDAY, QUIET, NOBDAY).forEach { r -> SuggestionChip({ ready = r; focus.clearFocus(); if (large) searching = false }, { Text(readyLabel(r)) }, Modifier.heightIn(min = 40.dp)) }
                                SuggestionChip({ citiesOpen = true }, { Text(stringResource(Res.string.people_ready_city)) }, Modifier.heightIn(min = 40.dp))
                            }
                        }
                    }
                    if (phone.recentSearches.isNotEmpty()) cardItems("recent", phone.recentSearches, { it }, title = {
                        CardTitle(stringResource(Res.string.people_recent), action = stringResource(Res.string.people_clear)) {
                            app.scope.launch { app.repo.prefs.update { it.copy(recentSearches = emptyList()) } }
                        }
                    }, divider = false) { r -> ItemRow(r, onClick = { query = r }, leading = { Icon(Icons.Rounded.History, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }) }
                } else {
                    if (ready.isNotEmpty() || cats.isNotEmpty() || lateOnly || sort != Sort.GROUP) item("filters") {
                        FlowRow(Modifier.padding(horizontal = 4.dp).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (ready.isNotEmpty()) RemovableChip(readyLabel(ready)) { ready = "" }
                            cats.mapNotNull(rules.settings::cat).forEach { c -> RemovableChip(c.label) { cats = cats - c.key } }
                            if (lateOnly) RemovableChip(stringResource(Res.string.people_late_only)) { lateOnly = false }
                            if (sort != Sort.GROUP) RemovableChip(stringResource(Res.string.people_sort_chip, stringResource(sort.label))) { sort = Sort.GROUP }
                        }
                    }
                    if (starred.isNotEmpty()) cardItems("starred", starred, { it.id }, title = { CardTitle(stringResource(Res.string.star_group)) }, divider = false) { c -> PersonBar(c, chosen = c.id == chosen) { openPerson(c) } }
                    groups.forEach { g ->
                        val open = g.cat.key in openGroups
                        // One more is shown rather than a row that says "1 more".
                        val shown = if (open || g.people.size <= FIRST + 1) g.people else g.people.take(FIRST)
                        val rest = g.people.size - FIRST
                        cardItems(
                            "g:" + g.cat.key, shown, { it.id },
                            title = { CardTitle(stringResource(Res.string.people_group, g.cat.label, g.people.size), if (g.late > 0) pluralStringResource(Res.plurals.people_to_call, g.late, g.late) else stringResource(Res.string.people_all_fine), urgent = g.late > 0) },
                            end = if (g.people.size <= FIRST + 1 && g.cat != Cat.FAMILY) null else { {
                                if (g.people.size > FIRST + 1) MoreRow(if (open) stringResource(Res.string.show_less) else pluralStringResource(if (g.late <= FIRST) Res.plurals.people_more_fine else Res.plurals.people_more, rest, rest), { openGroups = if (open) openGroups - g.cat.key else openGroups + g.cat.key }, open = open)
                                if (g.cat == Cat.FAMILY) MoreRow(stringResource(Res.string.family_title), { nav.open(Route.FamilyTree()) }, forward = true)
                            } },
                            divider = false, color = g.cat.color,
                        ) { c -> PersonBar(c, chosen = c.id == chosen) { openPerson(c) } }
                    }
                    if (groups.isEmpty() && results.isNotEmpty()) cardItems("list", results, { it.id }, title = { Spacer(Modifier.height(5.dp)) }, divider = false, columns = columns) { c -> PersonBar(c, detail = flatDetail(c, sort), chosen = c.id == chosen) { openPerson(c) } }
                    if (results.isEmpty()) item("none") {
                        Column(Modifier.fillMaxWidth().padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(Res.string.people_none_found), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton({ leaveSearch(); cats = emptyList(); lateOnly = false }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(Res.string.people_clear_search)) }
                        }
                    }
                }
            }
            if (large) ScrollBar(scroll, Modifier.align(Alignment.CenterEnd))
        }
    } }

    if (filterOpen) Overlay({ filterOpen = false }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            SectionTitle(stringResource(Res.string.people_category))
            val used = rules.settings.catOrder.filter { cat -> data.contacts.any { cat in it.cats } }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                used.forEach { c ->
                    val on = c.key in cats
                    PickChip(on, c.label, color = c.color) { cats = if (on) cats - c.key else cats + c.key }
                }
            }
            SwitchRow(stringResource(Res.string.people_late_only), lateOnly, { lateOnly = it })
            SectionTitle(stringResource(Res.string.people_sort))
            Choices(Sort.entries, sort, { stringResource(it.label) }, { sort = it })
            Spacer(Modifier.height(16.dp))
            MainButton(pluralStringResource(Res.plurals.people_show_n, results.size, results.size), { filterOpen = false }, Modifier.fillMaxWidth())
        }
    }

    if (citiesOpen) Overlay({ citiesOpen = false }, full = false) {
        val cities = data.contacts.map { it.city.trim() }.filter { it.isNotEmpty() }.groupBy { it.lowercase() }.values.sortedBy { it.first().lowercase() }
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            item { SectionTitle(stringResource(Res.string.people_ready_city)) }
            if (cities.isEmpty()) item { Text(stringResource(Res.string.people_no_cities), style = MaterialTheme.typography.bodyLarge) }
            items(cities, key = { it.first() }) { same ->
                Row(Modifier.fillMaxWidth().clickable { ready = CITY + same.first(); citiesOpen = false; focus.clearFocus() }.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(same.first(), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(pluralStringResource(Res.plurals.people_count, same.size, same.size), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Where someone is in the list beside a person: the number of the row. Null when they are in the closed part of a group. */
private fun placeOf(id: String, groups: List<Group>, starred: List<Contact>, open: List<String>): Int? {
    starred.indexOfFirst { it.id == id }.let { if (it >= 0) return it + 1 }
    var at = if (starred.isEmpty()) 0 else starred.size + 1
    for (g in groups) {
        val some = g.people.size > FIRST + 1
        val shown = if (some && g.cat.key !in open) g.people.take(FIRST) else g.people
        shown.indexOfFirst { it.id == id }.let { if (it >= 0) return at + 1 + it }
        at += 1 + shown.size + if (some || g.cat == Cat.FAMILY) 1 else 0
    }
    return null
}

/** The widest the search field gets. */
private val SearchWidth = 560.dp
/** How many more people a block of [Groups] shows with each click. */
private const val MORE = 20
/** The narrowest column of [Groups], in dp. */
private const val CardWidth = 250

/** A block on the page of [Groups]: how many columns it takes, and how many columns of people are in it. Without a group it is the card of the starred. */
private class Place(val group: Group?, val wide: Int)

/**
 * The groups as blocks in their colours, for a large window with nobody open. A group with many people takes more columns than one with few, and the blocks of a row end at the same height.
 */
@Composable
private fun Groups(groups: List<Group>, starred: List<Contact>, onOpen: (Contact) -> Unit) {
    val nav = LocalNav.current
    var shownOf by rememberSaveable { mutableStateOf(mapOf<String, Int>()) }
    val scroll = rememberScrollState()
    val taps = nav.topTaps
    val before = remember { taps }
    LaunchedEffect(taps) { if (taps != before) scroll.animateScrollTo(0) }
    val n = ((pageRoom.coerceAtMost(ThreeColumns.value + 40) - 40 + 12) / (CardWidth + 12)).toInt().coerceIn(1, 6)
    // A high window shows more rows of each group.
    val rows = ((windowHeight - 320) / 72).toInt().coerceIn(FIRST, 9)
    val lines = remember(groups, starred, n, rows) { arrange(groups, starred, n, rows) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).wrapContentWidth().pageWidth().fillMaxWidth().padding(pagePadding()), verticalArrangement = Arrangement.spacedBy(CardGap)) {
            var at = 0
            for (line in lines) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), Arrangement.spacedBy(ColumnGap)) {
                for (stack in line) Column(Modifier.weight(stack.maxOf { it.wide } + 0.001f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(CardGap)) {
                    stack.forEachIndexed { i, place -> key(place.group?.cat?.key) {
                        // The last block of a column fills what is left, so that a row has one lower edge.
                        val fill = if (i == stack.lastIndex) Modifier.weight(1f) else Modifier
                        GroupBlock(place, starred, rows, shownOf, { shownOf = it }, fill.rise(at++), onOpen)
                    } }
                }
            }
        }
        ScrollBar(scroll, Modifier.align(Alignment.CenterEnd))
    }
}

/** Puts the blocks in rows, and where one is much higher than the next ones, puts those on top of each other beside it. */
private fun arrange(groups: List<Group>, starred: List<Contact>, n: Int, rows: Int): List<List<List<Place>>> {
    val all = listOfNotNull(Place(null, 1).takeIf { starred.isNotEmpty() }) + groups.map { g -> Place(g, ((g.people.size + rows - 1) / rows).coerceIn(1, (n - 1).coerceAtLeast(1)).let { if (it == 1 && g.people.size > 4 && n >= 4) 2 else it }) }
    fun high(p: Place): Int { val people = p.group?.people?.size ?: starred.size; return 1 + minOf((people + p.wide - 1) / p.wide, rows + 1) + if (p.group?.cat == Cat.FAMILY || people > rows * p.wide + 1) 1 else 0 }
    val lines = mutableListOf<List<List<Place>>>()
    val left = all.toMutableList()
    while (left.isNotEmpty()) {
        val line = mutableListOf<MutableList<Place>>()
        var room = n
        // The highest block that fits decides how much can stand on top of each other beside it.
        val top = left.take(n).maxOf { high(it) }
        while (left.isNotEmpty() && left.first().wide <= room) {
            val p = left.removeAt(0)
            val stack = mutableListOf(p); var used = high(p)
            while (true) { val next = left.find { it.wide == p.wide && used + high(it) <= top } ?: break; left -= next; used += high(next); stack += next }
            line += stack; room -= p.wide
        }
        lines += line
    }
    return lines
}

@Composable
private fun GroupBlock(place: Place, starred: List<Contact>, rows: Int, shownOf: Map<String, Int>, onShow: (Map<String, Int>) -> Unit, modifier: Modifier, onOpen: (Contact) -> Unit) {
    val nav = LocalNav.current
    val g = place.group
    val moving = modifier.then(if (lively) Modifier.animateContentSize() else Modifier)
    val padding = PaddingValues(top = 4.dp, bottom = 8.dp)
    val people: @Composable (List<Contact>) -> Unit = { list ->
        list.chunked(place.wide).forEach { some -> Row(Modifier.padding(horizontal = if (place.wide > 1) 6.dp else 0.dp)) {
            some.forEach { c -> key(c.id) { Box(Modifier.weight(1f)) { PersonBar(c, flush = place.wide > 1) { onOpen(c) } } } }
            if (some.size < place.wide) Spacer(Modifier.weight((place.wide - some.size).toFloat()))
        } }
    }
    if (g == null) return Panel(moving, padding) { CardTitle(stringResource(Res.string.star_group)); people(starred) }
    val first = rows * place.wide
    val most = first + (shownOf[g.cat.key] ?: 0)
    Block(g.cat.color, moving, padding) {
        // One more is shown rather than a row that says "1 more".
        val shown = if (g.people.size <= most + 1) g.people else g.people.take(most)
        val rest = g.people.size - shown.size
        CardTitle(stringResource(Res.string.people_group, g.cat.label, g.people.size), if (g.late > 0) pluralStringResource(Res.plurals.people_to_call, g.late, g.late) else stringResource(Res.string.people_all_fine), urgent = g.late > 0)
        people(shown)
        if (rest > 0) MoreRow(pluralStringResource(if (g.late <= shown.size) Res.plurals.people_more_fine else Res.plurals.people_more, rest, rest), { onShow(shownOf + (g.cat.key to most - first + MORE)) })
        else if (g.people.size > first + 1) MoreRow(stringResource(Res.string.show_less), { onShow(shownOf - g.cat.key) }, open = true)
        if (g.cat == Cat.FAMILY) MoreRow(stringResource(Res.string.family_title), { nav.open(Route.FamilyTree()) }, forward = true)
    }
}

/** Where a name, a place or anything else about a person is typed. [closable] shows the cross that clears it or calls [onLeave]. */
@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, closable: Boolean, onLeave: () -> Unit, modifier: Modifier) {
    val focus = LocalFocusManager.current
    TextField(
        query, { onQuery(it.take(100)) }, modifier.testTag("search"),
        placeholder = { Text(stringResource(Res.string.people_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        trailingIcon = if (!closable) null else { { IconButton({ if (query.isEmpty()) onLeave() else onQuery("") }) { Icon(Icons.Rounded.Close, stringResource(if (query.isEmpty()) Res.string.close else Res.string.people_search_clear)) } } },
        singleLine = true, shape = MaterialTheme.shapes.medium,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

@Composable
private fun readyLabel(r: String): String = when (r) {
    BDAY -> stringResource(Res.string.people_ready_bday)
    QUIET -> stringResource(Res.string.people_ready_quiet)
    NOBDAY -> stringResource(Res.string.people_ready_nobday)
    else -> stringResource(Res.string.people_ready_city_named, r.removePrefix(CITY))
}

private fun readyMatches(rules: Rules, c: Contact, r: String): Boolean = when {
    r == BDAY -> c.birthday?.month == rules.today.month
    r == QUIET -> (rules.daysSince(c) ?: Int.MAX_VALUE) > 90
    r == NOBDAY -> c.birthday == null
    r.startsWith(CITY) -> c.city.trim().equals(r.removePrefix(CITY), true)
    else -> true
}

private fun matches(data: Snapshot, c: Contact, query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    if ((listOf(c.name, c.nick, c.city, c.home, c.work, c.company, c.job, c.edu, c.tags, c.notes) + c.phones + c.emails + (c.links + c.custom).map { it.value }).any { it.contains(q, true) }) return true
    // "9840022222" also finds "+91 98400 22222".
    val digits = q.filter { it.isDigit() }
    if (digits.length >= 4 && q.all { it.isDigit() || it in " +-()" } && c.phones.any { n -> n.filter { it.isDigit() }.contains(digits) }) return true
    return data.circlesOf(c.id).any { it.name.contains(q, true) }
}

@Composable
private fun RemovableChip(label: String, onRemove: () -> Unit) {
    val remove = stringResource(Res.string.people_remove_filter, label)
    InputChip(true, onRemove, { Text(label) }, Modifier.heightIn(min = 40.dp), trailingIcon = { Icon(Icons.Rounded.Close, remove, Modifier.size(18.dp)) })
}

/** In a list without groups each bar also says the group, or the date it is sorted by. */
@Composable
private fun flatDetail(c: Contact, sort: Sort): String {
    val rules = LocalRules.current
    val date = if (sort == Sort.DATE) rules.nextDate(c) else null
    return if (date != null) stringResource(Res.string.people_detail, date.date.label, shortDate(date.on)) else stringResource(Res.string.people_detail, rules.topCat(c).label, sinceTalk(c).lowercaseFirst())
}

/** "Yesterday" to "yesterday", for use in the middle of a sentence. */
internal fun String.lowercaseFirst() = replaceFirstChar { it.lowercase() }
