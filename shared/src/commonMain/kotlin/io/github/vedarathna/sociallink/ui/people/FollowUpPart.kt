package io.github.vedarathna.sociallink.ui.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.data.FollowUp
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.time.plusDays
import io.github.vedarathna.sociallink.ui.calendar.DayChoice
import io.github.vedarathna.sociallink.ui.kit.*
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

@Serializable
internal data class FollowUpForm(val on: Boolean = false, val promise: String = "", val text: String = "", val date: LocalDate)
private val keepForm = formSaver(FollowUpForm.serializer())

/** What the person wants to do after a talk, while they are still logging it. */
class FollowUpState internal constructor(private val form: MutableState<FollowUpForm>) {
    private var f get() = form.value; set(v) { form.value = v }
    internal val on get() = f.on
    internal val promise get() = f.promise
    internal val text get() = f.text
    internal val date get() = f.date
    internal fun turn(on: Boolean) { f = f.copy(on = on) }
    internal fun promise(p: String) { f = f.copy(promise = p) }
    internal fun write(t: String) { f = f.copy(text = t) }
    internal fun day(d: LocalDate) { f = f.copy(date = d) }

    /** Null when nothing was asked for. Without a text it says whom to follow up with. */
    fun result(names: List<String>): FollowUp? =
        if (!f.on) null else FollowUp(f.text.trim().ifEmpty { text(Res.string.next_default, names.joinToString(", ")) }, f.date, f.promise)
}

@Composable
fun rememberFollowUp(today: LocalDate, next: LocalDate? = null): FollowUpState {
    val form = rememberSaveable(stateSaver = keepForm) { mutableStateOf(FollowUpForm(on = next != null, date = next ?: today.plusDays(1))) }
    return remember(form) { FollowUpState(form) }
}

@Composable
fun FollowUpPart(s: FollowUpState) = Column {
    SwitchRow(stringResource(Res.string.next_title), s.on, s::turn)
    Reveal(s.on) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Choices(listOf("", "me", "them"), s.promise, { promiseName(it) }, s::promise)
            TextBox(s.text, s::write, stringResource(Res.string.next_what))
            DayChoice(s.date, s::day)
        }
    }
}

/** "I promised", "They promised", or just a reminder. */
@Composable
private fun promiseName(p: String) = stringResource(when (p) { "me" -> Res.string.next_me; "them" -> Res.string.next_them; else -> Res.string.next_plain })
