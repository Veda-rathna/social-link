package io.github.vedarathna.sociallink.ui.today

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.rules.TodayItem
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*

private val filters = listOf("all" to R.string.filter_all, "dates" to R.string.filter_dates, "missed" to R.string.filter_missed, "call" to R.string.filter_call, "up" to R.string.filter_up)

/** Everything waiting. [filter] is one of "all", "dates", "missed", "call", "up". */
@Composable
fun DueScreen(filter: String) {
    val rules = LocalRules.current
    val nav = LocalNav.current
    var chosen by rememberSaveable { mutableStateOf(filter) }
    val groups: List<Pair<Int, List<TodayItem>>> = remember(rules, chosen) {
        val dates = R.string.filter_dates to { rules.dueDates() + rules.dueReminders() + rules.dueEvents() }
        val missed = R.string.filter_missed to { rules.missed() }
        val call = R.string.filter_call to { rules.toCatchUp() }
        when (chosen) {
            "dates" -> listOf(dates); "missed" -> listOf(missed); "call" -> listOf(call)
            "up" -> listOf(R.string.filter_up to { rules.comingUp(60) })
            else -> listOf(dates, missed, call)
        }.map { it.first to it.second() }.filter { it.second.isNotEmpty() }
    }
    ListScreen(stringResource(R.string.due_title), onBack = { nav.back() }) {
        item(key = "filters") { Choices(filters.map { it.first }, chosen, { k -> stringResource(filters.first { it.first == k }.second) }, { chosen = it }, Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) }
        if (groups.isEmpty()) item(key = "empty") { EmptyState(Icons.Rounded.CheckCircle, stringResource(R.string.due_empty_title), stringResource(R.string.due_empty_text)) }
        groups.forEach { (title, list) ->
            cardItems("due$chosen$title", list, { it.key }, title = { CardTitle(stringResource(title), list.size.toString()) }, divider = title != R.string.filter_call) { TodayRow(it, buttons = chosen != "up") }
        }
    }
}
