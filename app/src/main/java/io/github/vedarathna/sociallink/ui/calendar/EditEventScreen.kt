package io.github.vedarathna.sociallink.ui.calendar

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*

/** The values of the form, in the order of [KEYS]. People are joined with commas so the list can be saved and compared. */
private val KEYS = listOf("title", "date", "time", "people", "place", "group", "remind", "repeat", "notes")

@Composable
fun EditEventScreen(route: Route.EditEvent) {
    val data = LocalData.current
    val existing: Event? = route.id?.let { data.event(it) }
    if (route.id != null && existing == null) { LeaveScreen(route); return }
    if (existing != null && existing.reminder) return EditReminderScreen(existing)
    val today = LocalRules.current.today
    val start = rememberSaveable {
        ArrayList(if (existing != null) listOf(existing.title, existing.date?.toString() ?: today.toString(), existing.time, existing.people.joinToString(","), existing.place, existing.group,
            existing.json.str("remind"), existing.repeat, existing.notes)
        else listOf("", parseDate(route.date)?.toString() ?: today.toString(), "", route.people.joinToString(","), "",
            route.circleId ?: "", "", "none", ""))
    }
    var values by rememberSaveable { mutableStateOf(ArrayList(start)) }
    fun get(k: String) = values[KEYS.indexOf(k)]
    fun set(k: String, v: String) { values = ArrayList(values).also { it[KEYS.indexOf(k)] = v } }
    fun value(k: String, v: String): Any = if (k == "people") v.split(',').filter { it.isNotEmpty() } else v

    var more by rememberSaveable { mutableStateOf(existing != null && listOf(existing.place, existing.group, existing.json.str("remind"), existing.notes).any { it.isNotEmpty() }) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val nav = LocalNav.current
    val app = LocalApp.current
    val needed = stringResource(R.string.ev_title_needed)
    val close = closeForm(values != start)

    fun record(keys: List<String>): kotlinx.serialization.json.JsonObject {
        if (existing == null) return newItem("event", "e", *keys.map { it to value(it, get(it).trim()) }.toTypedArray())
        // Only what was changed here, so a change that arrived meanwhile is kept.
        val changed = keys.filter { get(it) != start[KEYS.indexOf(it)] }.map { it to value(it, get(it).trim()) }.toMutableList<Pair<String, Any?>>()
        if (get("date") != start[1]) changed += "status" to null
        return existing.with(*changed.toTypedArray())
    }
    fun save() {
        if (get("title").isBlank()) { tried = true; nav.say(needed); return }
        val json = record(KEYS)
        app.run({ nav.say(it) }) { saveEvent(json, existing == null) }
        nav.back()
    }
    fun delete(e: Event) { app.run({ nav.say(it) }) { delete(e, e.title) }; nav.back() }

    FormScreen(stringResource(if (existing == null) R.string.ev_new else R.string.ev_edit), close, ::save) {
        if (existing != null && existing.status.isEmpty() && existing.date != null && existing.date < today) HappenedPanel(existing)
        TextBox(get("title"), { set("title", it) }, stringResource(R.string.ev_title), error = if (tried && get("title").isBlank()) stringResource(R.string.ev_title_needed) else null)
        DateBox(parseDate(get("date")), { d -> if (d != null) set("date", d.toString()) }, stringResource(R.string.ev_date), canClear = false)
        TimeBox(get("time"), { set("time", it) }, stringResource(R.string.ev_time))
        PeopleBox(get("people").split(',').filter { it.isNotEmpty() }, { set("people", it.joinToString(",")) }, stringResource(R.string.ev_people))
        MoreDetails(more, { more = true }) {
            TextBox(get("place"), { set("place", it) }, stringResource(R.string.ev_place))
            if (data.circles.isNotEmpty()) Field(stringResource(R.string.ev_circle)) {
                val none = stringResource(R.string.ev_none)
                Choices(listOf("") + data.circles.map { it.id }, get("group"), { data.circle(it)?.name ?: none }, { set("group", it) })
            }
            Field(stringResource(R.string.ev_remind)) {
                Choices((listOf("", "0", "1", "3", "7") + start[6]).distinct(), get("remind"), { remindLabel(it) }, { set("remind", it) })
            }
            if (existing == null) Field(stringResource(R.string.ev_repeats)) {
                Choices(listOf("none", "weekly", "monthly", "yearly"), get("repeat"), { repeatLabel(it) }, { set("repeat", it) })
                if (get("repeat") != "none") Text(stringResource(if (get("repeat") == "yearly") R.string.ev_saves_3 else R.string.ev_saves_12), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextBox(get("notes"), { set("notes", it) }, stringResource(R.string.ev_notes), lines = 3, maxLength = 2000)
        }
        if (existing != null) SoftButton(stringResource(R.string.ev_delete), { delete(existing) }, Modifier.align(Alignment.CenterHorizontally), danger = true)
    }
}

@Composable
private fun Field(label: String, content: @Composable ColumnScope.() -> Unit) = Column {
    Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
    Spacer(Modifier.height(4.dp))
    content()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HappenedPanel(e: Event) {
    val app = LocalApp.current
    val nav = LocalNav.current
    Panel {
        Text(stringResource(R.string.cal_did_it_happen), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(stringResource(R.string.cal_happened), { app.run({ nav.say(it) }) { eventHappened(e) } })
            TextButton({ app.run({ nav.say(it) }) { eventDismiss(e) } }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.cal_dismiss)) }
        }
    }
}

@Composable
private fun remindLabel(v: String): String = when (v) {
    "" -> stringResource(R.string.ev_remind_default); "0" -> stringResource(R.string.ev_remind_day); "7" -> stringResource(R.string.ev_remind_week)
    else -> v.toDoubleOrNull()?.toInt()?.let { pluralStringResource(R.plurals.ev_remind_days, it, it) } ?: v
}

@Composable
private fun repeatLabel(v: String): String = stringResource(when (v) {
    "weekly" -> R.string.ev_repeat_weekly; "monthly" -> R.string.ev_repeat_monthly; "yearly" -> R.string.ev_repeat_yearly; else -> R.string.ev_repeat_none
})
