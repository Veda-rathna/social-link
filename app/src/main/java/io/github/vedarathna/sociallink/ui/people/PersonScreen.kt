package io.github.vedarathna.sociallink.ui.people

import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.rotate
import androidx.compose.animation.core.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.PhoneMissed
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.rules.DateItem
import io.github.vedarathna.sociallink.rules.daysBetween
import io.github.vedarathna.sociallink.rules.nextOccurrence
import io.github.vedarathna.sociallink.rules.Family
import io.github.vedarathna.sociallink.rules.ME
import io.github.vedarathna.sociallink.ui.calendar.CircleBadge
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun PersonScreen(id: String) {
    val data = LocalData.current
    val c = data.contact(id) ?: return Gone(Route.Person(id)) { it.contact(id) != null }
    val nav = LocalNav.current
    val app = LocalApp.current
    val context = LocalContext.current
    var addingGift by rememberSaveable(id) { mutableStateOf(false) }
    var addingPhoto by rememberSaveable(id) { mutableStateOf(false) }
    val gifts = data.giftsFor(id)

    Column(Modifier.fillMaxSize()) {
        ScreenBar("", onBack = { nav.back() }) {
            StarButton(c)
            AddAction()
            var menu by remember { mutableStateOf(false) }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more_options)) }
                DropdownMenu(menu, { menu = false }) {
                    @Composable fun option(text: Int, icon: androidx.compose.ui.graphics.vector.ImageVector, danger: Boolean = false, run: () -> Unit) =
                        DropdownMenuItem({ Text(stringResource(text)) }, { menu = false; run() }, leadingIcon = { Icon(icon, null) },
                            colors = if (danger) MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error, leadingIconColor = MaterialTheme.colorScheme.error) else MenuDefaults.itemColors())
                    option(R.string.edit, Icons.Rounded.Edit) { nav.open(Route.EditPerson(id)) }
                    option(if (c.photo.isEmpty()) R.string.edit_add_photo else R.string.edit_change_photo, Icons.Rounded.AddAPhoto) { addingPhoto = true }
                    if (c.email.isNotBlank()) option(R.string.email, Icons.Rounded.Email) {
                        if (emailPerson(context, c) == ContactResult.NO_APP) nav.say(context.getString(R.string.no_app))
                    }
                    option(R.string.add_note, Icons.Rounded.EditNote) { nav.note(id) }
                    option(R.string.add_reminder, Icons.Rounded.Alarm) { nav.open(Route.EditReminder(people = listOf(id))) }
                    option(R.string.person_add_event, Icons.Rounded.Event) { nav.open(Route.EditEvent(people = listOf(id))) }
                    option(R.string.person_add_memory, Icons.Rounded.PhotoCamera) { nav.open(Route.EditMemory(id)) }
                    if (gifts.isEmpty()) option(R.string.person_add_gift_menu, Icons.Rounded.CardGiftcard) { addingGift = true }
                    if (Cat.FAMILY in c.cats || remember(data) { id in Family.of(data).members }) option(R.string.family_title, Icons.Rounded.AccountTree) { nav.open(Route.FamilyTree(id)) }
                    option(R.string.person_link, Icons.Rounded.Link) { nav.open(Route.LinkPeople(id)) }
                    option(R.string.delete, Icons.Rounded.Delete, danger = true) {
                        app.run({ nav.say(it) }) { deleteContact(c) }
                        nav.closeAll { it == Route.Person(id) || it == Route.EditPerson(id) }
                    }
                }
            }
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(Modifier.widthIn(max = MaxContentWidth).fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = EndSpace)) {
                item("header") { Header(c) { addingPhoto = true } }
                item("coming") { ComingUp(c) }
                if (gifts.isNotEmpty() || addingGift) item("gifts") { Gifts(c, gifts, focusField = addingGift && gifts.isEmpty()) }
                if (c.notes.isNotBlank()) item("notes") { Notes(c) }
                item("timeline") { Timeline(c) }
                item("memories") { Memories(c) }
                item("more") { Closed(c) }
            }
        }
    }
    if (addingPhoto) PhotoSheet(c.photo, { addingPhoto = false }, true, { context, uri -> personPhoto(context, uri) }) { p -> app.run({ nav.say(it) }) { setPhoto(app.repo.snapshot.value?.contact(id) ?: c, p) } }
}

/** The star of a person, filled when it is on. */
@Composable
private fun StarButton(c: Contact) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val size by animateFloatAsState(if (c.star) 1.1f else 1f, spring(dampingRatio = 0.4f), label = "star")
    IconToggleButton(c.star, { app.run({ nav.say(it) }) { star(c) } }) { Icon(if (c.star) Icons.Rounded.Star else Icons.Rounded.StarBorder, stringResource(R.string.star_add), Modifier.graphicsLayer { scaleX = size; scaleY = size }) }
}

/** Leaves a screen whose record no longer exists. */
@Composable
internal fun Gone(route: Route, stillThere: (Snapshot) -> Boolean) {
    val nav = LocalNav.current
    val app = LocalApp.current
    LaunchedEffect(route) {
        val latest = app.repo.snapshot.value
        if (nav.top == route && latest != null && !stillThere(latest)) nav.back()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Header(c: Contact, onPhoto: () -> Unit) {
    val rules = LocalRules.current
    val data = LocalData.current
    val nav = LocalNav.current
    val app = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            // Focusable so that opening the tablet's second pane never lands on the gift field and opens the keyboard.
            // The name shrinks before it breaks or is cut off.
            BasicText(c.name, Modifier.focusable().semantics { heading() }, style = MaterialTheme.typography.displayLarge.copy(color = LocalContentColor.current, lineHeight = 1.1.em, lineBreak = LineBreak.Heading), maxLines = if (c.name.trim().contains(' ')) 3 else 1, overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(18.sp, MaterialTheme.typography.displayLarge.fontSize, 1.sp))
            Text((listOf(c.nick) + rules.ranked(c).map { it.label }).filter { it.isNotBlank() }.joinToString(", "), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyLarge, color = soft)
        }
        if (c.photo.isNotEmpty()) { Spacer(Modifier.width(16.dp)); val taps = remember { MutableInteractionSource() }
            Photo(c, 88.dp, Modifier.pressed(taps).clip(MaterialTheme.shapes.medium).clickable(taps, ripple(), role = Role.Button, onClickLabel = stringResource(R.string.edit_change_photo), onClick = onPhoto)) }
    }
    Panel(Modifier.padding(bottom = CardGap)) {
        val last = data.lastTalked(c.id)
        val goal = rules.keepDays(c)
        val days = rules.daysSince(c)
        Text(when {
            last == null || days == null -> stringResource(R.string.person_never)
            days == 0 -> data.lastTalk(c.id)?.time?.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.person_talked_today_at, clockTime(it)) } ?: stringResource(R.string.person_talked_today)
            else -> pluralStringResource(R.plurals.person_since, days, days)
        }, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        if (goal > 0 && days != null) GoalBar(days, goal, Modifier.padding(top = 12.dp))
        Text(when {
            goal <= 0 -> stringResource(R.string.person_goal_off)
            days != null && days > goal -> pluralStringResource(R.plurals.person_line, goal, goal)
            else -> pluralStringResource(R.plurals.person_goal, goal, goal)
        }, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = soft)
        Spacer(Modifier.height(16.dp))
        val hasPhone = c.phone.isNotBlank()
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val log = { nav.log(LogRequest(listOf(c.id))) }
            if (hasPhone) {
                MainButton(stringResource(R.string.call), { nav.report(callPerson(context, app, c), context) }, Modifier.weight(1f).heightIn(min = 56.dp))
                SoftButton(stringResource(R.string.whatsapp), { scope.launch { nav.report(whatsApp(context, app, c), context) } }, Modifier.heightIn(min = 56.dp))
                SoftButton(stringResource(R.string.log_talk), log, Modifier.heightIn(min = 56.dp))
            } else MainButton(stringResource(R.string.log_talk), log, Modifier.weight(1f).heightIn(min = 56.dp))
        }
        if (!hasPhone) TextButton({ nav.open(Route.EditPerson(c.id)) }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.person_add_phone)) }
    }
}

@Composable
private fun ComingUp(c: Contact) {
    val rules = LocalRules.current
    val data = LocalData.current
    val nav = LocalNav.current
    val today = rules.today
    val dates = c.dates.map { d -> nextOccurrence(d.date, today).let { DateItem(c, d, it, daysBetween(today, it)) } }
    val events = data.eventsWith(c.id).filter { it.date != null && it.date >= today && it.status.isEmpty() }
    if (dates.isEmpty() && events.isEmpty()) return
    val rows: List<Pair<LocalDate, Any>> = (dates.map { it.on to it as Any } + events.map { it.date!! to it as Any }).sortedBy { it.first }
    TitledPanel(stringResource(R.string.person_coming)) {
        rows.forEachIndexed { i, (on, x) ->
            if (i > 0) rowDivider(CardPadding)
            val whenText = relativeDay(on) + if (daysBetween(today, on) > 366) " · " + on.year else ""
            if (x is DateItem) {
                val years = x.years?.let { pluralStringResource(if (x.isBirthday) R.plurals.person_turns else R.plurals.person_years, it, it) }
                ItemRow(x.date.label + if (years == null) "" else " · $years", detail = whenText, leading = { DateTile(on) })
            } else if (x is Event) {
                ItemRow(x.title, detail = if (x.time.isEmpty()) whenText else whenText + " · " + clockTime(x.time), onClick = { nav.open(Route.EditEvent(x.id)) }, leading = { DateTile(on) })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Gifts(c: Contact, gifts: List<Gift>, focusField: Boolean) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val today = LocalRules.current.today
    var text by rememberSaveable(c.id) { mutableStateOf("") }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(focusField) { if (focusField) runCatching { focus.requestFocus() } }
    fun add() {
        val t = text.trim()
        if (t.isEmpty()) return
        app.run({ nav.say(it) }) { save(newItem("gift", "g", "contact" to c.id, "text" to t, "given" to "", "created" to System.currentTimeMillis())) }
        text = ""
    }
    TitledPanel(stringResource(R.string.person_gifts)) {
        gifts.forEach { g ->
            key(g.id) {
                val delete = { app.run({ nav.say(it) }) { delete(g) } }
                val swipe = rememberSwipeToDismissBoxState()
                LaunchedEffect(swipe.currentValue) { if (swipe.currentValue != SwipeToDismissBoxValue.Settled) delete() }
                SwipeToDismissBox(swipe, backgroundContent = {
                    if (swipe.dismissDirection != SwipeToDismissBoxValue.Settled) Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (swipe.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Arrangement.Start else Arrangement.End) {
                        Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }) {
                    Row(Modifier.fillMaxWidth().background(if (swipe.dismissDirection == SwipeToDismissBoxValue.Settled) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLow).heightIn(min = 56.dp).padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        val given = g.given.isNotEmpty()
                        val mark = stringResource(R.string.person_gift_mark, g.text)
                        Checkbox(given, { on -> app.run({ nav.say(it) }) { save(g.with("given" to if (on) today.toString() else "")) } }, Modifier.semantics { contentDescription = mark })
                        Column(Modifier.weight(1f).padding(horizontal = 4.dp, vertical = 8.dp)) {
                            Text(g.text, style = MaterialTheme.typography.bodyLarge, textDecoration = if (given) TextDecoration.LineThrough else null)
                            parseDate(g.given)?.let { Text(stringResource(R.string.person_gift_given, shortDate(it)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.person_gift_options, g.text)) }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem({ Text(stringResource(R.string.delete)) }, { menu = false; delete() }, leadingIcon = { Icon(Icons.Rounded.Delete, null) })
                            }
                        }
                    }
                }
            }
        }
        InputBox(
            text, { text = it.take(200) }, stringResource(R.string.person_gift_hint), CardPadding.padding(vertical = 8.dp).focusRequester(focus),
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            actions = KeyboardActions(onDone = { add() }),
            trailing = { IconButton({ add() }, enabled = text.isNotBlank()) { Icon(Icons.Rounded.Add, stringResource(R.string.person_gift_add)) } },
        )
    }
}

@Composable
private fun Notes(c: Contact) {
    val nav = LocalNav.current
    TitledPanel(stringResource(R.string.field_notes), action = stringResource(R.string.add), onAction = { nav.note(c.id) }) {
        Text(c.notes, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyLarge)
    }
}

/** Joins the icons of a timeline with a line behind them. */
@Composable
private fun Modifier.joined(above: Boolean, below: Boolean): Modifier {
    val color = MaterialTheme.colorScheme.outlineVariant
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return drawBehind {
        val x = 36.dp.toPx().let { if (rtl) size.width - it else it }
        drawLine(color, Offset(x, if (above) 0f else size.height / 2), Offset(x, if (below) size.height else size.height / 2), 2.dp.toPx())
    }
}

private class Past(val date: LocalDate, val talk: Interaction?, val event: Event?)

@Composable
private fun Timeline(c: Contact) {
    val data = LocalData.current
    val nav = LocalNav.current
    val today = LocalRules.current.today
    var all by rememberSaveable(c.id) { mutableStateOf(false) }
    val talks = data.interactionsWith(c.id)
    // A confirmed event was also logged as a meeting with the same title, so it is listed once.
    val events = data.eventsWith(c.id).filter { e -> !e.reminder && e.date != null && e.date < today && !(e.status == "met" && talks.any { it.date == e.date && it.note == e.title }) }
    val list = (talks.map { Past(it.date!!, it, null) } + events.map { Past(it.date!!, null, it) }).sortedWith(compareByDescending<Past> { it.date }.thenByDescending { it.talk?.time ?: it.event!!.time })
    if (list.isEmpty()) return
    TitledPanel(stringResource(R.string.person_timeline), Modifier.animateContentSize(), action = if (list.size > 5 && !all) stringResource(R.string.see_all) else null, onAction = { all = true }) {
        val shown = if (all) list else list.take(5)
        shown.forEachIndexed { i, p ->
            val line = Modifier.joined(i > 0, i < shown.lastIndex)
            val x = p.talk
            if (x != null) {
                val what = typeName(x.type) + if (x.missed) " · " + stringResource(R.string.person_no_answer) else ""
                ItemRow(what, line, detail = listOf(dayAndTime(p.date, x.time), x.note).filter { it.isNotBlank() }.joinToString(" · "),
                    onClick = { nav.log(LogRequest(x.people, x.type, x.missed, x.id)) },
                    leading = { IconTile(talkIcon(x.type, x.missed)) })
            } else {
                val e = p.event!!
                val state = when (e.status) { "met" -> ""; "missed" -> stringResource(R.string.person_missed_event); "skipped" -> stringResource(R.string.person_skipped_event); else -> stringResource(R.string.person_open_event) }
                ItemRow(e.title, line, detail = listOf(dayAndTime(p.date, e.time), state).filter { it.isNotBlank() }.joinToString(" · "), onClick = { nav.open(Route.EditEvent(e.id)) },
                    leading = { IconTile(Icons.Rounded.Event) })
            }
        }
    }
}

@Composable
private fun Memories(c: Contact) {
    val data = LocalData.current
    val nav = LocalNav.current
    var all by rememberSaveable(c.id) { mutableStateOf(false) }
    val list = data.memoriesOf(c.id)
    if (list.isEmpty()) return
    TitledPanel(stringResource(R.string.person_memories), Modifier.animateContentSize(), action = if (list.size > 3 && !all) stringResource(R.string.see_all) else null, onAction = { all = true }) {
        (if (all) list else list.take(3)).forEach { m ->
            Row(Modifier.fillMaxWidth().clickable { nav.open(Route.EditMemory(c.id, m.id)) }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val photo = rememberPhoto(m.photo)
                if (photo != null) Image(photo, stringResource(R.string.memory_photo), Modifier.size(56.dp).clip(MaterialTheme.shapes.small), contentScale = ContentScale.Crop)
                else Icon(Icons.Rounded.PhotoCamera, null, tint = MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    if (m.text.isNotBlank()) Text(m.text, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(shortDate(m.date!!), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Details, connections and circles, closed until asked for. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Closed(c: Contact) {
    val data = LocalData.current
    val nav = LocalNav.current
    val app = LocalApp.current
    val met = listOfNotNull(c.met?.let { longDate(it) }, c.metWhere.ifBlank { null }, c.metHow.ifBlank { null }).joinToString(" · ")
    val details = listOf(
        R.string.field_phone to c.phone, R.string.field_email to c.email, R.string.field_city to c.city, R.string.field_home to c.home,
        R.string.field_work to c.work, R.string.field_edu to c.edu, R.string.field_met to met, R.string.field_likes to c.likes,
        R.string.field_dislikes to c.dislikes, R.string.field_tags to c.tags,
    ).filter { it.second.isNotBlank() }
    val links = data.relationsOf(c.id).map { r -> r to if (r.a == c.id) r.b else r.a }.filter { (_, o) -> o == ME || data.contact(o) != null }
    val circles = data.circlesOf(c.id)
    Column {
        if (details.isNotEmpty()) Expandable(c.id, stringResource(R.string.person_details)) {
            details.forEach { (label, value) ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        if (links.isNotEmpty()) Expandable(c.id, stringResource(R.string.person_connections)) {
            links.forEach { (r, id) ->
                val other = data.contact(id)
                val name = other?.name ?: stringResource(R.string.family_you)
                var menu by remember { mutableStateOf(false) }
                ItemRow(name, Modifier.combinedClickable(onLongClick = { menu = true }) { nav.open(if (other == null) Route.FamilyTree(c.id) else Route.Person(id)) }, detail = if (r.type == "parent" && r.a == c.id) stringResource(R.string.kin_child) else relationName(r.type),
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) { other?.let { photoOf(it)?.invoke() }; Box {
                            IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.person_link_options, name)) }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem({ Text(stringResource(R.string.person_remove_link)) }, { menu = false; app.run({ nav.say(it) }) { delete(r) } }, leadingIcon = { Icon(Icons.Rounded.LinkOff, null) })
                            }
                        } }
                    })
            }
        }
        if (circles.isNotEmpty()) Expandable(c.id, stringResource(R.string.person_circles)) {
            circles.forEach { g -> ItemRow(g.name, onClick = { nav.open(Route.CircleDetail(g.id)) }, leading = { CircleBadge(g) }) }
        }
        if (details.isEmpty()) TextButton({ nav.open(Route.EditPerson(c.id)) }, Modifier.heightIn(min = 48.dp)) {
            Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.person_add_details))
        }
    }
}

@Composable
private fun Expandable(personId: String, title: String, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable(personId, title) { mutableStateOf(false) }
    val state = stringResource(if (open) R.string.person_hide else R.string.person_show)
    Panel(Modifier.padding(bottom = CardGap), PaddingValues(0.dp)) {
        Row(Modifier.fillMaxWidth().clickable(onClickLabel = state) { open = !open }.semantics { stateDescription = state }.padding(horizontal = 16.dp).heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            val turn by animateFloatAsState(if (open) 180f else 0f, label = "arrow")
            Icon(Icons.Rounded.ExpandMore, null, Modifier.rotate(turn))
        }
        AnimatedVisibility(open) { Column(Modifier.padding(bottom = 8.dp), content = content) }
    }
}

@Composable
internal fun relationName(type: String): String {
    val id = when (type) {
        "friend" -> R.string.rel_friend; "close" -> R.string.rel_close; "family" -> R.string.rel_family; "spouse" -> R.string.rel_spouse
        "sibling" -> R.string.rel_sibling; "colleague" -> R.string.rel_colleague; "classmate" -> R.string.rel_classmate
        "parent" -> R.string.kin_parent; "mentor" -> R.string.rel_mentor; "introduced" -> R.string.rel_introduced; else -> null
    }
    return if (id == null) type.replaceFirstChar { it.uppercase() } else stringResource(id)
}
