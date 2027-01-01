package io.github.vedarathna.sociallink.ui.today

import io.github.vedarathna.sociallink.rules.reviewYear
import io.github.vedarathna.sociallink.ui.calendar.SoonRow
import io.github.vedarathna.sociallink.ui.calendar.rememberMeetingsAhead
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.rules.Rules
import io.github.vedarathna.sociallink.rules.TodayFilter
import io.github.vedarathna.sociallink.rules.TodayItem
import io.github.vedarathna.sociallink.ui.calendar.MeetingRow
import io.github.vedarathna.sociallink.ui.calendar.rememberMeetingsToLog
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.more.SampleDialog
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen() {
    val data = LocalData.current
    val rules = LocalRules.current
    val nav = LocalNav.current
    val app = LocalApp.current
    var filter by rememberSaveable { mutableStateOf(TodayFilter.ALL) }
    val everything = filter == TodayFilter.ALL
    val list = remember(rules, filter) { if (everything) rules.todayList(CALLS) else rules.dueNow(filter) }
    val coming = remember(rules, filter) { rules.ahead(filter) }
    val next = remember(rules, filter) { if (everything || filter == TodayFilter.RECONNECT) rules.nextInLine().take(3) else emptyList() }
    val calls = remember(rules, filter) { if (everything) rules.callList() else list.filterIsInstance<TodayItem.CatchUp>() }
    val things: List<TodayItem> = list.filter { it !is TodayItem.CatchUp }
    val met = if (everything || filter == TodayFilter.EVENTS) rememberMeetingsToLog().take(5) else emptyList()
    val soon = if (everything || filter == TodayFilter.EVENTS) rememberMeetingsAhead().take(5) else emptyList()
    // Only the first few missed ones are on this screen.
    val hidden = if (everything) (rules.missed().size - list.count { it is TodayItem.MissedCall || it is TodayItem.MissedEvent }).coerceAtLeast(0) else 0
    val clearable = remember(rules, filter) { rules.dueNow(filter) }
    var clearing by rememberSaveable { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var sample by rememberSaveable { mutableStateOf(false) }
    if (sample) SampleDialog { sample = false }

    val large = roomy
    // Tiles need room for a large number. On a narrow phone, and with large text, people are bars in a card.
    val tiles = large || (windowWidth >= 340 && LocalDensity.current.fontScale <= 1.3f)
    val callsShown = if (large) CALLS_LARGE else if (tiles) CALLS else CALLS_BARS
    val hero = things.firstOrNull { it is TodayItem.Date && it.item.daysLeft == 0 } as TodayItem.Date?
    val rows = things - setOfNotNull(hero)

    // The parts of the screen. A phone has them in one list.
    val empty: @Composable (Modifier) -> Unit = { modifier ->
        if (data.contacts.isEmpty()) EmptyState(Icons.Rounded.PersonAdd, stringResource(Res.string.no_people_title), stringResource(Res.string.no_people_text),
            action = stringResource(Res.string.add_first_person), more = stringResource(Res.string.sample_add), onMore = { sample = true }, onAction = { nav.open(Route.EditPerson()) })
        else if (!everything) EmptyState(filter.icon, stringResource(Res.string.filter_empty_title), stringResource(filter.emptyText), modifier)
        else QuietDay(rules, modifier)
    }
    val answers: LazyListScope.() -> Unit = {
        if (!everything && !large) item(key = "filter") { FilterChip(filter, Modifier.padding(start = 4.dp, bottom = 8.dp).animateItem()) { filter = TodayFilter.ALL } }
        if (list.isEmpty() && met.isEmpty() && soon.isEmpty()) item(key = "empty") { empty(Modifier.animateItem()) }
        if (hero != null) item(key = "hero") { DayHero(hero, Modifier.padding(bottom = CardGap).animateItem()) }
        if (rows.isNotEmpty()) cardItems(
            "things", rows, { it.key }, title = { CardTitle(stringResource(if (everything) Res.string.tab_today else filter.label), pluralStringResource(Res.plurals.things, rows.size, rows.size)) },
            end = if (hidden == 0) null else { { MoreRow(pluralStringResource(Res.plurals.more_missed, hidden, hidden), { nav.open(Route.Due("missed")) }, forward = true) } },
        ) { TodayRow(it) }
        if (soon.isNotEmpty()) cardItems("soon", soon, { it.event.key }, title = { CardTitle(stringResource(Res.string.brief_today), stringResource(Res.string.gcal_from)) }) { SoonRow(it) }
        if (met.isNotEmpty()) cardItems("met", met, { it.event.key }, title = { CardTitle(stringResource(Res.string.gcal_met), stringResource(Res.string.gcal_from)) }) { MeetingRow(it) }
    }
    val people: LazyListScope.() -> Unit = {
        if (rules.paused && (everything || filter == TodayFilter.RECONNECT)) item(key = "pause") { PauseCard(rules, Modifier.animateItem()) }
        if (calls.isNotEmpty()) {
            val shown = if (everything) calls.take(callsShown) else calls
            if (tiles) {
                item(key = "calls") { BlocksTitle(stringResource(Res.string.time_to_call), pluralStringResource(Res.plurals.people_count, calls.size, calls.size), Modifier.animateItem()) }
                items(shown.chunked(2), { it.first().key }, { "tiles" }) { TileRow(it, 2, Modifier.animateItem()) }
                if (shown.size < calls.size) item(key = "callsMore") { MoreCalls(calls.size - shown.size, Modifier.animateItem()) }
            } else cardItems(
                "calls", shown, { it.key }, title = { CardTitle(stringResource(Res.string.time_to_call), pluralStringResource(Res.plurals.people_count, calls.size, calls.size), urgent = true) },
                end = if (shown.size == calls.size) null else { { MoreRow(pluralStringResource(Res.plurals.more_calls, calls.size - shown.size, calls.size - shown.size), { nav.open(Route.Due("call")) }, forward = true) } },
                divider = false,
            ) { TodayRow(it) }
        }
        if (next.isNotEmpty()) cardItems("next", next, { it.id }, title = { CardTitle(stringResource(Res.string.next_in_line)) }, divider = false) { c -> PersonBar(c) { nav.open(Route.Person(c.id)) } }
    }
    val phone = LocalPhone.current
    val year = reviewYear(rules.today)?.takeIf { everything && it > phone.reviewSeen && data.interactions.any { x -> x.date!!.year == it } }
    val comingShown = if (large) 6 else 3
    val lookBack: LazyListScope.() -> Unit = { if (year != null) item(key = "year") { YearCard(year, Modifier.animateItem()) } }
    val ahead: LazyListScope.() -> Unit = {
        if (coming.isNotEmpty()) {
            val shown = if (expanded || !everything) coming else coming.take(comingShown)
            cardItems(
                "coming", shown, { it.key }, title = { CardTitle(stringResource(Res.string.filter_up)) },
                end = if (!everything || coming.size <= comingShown) null else { { MoreRow(if (expanded) stringResource(Res.string.show_less) else pluralStringResource(Res.plurals.more_coming, coming.size - comingShown, coming.size - comingShown), { expanded = !expanded }, open = expanded) } },
            ) { ComingRow(it) }
        }
    }
    val refresh: () -> Unit = {
        refreshing = true
        app.scope.launch {
            try { app.repo.syncNow() } finally { refreshing = false }
            nav.say(app.repo.sync.value.error?.let { text(Res.string.more_sync_error, it) } ?: text(Res.string.msg_up_to_date))
        }
    }

    Page(if (large) ThreeColumns else OneColumn) {
        Column(Modifier.fillMaxSize()) {
            ScreenBar(dayName(rules.today)) {
                // In a large window the filter is named up here, so that the columns keep the same top.
                if (large && !everything) FilterChip(filter, Modifier.padding(end = 8.dp)) { filter = TodayFilter.ALL }
                // A mouse cannot pull the list down.
                if (large && LocalPhone.current.google.isNotEmpty()) IconButton(refresh, enabled = !refreshing) { Icon(Icons.Rounded.Refresh, stringResource(Res.string.pc_refresh)) }
                FilterMenu(filter, { filter = it }, canClear = clearable.isNotEmpty()) { clearing = true }
            }
            PullToRefreshBox(refreshing, refresh, Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                val scroll = rememberLazyListState()
                TopOnTabTap(scroll)
                LazyColumn(Modifier.pageWidth().fillMaxSize().rise(), scroll, contentPadding = pagePadding()) {
                    if (!large) { answers(); people(); lookBack(); ahead(); return@LazyColumn }
                    // A large window: the day and what it asks for on top, then the people to call beside what is coming.
                    val others: @Composable ColumnScope.() -> Unit = {
                        if (soon.isNotEmpty()) TitledPanel(stringResource(Res.string.brief_today), note = stringResource(Res.string.gcal_from)) { soon.forEach { SoonRow(it) } }
                        if (met.isNotEmpty()) TitledPanel(stringResource(Res.string.gcal_met), note = stringResource(Res.string.gcal_from)) { met.forEach { MeetingRow(it) } }
                    }
                    val card: (@Composable (Modifier) -> Unit)? = if (rows.isEmpty()) null else { m -> ThingsCard(rows, stringResource(if (everything) Res.string.tab_today else filter.label), hidden, if (hero == null) 3 else 2, m) }
                    item(key = "top") {
                        if (list.isEmpty() && met.isEmpty() && soon.isEmpty()) empty(Modifier)
                        else if (hero != null && card != null && pageRoom >= HERO_BESIDE) SideBySide(0.58f, false, Modifier.padding(bottom = CardGap).animateItem(), { card(Modifier) }) { DayHero(hero) }
                        else Column(Modifier.animateItem()) { hero?.let { DayHero(it, Modifier.padding(bottom = CardGap)) }; card?.invoke(Modifier.padding(bottom = CardGap)) }
                    }
                    if (soon.isNotEmpty() || met.isNotEmpty()) item(key = "google") { Column { others() } }
                    item(key = "people") {
                        val anyone = calls.isNotEmpty() || next.isNotEmpty() || rules.paused
                        val beside = anyone && coming.isNotEmpty() && pageRoom >= COMING_BESIDE
                        val across = ((pageRoom * (if (beside) 0.7f else 1f) - 40) / 200).toInt().coerceIn(2, 5)
                        val left: @Composable () -> Unit = { Column {
                            if (rules.paused && (everything || filter == TodayFilter.RECONNECT)) PauseCard(rules, Modifier)
                            if (calls.isNotEmpty()) {
                                // Two full rows, or more when the window is high.
                                val most = if (everything) across * (if (windowHeight >= TALL) 3 else 2) else calls.size
                                val shown = if (calls.size <= most + 1) calls else calls.take(most)
                                BlocksTitle(stringResource(Res.string.time_to_call), pluralStringResource(Res.plurals.people_count, calls.size, calls.size))
                                shown.chunked(across).forEach { TileRow(it, across, high = 148) }
                                if (shown.size < calls.size) MoreCalls(calls.size - shown.size, Modifier)
                            }
                            if (next.isNotEmpty()) TitledPanel(stringResource(Res.string.next_in_line)) { Row(Modifier.padding(horizontal = 6.dp)) { next.forEach { c -> Box(Modifier.weight(1f)) { PersonBar(c, flush = true) { nav.open(Route.Person(c.id)) } } } } }
                            year?.let { YearCard(it, Modifier) }
                        } }
                        val right: @Composable (Modifier) -> Unit = { m -> Panel(m, PaddingValues(top = 4.dp, bottom = 8.dp)) {
                            CardTitle(stringResource(Res.string.filter_up))
                            (if (expanded || !everything) coming else coming.take(COMING_LARGE)).forEach { key(it.key) { ComingRow(it) } }
                            if (everything && coming.size > COMING_LARGE) MoreRow(if (expanded) stringResource(Res.string.show_less) else pluralStringResource(Res.plurals.more_coming, coming.size - COMING_LARGE, coming.size - COMING_LARGE), { expanded = !expanded }, open = expanded)
                        } }
                        if (beside) SideBySide(0.7f, true, Modifier.animateItem(), left) { right(Modifier.padding(bottom = CardGap)) }
                        else Column(Modifier.animateItem()) { left(); if (coming.isNotEmpty()) right(Modifier) }
                    }
                }
                if (large) ScrollBar(scroll, Modifier.align(Alignment.CenterEnd))
            }
        }
    }
    if (clearing) ClearDialog(clearable, { clearing = false }) { clearing = false; app.run({ nav.say(it) }) { clearAll(clearable) } }
}

/** How many people to call are on Today itself: as tiles, and as bars with large text. */
private const val CALLS = 6
private const val CALLS_BARS = 4
/** The most a large window can show of them. */
private const val CALLS_LARGE = 15
/** From this height on, in dp, a large window has three rows of them. */
private const val TALL = 1100
private const val COMING_LARGE = 7
/** The narrowest pages that have the day beside its things, and the people to call beside what is coming. */
private const val HERO_BESIDE = 800
private const val COMING_BESIDE = 840

/** What today asks for, in as many columns as fit. */
@Composable
private fun ThingsCard(things: List<TodayItem>, title: String, hidden: Int, most: Int, modifier: Modifier) {
    val nav = LocalNav.current
    Panel(modifier, PaddingValues(top = 4.dp, bottom = 8.dp)) {
        CardTitle(title, pluralStringResource(Res.plurals.things, things.size, things.size))
        val columns = (((pageRoom.coerceAtMost(ThreeColumns.value) - 40) * (if (most == 2) 0.58f else 1f)) / 330).toInt().coerceIn(1, most).coerceAtMost(things.size)
        things.chunked(columns).forEach { some -> Row {
            some.forEach { key(it.key) { Box(Modifier.weight(1f)) { TodayRow(it) } } }
            if (some.size < columns) Spacer(Modifier.weight((columns - some.size).toFloat()))
        } }
        if (hidden > 0) MoreRow(pluralStringResource(Res.plurals.more_missed, hidden, hidden), { nav.open(Route.Due("missed")) }, forward = true)
    }
}

/** Leads to everyone it is time to call. */
@Composable
private fun MoreCalls(count: Int, modifier: Modifier) {
    val nav = LocalNav.current
    Panel(modifier.padding(bottom = CardGap), PaddingValues(0.dp)) { MoreRow(pluralStringResource(Res.plurals.more_calls, count, count), { nav.open(Route.Due("call")) }, forward = true) }
}

/** Names what alone is shown. Tapping it shows everything again. */
@Composable
private fun FilterChip(filter: TodayFilter, modifier: Modifier, onClose: () -> Unit) =
    InputChip(true, onClose, { Text(stringResource(filter.label)) }, modifier.heightIn(min = 40.dp),
        leadingIcon = { Icon(filter.icon, null, Modifier.size(18.dp)) }, trailingIcon = { Icon(Icons.Rounded.Close, stringResource(Res.string.show_everything), Modifier.size(18.dp)) })

/** Shown instead of the cards when nothing needs an answer. */
@Composable
private fun QuietDay(rules: Rules, modifier: Modifier) {
    val talked = remember(rules) { rules.talkedThisWeek() }
    SolidBlock(modifier.padding(bottom = CardGap)) {
        Icon(Icons.Rounded.CheckCircle, null, Modifier.padding(bottom = 12.dp).size(36.dp))
        Text(stringResource(Res.string.nothing_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.displayMedium)
        Text(stringResource(Res.string.nobody_waiting) + if (talked > 0) " " + pluralStringResource(Res.plurals.talked_week, talked, talked) else "", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge)
        if (rules.comingUp().isEmpty()) Text(nextText(rules), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge)
    }
}

private val TodayFilter.label get() = when (this) {
    TodayFilter.ALL -> Res.string.filter_all; TodayFilter.BIRTHDAYS -> Res.string.only_birthdays; TodayFilter.EVENTS -> Res.string.only_events
    TodayFilter.RECONNECT -> Res.string.only_reconnect; TodayFilter.REMINDERS -> Res.string.only_reminders
}
private val TodayFilter.icon get() = when (this) {
    TodayFilter.ALL -> Icons.Rounded.WbSunny; TodayFilter.BIRTHDAYS -> Icons.Rounded.Cake; TodayFilter.EVENTS -> Icons.Rounded.Event
    TodayFilter.RECONNECT -> Icons.Rounded.Handshake; TodayFilter.REMINDERS -> Icons.Rounded.Alarm
}
private val TodayFilter.emptyText get() = when (this) {
    TodayFilter.BIRTHDAYS -> Res.string.filter_empty_birthdays; TodayFilter.EVENTS -> Res.string.filter_empty_events
    TodayFilter.RECONNECT -> Res.string.filter_empty_reconnect; TodayFilter.REMINDERS -> Res.string.filter_empty_reminders; TodayFilter.ALL -> Res.string.due_empty_text
}

/** The button at the top right: what to show, and clearing what is shown. */
@Composable
private fun FilterMenu(chosen: TodayFilter, onChoose: (TodayFilter) -> Unit, canClear: Boolean, onClear: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) { Icon(Icons.Rounded.FilterList, stringResource(Res.string.show_only), tint = if (chosen == TodayFilter.ALL) LocalContentColor.current else MaterialTheme.colorScheme.primary) }
        DropdownMenu(open, { open = false }) {
            TodayFilter.entries.forEach { f ->
                val on = f == chosen
                DropdownMenuItem({ Text(stringResource(f.label), color = if (on) MaterialTheme.colorScheme.primary else Color.Unspecified) }, { open = false; onChoose(f) },
                    Modifier.semantics { selected = on }, leadingIcon = { Icon(f.icon, null) }, trailingIcon = if (on) { { Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary) } } else null)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DropdownMenuItem({ Text(stringResource(Res.string.clear_all)) }, { open = false; onClear() }, enabled = canClear, leadingIcon = { Icon(Icons.Rounded.DoneAll, null) },
                colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error, leadingIconColor = MaterialTheme.colorScheme.error))
        }
    }
}

/** Says exactly what happens to each kind before clearing. */
@Composable
private fun ClearDialog(items: List<TodayItem>, onDismiss: () -> Unit, onClear: () -> Unit) {
    val lines = listOfNotNull(
        Res.string.clear_dates.takeIf { items.any { it is TodayItem.Date || it is TodayItem.Upcoming || it is TodayItem.Reminder } },
        Res.string.clear_missed.takeIf { items.any { it is TodayItem.MissedCall || it is TodayItem.MissedEvent } },
        Res.string.clear_calls.takeIf { items.any { it is TodayItem.CatchUp } },
        Res.string.clear_later,
    ).map { stringResource(it) }
    ConfirmDialog(pluralStringResource(Res.plurals.clear_title, items.size, items.size), lines.joinToString("\n\n"), stringResource(Res.string.clear_all), onClear, onDismiss)
}

/** A day that is coming, with its date in front. */
@Composable
internal fun ComingRow(item: TodayItem) {
    val data = LocalData.current
    val nav = LocalNav.current
    val person = personOf(data, item)
    val detail = when (item) {
        is TodayItem.Date -> listOf(item.item.date.label, relativeDay(item.item.on), itemExtra(data, item))
        is TodayItem.Reminder -> listOf(relativeDay(item.event.date!!), if (item.event.time.isEmpty()) "" else timeText(item.event.time), itemExtra(data, item))
        is TodayItem.Upcoming -> listOf(relativeDay(item.event.date!!), if (item.event.time.isEmpty()) "" else timeText(item.event.time), item.event.place)
        else -> emptyList()
    }.filter { it.isNotEmpty() }.joinToString(" · ")
    val on = when (item) { is TodayItem.Date -> item.item.on; is TodayItem.Reminder -> item.event.date; is TodayItem.Upcoming -> item.event.date; else -> null }
    ItemRow(itemTitle(data, item), detail = detail, onClick = openRoute(item, person)?.let { r -> { nav.open(r) } }, leading = on?.let { { DateTile(it, person?.let { p -> LocalRules.current.topCat(p).color }) } })
}

/** What comes next, for a day with nothing to do. */
@Composable
private fun nextText(rules: Rules): String {
    val data = LocalData.current
    return when (val next = remember(rules) { rules.comingUp(366).firstOrNull() }) {
        is TodayItem.Date -> stringResource(Res.string.nothing_next, itemTitle(data, next), next.item.date.label.lowercase(), dayMonth(next.item.on))
        is TodayItem.Reminder -> stringResource(Res.string.nothing_next_event, next.event.title, dayMonth(next.event.date!!))
        is TodayItem.Upcoming -> stringResource(Res.string.nothing_next_event, next.event.title, dayMonth(next.event.date!!))
        else -> stringResource(Res.string.nothing_ever)
    }
}
