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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.time.*
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import org.jetbrains.compose.resources.StringResource

private enum class Filter(val label: StringResource) { ALL(Res.string.hi_all), CALLS(Res.string.hi_calls), MEETINGS(Res.string.hi_meetings), EVENTS(Res.string.hi_events), MISSED(Res.string.hi_missed) }

private fun history(data: Snapshot, filter: Filter, today: LocalDate): List<Pair<YearMonth, List<Item>>> {
    val talks = data.interactions.filter {
        when (filter) { Filter.ALL -> true; Filter.CALLS -> it.type == "call" || it.type == "video call"; Filter.MEETINGS -> it.type == "meeting" || it.type == "visit"; Filter.EVENTS -> false; Filter.MISSED -> it.missed }
    }
    val events = if (filter == Filter.CALLS || filter == Filter.MEETINGS) emptyList() else data.events.filter {
        val d = it.date?.takeUnless { _ -> it.reminder } ?: return@filter false
        d <= today && (filter != Filter.MISSED || it.status == "missed" || (it.status.isEmpty() && d < today))
    }
    fun date(x: Item) = if (x is Interaction) x.date!! else (x as Event).date!!
    fun time(x: Item) = if (x is Interaction) x.time else (x as Event).time
    return (talks + events).sortedWith(compareByDescending<Item> { date(it) }.thenByDescending { time(it) }).groupBy { date(it).inMonth }.toList()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen() {
    val data = LocalData.current
    val nav = LocalNav.current
    val today = LocalRules.current.today
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    val months = remember(data, filter, today) { history(data, filter, today) }
    val columns = pageColumns.coerceAtMost(2)
    Page(if (columns > 1) TwoColumns else OneColumn) { ListScreen(stringResource(Res.string.hi_title), onBack = { nav.back() }) {
        item { Choices(Filter.entries, filter, { stringResource(it.label) }, { filter = it }, Modifier.padding(horizontal = if (roomy) 0.dp else 4.dp).padding(bottom = 8.dp)) }
        if (months.isEmpty()) item { EmptyState(Icons.Rounded.History, stringResource(Res.string.hi_empty), stringResource(Res.string.hi_empty_text)) }
        for ((month, list) in months) {
            cardItems("m:$month", list, { it.id }, title = { CardTitle(remember(month) { formatDate(month.firstDay, "MMMM yyyy") }) }, columns = columns) { x -> if (x is Interaction) TalkRow(x) else PastEventRow(x as Event) }
        }
    } }
}

@Composable
private fun TalkRow(x: Interaction) {
    val data = LocalData.current
    val nav = LocalNav.current
    val kind = typeName(x.type).let { if (x.missed) stringResource(Res.string.hi_missed_kind, it.lowercase()) else it }
    val detail = listOf(kind + ", " + dayAndTime(x.date!!, x.time), x.note).filter { it.isNotEmpty() }.joinToString(" · ")
    ItemRow(data.names(x.people).ifEmpty { stringResource(Res.string.hi_unknown) }, detail = detail, onClick = { nav.log(LogRequest(editId = x.id)) }, leading = { IconTile(talkIcon(x.type, x.missed)) })
}

@Composable
private fun PastEventRow(e: Event) {
    val data = LocalData.current
    val nav = LocalNav.current
    val today = LocalRules.current.today
    val status = when (e.status) {
        "missed" -> stringResource(Res.string.cal_status_missed); "skipped" -> stringResource(Res.string.cal_status_skipped)
        "" -> if (e.date!! < today) stringResource(Res.string.cal_status_open) else ""; else -> ""
    }
    val who = data.names(e.people)
    val detail = listOf(stringResource(Res.string.hi_event) + ", " + dayAndTime(e.date!!, e.time), status, who).filter { it.isNotEmpty() }.joinToString(" · ")
    ItemRow(e.title, detail = detail, onClick = { nav.open(Route.EditEvent(e.id)) }, leading = { IconTile(Icons.Rounded.Event) })
}
