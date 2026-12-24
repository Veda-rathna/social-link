package io.github.vedarathna.sociallink.ui.people

import io.github.vedarathna.sociallink.time.*
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.ui.calendar.DayChoice
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.datetime.LocalDate

/** A quick note about one person, kept on their profile. It can also become a reminder. [person] "" = not chosen yet. */
@Composable
fun NoteSheet(person: String, onClose: () -> Unit) {
    val data = LocalData.current
    val app = LocalApp.current
    val nav = LocalNav.current
    val today = LocalRules.current.today
    var who by rememberSaveable { mutableStateOf(person) }
    var text by rememberSaveable { mutableStateOf(nav.noteText) }
    var remind by rememberSaveable { mutableStateOf(false) }
    var date by rememberSaveable { mutableStateOf<LocalDate>(today.plusDays(1)) }
    var time by rememberSaveable { mutableStateOf("") }
    val contact = data.contact(who)

    Sheet(onClose) {
        SheetTitle(stringResource(Res.string.note_title))
        PeopleBox(listOf(who).filter { it.isNotEmpty() }, { who = it.firstOrNull() ?: "" }, stringResource(Res.string.note_about), single = true)
        TextBox(text, { text = it }, stringResource(Res.string.note_text), lines = 3, maxLength = 2000)
        SwitchRow(stringResource(Res.string.note_remind), remind, { remind = it })
        Reveal(remind) {
            DayChoice(date) { date = it }
            TimeBox(time, { time = it }, stringResource(Res.string.rem_time))
            if (time.isNotEmpty()) ExactTimeHint()
        }
        MainButton(stringResource(Res.string.save), {
            contact?.let { c -> app.run({ nav.say(it) }) { addNote(c, text.trim(), date.takeIf { remind }, time) } }
            onClose()
        }, Modifier.fillMaxWidth(), enabled = contact != null && text.isNotBlank())
    }
}
