package io.github.vedarathna.sociallink.ui.today

import io.github.vedarathna.sociallink.rules.reviewYear
import io.github.vedarathna.sociallink.ui.calendar.SoonRow
import io.github.vedarathna.sociallink.ui.calendar.rememberMeetingsAhead
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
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
    val things = list.filter { it !is TodayItem.CatchUp }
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
    // More people to call where a large window has the height for them.
    val callsShown = if (large && windowHeight >= TALL) CALLS_TALL else CALLS

    // The parts of the screen. A phone has them in one list, a wide window in two next to each other.
    val answers: LazyListScope.() -> Unit = {
        if (!everything && !large) item(key = "filter") { FilterChip(filter, Modifier.padding(start = 4.dp, bottom = 8.dp).animateItem()) { filter = TodayFilter.ALL } }
        if (list.isEmpty() && met.isEmpty() && soon.isEmpty()) item(key = "empty") {
            if (data.contacts.isEmpty()) EmptyState(Icons.Rounded.PersonAdd, stringResource(Res.string.no_people_title), stringResource(Res.string.no_people_text),
                action = stringResource(Res.string.add_first_person), more = stringResource(Res.string.sample_add), onMore = { sample = true }, onAction = { nav.open(Route.EditPerson()) })
            else if (!everything) EmptyState(filter.icon, stringResource(Res.string.filter_empty_title), stringResource(filter.emptyText), Modifier.animateItem())
            else QuietDay(rules, Modifier.animateItem())
        }
        if (things.isNotEmpty()) cardItems(
            "things", things, { it.key }, title = { CardTitle(stringResource(if (everything) Res.string.tab_today else filter.label), pluralStringResource(Res.plurals.things, things.size, things.size)) },
            end = if (hidden == 0) null else { { MoreRow(pluralStringResource(Res.plurals.more_missed, hidden, hidden), { nav.open(Route.Due("missed")) }, forward = true) } },
        ) { TodayRow(it) }
        if (soon.isNotEmpty()) cardItems("soon", soon, { it.event.key }, title = { CardTitle(stringResource(Res.string.brief_today), stringResource(Res.string.gcal_from)) }) { SoonRow(it) }
        if (met.isNotEmpty()) cardItems("met", met, { it.event.key }, title = { CardTitle(stringResource(Res.string.gcal_met), stringResource(Res.string.gcal_from)) }) { MeetingRow(it) }
    }
    val people: LazyListScope.() -> Unit = {
        if (rules.paused && (everything || filter == TodayFilter.RECONNECT)) item(key = "pause") { PauseCard(rules, Modifier.animateItem()) }
        if (calls.isNotEmpty()) {
            val shown = if (everything) calls.take(callsShown) else calls
            cardItems(
                "calls", shown, { it.key }, title = { CardTitle(stringResource(Res.string.time_to_call), pluralStringResource(Res.plurals.people_count, calls.size, calls.size), urgent = true) },
                end = if (shown.size == calls.size) null else { { MoreRow(pluralStringResource(Res.plurals.more_calls, calls.size - shown.size, calls.size - shown.size), { nav.open(Route.Due("call")) }, forward = true) } },
                divider = false,
            ) { TodayRow(it) }
        }
        if (next.isNotEmpty()) cardItems("next", next, { it.id }, title = { CardTitle(stringResource(Res.string.next_in_line)) }, divider = false) { c -> PersonBar(c) { nav.open(Route.Person(c.id)) } }
    }
    val phone = LocalPhone.current
    val year = reviewYear(rules.today)?.takeIf { everything && it > phone.reviewSeen && data.interactions.any { x -> x.date!!.year == it } }
    // In a very wide window what is coming has a column of its own.
    val three = large && pageRoom >= THREE_WIDE && everything && coming.isNotEmpty() && (calls.isNotEmpty() || next.isNotEmpty())
    val comingShown = if (three) 8 else 3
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
    // Two columns only when both have something and neither gets cramped.
    val two = large && windowWidth >= TWO_WIDE && (calls.isNotEmpty() || next.isNotEmpty()) && (things.isNotEmpty() || met.isNotEmpty() || coming.isNotEmpty() || list.isEmpty())
    val refresh: () -> Unit = {
        refreshing = true
        app.scope.launch {
            try { app.repo.syncNow() } finally { refreshing = false }
            nav.say(app.repo.sync.value.error?.let { text(Res.string.more_sync_error, it) } ?: text(Res.string.msg_up_to_date))
        }
    }

    Page(if (three) ThreeColumns else if (two) TwoColumns else OneColumn) {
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
                if (three) Lists({ answers(); lookBack() }, people, ahead, topOnTap = true)
                else if (two) Lists({ answers(); lookBack(); ahead() }, people, topOnTap = true)
                else {
                    LazyColumn(Modifier.pageWidth().fillMaxSize().rise(), scroll, contentPadding = pagePadding()) { answers(); people(); lookBack(); ahead() }
                    if (large) ScrollBar(scroll, Modifier.align(Alignment.CenterEnd))
                }
            }
        }
    }
    if (clearing) ClearDialog(clearable, { clearing = false }) { clearing = false; app.run({ nav.say(it) }) { clearAll(clearable) } }
}

/** How many people to call are on Today itself. */
private const val CALLS = 4
/** More of them in a large window at least [TALL] dp high. */
private const val CALLS_TALL = 8
private const val TALL = 760
/** The narrowest window where Today has two columns. */
private const val TWO_WIDE = 1080
/** The narrowest page with three columns. */
private const val THREE_WIDE = 1240

/** Names what alone is shown. Tapping it shows everything again. */
@Composable
private fun FilterChip(filter: TodayFilter, modifier: Modifier, onClose: () -> Unit) =
    InputChip(true, onClose, { Text(stringResource(filter.label)) }, modifier.heightIn(min = 40.dp),
        leadingIcon = { Icon(filter.icon, null, Modifier.size(18.dp)) }, trailingIcon = { Icon(Icons.Rounded.Close, stringResource(Res.string.show_everything), Modifier.size(18.dp)) })

/** Shown instead of the cards when nothing needs an answer. */
@Composable
private fun QuietDay(rules: Rules, modifier: Modifier) {
    val talked = remember(rules) { rules.talkedThisWeek() }
    val ink = MaterialTheme.colorScheme.onPrimary
    Column(modifier.fillMaxWidth().padding(bottom = CardGap).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.primary).padding(horizontal = 16.dp, vertical = 20.dp)) {
        Icon(Icons.Rounded.CheckCircle, null, Modifier.padding(bottom = 8.dp).size(32.dp), tint = ink)
        Text(stringResource(Res.string.nothing_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium, color = ink)
        Text(stringResource(Res.string.nobody_waiting) + if (talked > 0) " " + pluralStringResource(Res.plurals.talked_week, talked, talked) else "", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge, color = ink)
        if (rules.comingUp().isEmpty()) Text(nextText(rules), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge, color = ink)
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
    ItemRow(itemTitle(data, item), detail = detail, onClick = openRoute(item, person)?.let { r -> { nav.open(r) } }, leading = on?.let { { DateTile(it) } })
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
