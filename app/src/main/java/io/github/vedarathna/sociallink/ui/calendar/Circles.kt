package io.github.vedarathna.sociallink.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Workspaces
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.launch

@Composable
fun CirclesScreen() {
    val data = LocalData.current
    val nav = LocalNav.current
    ListScreen(stringResource(R.string.ci_title), onBack = { nav.back() }) {
        if (data.circles.isEmpty() && data.sharedIn.isEmpty()) item {
            EmptyState(Icons.Rounded.Workspaces, stringResource(R.string.ci_empty), stringResource(R.string.ci_empty_text), action = stringResource(R.string.ci_new), onAction = { nav.open(Route.EditCircle()) })
        } else item { MainButton(stringResource(R.string.ci_new), { nav.open(Route.EditCircle()) }, Modifier.fillMaxWidth().padding(bottom = CardGap)) }
        cardItems("own", data.circles, { it.id }) { g ->
            val people = g.members.count { data.contact(it) != null }
            val shared = data.sharedOut.count { it.groupId == g.id }
            var detail = pluralStringResource(R.plurals.ci_people, people, people)
            if (shared > 0) detail += ", " + pluralStringResource(R.plurals.ci_shared_with, shared, shared)
            ItemRow(g.name, detail = detail, onClick = { nav.open(Route.CircleDetail(g.id)) }, leading = { ColorDot(g.color) })
        }
        if (data.sharedIn.isNotEmpty()) {
            cardItems("in", data.sharedIn, { it.ownerId + "/" + it.group.id }, title = { CardTitle(stringResource(R.string.ci_shared_with_you)) }) { s ->
                ItemRow(s.group.name, detail = stringResource(R.string.ci_shared_by, s.ownerName), onClick = { nav.open(Route.SharedCircleDetail(s.ownerId, s.group.id)) }, leading = { ColorDot(s.group.color) })
            }
        }
    }
}

@Composable
fun CircleScreen(id: String) {
    val data = LocalData.current
    val nav = LocalNav.current
    val app = LocalApp.current
    val today = LocalRules.current.today
    val g = data.circle(id)
    if (g == null) { LeaveScreen(Route.CircleDetail(id)); return }
    var sharing by rememberSaveable { mutableStateOf(false) }
    var allMembers by rememberSaveable { mutableStateOf(false) }
    var allEvents by rememberSaveable { mutableStateOf(false) }
    val members = remember(data, g) { g.members.mapNotNull { data.contact(it) }.sortedBy { it.name.lowercase() } }
    val events = remember(data, id, today) { data.events.filter { it.group == id && it.date != null && it.date >= today } }
    val seeAll = stringResource(R.string.see_all)
    ListScreen(g.name, onBack = { nav.back() }, actions = {
        Overflow(
            stringResource(R.string.edit) to { nav.open(Route.EditCircle(id)) },
            stringResource(R.string.ci_sharing) to { sharing = true },
            stringResource(R.string.delete) to { app.run({ nav.say(it) }) { delete(g, g.name) }; nav.back() },
        )
    }) {
        if (g.desc.isNotEmpty()) item { Text(g.desc, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item { MainButton(stringResource(R.string.cal_add_event), { nav.open(Route.EditEvent(people = g.members, circleId = id)) }, Modifier.fillMaxWidth().padding(top = 4.dp, bottom = CardGap)) }
        if (events.isNotEmpty()) {
            cardItems("events", if (allEvents) events else events.take(3), { it.id }, title = { CardTitle(stringResource(R.string.ci_events), action = if (events.size > 3 && !allEvents) seeAll else null, onAction = { allEvents = true }) }) { EventRow(it, showDate = true) }
        }
        cardItems("members", if (allMembers) members else members.take(8), { it.id }, title = { CardTitle(stringResource(R.string.ci_members), action = if (members.size > 8 && !allMembers) seeAll else null, onAction = { allMembers = true }) },
            end = if (members.isNotEmpty()) null else { { Text(stringResource(R.string.ci_no_members), CardPadding.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) } }) { c ->
            val last = data.lastTalked(c.id)
            ItemRow(c.name, detail = if (last == null) stringResource(R.string.ci_no_talk) else stringResource(R.string.ci_last_talk, relativeDay(last).lowercase()),
                onClick = { nav.open(Route.Person(c.id)) }, trailing = photoOf(c))
        }
    }
    if (sharing) SharingSheet(g) { sharing = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SharingSheet(g: Circle, onDismiss: () -> Unit) {
    val data = LocalData.current
    val app = LocalApp.current
    var email by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val offline = stringResource(R.string.ci_share_offline)
    val needed = stringResource(R.string.ci_email_needed)
    fun send(after: () -> Unit = {}, call: suspend () -> Unit) {
        busy = true; error = null
        app.scope.launch {
            try { app.repo.syncNow(); call(); app.repo.syncNow(); after() }
            catch (e: ApiError) { error = if (e.status == 0) offline else e.message }
            finally { busy = false }
        }
    }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.ci_share_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.ci_share_explain), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            data.sharedOut.filter { it.groupId == g.id }.forEach { s ->
                ItemRow(s.name.ifEmpty { s.email }, detail = s.email, trailing = {
                    TextButton({ send { app.repo.api.unshare(g.id, s.userId) } }, Modifier.heightIn(min = 48.dp), enabled = !busy) { Text(stringResource(R.string.ci_stop)) }
                })
            }
            TextBox(email, { email = it; error = null }, stringResource(R.string.ci_their_email), keyboard = KeyboardType.Email, error = error)
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            MainButton(stringResource(R.string.ci_share), {
                if (email.isBlank()) error = needed else { val to = email.trim(); send({ email = "" }) { app.repo.api.share(g.id, to) } }
            }, Modifier.fillMaxWidth(), enabled = !busy)
        }
    }
}

@Composable
fun SharedCircleScreen(ownerId: String, id: String) {
    val data = LocalData.current
    val nav = LocalNav.current
    val app = LocalApp.current
    val today = LocalRules.current.today
    val route = Route.SharedCircleDetail(ownerId, id)
    val s = data.sharedIn.find { it.ownerId == ownerId && it.group.id == id }
    if (s == null) { LeaveScreen(route); return }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var allPeople by rememberSaveable { mutableStateOf(false) }
    var allEvents by rememberSaveable { mutableStateOf(false) }
    // Coming events first, then past ones with the newest first.
    val events = remember(s, today) { s.events.filter { it.date != null }.sortedBy { it.date }.let { all -> all.filter { it.date!! >= today } + all.filter { it.date!! < today }.reversed() } }
    val people = remember(s) { s.contacts.sortedBy { it.name.lowercase() } }
    val seeAll = stringResource(R.string.see_all)
    val offline = stringResource(R.string.ci_leave_offline)
    val leave = stringResource(R.string.ci_leave)
    val left = stringResource(R.string.ci_left, s.group.name)
    ListScreen(s.group.name, subtitle = stringResource(R.string.ci_shared_by, s.ownerName), onBack = { nav.back() }, actions = { Overflow(leave to { leaving = true }) }) {
        item { MainButton(stringResource(R.string.cal_add_event), { nav.open(Route.EditEvent(ownerId = ownerId, circleId = id)) }, Modifier.fillMaxWidth().padding(bottom = CardGap)) }
        if (events.isNotEmpty()) {
            cardItems("events", if (allEvents) events else events.take(5), { it.id }, title = { CardTitle(stringResource(R.string.ci_all_events), action = if (events.size > 5 && !allEvents) seeAll else null, onAction = { allEvents = true }) }) { EventRow(it, showDate = true, inShared = true) }
        }
        if (people.isNotEmpty()) {
            cardItems("people", if (allPeople) people else people.take(8), { it.id }, title = { CardTitle(stringResource(R.string.ci_members), action = if (people.size > 8 && !allPeople) seeAll else null, onAction = { allPeople = true }) }) { c ->
                ItemRow(c.name, detail = c.birthday?.let { stringResource(R.string.cal_birthday) + ", " + longDate(it) }, trailing = photoOf(c))
            }
        }
    }
    if (leaving) ConfirmDialog(stringResource(R.string.ci_leave_title), stringResource(R.string.ci_leave_text, s.ownerName), stringResource(R.string.ci_leave_yes), {
        leaving = false
        app.scope.launch {
            try { app.repo.api.leaveShared(ownerId, id); app.repo.syncNow(); if (nav.top == route) nav.back(); nav.say(left) }
            catch (e: ApiError) { nav.say(if (e.status == 0) offline else e.message ?: offline) }
        }
    }, { leaving = false })
}

private val swatches = listOf(
    "#E5173F" to R.string.ci_color_red, "#FF9D4D" to R.string.ci_color_orange, "#F5C842" to R.string.ci_color_yellow, "#33D69F" to R.string.ci_color_green,
    "#3FD8FF" to R.string.ci_color_cyan, "#5B8CFF" to R.string.ci_color_blue, "#8C5CFF" to R.string.ci_color_purple, "#FF6FB5" to R.string.ci_color_pink,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditCircleScreen(id: String?) {
    val data = LocalData.current
    val nav = LocalNav.current
    val app = LocalApp.current
    val g = id?.let { data.circle(it) }
    if (id != null && g == null) { LeaveScreen(Route.EditCircle(id)); return }
    val start = rememberSaveable { arrayListOf(g?.name ?: "", g?.desc ?: "", g?.color?.ifEmpty { null } ?: swatches[4].first, g?.members.orEmpty().joinToString(",")) }
    var name by rememberSaveable { mutableStateOf(start[0]) }
    var desc by rememberSaveable { mutableStateOf(start[1]) }
    var color by rememberSaveable { mutableStateOf(start[2]) }
    var members by rememberSaveable { mutableStateOf(start[3]) }
    var more by rememberSaveable { mutableStateOf(start[1].isNotEmpty()) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val needed = stringResource(R.string.ci_name_needed)
    val close = closeForm(listOf(name, desc, color, members) != start)
    FormScreen(stringResource(if (id == null) R.string.ci_new else R.string.ci_edit), close, {
        if (name.isBlank()) { tried = true; nav.say(needed) } else {
            val list = members.split(',').filter { it.isNotEmpty() }
            val fields = arrayOf("name" to name.trim(), "desc" to desc.trim(), "color" to color, "members" to list)
            val json = g?.with(*fields) ?: newItem("group", "g", *fields)
            app.run({ nav.say(it) }) { save(json, name = name.trim()) }
            nav.back()
        }
    }) {
        TextBox(name, { name = it }, stringResource(R.string.ci_name), error = if (tried && name.isBlank()) stringResource(R.string.ci_name_needed) else null)
        Text(stringResource(R.string.ci_colour), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val all = if (swatches.any { it.first.equals(start[2], true) }) swatches else swatches + (start[2] to R.string.ci_color_current)
            for ((hex, label) in all) {
                val on = hex.equals(color, true)
                val fill = circleColor(hex, MaterialTheme.colorScheme.primary)
                val said = stringResource(label)
                Box(Modifier.size(48.dp).clip(CircleShape).background(fill).selectable(on, role = Role.RadioButton) { color = hex }.semantics { contentDescription = said }, contentAlignment = Alignment.Center) {
                    if (on) Icon(Icons.Rounded.Check, null, tint = if (fill.luminance() > 0.4f) Color.Black else Color.White)
                }
            }
        }
        PeopleBox(members.split(',').filter { it.isNotEmpty() }, { members = it.joinToString(",") }, stringResource(R.string.ci_members))
        MoreDetails(more, { more = true }) { TextBox(desc, { desc = it }, stringResource(R.string.ci_desc), lines = 2, maxLength = 500) }
    }
}
