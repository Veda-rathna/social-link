package io.github.vedarathna.sociallink.ui.people

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.data.Contact
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.rules.Likeness
import io.github.vedarathna.sociallink.rules.findTwins
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*

/** People who may have been added twice. Merging keeps everything of both, and can be undone. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DuplicatesScreen() {
    val data = LocalData.current
    val nav = LocalNav.current
    val app = LocalApp.current
    val list = remember(data) { findTwins(data) }
    ListScreen(stringResource(Res.string.twin_title), onBack = { nav.back() }) {
        if (list.isEmpty()) { item { EmptyState(Icons.Rounded.CheckCircle, stringResource(Res.string.twin_none), stringResource(Res.string.twin_none_text)) }; return@ListScreen }
        item { Text(stringResource(Res.string.twin_text), Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        list.forEach { t ->
            item(t.a.id + "|" + t.b.id) {
                TitledPanel(stringResource(when (t.why) { Likeness.PHONE -> Res.string.twin_phone; Likeness.EMAIL -> Res.string.twin_email; Likeness.NAME -> Res.string.twin_name }), Modifier.animateItem()) {
                    for (c in listOf(t.a, t.b)) ItemRow(c.name, detail = twinDetail(c), onClick = { nav.open(Route.Person(c.id)) }, trailing = photoOf(c))
                    FlowRow(CardPadding.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MainButton(stringResource(Res.string.twin_merge), { app.run({ nav.say(it) }) { merge(t.a, t.b) } })
                        TextButton({ app.run({ nav.say(it) }) { tellApart(t.a, t.b) } }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(Res.string.twin_apart)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun twinDetail(c: Contact): String {
    val n = LocalData.current.interactionsWith(c.id).size
    return (c.phones.take(1) + c.emails.take(1) + c.city + pluralStringResource(Res.plurals.more_talk_count, n, n)).filter { it.isNotBlank() }.joinToString(" · ")
}
