package io.github.vedarathna.sociallink.ui.people

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.rules.readSentence
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*

/**
 * One box for what happened. The app finds who, how and when in it, shows that, and opens the usual sheet filled in, where
 * everything can still be changed. The whole sentence stays as the note. [person] is who it is about, or empty.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SentenceSheet(person: String, onClose: () -> Unit) {
    val data = LocalData.current
    val nav = LocalNav.current
    val today = LocalRules.current.today
    var words by rememberSaveable { mutableStateOf("") }
    var picked by rememberSaveable { mutableStateOf(listOf<String>()) }
    val read = remember(words, data, today) { readSentence(words, data, today) }
    val open = read.unclear.filter { u -> u.none { it == person } }
    val people = (listOf(person).filter { it.isNotEmpty() } + read.people + picked.filter { p -> open.any { p in it } }).distinct()

    fun log() {
        if (words.isBlank()) return
        onClose()
        nav.log(LogRequest(people, read.type, read.missed, date = read.date, note = words.trim(), next = read.next))
    }
    fun note() { onClose(); nav.note(people.singleOrNull(), words.trim()) }

    val field = remember { FocusRequester() }
    Sheet(onClose, onSave = ::log, takeKeys = false) {
        SheetTitle(stringResource(Res.string.say_title))
        TextBox(words, { words = it }, stringResource(Res.string.say_text), Modifier.focusRequester(field), lines = 3, maxLength = 2000)
        LaunchedEffect(Unit) { runCatching { field.requestFocus() } }
        if (words.isBlank()) Text(stringResource(Res.string.say_example), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else {
            for (u in open) Column {
                Text(stringResource(Res.string.say_which), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    u.take(8).forEach { id -> PickChip(id in picked, data.contact(id)?.name.orEmpty()) { picked = if (id in picked) picked - id else picked - u.toSet() + id } }
                }
            }
            val found = listOfNotNull(data.names(people).ifEmpty { null }, if (read.missed) stringResource(Res.string.sheet_no_answer) else typeName(read.type), relativeDay(read.date), read.next?.let { stringResource(Res.string.say_next, relativeDay(it)) })
            Text(found.joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
        }
        MainButton(stringResource(Res.string.say_log), ::log, Modifier.fillMaxWidth(), enabled = words.isNotBlank())
        SoftButton(stringResource(Res.string.say_note), ::note, Modifier.fillMaxWidth(), enabled = words.isNotBlank())
    }
}
