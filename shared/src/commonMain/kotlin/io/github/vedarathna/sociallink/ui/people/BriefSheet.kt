package io.github.vedarathna.sociallink.ui.people

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.data.Event
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.rules.Brief
import io.github.vedarathna.sociallink.rules.Family
import io.github.vedarathna.sociallink.rules.briefOf
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import io.github.vedarathna.sociallink.ui.today.promiseText

/** What is good to know before a call or a meeting, on one card for each person. */
@Composable
fun BriefSheet(ids: List<String>, onClose: () -> Unit) {
    val data = LocalData.current
    val rules = LocalRules.current
    val app = LocalApp.current
    val nav = LocalNav.current
    val people = ids.mapNotNull { data.contact(it) }
    if (people.isEmpty()) { LaunchedEffect(Unit) { onClose() }; return }
    val briefs = remember(data, ids) { Family.of(data).let { f -> people.map { briefOf(data, rules, f, it) } } }
    Sheet(onClose) {
        SheetTitle(if (people.size == 1) people[0].name else stringResource(Res.string.brief_title))
        briefs.forEachIndexed { i, b ->
            if (i > 0) rowDivider()
            if (people.size > 1) Text(b.person.name, style = MaterialTheme.typography.titleLarge)
            BriefLines(b)
        }
        val one = people.singleOrNull()
        if (one != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (one.phone.isNotBlank()) MainButton(stringResource(Res.string.call), { onClose(); nav.call(app, one) }, Modifier.weight(1f))
            SoftButton(stringResource(Res.string.open_profile), { onClose(); nav.open(Route.Person(one.id)) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun BriefLines(b: Brief) {
    if (b.isEmpty) { Text(stringResource(Res.string.brief_empty), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant); return }
    Part(Res.string.brief_talks, b.talks.map { x -> listOf(relativeDay(x.date!!), typeName(x.type).lowercase(), x.note).filter { it.isNotBlank() }.joinToString(" · ") })
    Part(Res.string.brief_open, b.open.map { openLine(it) })
    Part(Res.string.person_coming, b.dates.map { it.date.label + " · " + relativeDay(it.on) })
    Part(Res.string.brief_family, listOfNotNull(
        b.partners.takeIf { it.isNotEmpty() }?.let { stringResource(Res.string.brief_partner, it.joinToString(", ")) },
        b.children.takeIf { it.isNotEmpty() }?.let { stringResource(Res.string.brief_children, it.joinToString(", ")) },
    ))
    Part(Res.string.field_notes, b.notes)
    Part(Res.string.field_likes, listOf(b.person.likes).filter { it.isNotBlank() })
    Part(Res.string.person_gifts, listOf(b.gifts.joinToString(", ")).filter { it.isNotEmpty() })
}

@Composable
private fun openLine(e: Event) = listOf(e.title, promiseText(e), relativeDay(e.date!!)).filter { it.isNotEmpty() }.joinToString(" · ")

@Composable
private fun Part(title: org.jetbrains.compose.resources.StringResource, lines: List<String>) {
    if (lines.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
        lines.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
    }
}
