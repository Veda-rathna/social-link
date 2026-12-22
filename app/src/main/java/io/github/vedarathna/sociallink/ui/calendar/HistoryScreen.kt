package io.github.vedarathna.sociallink.ui.calendar

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.theme.Water
import androidx.compose.ui.draw.clip
import io.github.vedarathna.sociallink.ui.nav.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class Filter(val label: Int) { ALL(R.string.hi_all), CALLS(R.string.hi_calls), MEETINGS(R.string.hi_meetings), EVENTS(R.string.hi_events), MISSED(R.string.hi_missed) }

private fun history(data: Snapshot, filter: Filter, today: LocalDate): List<Pair<YearMonth, List<Item>>> {
    val talks = data.interactions.filter {
        when (filter) { Filter.ALL -> true; Filter.CALLS -> it.type == "call" || it.type == "video call"; Filter.MEETINGS -> it.type == "meeting" || it.type == "visit"; Filter.EVENTS -> false; Filter.MISSED -> it.missed }
    }
    val events = if (filter == Filter.CALLS || filter == Filter.MEETINGS) emptyList() else data.allEvents.filter {
        val d = it.date?.takeUnless { _ -> it.reminder } ?: return@filter false
        d <= today && (filter != Filter.MISSED || it.status == "missed" || (it.status.isEmpty() && it.share == null && d < today))
    }
    fun date(x: Item) = if (x is Interaction) x.date!! else (x as Event).date!!
    return (talks + events).sortedByDescending { date(it) }.groupBy { YearMonth.from(date(it)) }.toList()
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen() {
    val data = LocalData.current
    val nav = LocalNav.current
    val today = LocalRules.current.today
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    val months = remember(data, filter, today) { history(data, filter, today) }
    val format = remember { DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()) }
    ListScreen(stringResource(R.string.hi_title), onBack = { nav.back() }) {
        item { Choices(Filter.entries, filter, { stringResource(it.label) }, { filter = it }) }
        if (months.isEmpty()) item { EmptyState(Icons.Rounded.History, stringResource(R.string.hi_empty), stringResource(R.string.hi_empty_text)) }
        for ((month, list) in months) {
            stickyHeader(key = month.toString()) {
                Text(month.format(format), Modifier.padding(top = 10.dp, bottom = 4.dp).clip(Slant(10.dp)).background(Water.Paper).padding(horizontal = 22.dp, vertical = 4.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleSmall, color = Water.Ink)
            }
            items(list, key = { it.id }) { x -> if (x is Interaction) TalkRow(x) else PastEventRow(x as Event) }
        }
    }
}

@Composable
private fun RowIcon(icon: androidx.compose.ui.graphics.vector.ImageVector) = Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) }

@Composable
private fun TalkRow(x: Interaction) {
    val data = LocalData.current
    val nav = LocalNav.current
    val kind = typeName(x.type).let { if (x.missed) stringResource(R.string.hi_missed_kind, it.lowercase()) else it }
    val detail = listOf(kind + ", " + shortDate(x.date!!), x.note).filter { it.isNotEmpty() }.joinToString(" · ")
    val icon = when (x.type) {
        "meeting" -> Icons.Rounded.Groups; "message" -> Icons.Rounded.ChatBubble; "visit" -> Icons.Rounded.Home; "video call" -> Icons.Rounded.Videocam
        else -> if (x.missed) Icons.Rounded.PhoneMissed else Icons.Rounded.Call
    }
    ItemRow(data.names(x.people).ifEmpty { stringResource(R.string.hi_unknown) }, detail = detail, onClick = { nav.log(LogRequest(editId = x.id)) }, leading = { RowIcon(icon) })
}

@Composable
private fun PastEventRow(e: Event) {
    val data = LocalData.current
    val nav = LocalNav.current
    val today = LocalRules.current.today
    val status = when (e.status) {
        "missed" -> stringResource(R.string.cal_status_missed); "skipped" -> stringResource(R.string.cal_status_skipped)
        "" -> if (e.share == null && e.date!! < today) stringResource(R.string.cal_status_open) else ""; else -> ""
    }
    val who = e.share?.let { stringResource(R.string.cal_shared_circle, it.group.name) } ?: data.names(e.people)
    val detail = listOf(stringResource(R.string.hi_event) + ", " + shortDate(e.date!!), status, who).filter { it.isNotEmpty() }.joinToString(" · ")
    ItemRow(e.title, detail = detail, onClick = { nav.open(Route.EditEvent(e.id, ownerId = e.share?.ownerId, circleId = e.share?.group?.id)) }, leading = { RowIcon(Icons.Rounded.Event) })
}
