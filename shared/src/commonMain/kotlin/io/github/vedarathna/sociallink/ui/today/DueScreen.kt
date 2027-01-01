package io.github.vedarathna.sociallink.ui.today

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.Alignment
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.StringResource
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.rules.TodayItem
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*

private val filters = listOf("all" to Res.string.filter_all, "dates" to Res.string.filter_dates, "missed" to Res.string.filter_missed, "call" to Res.string.filter_call, "up" to Res.string.filter_up)

/** Everything waiting. [filter] is one of "all", "dates", "missed", "call", "up". */
@Composable
fun DueScreen(filter: String) {
    val rules = LocalRules.current
    val nav = LocalNav.current
    var chosen by rememberSaveable { mutableStateOf(filter) }
    val groups: List<Pair<StringResource, List<TodayItem>>> = remember(rules, chosen) {
        val dates = Res.string.filter_dates to { rules.dueDates() + rules.dueReminders() + rules.dueEvents() }
        val missed = Res.string.filter_missed to { rules.missed() }
        val call = Res.string.filter_call to { rules.toCatchUp() }
        when (chosen) {
            "dates" -> listOf(dates); "missed" -> listOf(missed); "call" -> listOf(call)
            "up" -> listOf(Res.string.filter_up to { rules.comingUp(60) })
            else -> listOf(dates, missed, call)
        }.map { it.first to it.second() }.filter { it.second.isNotEmpty() }
    }
    val choose: @Composable () -> Unit = { Choices(filters.map { it.first }, chosen, { k -> stringResource(filters.first { it.first == k }.second) }, { chosen = it }, Modifier.padding(horizontal = if (roomy) 0.dp else 4.dp, vertical = 4.dp)) }
    val columns = pageColumns
    // A wide page has the kinds next to each other.
    if (columns > 1 && groups.size > 1) return Page(if (columns >= 3 && groups.size >= 3) ThreeColumns else TwoColumns) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            ScreenBar(stringResource(Res.string.due_title), onBack = { nav.back() })
            Box(Modifier.fillMaxWidth().wrapContentWidth(pageSide).pageWidth().fillMaxWidth().padding(start = pageStart, end = pageEnd)) { choose() }
            val lists = groups.map { (title, list) -> val one: LazyListScope.() -> Unit = { dueCard(title, list, chosen) }; one }
            if (columns >= 3 || lists.size == 2) Lists(*lists.toTypedArray())
            else Lists(lists[0], { lists.drop(1).forEach { it() } })
        }
    }
    Page(if (columns > 1) TwoColumns else OneColumn) { ListScreen(stringResource(Res.string.due_title), onBack = { nav.back() }) {
        item(key = "filters") { choose() }
        if (groups.isEmpty()) item(key = "empty") { EmptyState(Icons.Rounded.CheckCircle, stringResource(Res.string.due_empty_title), stringResource(Res.string.due_empty_text)) }
        groups.forEach { (title, list) -> dueCard(title, list, chosen, columns.coerceAtMost(2)) }
    } }
}

private fun LazyListScope.dueCard(title: StringResource, list: List<TodayItem>, chosen: String, columns: Int = 1) =
    cardItems("due$chosen${title.key}", list, { it.key }, title = { CardTitle(stringResource(title), list.size.toString()) }, divider = title != Res.string.filter_call, columns = columns) { TodayRow(it, buttons = chosen != "up") }
