package io.github.vedarathna.sociallink.ui.more

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.data.Contact
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.rules.yearReview
import io.github.vedarathna.sociallink.time.formatDate
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.datetime.LocalDate

/** A year of keeping in touch: who the user talked to, who came back, and who drifted away. */
@Composable
fun YearReviewScreen(start: Int) {
    val data = LocalData.current
    val nav = LocalNav.current
    val today = LocalRules.current.today
    val years = remember(data) { (data.interactions.map { it.date!!.year }.filter { it <= today.year } + start).distinct().sortedDescending().take(5) }
    var year by rememberSaveable { mutableStateOf(start) }
    val r = remember(data, year) { yearReview(data, year, today) }
    @Composable fun people(title: org.jetbrains.compose.resources.StringResource, list: List<Contact>, detail: @Composable (Contact) -> String?) {
        if (list.isNotEmpty()) TitledPanel(stringResource(title)) { list.forEach { c -> ItemRow(c.name, detail = detail(c), onClick = { nav.open(Route.Person(c.id)) }, trailing = photoOf(c)) } }
    }
    val title = stringResource(Res.string.year_title)
    val choose: @Composable () -> Unit = { if (years.size > 1) Choices(years, year, { it.toString() }, { year = it }, Modifier.padding(bottom = 8.dp)) }
    val sums: LazyListScope.() -> Unit = {
        item {
            Panel(Modifier.padding(bottom = CardGap)) {
                Text(pluralStringResource(Res.plurals.year_talks, r.talks, r.talks), style = MaterialTheme.typography.headlineMedium)
                Text(pluralStringResource(Res.plurals.year_people, r.people, r.people), style = MaterialTheme.typography.titleMedium)
                val more = listOfNotNull(
                    r.busiest?.let { stringResource(Res.string.year_busiest, formatDate(LocalDate(year, it, 1), "LLLL")) },
                    if (r.added > 0) pluralStringResource(Res.plurals.year_added, r.added, r.added) else null,
                    if (r.gifts > 0) pluralStringResource(Res.plurals.year_gifts, r.gifts, r.gifts) else null,
                    if (r.memories > 0) pluralStringResource(Res.plurals.year_memories, r.memories, r.memories) else null,
                )
                if (more.isNotEmpty()) Text(more.joinToString("\n"), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    val most: LazyListScope.() -> Unit = {
        item { people(Res.string.year_most, r.most.map { it.first }) { c -> r.most.first { it.first.id == c.id }.second.let { pluralStringResource(Res.plurals.year_talks, it, it) } } }
    }
    val others: LazyListScope.() -> Unit = {
        item { people(Res.string.year_back, r.back) { null } }
        item { people(Res.string.year_drifted, r.drifted) { sinceTalk(it) } }
    }
    if (pageColumns > 1 && r.talks > 0) Page(TwoColumns) { Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        ScreenBar(title, onBack = { nav.back() })
        Box(Modifier.fillMaxWidth().wrapContentWidth(pageSide).pageWidth().fillMaxWidth().padding(start = pageStart, end = pageEnd)) { choose() }
        Lists({ sums(); others() }, most)
    } } else ListScreen(title, onBack = { nav.back() }) {
        item { choose() }
        if (r.talks == 0) { item { EmptyState(Icons.Rounded.History, stringResource(Res.string.year_none), stringResource(Res.string.year_none_text)) }; return@ListScreen }
        sums(); most(); others()
    }
}
