package io.github.vedarathna.sociallink.ui.calendar

import io.github.vedarathna.sociallink.time.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.data.Event
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

@Serializable
private data class ReminderForm(val text: String, val date: LocalDate, val time: String, val people: List<String>)
private val keepForm = formSaver(ReminderForm.serializer())

/** A new reminder, or [old] to change one. */
@Composable
fun EditReminderScreen(old: Event?, people: List<String> = emptyList()) {
    val nav = LocalNav.current
    val app = LocalApp.current
    val today = LocalRules.current.today
    val start = rememberSaveable(saver = keepForm) {
        if (old == null) ReminderForm("", today.plusDays(1), "", people) else ReminderForm(old.title, old.date ?: today, old.time, old.people)
    }
    var f by rememberSaveable(stateSaver = keepForm) { mutableStateOf(start) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val close = closeForm(f != start)
    val needed = stringResource(Res.string.rem_text_needed)

    fun save() {
        if (f.text.isBlank()) { tried = true; nav.say(needed); return }
        app.run({ nav.say(it) }) { remind(f.text.trim(), f.date, f.time, f.people, old) }
        nav.back()
    }

    FormScreen(stringResource(if (old == null) Res.string.rem_new else Res.string.rem_edit), close, ::save) {
        if (!LocalPhone.current.remindersOn) Text(stringResource(Res.string.rem_off), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
        TextBox(f.text, { f = f.copy(text = it) }, stringResource(Res.string.rem_text), error = if (tried && f.text.isBlank()) stringResource(Res.string.rem_text_needed) else null)
        DayChoice(f.date) { f = f.copy(date = it) }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TimeBox(f.time, { f = f.copy(time = it) }, stringResource(Res.string.rem_time))
            if (f.time.isEmpty()) Text(stringResource(Res.string.rem_no_time), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else ExactTimeHint()
        }
        PeopleBox(f.people, { f = f.copy(people = it) }, stringResource(Res.string.rem_about))
        if (old != null) {
            if (old.status.isEmpty()) SoftButton(stringResource(Res.string.rem_done), { app.run({ nav.say(it) }) { remindDone(old) }; nav.back() }, Modifier.align(Alignment.CenterHorizontally), icon = Icons.Rounded.Check)
            SoftButton(stringResource(Res.string.rem_delete), { app.run({ nav.say(it) }) { delete(old, old.title) }; nav.back() }, Modifier.align(Alignment.CenterHorizontally), danger = true)
        }
    }
}

/** Today, tomorrow, next Monday, or any other day. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayChoice(date: LocalDate, onPick: (LocalDate) -> Unit) {
    val today = LocalRules.current.today
    val monday = today.next(DayOfWeek.MONDAY)
    val quick = listOf(today to Res.string.today_word, today.plusDays(1) to Res.string.tomorrow, monday to Res.string.rem_next_week).distinctBy { it.first }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Choices(quick.map { it.first }, date, { d -> stringResource(quick.first { it.first == d }.second) }, onPick)
        DateBox(date, { d -> if (d != null) onPick(d) }, stringResource(Res.string.rem_date), canClear = false)
    }
}
