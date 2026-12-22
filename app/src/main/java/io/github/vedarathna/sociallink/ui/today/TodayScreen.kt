package io.github.vedarathna.sociallink.ui.today

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.rules.Rules
import io.github.vedarathna.sociallink.rules.TodayItem
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.launch

/** How many things are waiting in total, more than Today shows. */
private fun waiting(rules: Rules) = rules.dueDates().size + rules.dueEvents().size + rules.missed().size + rules.toCatchUp().size

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen() {
    val data = LocalData.current
    val rules = LocalRules.current
    val nav = LocalNav.current
    val app = LocalApp.current
    val context = LocalContext.current
    val list = remember(rules) { rules.todayList() }
    val coming = remember(rules) { rules.comingUp() }
    val total = remember(rules) { waiting(rules) }
    var refreshing by remember { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        ScreenBar(stringResource(R.string.tab_today), dayName(rules.today))
        PullToRefreshBox(
            refreshing,
            { refreshing = true; app.scope.launch { try { app.repo.syncNow() } finally { refreshing = false } } },
            Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                Modifier.widthIn(max = MaxContentWidth).fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = FabSpace),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (list.isEmpty()) item(key = "empty") {
                    if (data.contacts.isEmpty()) EmptyState(Icons.Rounded.PersonAdd, stringResource(R.string.no_people_title), stringResource(R.string.no_people_text),
                        action = stringResource(R.string.add_first_person), onAction = { nav.open(Route.EditPerson()) })
                    else EmptyState(Icons.Rounded.WbSunny, stringResource(R.string.nothing_title), nextText(rules), Modifier.animateItem())
                } else item(key = "summary") {
                    Text(summaryText(context, counts(list)), Modifier.padding(bottom = 2.dp).animateItem(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(list, key = { it.key }) { TodayCard(it, Modifier.animateItem()) }
                if (total > list.size) item(key = "all") {
                    Box(Modifier.fillMaxWidth().animateItem(), contentAlignment = Alignment.Center) {
                        TextButton({ nav.open(Route.Due()) }, Modifier.heightIn(min = 48.dp)) { Text(pluralStringResource(R.plurals.see_all_waiting, total, total)) }
                    }
                }
                if (coming.isNotEmpty()) item(key = "coming") {
                    Column(Modifier.animateItem()) {
                        rowDivider()
                        ItemRow(
                            pluralStringResource(R.plurals.coming_up, coming.size, coming.size).substringBefore(':'),
                            detail = pluralStringResource(R.plurals.coming_up, coming.size, coming.size).substringAfter(": "),
                            onClick = { expanded = !expanded },
                            trailing = { Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, stringResource(if (expanded) R.string.hide_coming_up else R.string.show_coming_up)) },
                        )
                    }
                }
                if (expanded) items(coming, key = { "up|" + it.key }) { ComingRow(it, Modifier.animateItem()) }
            }
        }
    }
}

@Composable
private fun ComingRow(item: TodayItem, modifier: Modifier) {
    val data = LocalData.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val person = personOf(data, item)
    val detail = when (item) {
        is TodayItem.Date -> listOf(dayMonth(item.item.on), item.item.date.label, itemExtra(context, item))
        is TodayItem.Upcoming -> listOf(dayMonth(item.event.date!!), if (item.event.time.isEmpty()) "" else timeText(context, item.event.time), item.event.place)
        else -> emptyList()
    }.filter { it.isNotEmpty() }.joinToString(" · ")
    ItemRow(itemTitle(context, data, item), modifier, detail = detail, onClick = openRoute(item, person)?.let { r -> { nav.open(r) } }, leading = { Leading(person, Icons.Rounded.Event) })
}

/** What comes next, for a day with nothing to do. */
@Composable
private fun nextText(rules: Rules): String {
    val data = LocalData.current
    val context = LocalContext.current
    return when (val next = remember(rules) { rules.comingUp(366).firstOrNull() }) {
        is TodayItem.Date -> stringResource(R.string.nothing_next, itemTitle(context, data, next), next.item.date.label.lowercase(), dayMonth(next.item.on))
        is TodayItem.Upcoming -> stringResource(R.string.nothing_next_event, next.event.title, dayMonth(next.event.date!!))
        else -> stringResource(R.string.nothing_ever)
    }
}
