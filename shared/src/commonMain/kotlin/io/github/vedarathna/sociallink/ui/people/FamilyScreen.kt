package io.github.vedarathna.sociallink.ui.people

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.input.pointer.PointerEventType
import kotlin.math.abs
import kotlin.math.pow
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.indication
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.background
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.StringResource
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.data.Cat
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.rules.*
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The ways to add someone, as they are saved, with a word and an icon for each. */
private class Tie(val key: String, val label: StringResource, val icon: ImageVector, val yours: StringResource, val theirs: StringResource)
private val ties = listOf(
    Tie("parent", Res.string.family_add_parent, Icons.Rounded.SupervisorAccount, Res.string.family_your_parent, Res.string.family_their_parent),
    Tie("spouse", Res.string.family_add_spouse, Icons.Rounded.Favorite, Res.string.family_your_spouse, Res.string.family_their_spouse),
    Tie("sibling", Res.string.family_add_sibling, Icons.Rounded.People, Res.string.family_your_sibling, Res.string.family_their_sibling),
    Tie("child", Res.string.family_add_child, Icons.Rounded.ChildCare, Res.string.family_your_child, Res.string.family_their_child),
)
private fun tie(key: String) = ties.first { it.key == key }

@Composable internal fun nameOf(id: String): String = LocalData.current.contact(id)?.name ?: stringResource(Res.string.family_you)
@Composable private fun tieTitle(key: String, of: String) = if (of == ME) stringResource(tie(key).yours) else stringResource(tie(key).theirs, nameOf(of))

@Composable
internal fun kinName(kin: Kin?): String = stringResource(when (kin) {
    Kin.YOU -> Res.string.family_you; Kin.PARTNER -> Res.string.kin_partner; Kin.PARENT -> Res.string.kin_parent; Kin.CHILD -> Res.string.kin_child; Kin.SIBLING -> Res.string.kin_sibling
    Kin.GRANDPARENT -> Res.string.kin_grandparent; Kin.GRANDCHILD -> Res.string.kin_grandchild; Kin.GREAT_GRANDPARENT -> Res.string.kin_great_grandparent; Kin.GREAT_GRANDCHILD -> Res.string.kin_great_grandchild
    Kin.AUNT_UNCLE -> Res.string.kin_aunt_uncle; Kin.NIECE_NEPHEW -> Res.string.kin_niece_nephew; Kin.COUSIN -> Res.string.kin_cousin; Kin.PARENT_IN_LAW -> Res.string.kin_parent_in_law
    Kin.SIBLING_IN_LAW -> Res.string.kin_sibling_in_law; Kin.CHILD_IN_LAW -> Res.string.kin_child_in_law; Kin.STEP_PARENT -> Res.string.kin_step_parent; Kin.RELATIVE -> Res.string.kin_relative
    null -> Res.string.kin_none
})

/** Brothers and sisters stand in order of age when birthdays with a year are known. */
internal fun ageOrder(s: Snapshot): (String) -> Long = { id -> s.contact(id)?.birthday?.takeIf { it.year > 1900 }?.toEpochDays() ?: Long.MAX_VALUE }

/** The family as a tree that can be moved and zoomed, or as a list. Tapping someone shows what can be added to them. */
@Composable
fun FamilyScreen(focus: String?) {
    val data = LocalData.current
    val nav = LocalNav.current
    val app = LocalApp.current
    // Every save and sync brings new data. The tree is only made again when the family itself is different, so it does not move or blink.
    val links = remember(data) { data.relations.filter { it.type in Family.PLACING }.map { listOf(it.id, it.a, it.b, it.type) }.toSet() to data.contacts.map { it.id }.toSet() }
    val family = remember(links) { Family.of(data) }
    val kin = remember(family) { family.members.associateWith { family.kin(it) } }
    val waiting = remember(family, data) { data.contacts.filter { Cat.FAMILY in it.cats && !it.archived && it.id !in family.members } }
    var asList by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    /** What is being added to [selected]. */
    var adding by rememberSaveable { mutableStateOf<String?>(null) }
    var placing by rememberSaveable { mutableStateOf<String?>(null) }
    var saving by rememberSaveable { mutableStateOf(false) }
    fun add(of: String, link: String, id: String?, name: String) { selected = null; adding = null; placing = null; app.run({ nav.say(it) }) { addRelative(of, link, id, name) } }

    BackHandler(asList) { asList = false }
    val large = roomy
    val drawn = family.members.size > 1 && !asList
    // The tree uses all of a large window, so its title and the strip below start at the left edge.
    Page(if (drawn) WholeWindow else OneColumn) { Column(Modifier.fillMaxSize()) {
        ScreenBar(stringResource(Res.string.family_title), if (family.members.size > 1) stringResource(if (large) Res.string.computer_family_hint else Res.string.family_hint) else null, onBack = { nav.back() }) {
            if (family.members.size > 1) IconButton({ saving = true }) { Icon(Icons.Rounded.SaveAlt, stringResource(Res.string.tree_save)) }
            if (family.members.size > 1) IconButton({ asList = !asList }) {
                Icon(if (asList) Icons.Rounded.AccountTree else Icons.AutoMirrored.Rounded.List, stringResource(if (asList) Res.string.family_show_tree else Res.string.family_show_list))
            }
        }
        if (family.members.size == 1 || asList) FamilyList(family, kin, waiting.map { it.id }, { selected = it }, { placing = it }) { selected = ME; adding = it }
        else {
            Tree(family, kin, focus?.takeIf { it in family.members }, selected, Modifier.weight(1f)) { selected = it }
            if (waiting.isNotEmpty()) Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow).navigationBarsPadding().padding(vertical = if (large) 16.dp else 8.dp)) {
                val side = if (large) pageMargin else 16.dp
                Text(stringResource(Res.string.family_waiting), Modifier.padding(horizontal = side, vertical = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val chips: @Composable () -> Unit = { waiting.forEach { c -> SuggestionChip({ placing = c.id }, { Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.heightIn(min = if (large) 40.dp else 48.dp), icon = { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)) }) } }
                // A mouse cannot push a row sideways, so there the names go on to the next line.
                @OptIn(ExperimentalLayoutApi::class)
                if (large) FlowRow(Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState()).padding(horizontal = side), horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
                else Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = side), horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
            }
        }
    } }

    if (saving) SaveFamilySheet(family, kin) { saving = false }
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
    // Name plates grow with the text size of the phone.
    val text = density.fontScale.coerceIn(1f, 2f)
    val sizes = remember(density) { with(density) { TreeSizes((104 * (1 + (text - 1) * 0.7f)).dp.toPx(), (PORTRAIT - 4 + 66 * text).dp.toPx(), 12.dp.toPx(), 8.dp.toPx(), 56.dp.toPx(), 12.dp.toPx(), (PORTRAIT / 2).dp.toPx()) } }
    val ages = remember(data, family) { ageOrder(data).let { age -> family.members.associateWith(age) } }
    val tree = remember(family, sizes, ages) { layoutFamily(family, sizes) { ages[it] ?: Long.MAX_VALUE } }
    val spots = remember(tree) { tree.spots.associateBy { it.id } }
    val branches = remember(tree, density) { tree.lines.mapIndexed { i, l -> Branch(l, i, density.density) } }
    // A heart joins partners. Two parents who are not partners have only the branch between them.
    val couples = remember(tree) { tree.lines.filter { l -> l.points.size == 2 && l.people.first().let { a -> l.people.any { it in family.partnersOf(a) } } } }

    var view by remember { mutableStateOf(IntSize.Zero) }
    val pad = with(density) { 16.dp.toPx() }
    fun held(c: Camera): Camera {
        fun hold(at: Float, room: Float, long: Float) = (room - long - pad).let { at.coerceIn(minOf(pad, it), maxOf(pad, it)) }
        return c.copy(x = hold(c.x, view.width.toFloat(), tree.width * c.scale), y = hold(c.y, view.height.toFloat(), tree.height * c.scale))
    }
    // A large window shows a small family larger, so that it does not sit lost in the middle.
    val large = roomy
    val fit = if (view.width == 0) 1f else minOf((view.width - pad * 2) / tree.width, (view.height - pad * 2) / tree.height, if (large) 1.3f else 1f)
    fun around(id: String, scale: Float): Camera = spots.getValue(id).let { held(Camera(scale, view.width / 2 - it.x * scale, view.height / 2 - (it.y + sizes.height / 2) * scale)) }
    fun whole() = Camera(fit, (view.width - tree.width * fit) / 2, (view.height - tree.height * fit) / 2)
    var all by remember { mutableStateOf(false) }
    /** All of it when names can still be read, and otherwise the part around one person. */
    fun start() = if (all || (fit >= READABLE && focus == null)) whole() else if (fit >= READABLE) around(focus!!, maxOf(fit, 0.9f)) else around(focus ?: ME, 0.8f)

    var camera by remember { mutableStateOf<Camera?>(null) }
    var moved by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    /** The tree that the camera was last set for, and the one that [change] starts from. Null = nothing was shown yet. */
    var known by remember { mutableStateOf(spots) }
    var before by remember { mutableStateOf<TreeLayout?>(null) }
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
        known = spots
    }
    // On its own, so that a new screen size can never stop it halfway and leave the branches faint.
    val old = remember { arrayOf<TreeLayout?>(null) }
    LaunchedEffect(tree) {
        before = old[0]; old[0] = tree
        change.snapTo(0f); change.animateTo(1f, tween(450))
        before = tree
    }
    // Branches that were there before stay as they are. Only new ones grow in.
    val stay = remember(before) { before?.lines.orEmpty().map { it.people to it.points }.toSet() }
    val from = remember(before) { before?.spots.orEmpty().associateBy { it.id } }

    /** Zooms by [zoom] with the point [center] staying put, then moves by [pan]. */
    fun move(center: Offset, pan: Offset, zoom: Float) {
        val c = camera ?: return
        moving?.cancel(); moved = true; all = false
        val scale = (c.scale * zoom).coerceIn(minOf(fit, READABLE) * 0.9f, 1.8f); val by = scale / c.scale
        camera = held(Camera(scale, center.x - (center.x - c.x) * by + pan.x, center.y - (center.y - c.y) * by + pan.y))
    }

    val cam = camera
    val said = stringResource(Res.string.family_picture)
    Box(modifier.fillMaxWidth().clipToBounds().onSizeChanged { view = it }.semantics { contentDescription = said }
        .pointerInput(tree, view) {
            detectTransformGestures { center, pan, zoom, _ -> move(center, pan, zoom) }
        }
        // The wheel of a mouse zooms where the pointer is. Sideways, as with Shift or a touchpad, it moves the tree.
        .pointerInput(tree, view, large) {
            if (large) awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent()
                    if (e.type != PointerEventType.Scroll) continue
                    val at = e.changes.first()
                    val d = at.scrollDelta
                    if (abs(d.x) > abs(d.y)) move(at.position, Offset(-d.x * 48.dp.toPx(), 0f), 1f)
                    else move(at.position, Offset.Zero, 1.1f.pow(-d.y.coerceIn(-3f, 3f)))
                    e.changes.forEach { it.consume() }
                }
            }
        }
        .pointerInput(tree, view) {
            detectTapGestures(onDoubleTap = { p ->
                val c = camera ?: return@detectTapGestures
                if (c.scale > if (large) fit * 1.05f else 0.95f) { moved = false; all = true; glide(whole()) }
                else { moved = true; all = false; val to = if (large) 1.6f else 1.2f; val by = to / c.scale; glide(held(Camera(to, p.x - (p.x - c.x) * by, p.y - (p.y - c.y) * by))) }
            })
        }
    ) {
        if (cam != null) {
            val near = selected
            // The branches are drawn on the whole view. Drawn on the tree itself, which takes no room, a phone may leave them out once its corner is off the screen.
            Spacer(Modifier.fillMaxSize().drawBehind {
                val c = camera ?: return@drawBehind
                // Mixed with the background instead of see-through, so branches that share a trunk do not show where they overlap.
                fun draw(b: Branch, wood: Color, leaves: Color) { drawPath(b.wood, wood); drawPath(b.leaves, leaves) }
                withTransform({ translate(c.x, c.y); scale(c.scale, c.scale, Offset.Zero) }) {
                    branches.forEachIndexed { i, b ->
                        val seen = if (tree.lines[i].let { it.people to it.points } in stay) 1f else change.value
                        draw(b, lerp(colors.background, colors.primary, 0.42f * seen), lerp(colors.background, colors.primary, 0.68f * seen))
                    }
                    if (near != null) branches.forEach { if (near in it.people) draw(it, colors.primary, colors.primary) }
                }
            })
            Layout(
                {
                    tree.spots.forEach { key(it.id) { MemberCard(it.id, kin[it.id], it.id == selected || (selected == null && it.id == focus)) { onTap(it.id) } } }
                    couples.forEach { Icon(Icons.Rounded.Favorite, null, tint = colors.primary) }
                },
                Modifier.graphicsLayer { transformOrigin = TransformOrigin(0f, 0f); camera?.let { scaleX = it.scale; scaleY = it.scale; translationX = it.x; translationY = it.y } },
            ) { cards, _ ->
                val card = Constraints.fixed(sizes.width.roundToInt(), sizes.height.roundToInt()); val heart = 18.dp.roundToPx()
                val placed = cards.take(tree.spots.size).map { it.measure(card) }
                val hearts = cards.drop(tree.spots.size).map { it.measure(Constraints.fixed(heart, heart)) }
                // The tree is often larger than the screen, so it takes no room itself.
                layout(0, 0) {
                    placed.forEachIndexed { i, p ->
                        val to = tree.spots[i]; val start = from[to.id]; val t = change.value
                        val x = (start?.x ?: to.x).let { it + (to.x - it) * t }; val y = (start?.y ?: to.y).let { it + (to.y - it) * t }
                        p.placeWithLayer((x - sizes.width / 2).roundToInt(), y.roundToInt()) { if (start == null) { alpha = t; scaleX = 0.8f + 0.2f * t; scaleY = scaleX } }
                    }
                    hearts.forEachIndexed { i, p -> val (a, b) = couples[i].points; p.placeWithLayer(((a.first + b.first - heart) / 2).roundToInt(), (a.second - heart / 2f).roundToInt()) { alpha = change.value } }
                }
            }
        }
        AnimatedVisibility(moved || (cam != null && cam.scale - fit > 0.01f), Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(if (large) 32.dp else 16.dp), enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.staysBelowMessages()) { ActionTile(Icons.Rounded.CenterFocusStrong, stringResource(Res.string.family_fit)) { moved = false; all = true; glide(whole()) } }
        }
    }
}

/** Wider than any window. */
private val WholeWindow = 10_000.dp

/** Below this size names in the tree are hard to read. */
private const val READABLE = 0.6f

/** How wide a portrait is, in dp. */
private const val PORTRAIT = 64

/** A connection as wood that gets thinner towards the child, with a few leaves. */
internal class Branch(line: TreeLine, number: Int, dp: Float) {
    val people = line.people
    val wood = Path()
    val leaves = Path()

    init {
        val p = line.points.map { Offset(it.first, it.second) }
        if (p.size == 2) { val half = 2.5f * dp; wood.addRect(Rect(minOf(p[0].x, p[1].x), p[0].y - half, maxOf(p[0].x, p[1].x), p[0].y + half)) }
        else {
            val start = p[1]; val a = p[2]; val b = p[3]; val end = p[4]
            fun at(t: Float): Offset { val u = 1 - t; return start * (u * u * u) + a * (3 * u * u * t) + b * (3 * u * t * t) + end * (t * t * t) }
            fun along(t: Float): Offset { val u = 1 - t; val d = (a - start) * (u * u) + (b - a) * (2 * u * t) + (end - b) * (t * t); return d.getDistance().let { if (it < 0.01f) Offset(0f, 1f) else d / it } }
            val thick = 4f * dp; val thin = 1.75f * dp
            val left = ArrayList<Offset>(); val right = ArrayList<Offset>()
            fun side(o: Offset, d: Offset, half: Float) { val n = Offset(-d.y, d.x) * half; left += o + n; right += o - n }
            if (p[0] != start) side(p[0], Offset(0f, 1f), thick)
            for (i in 0..STEPS) { val t = i / STEPS.toFloat(); side(at(t), along(t), thick + (thin - thick) * t) }
            (left + right.asReversed()).forEachIndexed { i, o -> if (i == 0) wood.moveTo(o.x, o.y) else wood.lineTo(o.x, o.y) }
            wood.close()
            // Leaves grow from both sides, leaning towards the child. Each branch has its own places, so a family does not look stamped.
            val places = if ((end - start).getDistance() > 110 * dp) listOf(0.36f, 0.56f, 0.78f) else listOf(0.45f, 0.72f)
            places.forEachIndexed { i, t0 ->
                val t = t0 + (number % 3 - 1) * 0.04f; val d = along(t); val turn = if ((i + number) % 2 == 0) 1f else -1f
                val n = Offset(-d.y, d.x) * turn; val long = (14f + (number + i) % 3 * 1.5f) * dp
                val root = at(t) + n * (thick + (thin - thick) * t) * 0.6f; val way = (d * 0.65f + n * 0.76f); val tip = root + way * long; val wide = Offset(-way.y, way.x) * (long * 0.42f); val mid = root + way * (long * 0.45f)
                leaves.moveTo(root.x, root.y); leaves.quadraticTo((mid + wide).x, (mid + wide).y, tip.x, tip.y); leaves.quadraticTo((mid - wide).x, (mid - wide).y, root.x, root.y); leaves.close()
            }
        }
    }
    private companion object { const val STEPS = 28 }
}

internal fun initials(name: String): String = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.let { w -> (w.take(1) + if (w.size > 1) w.takeLast(1) else emptyList()) }.joinToString("") { it.take(if (it[0].isHighSurrogate()) 2 else 1).uppercase() }

/** A person in the tree: a round portrait with a name plate. The ring around it closes as days pass, and is full when it is time to call. */
@Composable
private fun MemberCard(id: String, kin: Kin?, marked: Boolean, onTap: () -> Unit) {
    val c = LocalData.current.contact(id)
    val rules = LocalRules.current
    val colors = MaterialTheme.colorScheme
    val late = c != null && rules.isLate(c)
    val full by animateFloatAsState(if (c == null) 0f else if (late) 1f else rules.fill(c), tween(450), label = "ring")
    val taps = remember { MutableInteractionSource() }
    val said = if (c == null) "" else stringResource(if (late) Res.string.bar_time_to_call else Res.string.bar_fine)
    val face = if (c == null) colors.primary else if (late) colors.tertiaryContainer else colors.surfaceContainerLow
    val ink = if (c == null) colors.onPrimary else if (late) colors.onTertiaryContainer else colors.primary
    Column(
        Modifier.pressed(taps).clickable(taps, null, onClick = onTap).semantics(mergeDescendants = true) { stateDescription = said },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(PORTRAIT.dp).drawBehind {
                val line = 4.dp.toPx(); val at = Offset(line / 2, line / 2); val round = Size(size.width - line, size.height - line)
                if (marked) drawCircle(colors.primaryContainer, size.width / 2 + 6.dp.toPx())
                drawCircle(face)
                drawCircle(if (c == null) colors.primary else colors.surfaceVariant, size.width / 2 - line / 2, style = Stroke(line))
                if (full > 0f) drawArc(if (late) colors.tertiary else colors.primary, -90f, 360f * full, false, at, round, style = Stroke(line, cap = StrokeCap.Round))
            }.clip(CircleShape).indication(taps, ripple()),
            contentAlignment = Alignment.Center,
        ) {
            val photo = c?.photo?.takeIf { it.isNotEmpty() }?.let { rememberPhoto(it) }
            if (photo != null) Image(photo, null, Modifier.size((PORTRAIT - 12).dp).clip(CircleShape), contentScale = ContentScale.Crop)
            else if (c == null) Icon(Icons.Rounded.Person, null, Modifier.size(32.dp), tint = ink)
            // The letters are a picture of the name, which is read out below, so they keep their size.
            else Text(initials(c.name), Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge.copy(fontSize = with(LocalDensity.current) { 20.dp.toSp() }), color = ink, maxLines = 1)
        }
        Column(
            Modifier.offset(y = (-4).dp).clip(MaterialTheme.shapes.small).background(if (c == null) colors.primary else if (late) colors.tertiaryContainer else colors.surfaceContainerLow).padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(nameOf(id), style = MaterialTheme.typography.titleSmall.copy(lineHeight = 1.2.em), color = if (c == null || late) ink else colors.onSurface, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            // Long words such as "great-grandparent" get a little smaller instead of being cut off.
            val word = MaterialTheme.typography.labelMedium
            if (c != null) BasicText(kinName(kin), style = word.copy(color = if (late) ink else colors.onSurfaceVariant, textAlign = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(word.fontSize * 0.7f, word.fontSize, 0.5.sp))
        }
    }
}

/** The same people as rows, for those who read with a screen reader or large text, and the start of an empty tree. */
@Composable
private fun FamilyList(family: Family, kin: Map<String, Kin?>, waiting: List<String>, onTap: (String) -> Unit, onPlace: (String) -> Unit, onStart: (String) -> Unit) =
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val data = LocalData.current
        val state = rememberLazyListState()
        val room = if (roomy) pagePadding() else PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = EndSpace)
        LazyColumn((if (roomy) Modifier.pageWidth() else Modifier.widthIn(max = MaxContentWidth)).fillMaxSize(), state, contentPadding = room) {
            if (family.members.size == 1) item("start") {
                TitledPanel(stringResource(Res.string.family_start_title)) {
                    Text(stringResource(Res.string.family_start_text), CardPadding, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TieTiles(CardPadding.padding(top = 16.dp, bottom = 8.dp), onStart)
                }
            } else cardItems("family", family.members.sortedWith(compareBy({ kin[it]?.ordinal ?: 99 }, { data.contact(it)?.name?.lowercase() })), { it }, title = { CardTitle(stringResource(Res.string.family_group)) }) { id ->
                ItemRow(nameOf(id), detail = if (id == ME) null else kinName(kin[id]), onClick = { onTap(id) }, trailing = data.contact(id)?.let { photoOf(it) })
            }
            if (waiting.isNotEmpty()) cardItems("waiting", waiting, { it }, title = { CardTitle(stringResource(Res.string.family_waiting)) }) { id ->
                ItemRow(nameOf(id), onClick = { onPlace(id) }, trailing = { Icon(Icons.Rounded.Add, stringResource(Res.string.family_place_save), tint = MaterialTheme.colorScheme.primary) })
            }
        }
        if (roomy) ScrollBar(state, Modifier.align(Alignment.CenterEnd))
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
    val c = data.contact(id)
    Sheet(onClose) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SheetTitle(nameOf(id))
                if (c != null) Text(kinName(kin) + " · " + sinceTalk(c), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (c != null && c.phone.isNotBlank()) { Spacer(Modifier.width(8.dp)); ActionTile(callIcon, stringResource(Res.string.call_name, c.name), strong = LocalRules.current.isLate(c)) { nav.call(app, c) } }
            if (c != null) { Spacer(Modifier.width(8.dp)); ActionTile(Icons.Rounded.Person, stringResource(Res.string.family_open)) { onClose(); nav.open(Route.Person(id)) } }
        }
        Text(stringResource(Res.string.family_add), Modifier.padding(top = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TieTiles(onPick = onAdd)
        val links = family.links.filter { it.a == id || it.b == id }
        if (links.isNotEmpty()) {
            Text(stringResource(Res.string.family_links), Modifier.padding(top = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column { links.forEach { l ->
                val other = nameOf(if (l.a == id) l.b else l.a)
                ItemRow(other, detail = stringResource(tie(if (l.type == "parent" && l.a == id) "child" else l.type).label), trailing = {
                    IconButton({ app.run({ nav.say(it) }) { delete(l, other) } }) { Icon(Icons.Rounded.LinkOff, stringResource(Res.string.family_remove, other)) }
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
    val you = stringResource(Res.string.family_you)
    var q by rememberSaveable { mutableStateOf("") }
    val typed = q.trim()
    val list = remember(typed, people) { people.filter { id -> typed.isEmpty() || (data.contact(id)?.let { it.name + " " + it.nick } ?: you).contains(typed, true) } }
    Overlay(onClose) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f).padding(horizontal = 16.dp).imePadding()) {
            SheetTitle(title)
            TextBox(q, { q = it }, stringResource(if (onNew != null) Res.string.family_name else Res.string.search_people), Modifier.padding(top = 12.dp), maxLength = 80)
            LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
                if (onNew != null) item("new") {
                    if (typed.isEmpty()) Text(stringResource(Res.string.family_type), Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else ItemRow(stringResource(Res.string.family_new, typed), detail = stringResource(Res.string.family_new_detail), onClick = { onNew(typed) }, leading = { IconTile(Icons.Rounded.PersonAdd) })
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
    if (choosing) return ChooseSheet(stringResource(Res.string.family_place_choose), family.members.toList(), { choosing = false }, null) { of = it; choosing = false }
    val fits = family.canAdd(of, link, id)
    Sheet(onClose) {
        SheetTitle(stringResource(Res.string.family_place, nameOf(id)))
        Text(stringResource(Res.string.family_place_is), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Choices(ties, tie(link), { stringResource(it.label) }, { link = it.key })
        PickBox(nameOf(of), stringResource(Res.string.family_place_of), { choosing = true }, Modifier, if (fits) null else stringResource(Res.string.family_place_conflict)) { Icon(Icons.Rounded.PersonSearch, null) }
        MainButton(stringResource(Res.string.family_place_save), { onSave(of, link) }, if (roomy) Modifier.align(Alignment.End) else Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = fits)
    }
}
