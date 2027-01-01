package io.github.vedarathna.sociallink.ui.people

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.rules.*
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.more.Buttons
import io.github.vedarathna.sociallink.ui.more.buttonWidth
import io.github.vedarathna.sociallink.ui.nav.*

/** Tasks and money with this person, from Lifora. Nothing at all while the apps are not connected. */
@Composable
internal fun LiforaCard(c: Contact) {
    val app = LocalApp.current
    val together = app.together ?: return
    val nav = LocalNav.current
    val data = LocalData.current
    val today = LocalRules.current.today
    val on = data.together?.on == true
    val received by together.file.collectAsState()
    // In the test version the sample people show how it looks before anything is connected.
    val example = !on && together.tie.test && c.id.startsWith(SAMPLE)
    val file = if (example) remember(today) { sampleLifora(today) } else received?.takeIf { on && it.state == TieState.ON }
    val view = remember(file, data) { file?.let { LiforaView(it, data) } } ?: return
    val owed = view.owed(c.id)
    val tasks = view.tasks(c.id)
    val exampleText = stringResource(Res.string.tie_example_tap)
    val missing = stringResource(Res.string.tie_missing)
    fun lifora(rest: String) { if (example) nav.say(exampleText) else if (!together.openLifora(rest)) nav.say(missing) }

    TitledPanel(stringResource(if (example) Res.string.tie_card_example else Res.string.tie_card)) {
        owed.forEach { m ->
            val amount = money(m.balance, m.currency)
            val due = m.due?.takeIf { !isZero(m.balance) }
            ItemRow(
                when { isZero(m.balance) -> stringResource(Res.string.tie_settled); m.balance.startsWith("-") -> stringResource(Res.string.tie_you_owe, amount); else -> stringResource(Res.string.tie_owes_you, amount) },
                detail = due?.let { stringResource(Res.string.tie_due, relativeDay(it).lowercase()) },
                detailColor = if (due != null && due < today) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                leading = { IconTile(Icons.Rounded.Payments) },
            )
            m.last.sortedByDescending { it.date }.take(3).forEach { e ->
                val line = stringResource(when (e.kind) { "lent" -> Res.string.tie_lent; "repaid" -> Res.string.tie_repaid; "borrowed" -> Res.string.tie_borrowed; else -> Res.string.tie_paid }, money(e.amount, m.currency))
                Text(listOf(line, e.note, shortDate(e.date)).filter { it.isNotEmpty() }.joinToString(" · "), CardPadding.padding(start = 52.dp, bottom = 6.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (owed.isNotEmpty() && tasks.isNotEmpty()) rowDivider(CardPadding.padding(top = 4.dp))
        tasks.forEach { t ->
            key(t.id) {
                val done = view.ticked(t)
                val mark = stringResource(Res.string.tie_tick, t.title)
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(done, { v -> if (example) nav.say(exampleText) else if (!t.tick) lifora("") else app.run({ nav.say(it) }) { together.tick(t, v) } }, Modifier.semantics { contentDescription = mark })
                    Column(Modifier.weight(1f).padding(start = 4.dp, top = 8.dp, bottom = 8.dp)) {
                        Text(t.title, style = MaterialTheme.typography.bodyLarge, textDecoration = if (done) TextDecoration.LineThrough else null)
                        val detail = if (view.waits(t)) stringResource(Res.string.tie_waiting) else t.date?.let { d -> relativeDay(d) + if (t.time.isEmpty()) "" else " · " + clockTime(t.time) }
                        if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium, color = if (!view.waits(t) && t.date != null && t.date < today) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Column(CardPadding.padding(top = 8.dp, bottom = 8.dp)) { Buttons {
            owed.firstOrNull()?.let { m -> SoftButton(stringResource(Res.string.tie_update), { lifora("?tab=money&focus=" + urlPart(m.id)) }, Modifier.buttonWidth(), icon = Icons.Rounded.Payments) }
            SoftButton(stringResource(Res.string.tie_add_task), { lifora("?action=task&person=" + urlPart(c.id)) }, Modifier.buttonWidth(), icon = Icons.Rounded.Add)
        } }
    }
}
