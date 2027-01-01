package io.github.vedarathna.sociallink.ui.calendar

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Workspaces
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*

@Composable
fun CirclesScreen() {
    val data = LocalData.current
    val nav = LocalNav.current
    val large = roomy
    val columns = pageColumns.coerceAtMost(2)
    Page(if (columns > 1) TwoColumns else OneColumn) { ListScreen(stringResource(Res.string.ci_title), onBack = { nav.back() }, actions = {
        if (large && data.circles.isNotEmpty()) MainButton(stringResource(Res.string.ci_new), { nav.open(Route.EditCircle()) }, icon = Icons.Rounded.Add)
    }) {
        if (data.circles.isEmpty()) item {
            EmptyState(Icons.Rounded.Workspaces, stringResource(Res.string.ci_empty), stringResource(Res.string.ci_empty_text), action = stringResource(Res.string.ci_new), onAction = { nav.open(Route.EditCircle()) })
        } else if (!large) item { MainButton(stringResource(Res.string.ci_new), { nav.open(Route.EditCircle()) }, Modifier.fillMaxWidth().padding(bottom = CardGap)) }
        cardItems("own", data.circles, { it.id }, columns = columns) { g ->
            val people = g.members.count { data.contact(it) != null }
            ItemRow(g.name, detail = pluralStringResource(Res.plurals.ci_people, people, people), onClick = { nav.open(Route.CircleDetail(g.id)) }, leading = { CircleBadge(g) })
        }
    } }
}

@Composable
fun CircleScreen(id: String) {
    val data = LocalData.current
    val nav = LocalNav.current
    val app = LocalApp.current
    val today = LocalRules.current.today
    val g = data.circle(id)
    if (g == null) { LeaveScreen(Route.CircleDetail(id)); return }
    var allMembers by rememberSaveable { mutableStateOf(false) }
    var allEvents by rememberSaveable { mutableStateOf(false) }
    val members = remember(data, g) { g.members.mapNotNull { data.contact(it) }.sortedBy { it.name.lowercase() } }
    val events = remember(data, id, today) { data.events.filter { it.group == id && it.date != null && it.date >= today } }
    val seeAll = stringResource(Res.string.see_all)
    val large = roomy
    // Events and members next to each other when there are both and the window is wide.
    val two = large && pageRoom >= 840 && events.isNotEmpty()
    val add = { nav.open(Route.EditEvent(people = g.members, circleId = id)) }
    val actions: @Composable RowScope.() -> Unit = {
        if (large) MainButton(stringResource(Res.string.cal_add_event), add, icon = Icons.Rounded.Add)
        Overflow(
            stringResource(Res.string.edit) to { nav.open(Route.EditCircle(id)) },
            stringResource(Res.string.delete) to { app.run({ nav.say(it) }) { delete(g, g.name) }; nav.back() },
        )
    }
    val about: @Composable () -> Unit = {
        Row(Modifier.padding(start = if (large) 0.dp else 8.dp, bottom = if (large) 16.dp else 12.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleBadge(g, 56.dp); Spacer(Modifier.width(16.dp))
            Text(g.desc.ifEmpty { pluralStringResource(Res.plurals.ci_people, members.size, members.size) }, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    val coming: LazyListScope.() -> Unit = {
        if (events.isNotEmpty()) {
            cardItems("events", if (allEvents) events else events.take(3), { it.id }, title = { CardTitle(stringResource(Res.string.ci_events), action = if (events.size > 3 && !allEvents) seeAll else null, onAction = { allEvents = true }) }) { EventRow(it, showDate = true) }
        }
    }
    val who: LazyListScope.() -> Unit = {
        cardItems("members", if (allMembers) members else members.take(8), { it.id }, title = { CardTitle(stringResource(Res.string.ci_members), action = if (members.size > 8 && !allMembers) seeAll else null, onAction = { allMembers = true }) },
            end = if (members.isNotEmpty()) null else { { Text(stringResource(Res.string.ci_no_members), CardPadding.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) } }) { c ->
            val last = data.lastTalked(c.id)
            ItemRow(c.name, detail = if (last == null) stringResource(Res.string.ci_no_talk) else stringResource(Res.string.ci_last_talk, relativeDay(last).lowercase()),
                onClick = { nav.open(Route.Person(c.id)) }, trailing = photoOf(c))
        }
    }
    if (two) Page(TwoColumns) {
        Column(Modifier.fillMaxSize()) {
            ScreenBar(g.name, onBack = { nav.back() }, actions = actions)
            Box(Modifier.fillMaxWidth().wrapContentWidth(pageSide).pageWidth().fillMaxWidth().padding(start = pageStart, end = pageEnd).padding(top = 8.dp)) { about() }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { Lists(coming, who) }
        }
    } else ListScreen(g.name, onBack = { nav.back() }, actions = actions) {
        item { about() }
        if (!large) item { MainButton(stringResource(Res.string.cal_add_event), add, Modifier.fillMaxWidth().padding(top = 4.dp, bottom = CardGap)) }
        coming()
        who()
    }
}

@Composable
fun EditCircleScreen(id: String?) {
    val data = LocalData.current
    val nav = LocalNav.current
    val app = LocalApp.current
    val g = id?.let { data.circle(it) }
    if (id != null && g == null) { LeaveScreen(Route.EditCircle(id)); return }
    val start = rememberSaveable { arrayListOf(g?.name ?: "", g?.desc ?: "", g?.color?.ifEmpty { null } ?: swatches[4].first, g?.members.orEmpty().joinToString(","), g?.shape ?: "", g?.mark ?: "") }
    var name by rememberSaveable { mutableStateOf(start[0]) }
    var desc by rememberSaveable { mutableStateOf(start[1]) }
    var color by rememberSaveable { mutableStateOf(start[2]) }
    var members by rememberSaveable { mutableStateOf(start[3]) }
    var shape by rememberSaveable { mutableStateOf(start[4]) }
    var mark by rememberSaveable { mutableStateOf(start[5]) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var more by rememberSaveable { mutableStateOf(start[1].isNotEmpty()) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val needed = stringResource(Res.string.ci_name_needed)
    val close = closeForm(listOf(name, desc, color, members, shape, mark) != start)
    FormScreen(stringResource(if (id == null) Res.string.ci_new else Res.string.ci_edit), close, {
        if (name.isBlank()) { tried = true; nav.say(needed) } else {
            val list = members.split(',').filter { it.isNotEmpty() }
            val fields = arrayOf("name" to name.trim(), "desc" to desc.trim(), "color" to color, "shape" to shape.ifEmpty { null }, "mark" to mark.ifEmpty { null }, "members" to list)
            val json = g?.with(*fields) ?: newItem("group", "g", *fields)
            app.run({ nav.say(it) }) { save(json, name = name.trim()) }
            nav.back()
        }
    }) {
        TextBox(name, { name = it }, stringResource(Res.string.ci_name), error = if (tried && name.isBlank()) stringResource(Res.string.ci_name_needed) else null)
        Panel(padding = PaddingValues(0.dp)) {
            ItemRow(stringResource(Res.string.look_badge), detail = stringResource(Res.string.look_badge_detail), onClick = { choosing = true }, leading = { CircleBadge(name, color, shape, mark, 56.dp) },
                trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
        }
        PeopleBox(members.split(',').filter { it.isNotEmpty() }, { members = it.joinToString(",") }, stringResource(Res.string.ci_members))
        MoreDetails(more, { more = true }) { TextBox(desc, { desc = it }, stringResource(Res.string.ci_desc), lines = 2, maxLength = 500) }
    }
    if (choosing) BadgeSheet(name, color, start[2], shape, mark, { color = it }, { shape = it }, { mark = it }) { choosing = false }
}
