package io.github.vedarathna.sociallink.ui.today

import io.github.vedarathna.sociallink.ui.theme.Water
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.Spring
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.rules.Rules
import io.github.vedarathna.sociallink.rules.TodayFilter
import io.github.vedarathna.sociallink.rules.TodayItem
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen() {
    val data = LocalData.current
    val rules = LocalRules.current
    val nav = LocalNav.current
    val app = LocalApp.current
    val context = LocalContext.current
    var filter by rememberSaveable { mutableStateOf(TodayFilter.ALL) }
    val everything = filter == TodayFilter.ALL
    val list = remember(rules, filter) { if (everything) rules.todayList() else rules.dueNow(filter) }
    val coming = remember(rules, filter) { rules.ahead(filter) }
    val total = remember(rules, filter) { if (everything) rules.waiting() else list.size }
    val clearable = remember(rules, filter) { rules.dueNow(filter) }
    var clearing by rememberSaveable { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        ScreenBar(stringResource(R.string.tab_today), dayName(rules.today)) {
            FilterMenu(filter, { filter = it }, canClear = clearable.isNotEmpty()) { clearing = true }
        }
        PullToRefreshBox(
            refreshing,
            { refreshing = true; app.scope.launch { try { app.repo.syncNow() } finally { refreshing = false } } },
            Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                Modifier.widthIn(max = MaxContentWidth).fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = FabSpace),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!everything) item(key = "filter") {
                    InputChip(true, { filter = TodayFilter.ALL }, { Text(stringResource(filter.label)) }, Modifier.heightIn(min = 40.dp).animateItem(),
                        leadingIcon = { Icon(filter.icon, null, Modifier.size(18.dp)) }, trailingIcon = { Icon(Icons.Rounded.Close, stringResource(R.string.show_everything), Modifier.size(18.dp)) })
                }
                if (list.isEmpty()) item(key = "empty") {
                    if (data.contacts.isEmpty()) EmptyState(Icons.Rounded.PersonAdd, stringResource(R.string.no_people_title), stringResource(R.string.no_people_text),
                        action = stringResource(R.string.add_first_person), onAction = { nav.open(Route.EditPerson()) })
                    else if (!everything) EmptyState(filter.icon, stringResource(R.string.filter_empty_title), stringResource(filter.emptyText), Modifier.animateItem())
                    else EmptyState(Icons.Rounded.WbSunny, stringResource(R.string.nothing_title), nextText(rules), Modifier.animateItem())
                } else item(key = "summary") {
                    Summary(total, summaryText(context, counts(list)), Modifier.animateItem())
                }
                itemsIndexed(list, key = { _, it -> it.key }) { i, it -> TodayCard(it, Modifier.animateItem(placementSpec = spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow, IntOffset.VisibilityThreshold)), lead = i == 0) }
                if (list.isNotEmpty() && total > list.size) item(key = "all") {
                    Box(Modifier.fillMaxWidth().animateItem(), contentAlignment = Alignment.Center) {
                        TextButton({ nav.open(Route.Due()) }, Modifier.heightIn(min = 48.dp)) { Text(pluralStringResource(R.plurals.see_all_waiting, total, total)) }
                    }
                }
                if (!everything && coming.isNotEmpty()) item(key = "next") { SectionTitle(stringResource(R.string.next_up), Modifier.animateItem()) }
                if (everything && coming.isNotEmpty()) item(key = "coming") {
                    Column(Modifier.animateItem()) {
                        ItemRow(
                            pluralStringResource(R.plurals.coming_up, coming.size, coming.size).substringBefore(':'),
                            detail = pluralStringResource(R.plurals.coming_up, coming.size, coming.size).substringAfter(": "),
                            onClick = { expanded = !expanded },
                            trailing = { Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, stringResource(if (expanded) R.string.hide_coming_up else R.string.show_coming_up)) },
                        )
                    }
                }
                if (expanded || !everything) items(coming, key = { "up|" + it.key }) { ComingRow(it, Modifier.animateItem()) }
            }
        }
    }
    if (clearing) ClearDialog(clearable, { clearing = false }) { clearing = false; app.run({ nav.say(it) }) { clearAll(clearable) } }
}

private val TodayFilter.label get() = when (this) {
    TodayFilter.ALL -> R.string.filter_all; TodayFilter.BIRTHDAYS -> R.string.only_birthdays; TodayFilter.EVENTS -> R.string.only_events
    TodayFilter.RECONNECT -> R.string.only_reconnect; TodayFilter.REMINDERS -> R.string.only_reminders
}
private val TodayFilter.icon get() = when (this) {
    TodayFilter.ALL -> Icons.Rounded.WbSunny; TodayFilter.BIRTHDAYS -> Icons.Rounded.Cake; TodayFilter.EVENTS -> Icons.Rounded.Event
    TodayFilter.RECONNECT -> Icons.Rounded.Handshake; TodayFilter.REMINDERS -> Icons.Rounded.Alarm
}
private val TodayFilter.emptyText get() = when (this) {
    TodayFilter.BIRTHDAYS -> R.string.filter_empty_birthdays; TodayFilter.EVENTS -> R.string.filter_empty_events
    TodayFilter.RECONNECT -> R.string.filter_empty_reconnect; TodayFilter.REMINDERS -> R.string.filter_empty_reminders; TodayFilter.ALL -> R.string.due_empty_text
}

/** The button at the top right: what to show, and clearing what is shown. */
@Composable
private fun FilterMenu(chosen: TodayFilter, onChoose: (TodayFilter) -> Unit, canClear: Boolean, onClear: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) { Icon(Icons.Rounded.FilterList, stringResource(R.string.show_only), tint = if (chosen == TodayFilter.ALL) LocalContentColor.current else MaterialTheme.colorScheme.primary) }
        DropdownMenu(open, { open = false }) {
            TodayFilter.entries.forEach { f ->
                val on = f == chosen
                DropdownMenuItem({ Text(stringResource(f.label), color = if (on) MaterialTheme.colorScheme.primary else Color.Unspecified) }, { open = false; onChoose(f) },
                    Modifier.semantics { selected = on }, leadingIcon = { Icon(f.icon, null) }, trailingIcon = if (on) { { Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary) } } else null)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DropdownMenuItem({ Text(stringResource(R.string.clear_all)) }, { open = false; onClear() }, enabled = canClear, leadingIcon = { Icon(Icons.Rounded.DoneAll, null) },
                colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error, leadingIconColor = MaterialTheme.colorScheme.error))
        }
    }
}

/** Says exactly what happens to each kind before clearing. */
@Composable
private fun ClearDialog(items: List<TodayItem>, onDismiss: () -> Unit, onClear: () -> Unit) {
    val lines = listOfNotNull(
        R.string.clear_dates.takeIf { items.any { it is TodayItem.Date || it is TodayItem.Upcoming || it is TodayItem.Reminder } },
        R.string.clear_missed.takeIf { items.any { it is TodayItem.MissedCall || it is TodayItem.MissedEvent } },
        R.string.clear_calls.takeIf { items.any { it is TodayItem.CatchUp } },
        R.string.clear_later,
    ).map { stringResource(it) }
    ConfirmDialog(pluralStringResource(R.plurals.clear_title, items.size, items.size), lines.joinToString("\n\n"), stringResource(R.string.clear_all), onClear, onDismiss)
}

/** How much there is today: a large number that rolls when it changes, and the same in words. */
@Composable
private fun Summary(count: Int, words: String, modifier: Modifier) = Row(modifier.fillMaxWidth().entrance().padding(start = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
    AnimatedContent(count, Modifier.clearAndSetSemantics {}, label = "count", transitionSpec = {
        val up = if (targetState > initialState) 1 else -1
        (slideInVertically(spring(Spring.DampingRatioMediumBouncy)) { it * up } + fadeIn()) togetherWith (slideOutVertically { -it * up } + fadeOut())
    }) { Text(it.toString(), style = MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.primary) }
    Spacer(Modifier.width(16.dp))
    Text(words, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = Water.Foam)
}

@Composable
private fun ComingRow(item: TodayItem, modifier: Modifier) {
    val data = LocalData.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val person = personOf(data, item)
    val detail = when (item) {
        is TodayItem.Date -> listOf(dayMonth(item.item.on), item.item.date.label, itemExtra(context, data, item))
        is TodayItem.Reminder -> listOf(dayMonth(item.event.date!!), if (item.event.time.isEmpty()) "" else timeText(context, item.event.time), itemExtra(context, data, item))
        is TodayItem.Upcoming -> listOf(dayMonth(item.event.date!!), if (item.event.time.isEmpty()) "" else timeText(context, item.event.time), item.event.place)
        else -> emptyList()
    }.filter { it.isNotEmpty() }.joinToString(" · ")
    ItemRow(itemTitle(context, data, item), modifier, detail = detail, onClick = openRoute(item, person)?.let { r -> { nav.open(r, "up|" + item.key) } }, leading = { Leading(person, itemIcon(item), flight = "up|" + item.key) })
}

/** What comes next, for a day with nothing to do. */
@Composable
private fun nextText(rules: Rules): String {
    val data = LocalData.current
    val context = LocalContext.current
    return when (val next = remember(rules) { rules.comingUp(366).firstOrNull() }) {
        is TodayItem.Date -> stringResource(R.string.nothing_next, itemTitle(context, data, next), next.item.date.label.lowercase(), dayMonth(next.item.on))
        is TodayItem.Reminder -> stringResource(R.string.nothing_next_event, next.event.title, dayMonth(next.event.date!!))
        is TodayItem.Upcoming -> stringResource(R.string.nothing_next_event, next.event.title, dayMonth(next.event.date!!))
        else -> stringResource(R.string.nothing_ever)
    }
}
