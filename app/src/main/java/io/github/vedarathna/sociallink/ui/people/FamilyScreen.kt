package io.github.vedarathna.sociallink.ui.people

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.Cat
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.rules.*
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The ways to add someone, as they are saved, with a word and an icon for each. */
private class Tie(val key: String, val label: Int, val icon: ImageVector, val yours: Int, val theirs: Int)
private val ties = listOf(
    Tie("parent", R.string.family_add_parent, Icons.Rounded.SupervisorAccount, R.string.family_your_parent, R.string.family_their_parent),
    Tie("spouse", R.string.family_add_spouse, Icons.Rounded.Favorite, R.string.family_your_spouse, R.string.family_their_spouse),
    Tie("sibling", R.string.family_add_sibling, Icons.Rounded.People, R.string.family_your_sibling, R.string.family_their_sibling),
    Tie("child", R.string.family_add_child, Icons.Rounded.ChildCare, R.string.family_your_child, R.string.family_their_child),
)
private fun tie(key: String) = ties.first { it.key == key }

@Composable private fun nameOf(id: String): String = LocalData.current.contact(id)?.name ?: stringResource(R.string.family_you)
@Composable private fun tieTitle(key: String, of: String) = if (of == ME) stringResource(tie(key).yours) else stringResource(tie(key).theirs, nameOf(of))

@Composable
internal fun kinName(kin: Kin?): String = stringResource(when (kin) {
    Kin.YOU -> R.string.family_you; Kin.PARTNER -> R.string.kin_partner; Kin.PARENT -> R.string.kin_parent; Kin.CHILD -> R.string.kin_child; Kin.SIBLING -> R.string.kin_sibling
    Kin.GRANDPARENT -> R.string.kin_grandparent; Kin.GRANDCHILD -> R.string.kin_grandchild; Kin.GREAT_GRANDPARENT -> R.string.kin_great_grandparent; Kin.GREAT_GRANDCHILD -> R.string.kin_great_grandchild
    Kin.AUNT_UNCLE -> R.string.kin_aunt_uncle; Kin.NIECE_NEPHEW -> R.string.kin_niece_nephew; Kin.COUSIN -> R.string.kin_cousin; Kin.PARENT_IN_LAW -> R.string.kin_parent_in_law
    Kin.SIBLING_IN_LAW -> R.string.kin_sibling_in_law; Kin.CHILD_IN_LAW -> R.string.kin_child_in_law; Kin.STEP_PARENT -> R.string.kin_step_parent; Kin.RELATIVE -> R.string.kin_relative
    null -> R.string.kin_none
})

/** Brothers and sisters stand in order of age when birthdays with a year are known. */
private fun ageOrder(s: Snapshot): (String) -> Long = { id -> s.contact(id)?.birthday?.takeIf { it.year > 1900 }?.toEpochDay() ?: Long.MAX_VALUE }

/** The family as a tree that can be moved and zoomed, or as a list. Tapping someone shows what can be added to them. */
@Composable
fun FamilyScreen(focus: String?) {
    val data = LocalData.current
    val nav = LocalNav.current
    val app = LocalApp.current
    val family = remember(data) { Family.of(data) }
    val kin = remember(family) { family.members.associateWith { family.kin(it) } }
    val waiting = remember(family) { data.contacts.filter { Cat.FAMILY in it.cats && !it.archived && it.id !in family.members } }
    var asList by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    /** What is being added to [selected]. */
    var adding by rememberSaveable { mutableStateOf<String?>(null) }
    var placing by rememberSaveable { mutableStateOf<String?>(null) }
    fun add(of: String, link: String, id: String?, name: String) { selected = null; adding = null; placing = null; app.run({ nav.say(it) }) { addRelative(of, link, id, name) } }

    BackHandler(asList) { asList = false }
    Column(Modifier.fillMaxSize()) {
        ScreenBar(stringResource(R.string.family_title), if (family.members.size > 1) stringResource(R.string.family_hint) else null, onBack = { nav.back() }) {
            if (family.members.size > 1) IconButton({ asList = !asList }) {
                Icon(if (asList) Icons.Rounded.AccountTree else Icons.AutoMirrored.Rounded.List, stringResource(if (asList) R.string.family_show_tree else R.string.family_show_list))
            }
        }
        if (family.members.size == 1 || asList) FamilyList(family, kin, waiting.map { it.id }, { selected = it }, { placing = it }) { selected = ME; adding = it }
        else {
            Tree(family, kin, focus?.takeIf { it in family.members }, selected, Modifier.weight(1f)) { selected = it }
            if (waiting.isNotEmpty()) Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow).navigationBarsPadding().padding(vertical = 8.dp)) {
                Text(stringResource(R.string.family_waiting), Modifier.padding(horizontal = 16.dp, vertical = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    waiting.forEach { c -> SuggestionChip({ placing = c.id }, { Text(c.name, maxLines = 1) }, Modifier.heightIn(min = 48.dp), icon = { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)) }) }
                }
            }
        }
    }

    val who = selected?.takeIf { it == ME || data.contact(it) != null }
    val link = adding
    if (who != null && link != null) {
        val people = remember(family, who, link) { (listOf(ME) + data.contacts.sortedBy { Cat.FAMILY !in it.cats }.map { it.id }).filter { family.canAdd(who, link, it) } }
        ChooseSheet(tieTitle(link, who), people, { adding = null; selected = null }, { add(who, link, null, it) }) { id -> add(who, link, id, data.contact(id)?.name.orEmpty()) }
    } else if (who != null) MemberSheet(who, family, kin[who], { selected = null }) { adding = it }
    placing?.takeIf { data.contact(it) != null }?.let { id -> PlaceSheet(id, family, { placing = null }) { of, tie -> add(of, tie, id, data.contact(id)?.name.orEmpty()) } }
}

/** Where the tree is on the screen: [scale], and where its top left corner is. */
private data class Camera(val scale: Float, val x: Float, val y: Float)

@Composable
private fun Tree(family: Family, kin: Map<String, Kin?>, focus: String?, selected: String?, modifier: Modifier, onTap: (String) -> Unit) {
    val data = LocalData.current
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    // Cards grow with the text size of the phone.
    val text = density.fontScale.coerceIn(1f, 2f)
    val sizes = remember(density) { with(density) { TreeSizes((136 * (1 + (text - 1) * 0.7f)).dp.toPx(), (72 * text).dp.toPx(), 20.dp.toPx(), 16.dp.toPx(), 56.dp.toPx(), 12.dp.toPx()) } }
    val tree = remember(family, sizes) { layoutFamily(family, sizes, ageOrder(data)) }
    val spots = remember(tree) { tree.spots.associateBy { it.id } }

    var view by remember { mutableStateOf(IntSize.Zero) }
    val pad = with(density) { 16.dp.toPx() }
    fun held(c: Camera): Camera {
        fun hold(at: Float, room: Float, long: Float) = (room - long - pad).let { at.coerceIn(minOf(pad, it), maxOf(pad, it)) }
        return c.copy(x = hold(c.x, view.width.toFloat(), tree.width * c.scale), y = hold(c.y, view.height.toFloat(), tree.height * c.scale))
    }
    val fit = if (view.width == 0) 1f else minOf((view.width - pad * 2) / tree.width, (view.height - pad * 2) / tree.height, 1f)
    fun around(id: String, scale: Float): Camera = spots.getValue(id).let { held(Camera(scale, view.width / 2 - it.x * scale, view.height / 2 - (it.y + sizes.height / 2) * scale)) }
    fun whole() = Camera(fit, (view.width - tree.width * fit) / 2, (view.height - tree.height * fit) / 2)
    var all by remember { mutableStateOf(false) }
    /** All of it when names can still be read, and otherwise the part around one person. */
    fun start() = if (all || (fit >= READABLE && focus == null)) whole() else if (fit >= READABLE) around(focus!!, maxOf(fit, 0.9f)) else around(focus ?: ME, 0.8f)

    var camera by remember { mutableStateOf<Camera?>(null) }
    var moved by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var known by remember { mutableStateOf(spots) }
    var before by remember { mutableStateOf(spots) }
    val change = remember { Animatable(0f) }
    fun glide(to: Camera) { val from = camera ?: return; moving?.cancel(); moving = scope.launch { Animatable(0f).animateTo(1f, tween(350)) { camera = Camera(from.scale + (to.scale - from.scale) * value, from.x + (to.x - from.x) * value, from.y + (to.y - from.y) * value) } } }

    LaunchedEffect(tree, view) {
        if (view.width == 0) return@LaunchedEffect
        val now = camera
        if (now == null || !moved) { if (now == null) camera = start() else glide(start()) }
        else {
            // The person last looked at stays where they are while the tree makes room.
            val at = (selected ?: ME).let { id -> spots[id]?.let { new -> known[id]?.let { old -> new to old } } }
            camera = held(if (at == null) now else now.copy(x = now.x + (at.second.x - at.first.x) * now.scale, y = now.y + (at.second.y - at.first.y) * now.scale))
        }
        if (known !== spots || change.value == 0f) { before = known; known = spots; change.snapTo(0f); change.animateTo(1f, tween(450)) }
    }

    val cam = camera
    val said = stringResource(R.string.family_picture)
    Box(modifier.fillMaxWidth().clipToBounds().onSizeChanged { view = it }.semantics { contentDescription = said }
        .pointerInput(tree) {
            detectTransformGestures { center, pan, zoom, _ ->
                val c = camera ?: return@detectTransformGestures
                moving?.cancel(); moved = true; all = false
                val scale = (c.scale * zoom).coerceIn(minOf(fit, READABLE) * 0.9f, 1.8f); val by = scale / c.scale
                camera = held(Camera(scale, center.x - (center.x - c.x) * by + pan.x, center.y - (center.y - c.y) * by + pan.y))
            }
        }
        .pointerInput(tree) {
            detectTapGestures(onDoubleTap = { p ->
                val c = camera ?: return@detectTapGestures
                if (c.scale > 0.95f) { moved = false; all = true; glide(whole()) }
                else { moved = true; all = false; val by = 1.2f / c.scale; glide(held(Camera(1.2f, p.x - (p.x - c.x) * by, p.y - (p.y - c.y) * by))) }
            })
        }
    ) {
        if (cam != null) {
            val near = selected
            Layout(
                { tree.spots.forEach { key(it.id) { MemberCard(it.id, kin[it.id], it.id == selected || (selected == null && it.id == focus)) { onTap(it.id) } } } },
                Modifier.graphicsLayer { transformOrigin = TransformOrigin(0f, 0f); camera?.let { scaleX = it.scale; scaleY = it.scale; translationX = it.x; translationY = it.y } }
                    .drawBehind {
                        val bend = PathEffect.cornerPathEffect(12.dp.toPx())
                        fun draw(lines: List<TreeLine>, color: androidx.compose.ui.graphics.Color, width: Float) = lines.forEach { l ->
                            val path = Path().apply { l.points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) } }
                            drawPath(path, color, change.value, Stroke(width, cap = StrokeCap.Round, pathEffect = bend))
                        }
                        draw(tree.lines, colors.outline, 2.dp.toPx())
                        if (near != null) draw(tree.lines.filter { near in it.people }, colors.primary, 3.dp.toPx())
                    },
            ) { cards, _ ->
                val card = Constraints.fixed(sizes.width.roundToInt(), sizes.height.roundToInt())
                val placed = cards.map { it.measure(card) }
                // The tree is often larger than the screen, so it takes no room itself.
                layout(0, 0) {
                    placed.forEachIndexed { i, p ->
                        val to = tree.spots[i]; val from = before[to.id]; val t = change.value
                        val x = (from?.x ?: to.x).let { it + (to.x - it) * t }; val y = (from?.y ?: to.y).let { it + (to.y - it) * t }
                        p.placeWithLayer((x - sizes.width / 2).roundToInt(), y.roundToInt()) { if (from == null) { alpha = t; scaleX = 0.8f + 0.2f * t; scaleY = scaleX } }
                    }
                }
            }
        }
        AnimatedVisibility(moved || (cam != null && cam.scale - fit > 0.01f), Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp), enter = fadeIn(), exit = fadeOut()) {
            ActionTile(Icons.Rounded.CenterFocusStrong, stringResource(R.string.family_fit)) { moved = false; all = true; glide(whole()) }
        }
    }
}

/** Below this size names in the tree are hard to read. */
private const val READABLE = 0.6f

/** A person in the tree. It fills as days pass, like the bars on the other screens. */
@Composable
private fun MemberCard(id: String, kin: Kin?, marked: Boolean, onTap: () -> Unit) {
    val c = LocalData.current.contact(id)
    val rules = LocalRules.current
    val colors = MaterialTheme.colorScheme
    val late = c != null && rules.isLate(c)
    val full by animateFloatAsState(if (c == null || late) 1f else rules.fill(c), tween(450), label = "card")
    val fill = if (c == null) colors.primary else if (late) colors.tertiaryContainer else colors.primaryContainer
    val track = colors.surfaceContainerLow
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val taps = remember { MutableInteractionSource() }
    val ink = if (c == null) colors.onPrimary else if (late) colors.onTertiaryContainer else colors.onSurface
    Row(
        Modifier.pressed(taps).clip(MaterialTheme.shapes.medium).drawBehind {
            drawRect(track)
            val w = size.width * full
            if (w > 0f) drawRoundRect(fill, Offset(if (rtl) size.width - w else 0f, 0f), Size(w, size.height), CornerRadius(16.dp.toPx()))
        }.then(if (marked) Modifier.border(3.dp, colors.primary, MaterialTheme.shapes.medium) else Modifier)
            .clickable(taps, ripple(), onClick = onTap).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(nameOf(id), style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (c != null) Text(kinName(kin), style = MaterialTheme.typography.labelMedium, color = if (late) ink else colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (c != null && c.photo.isNotEmpty() && LocalDensity.current.fontScale <= 1.3f) { Spacer(Modifier.width(8.dp)); Photo(c, 32.dp) }
    }
}

/** The same people as rows, for those who read with a screen reader or large text, and the start of an empty tree. */
@Composable
private fun FamilyList(family: Family, kin: Map<String, Kin?>, waiting: List<String>, onTap: (String) -> Unit, onPlace: (String) -> Unit, onStart: (String) -> Unit) =
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val data = LocalData.current
        LazyColumn(Modifier.widthIn(max = MaxContentWidth).fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = EndSpace)) {
            if (family.members.size == 1) item("start") {
                TitledPanel(stringResource(R.string.family_start_title)) {
                    Text(stringResource(R.string.family_start_text), CardPadding, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TieTiles(CardPadding.padding(top = 16.dp, bottom = 8.dp), onStart)
                }
            } else cardItems("family", family.members.sortedWith(compareBy({ kin[it]?.ordinal ?: 99 }, { data.contact(it)?.name?.lowercase() })), { it }, title = { CardTitle(stringResource(R.string.family_group)) }) { id ->
                ItemRow(nameOf(id), detail = if (id == ME) null else kinName(kin[id]), onClick = { onTap(id) }, trailing = data.contact(id)?.let { photoOf(it) })
            }
            if (waiting.isNotEmpty()) cardItems("waiting", waiting, { it }, title = { CardTitle(stringResource(R.string.family_waiting)) }) { id ->
                ItemRow(nameOf(id), onClick = { onPlace(id) }, trailing = { Icon(Icons.Rounded.Add, stringResource(R.string.family_place_save), tint = MaterialTheme.colorScheme.primary) })
            }
        }
    }

/** Parent, partner, sibling and child as equal tiles with their word below. */
@Composable
private fun TieTiles(modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    val inRow = if (LocalDensity.current.fontScale > 1.3f) 2 else 4
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ties.chunked(inRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { t ->
                    val taps = remember { MutableInteractionSource() }
                    Column(
                        Modifier.weight(1f).pressed(taps).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.secondaryContainer).clickable(taps, ripple()) { onPick(t.key) }.padding(horizontal = 4.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(t.icon, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        Text(stringResource(t.label), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer, textAlign = TextAlign.Center, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** One person of the tree: their page, who can be added to them, and the links that hold them in place. */
@Composable
private fun MemberSheet(id: String, family: Family, kin: Kin?, onClose: () -> Unit, onAdd: (String) -> Unit) {
    val data = LocalData.current
    val nav = LocalNav.current
    val app = LocalApp.current
    val context = LocalContext.current
    val c = data.contact(id)
    Sheet(onClose) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SheetTitle(nameOf(id))
                if (c != null) Text(kinName(kin) + " · " + sinceTalk(c), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (c != null && c.phone.isNotBlank()) { Spacer(Modifier.width(8.dp)); ActionTile(Icons.Rounded.Call, stringResource(R.string.call_name, c.name), strong = LocalRules.current.isLate(c)) { nav.report(callPerson(context, app, c), context) } }
            if (c != null) { Spacer(Modifier.width(8.dp)); ActionTile(Icons.Rounded.Person, stringResource(R.string.family_open)) { onClose(); nav.open(Route.Person(id)) } }
        }
        Text(stringResource(R.string.family_add), Modifier.padding(top = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TieTiles(onPick = onAdd)
        val links = family.links.filter { it.a == id || it.b == id }
        if (links.isNotEmpty()) {
            Text(stringResource(R.string.family_links), Modifier.padding(top = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column { links.forEach { l ->
                val other = nameOf(if (l.a == id) l.b else l.a)
                ItemRow(other, detail = stringResource(tie(if (l.type == "parent" && l.a == id) "child" else l.type).label), trailing = {
                    IconButton({ app.run({ nav.say(it) }) { delete(l, other) } }) { Icon(Icons.Rounded.LinkOff, stringResource(R.string.family_remove, other)) }
                })
            } }
        }
    }
}

/** Chooses one of [people], or with [onNew] a new person by typing a name. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChooseSheet(title: String, people: List<String>, onClose: () -> Unit, onNew: ((String) -> Unit)?, onPick: (String) -> Unit) {
    val data = LocalData.current
    val you = stringResource(R.string.family_you)
    var q by rememberSaveable { mutableStateOf("") }
    val typed = q.trim()
    val list = remember(typed, people) { people.filter { id -> typed.isEmpty() || (data.contact(id)?.let { it.name + " " + it.nick } ?: you).contains(typed, true) } }
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f).padding(horizontal = 16.dp).imePadding()) {
            SheetTitle(title)
            TextBox(q, { q = it }, stringResource(if (onNew != null) R.string.family_name else R.string.search_people), Modifier.padding(top = 12.dp), maxLength = 80)
            LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
                if (onNew != null) item("new") {
                    if (typed.isEmpty()) Text(stringResource(R.string.family_type), Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else ItemRow(stringResource(R.string.family_new, typed), detail = stringResource(R.string.family_new_detail), onClick = { onNew(typed) }, leading = { IconTile(Icons.Rounded.PersonAdd) })
                }
                items(list, { it }) { id -> ItemRow(nameOf(id), onClick = { onPick(id) }, trailing = data.contact(id)?.let { photoOf(it) }) }
                item { Spacer(Modifier.navigationBarsPadding().height(16.dp)) }
            }
        }
    }
}

/** Puts someone from the Family category into the tree. */
@Composable
private fun PlaceSheet(id: String, family: Family, onClose: () -> Unit, onSave: (String, String) -> Unit) {
    var link by rememberSaveable(id) { mutableStateOf("parent") }
    var of by rememberSaveable(id) { mutableStateOf(ME) }
    var choosing by rememberSaveable(id) { mutableStateOf(false) }
    if (choosing) return ChooseSheet(stringResource(R.string.family_place_choose), family.members.toList(), { choosing = false }, null) { of = it; choosing = false }
    val fits = family.canAdd(of, link, id)
    Sheet(onClose) {
        SheetTitle(stringResource(R.string.family_place, nameOf(id)))
        Text(stringResource(R.string.family_place_is), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Choices(ties, tie(link), { stringResource(it.label) }, { link = it.key })
        PickBox(nameOf(of), stringResource(R.string.family_place_of), { choosing = true }, Modifier, if (fits) null else stringResource(R.string.family_place_conflict)) { Icon(Icons.Rounded.PersonSearch, null) }
        MainButton(stringResource(R.string.family_place_save), { onSave(of, link) }, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = fits)
    }
}
