package io.github.vedarathna.sociallink.ui.people

import io.github.vedarathna.sociallink.rules.betterGoal
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import org.jetbrains.compose.resources.StringResource
import io.github.vedarathna.sociallink.time.*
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
import io.github.vedarathna.sociallink.res.*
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
import kotlinx.datetime.LocalDate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalDensity

@Composable
fun PersonScreen(id: String) {
    val data = LocalData.current
    val c = data.contact(id) ?: return Gone(Route.Person(id)) { it.contact(id) != null }
    val nav = LocalNav.current
    val app = LocalApp.current
    var addingGift by rememberSaveable(id) { mutableStateOf(false) }
    var addingPhoto by rememberSaveable(id) { mutableStateOf(false) }
    val gifts = data.giftsFor(id)

    val actions: @Composable RowScope.() -> Unit = { PersonActions(c, gifts.isEmpty(), onPhoto = { addingPhoto = true }, onGift = { addingGift = true }) }
    val talk: @Composable () -> Unit = {
        LiforaCard(c)
        ComingUp(c)
        if (gifts.isNotEmpty() || addingGift) Gifts(c, gifts, focusField = addingGift && gifts.isEmpty())
        if (c.notes.isNotBlank()) Notes(c)
    }

    if (roomy) WidePerson(c, actions, onPhoto = { addingPhoto = true }, before = talk)
    else Column(Modifier.fillMaxSize()) {
        ScreenBar("", onBack = { nav.back() }, actions = actions)
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(Modifier.widthIn(max = MaxContentWidth).fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = EndSpace)) {
                item("header") { PersonBlock(c, { addingPhoto = true }, Modifier.padding(bottom = CardGap)); SinceBlock(c, Modifier.padding(bottom = CardGap)) }
                item("lifora") { LiforaCard(c) }
                item("coming") { ComingUp(c) }
                if (gifts.isNotEmpty() || addingGift) item("gifts") { Gifts(c, gifts, focusField = addingGift && gifts.isEmpty()) }
                if (c.notes.isNotBlank()) item("notes") { Notes(c) }
                item("timeline") { Timeline(c) }
                item("memories") { Memories(c) }
                item("more") { Closed(c) }
            }
        }
    }
    if (addingPhoto) PhotoSheet(c.photo, { addingPhoto = false }, true, { personPhoto(it) }) { p -> app.run({ nav.say(it) }) { setPhoto(app.repo.snapshot.value?.contact(id) ?: c, p) } }
}

/**
 * A person in a large window: the block with the name beside the one with the days, and under them cards in up to three columns.
 * Beside the list there is no arrow, but a cross.
 */
@Composable
private fun WidePerson(c: Contact, actions: @Composable RowScope.() -> Unit, onPhoto: () -> Unit, before: @Composable () -> Unit) {
    val nav = LocalNav.current
    val beside = LocalBeside.current
    val state = rememberLazyListState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val two = maxWidth >= TwoColumnsFrom
        val three = maxWidth >= ThreeColumnsFrom
        Box(Modifier.fillMaxSize(), if (beside) Alignment.TopStart else Alignment.TopCenter) {
            Page(if (two) ThreeColumns else OneColumn) {
                LazyColumn(Modifier.pageWidth().fillMaxSize(), state, contentPadding = PaddingValues(start = pageStart, end = pageEnd, top = if (titleBarHeight > 0.dp) 4.dp else 20.dp, bottom = 32.dp)) {
                    item("top") {
                        val name: @Composable () -> Unit = {
                            PersonBlock(c, onPhoto, Modifier.rise(), back = if (beside) null else { { nav.back() } }) { actions(); if (beside) CloseButton({ nav.back() }) }
                        }
                        if (two) SideBySide(if (three) 0.66f else 0.6f, true, Modifier.padding(bottom = CardGap), name) { SinceBlock(c, Modifier.rise(1)) }
                        else Column { name(); Spacer(Modifier.height(CardGap)); SinceBlock(c, Modifier.rise(1).padding(bottom = CardGap)) }
                    }
                    item("columns") {
                        if (two) Row(horizontalArrangement = Arrangement.spacedBy(ColumnGap)) {
                            Column(Modifier.weight(1f).rise(2)) { before(); if (!three) Memories(c) }
                            Column(Modifier.weight(1f).rise(3)) { Timeline(c); if (!three) Closed(c) }
                            if (three) Column(Modifier.weight(1f).rise(4)) { Memories(c); Closed(c) }
                        } else Column(Modifier.rise(2)) { before(); Timeline(c); Memories(c); Closed(c) }
                    }
                }
            }
        }
        ScrollBar(state, Modifier.align(Alignment.CenterEnd))
    }
}

/** From this width on, the page of a person has two columns. */
private val TwoColumnsFrom = 800.dp
/** And from this width on three, with the memories and details at the end. */
private val ThreeColumnsFrom = 1100.dp

/** The buttons of a person's page: star, and the menu with everything else. */
@Composable
private fun RowScope.PersonActions(c: Contact, noGifts: Boolean, onPhoto: () -> Unit, onGift: () -> Unit) {
    val data = LocalData.current
    val nav = LocalNav.current
    val app = LocalApp.current
    val id = c.id
    StarButton(c)
    AddAction()
    var menu by remember { mutableStateOf(false) }
    Box {
        IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(Res.string.more_options)) }
        DropdownMenu(menu, { menu = false }) {
            @Composable fun option(text: StringResource, icon: androidx.compose.ui.graphics.vector.ImageVector, danger: Boolean = false, run: () -> Unit) =
                DropdownMenuItem({ Text(stringResource(text)) }, { menu = false; run() }, leadingIcon = { Icon(icon, null) },
                    colors = if (danger) MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error, leadingIconColor = MaterialTheme.colorScheme.error) else MenuDefaults.itemColors())
            option(Res.string.edit, Icons.Rounded.Edit) { nav.open(Route.EditPerson(id)) }
            option(if (c.photo.isEmpty()) Res.string.edit_add_photo else Res.string.edit_change_photo, Icons.Rounded.AddAPhoto, run = onPhoto)
            if (c.email.isNotBlank()) option(Res.string.email, Icons.Rounded.Email) {
                if (emailPerson(app, c) == ContactResult.NO_APP) nav.say(text(Res.string.no_app))
            }
            option(Res.string.add_note, Icons.Rounded.EditNote) { nav.note(id) }
            option(Res.string.add_reminder, Icons.Rounded.Alarm) { nav.open(Route.EditReminder(people = listOf(id))) }
            option(Res.string.person_add_event, Icons.Rounded.Event) { nav.open(Route.EditEvent(people = listOf(id))) }
            option(Res.string.person_add_memory, Icons.Rounded.PhotoCamera) { nav.open(Route.EditMemory(id)) }
            if (noGifts) option(Res.string.person_add_gift_menu, Icons.Rounded.CardGiftcard, run = onGift)
            if (Cat.FAMILY in c.cats || remember(data) { id in Family.of(data).members }) option(Res.string.family_title, Icons.Rounded.AccountTree) { nav.open(Route.FamilyTree(id)) }
            option(Res.string.person_link, Icons.Rounded.Link) { nav.open(Route.LinkPeople(id)) }
            option(Res.string.delete, Icons.Rounded.Delete, danger = true) {
                app.run({ nav.say(it) }) { deleteContact(c) }
                nav.closeAll { it == Route.Person(id) || it == Route.EditPerson(id) }
            }
        }
    }
}

/** The star of a person, filled when it is on. */
@Composable
private fun StarButton(c: Contact) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val size by animateFloatAsState(if (c.star) 1.1f else 1f, spring(dampingRatio = 0.4f), label = "star")
    IconToggleButton(c.star, { app.run({ nav.say(it) }) { star(c) } }) { Icon(if (c.star) Icons.Rounded.Star else Icons.Rounded.StarBorder, stringResource(Res.string.star_add), Modifier.graphicsLayer { scaleX = size; scaleY = size }) }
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

/** What they are to you, then the name. */
@Composable
private fun Name(c: Contact, style: TextStyle, modifier: Modifier = Modifier) {
    val rules = LocalRules.current
    Column(modifier) {
        Text((listOf(c.nick) + rules.ranked(c).map { it.label }).filter { it.isNotBlank() }.joinToString(", "), Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.titleSmall)
        // Focusable so that opening the tablet's second pane never lands on the gift field and opens the keyboard.
        // The name shrinks before it breaks or is cut off.
        BasicText(c.name, Modifier.focusable().semantics { heading() }, style = style.copy(color = LocalContentColor.current, lineHeight = 1.0.em, lineBreak = LineBreak.Heading), maxLines = if (c.name.trim().contains(' ')) 3 else 1, overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(18.sp, style.fontSize, 1.sp))
    }
}

/** The photo, which can be tapped to change it. */
@Composable
private fun PersonPhoto(c: Contact, size: Dp, onClick: () -> Unit) {
    val taps = remember { MutableInteractionSource() }
    Photo(c, size, Modifier.pressed(taps).clip(MaterialTheme.shapes.medium).clickable(taps, ripple(), role = Role.Button, onClickLabel = stringResource(Res.string.edit_change_photo), onClick = onClick))
}

/** Who this is, as a block in the colour of their group: the name as large as it fits, the photo, and the ways to get in touch. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonBlock(c: Contact, onPhoto: () -> Unit, modifier: Modifier = Modifier, back: (() -> Unit)? = null, actions: (@Composable RowScope.() -> Unit)? = null) {
    val nav = LocalNav.current
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    // With a mouse the buttons keep their own width.
    val large = roomy
    val photo = if (large) 168.dp else 96.dp
    Box(modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(LocalRules.current.topCat(c).color), propagateMinConstraints = true) { OnBlock(LocalRules.current.topCat(c).color) {
        Column(Modifier.fillMaxWidth().padding(start = if (large) 24.dp else 20.dp, end = if (large) 12.dp else 16.dp, top = if (large) 12.dp else 18.dp, bottom = if (large) 24.dp else 16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            if (actions != null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (back != null) IconButton(back, Modifier.offset(x = (-12).dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.back)) }
                Spacer(Modifier.weight(1f))
                actions()
            }
            Row(Modifier.fillMaxWidth().padding(end = if (large) 12.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
                Name(c, MaterialTheme.typography.displayLarge.let { if (large) it.copy(fontSize = 76.sp, letterSpacing = (-0.035).em) else it }, Modifier.weight(1f))
                if (c.photo.isNotEmpty()) { Spacer(Modifier.width(16.dp)); PersonPhoto(c, photo, onPhoto) }
            }
            val hasPhone = c.phone.isNotBlank()
            val tall = if (large) 52.dp else 56.dp
            FlowRow(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val log = { nav.log(LogRequest(listOf(c.id))) }
                if (hasPhone) {
                    MainButton(stringResource(Res.string.call), { nav.call(app, c) }, (if (large) Modifier.widthIn(min = 160.dp) else Modifier.weight(1f)).heightIn(min = tall), icon = callIcon)
                    SoftButton(stringResource(Res.string.whatsapp), { scope.launch { nav.report(whatsApp(app, c)) } }, Modifier.heightIn(min = tall))
                    SoftButton(stringResource(Res.string.log_talk), log, Modifier.heightIn(min = tall))
                } else {
                    MainButton(stringResource(Res.string.log_talk), log, (if (large) Modifier.widthIn(min = 160.dp) else Modifier.weight(1f)).heightIn(min = tall))
                    SoftButton(stringResource(Res.string.person_add_phone), { nav.open(Route.EditPerson(c.id)) }, Modifier.heightIn(min = tall))
                }
            }
        }
    } }
}

/** How long it has been, as a large number on a dark block, and what may help before the next talk. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SinceBlock(c: Contact, modifier: Modifier = Modifier) {
    val rules = LocalRules.current
    val data = LocalData.current
    val nav = LocalNav.current
    val last = data.lastTalked(c.id)
    val goal = rules.keepDays(c)
    val days = rules.daysSince(c)
    SolidBlock(modifier, PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp)) {
        if (last != null && days != null && days > 0) {
            val said = pluralStringResource(Res.plurals.person_since, days, days)
            val size = if (LocalDensity.current.fontScale > 1.3f) 48.sp else if (roomy) 84.sp else 76.sp
            // Read out as one sentence.
            FlowRow(Modifier.clearAndSetSemantics { text = AnnotatedString(said); heading() }, horizontalArrangement = Arrangement.spacedBy(14.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                Text(days.toString(), style = MaterialTheme.typography.displayLarge.copy(fontSize = size, lineHeight = size, letterSpacing = (-0.035).em), maxLines = 1, softWrap = false)
                Text(said.removePrefix(days.toString()).trim(), if (LocalDensity.current.fontScale > 1.3f) Modifier else Modifier.widthIn(max = 130.dp), style = MaterialTheme.typography.titleLarge)
            }
        } else Text(
            if (last == null || days == null) stringResource(Res.string.person_never)
            else data.lastTalk(c.id)?.time?.takeIf { it.isNotEmpty() }?.let { stringResource(Res.string.person_talked_today_at, clockTime(it)) } ?: stringResource(Res.string.person_talked_today),
            Modifier.padding(vertical = 8.dp).semantics { heading() }, style = MaterialTheme.typography.displaySmall,
        )
        // In a large window the block is as high as the one with the name, and the rest stands at its foot.
        if (roomy) Spacer(Modifier.weight(1f))
        val cat = rules.topCat(c)
        if (goal > 0 && days != null && !rules.paused) GoalBar(days, goal, Modifier.padding(top = 12.dp), cat.color, (if (cat == Cat.FAMILY) Cat.CLOSE else Cat.FAMILY).color)
        Text(when {
            goal <= 0 -> stringResource(Res.string.person_goal_off)
            days != null && days > goal -> pluralStringResource(Res.plurals.person_line, goal, goal)
            else -> pluralStringResource(Res.plurals.person_goal, goal, goal)
        }, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        BetterGoal(c)
        FlowRow(Modifier.offset(x = (-12).dp).padding(top = 4.dp)) {
            TextButton({ nav.brief = listOf(c.id) }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(Res.string.brief_title)) }
            if (c.phone.isNotBlank()) TextButton({ nav.wish = c.id to "" }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(Res.string.wish_write)) }
        }
    }
}

/** Offers a goal that fits how often the two really talk. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BetterGoal(c: Contact) {
    val rules = LocalRules.current
    val app = LocalApp.current
    val nav = LocalNav.current
    val better = remember(rules, c) { rules.betterGoal(c) } ?: return
    val goal = rules.keepDays(c)
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(pluralStringResource(Res.plurals.goal_usual, better, better), style = MaterialTheme.typography.bodyLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(pluralStringResource(Res.plurals.goal_change, better, better), { app.run({ nav.say(it) }) { setGoal(c, better) } })
            TextButton({ app.run({ nav.say(it) }) { keepGoal(c, goal) } }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(Res.string.goal_keep)) }
        }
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
    TitledPanel(stringResource(Res.string.person_coming)) {
        rows.forEachIndexed { i, (on, x) ->
            if (i > 0) rowDivider(CardPadding)
            val whenText = relativeDay(on) + if (daysBetween(today, on) > 366) " · " + on.year else ""
            if (x is DateItem) {
                val years = x.years?.let { pluralStringResource(if (x.isBirthday) Res.plurals.person_turns else Res.plurals.person_years, it, it) }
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
        app.run({ nav.say(it) }) { save(newItem("gift", "g", "contact" to c.id, "text" to t, "given" to "", "created" to nowMillis())) }
        text = ""
    }
    TitledPanel(stringResource(Res.string.person_gifts)) {
        gifts.forEach { g ->
            key(g.id) {
                val delete = { app.run({ nav.say(it) }) { delete(g) } }
                val swipe = rememberSwipeToDismissBoxState()
                LaunchedEffect(swipe.currentValue) { if (swipe.currentValue != SwipeToDismissBoxValue.Settled) delete() }
                SwipeToDismissBox(swipe, backgroundContent = {
                    if (swipe.dismissDirection != SwipeToDismissBoxValue.Settled) Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (swipe.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Arrangement.Start else Arrangement.End) {
                        Icon(Icons.Rounded.Delete, stringResource(Res.string.delete), tint = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }) {
                    Row(Modifier.fillMaxWidth().background(if (swipe.dismissDirection == SwipeToDismissBoxValue.Settled) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLow).heightIn(min = 56.dp).padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        val given = g.given.isNotEmpty()
                        val mark = stringResource(Res.string.person_gift_mark, g.text)
                        Checkbox(given, { on -> app.run({ nav.say(it) }) { save(g.with("given" to if (on) today.toString() else "")) } }, Modifier.semantics { contentDescription = mark })
                        Column(Modifier.weight(1f).padding(horizontal = 4.dp, vertical = 8.dp)) {
                            Text(g.text, style = MaterialTheme.typography.bodyLarge, textDecoration = if (given) TextDecoration.LineThrough else null)
                            parseDate(g.given)?.let { Text(stringResource(Res.string.person_gift_given, shortDate(it)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(Res.string.person_gift_options, g.text)) }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem({ Text(stringResource(Res.string.delete)) }, { menu = false; delete() }, leadingIcon = { Icon(Icons.Rounded.Delete, null) })
                            }
                        }
                    }
                }
            }
        }
        InputBox(
            text, { text = it.take(200) }, stringResource(Res.string.person_gift_hint), CardPadding.padding(vertical = 8.dp).focusRequester(focus),
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            actions = KeyboardActions(onDone = { add() }),
            trailing = { IconButton({ add() }, enabled = text.isNotBlank()) { Icon(Icons.Rounded.Add, stringResource(Res.string.person_gift_add)) } },
        )
    }
}

@Composable
private fun Notes(c: Contact) {
    val nav = LocalNav.current
    TitledPanel(stringResource(Res.string.field_notes), action = stringResource(Res.string.add), onAction = { nav.note(c.id) }) {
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
    TitledPanel(stringResource(Res.string.person_timeline), Modifier.animateContentSize(), action = if (list.size > 5 && !all) stringResource(Res.string.see_all) else null, onAction = { all = true }) {
        val shown = if (all) list else list.take(5)
        shown.forEachIndexed { i, p ->
            val line = Modifier.joined(i > 0, i < shown.lastIndex)
            val x = p.talk
            if (x != null) {
                val what = typeName(x.type) + if (x.missed) " · " + stringResource(Res.string.person_no_answer) else ""
                ItemRow(what, line, detail = listOf(dayAndTime(p.date, x.time), x.note).filter { it.isNotBlank() }.joinToString(" · "),
                    onClick = { nav.log(LogRequest(x.people, x.type, x.missed, x.id)) },
                    leading = { IconTile(talkIcon(x.type, x.missed)) })
            } else {
                val e = p.event!!
                val state = when (e.status) { "met" -> ""; "missed" -> stringResource(Res.string.person_missed_event); "skipped" -> stringResource(Res.string.person_skipped_event); else -> stringResource(Res.string.person_open_event) }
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
    TitledPanel(stringResource(Res.string.person_memories), Modifier.animateContentSize(), action = if (list.size > 3 && !all) stringResource(Res.string.see_all) else null, onAction = { all = true }) {
        val shown = if (all) list else list.take(3)
        // The newest picture is large, the others are small beside their text.
        val large = shown.firstOrNull { it.photo.isNotEmpty() }
        shown.forEach { m ->
            if (m === large) rememberPhoto(m.photo)?.let { photo ->
                Column(Modifier.fillMaxWidth().clickable { nav.open(Route.EditMemory(c.id, m.id)) }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Image(photo, stringResource(Res.string.memory_photo), Modifier.fillMaxWidth().aspectRatio(1.7f).clip(MaterialTheme.shapes.medium), contentScale = ContentScale.Crop)
                    if (m.text.isNotBlank()) Text(m.text, Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(shortDate(m.date!!), Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                return@forEach
            }
            Row(Modifier.fillMaxWidth().clickable { nav.open(Route.EditMemory(c.id, m.id)) }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val photo = rememberPhoto(m.photo)
                if (photo != null) Image(photo, stringResource(Res.string.memory_photo), Modifier.size(56.dp).clip(MaterialTheme.shapes.small), contentScale = ContentScale.Crop)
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
        Res.string.field_phone to c.phone, Res.string.field_email to c.email, Res.string.field_company to c.company, Res.string.field_job to c.job, Res.string.field_city to c.city, Res.string.field_home to c.home,
        Res.string.field_work to c.work, Res.string.field_edu to c.edu, Res.string.field_met to met, Res.string.field_likes to c.likes,
        Res.string.field_dislikes to c.dislikes, Res.string.field_tags to c.tags,
    ).filter { it.second.isNotBlank() }
    val links = data.relationsOf(c.id).map { r -> r to if (r.a == c.id) r.b else r.a }.filter { (_, o) -> o == ME || data.contact(o) != null }
    val circles = data.circlesOf(c.id)
    Column {
        val more = c.morePhones + c.moreEmails + c.links + c.custom
        if (details.isNotEmpty() || more.isNotEmpty()) Expandable(c.id, stringResource(Res.string.person_details)) {
            details.forEach { (label, value) ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value, style = MaterialTheme.typography.bodyLarge)
                }
            }
            val phoneLabel = stringResource(Res.string.field_phone)
            val emailLabel = stringResource(Res.string.field_email)
            val noApp = stringResource(Res.string.no_app)
            c.morePhones.forEach { p -> MoreValue(p.label.ifBlank { phoneLabel }, p.value) { nav.call(app, Contact(c.with("phone" to p.value))) } }
            c.moreEmails.forEach { e -> MoreValue(e.label.ifBlank { emailLabel }, e.value) { if (emailPerson(app, Contact(c.with("email" to e.value))) == ContactResult.NO_APP) nav.say(noApp) } }
            c.links.forEach { l -> MoreValue(l.label, l.value, webAddress(l.value)?.let { a -> { if (!app.platform.open(a)) nav.say(noApp) } }) }
            c.custom.forEach { x -> MoreValue(x.label, x.value, null) }
        }
        if (links.isNotEmpty()) Expandable(c.id, stringResource(Res.string.person_connections)) {
            links.forEach { (r, id) ->
                val other = data.contact(id)
                val name = other?.name ?: stringResource(Res.string.family_you)
                var menu by remember { mutableStateOf(false) }
                ItemRow(name, Modifier.combinedClickable(onLongClick = { menu = true }) { nav.open(if (other == null) Route.FamilyTree(c.id) else Route.Person(id)) }, detail = if (r.type == "parent" && r.a == c.id) stringResource(Res.string.kin_child) else relationName(r.type),
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) { other?.let { photoOf(it)?.invoke() }; Box {
                            IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(Res.string.person_link_options, name)) }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem({ Text(stringResource(Res.string.person_remove_link)) }, { menu = false; app.run({ nav.say(it) }) { delete(r) } }, leadingIcon = { Icon(Icons.Rounded.LinkOff, null) })
                            }
                        } }
                    })
            }
        }
        if (circles.isNotEmpty()) Expandable(c.id, stringResource(Res.string.person_circles)) {
            circles.forEach { g -> ItemRow(g.name, onClick = { nav.open(Route.CircleDetail(g.id)) }, leading = { CircleBadge(g) }) }
        }
        if (details.isEmpty() && more.isEmpty()) TextButton({ nav.open(Route.EditPerson(c.id)) }, Modifier.heightIn(min = 48.dp)) {
            Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); Text(stringResource(Res.string.person_add_details))
        }
    }
}

/** One more number, address or detail. Those that lead somewhere can be opened. */
@Composable
private fun MoreValue(label: String, value: String, onOpen: (() -> Unit)?) =
    Column(Modifier.fillMaxWidth().then(if (onOpen == null) Modifier else Modifier.clickable(onClick = onOpen)).padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (label.isNotBlank()) Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge, color = if (onOpen == null) Color.Unspecified else MaterialTheme.colorScheme.primary)
    }

/** A web address that is safe to open, or null when [s] is only a name. */
internal fun webAddress(s: String): String? {
    val t = s.trim()
    val plain = t.removePrefix("https://").removePrefix("http://")
    return if (Regex("""[\w-]+(\.[\w-]+)+([/?#]\S*)?""").matches(plain)) "https://$plain" else null
}

@Composable
private fun Expandable(personId: String, title: String, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable(personId, title) { mutableStateOf(false) }
    val state = stringResource(if (open) Res.string.person_hide else Res.string.person_show)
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
        "friend" -> Res.string.rel_friend; "close" -> Res.string.rel_close; "family" -> Res.string.rel_family; "spouse" -> Res.string.rel_spouse
        "sibling" -> Res.string.rel_sibling; "colleague" -> Res.string.rel_colleague; "classmate" -> Res.string.rel_classmate
        "parent" -> Res.string.kin_parent; "mentor" -> Res.string.rel_mentor; "introduced" -> Res.string.rel_introduced; else -> null
    }
    return if (id == null) type.replaceFirstChar { it.uppercase() } else stringResource(id)
}
