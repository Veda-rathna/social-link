package io.github.vedarathna.sociallink.ui.calendar

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.rules.seriesId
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
    val needed = stringResource(Res.string.ev_title_needed)
    val close = closeForm(values != start)

    fun record(keys: List<String>): kotlinx.serialization.json.JsonObject {
        if (existing == null) return newItem("event", "e", *keys.map { it to value(it, get(it).trim()) }.toTypedArray())
        // Only what was changed here, so a change that arrived meanwhile is kept.
        val changed = keys.filter { get(it) != start[KEYS.indexOf(it)] }.map { it to value(it, get(it).trim()) }.toMutableList<Pair<String, Any?>>()
        if (get("date") != start[1]) changed += "status" to null
        return existing.with(*changed.toTypedArray())
    }
    // One of several times of an event that goes on.
    val goesOn = existing != null && existing.series.isNotEmpty() && data.series.any { it.id == seriesId(existing.series) && !it.ended }
    var asking by rememberSaveable { mutableStateOf("") }
    fun save() {
        if (get("title").isBlank()) { tried = true; nav.say(needed); return }
        val json = record(KEYS)
        if (goesOn && values != start) { asking = "save"; return }
        app.run({ nav.say(it) }) { saveEvent(json, existing == null) }
        nav.back()
    }
    fun delete(e: Event) { if (goesOn) { asking = "delete"; return }; app.run({ nav.say(it) }) { delete(e, e.title) }; nav.back() }

    FormScreen(stringResource(if (existing == null) Res.string.ev_new else Res.string.ev_edit), close, ::save) {
        if (existing != null && existing.status.isEmpty() && existing.date != null && existing.date < today) HappenedPanel(existing)
        TextBox(get("title"), { set("title", it) }, stringResource(Res.string.ev_title), error = if (tried && get("title").isBlank()) stringResource(Res.string.ev_title_needed) else null)
        DateBox(parseDate(get("date")), { d -> if (d != null) set("date", d.toString()) }, stringResource(Res.string.ev_date), canClear = false)
        TimeBox(get("time"), { set("time", it) }, stringResource(Res.string.ev_time))
        PeopleBox(get("people").split(',').filter { it.isNotEmpty() }, { set("people", it.joinToString(",")) }, stringResource(Res.string.ev_people))
        MoreDetails(more, { more = true }) {
            TextBox(get("place"), { set("place", it) }, stringResource(Res.string.ev_place))
            if (data.circles.isNotEmpty()) Field(stringResource(Res.string.ev_circle)) {
                val none = stringResource(Res.string.ev_none)
                Choices(listOf("") + data.circles.map { it.id }, get("group"), { data.circle(it)?.name ?: none }, { set("group", it) })
            }
            Field(stringResource(Res.string.ev_remind)) {
                Choices((listOf("", "0", "1", "3", "7") + start[6]).distinct(), get("remind"), { remindLabel(it) }, { set("remind", it) })
            }
            if (existing == null) Field(stringResource(Res.string.ev_repeats)) {
                Choices(listOf("none", "weekly", "monthly", "yearly"), get("repeat"), { repeatLabel(it) }, { set("repeat", it) })
                if (get("repeat") != "none") Text(stringResource(Res.string.ev_goes_on), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextBox(get("notes"), { set("notes", it) }, stringResource(Res.string.ev_notes), lines = 3, maxLength = 2000)
        }
        if (existing != null) SoftButton(stringResource(Res.string.ev_delete), { delete(existing) }, Modifier.align(Alignment.CenterHorizontally), danger = true)
    }
    if (asking.isNotEmpty() && existing != null) {
        val saving = asking == "save"
        fun answer(block: suspend Actions.() -> Done) { asking = ""; app.run({ nav.say(it) }, block); nav.back() }
        AlertDialog(
            onDismissRequest = { asking = "" },
            title = { Text(stringResource(if (saving) Res.string.series_save else Res.string.series_delete)) },
            text = { Text(stringResource(Res.string.series_text)) },
            confirmButton = { TextButton({ val json = record(KEYS); answer { if (saving) saveEventAndLater(existing, json) else deleteEventAndLater(existing) } }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(Res.string.series_later)) } },
            dismissButton = { TextButton({ val json = record(KEYS); answer { if (saving) saveEvent(json, false) else delete(existing, existing.title) } }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(Res.string.series_one)) } },
        )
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
        Text(stringResource(Res.string.cal_did_it_happen), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(stringResource(Res.string.cal_happened), { app.run({ nav.say(it) }) { eventHappened(e) } })
            TextButton({ app.run({ nav.say(it) }) { eventDismiss(e) } }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(Res.string.cal_dismiss)) }
        }
    }
}

@Composable
private fun remindLabel(v: String): String = when (v) {
    "" -> stringResource(Res.string.ev_remind_default); "0" -> stringResource(Res.string.ev_remind_day); "7" -> stringResource(Res.string.ev_remind_week)
    else -> v.toDoubleOrNull()?.toInt()?.let { pluralStringResource(Res.plurals.ev_remind_days, it, it) } ?: v
}

@Composable
private fun repeatLabel(v: String): String = stringResource(when (v) {
    "weekly" -> Res.string.ev_repeat_weekly; "monthly" -> Res.string.ev_repeat_monthly; "yearly" -> Res.string.ev_repeat_yearly; else -> Res.string.ev_repeat_none
})
