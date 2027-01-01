package io.github.vedarathna.sociallink.ui.kit

import androidx.compose.foundation.border
import androidx.compose.ui.semantics.selected
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.data.Contact
import io.github.vedarathna.sociallink.ui.nav.*

/** "34 days ago", "Today", or that no talk was logged. */
@Composable
fun sinceTalk(c: Contact): String = LocalData.current.lastTalked(c.id)?.let { relativeDay(it) } ?: stringResource(Res.string.no_talk)

/**
 * A person as a bar with their name on it. It fills as days pass, in the colour of the person's group. When it is time to call it is dark, with a call button.
 * [detail] replaces the days since the last talk, and [menu] adds a button before the call button. [flush] is for bars next to each other, and [plain] for a list that is not about the days: the whole bar has the colour of the group.
 */
@Composable
fun PersonBar(c: Contact, modifier: Modifier = Modifier, detail: String? = null, menu: (@Composable () -> Unit)? = null, chosen: Boolean = false, flush: Boolean = false, plain: Boolean = false, onClick: () -> Unit) {
    val rules = LocalRules.current
    val app = LocalApp.current
    val nav = LocalNav.current
    val colors = MaterialTheme.colorScheme
    val late = !plain && rules.isLate(c) && !c.archived
    // The bars fill as the page opens.
    val arrives = rememberArrives()
    var filled by remember { mutableStateOf(!arrives) }
    LaunchedEffect(Unit) { filled = true }
    val full by animateFloatAsState(if (!filled) 0f else if (late || plain) 1f else rules.fill(c), tween(450), label = "bar")
    val block = LocalBlock.current
    val own = rules.topCat(c).color
    val fill = if (late) colors.primary else if (block != null) lerp(block, Color.White, 0.62f) else own.quiet(strong = true)
    val track = if (late) colors.primary else if (block != null) lerp(block, Color.White, 0.32f) else own.quiet()
    val ink = if (late) colors.onPrimary else colors.onSurface
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val taps = remember { MutableInteractionSource() }
    val said = stringResource(if (late) Res.string.bar_time_to_call else Res.string.bar_fine)
    val call = { nav.call(app, c) }
    val log = { nav.log(LogRequest(listOf(c.id))) }
    val callText = stringResource(Res.string.call); val logText = stringResource(Res.string.log_a_talk); val quickText = stringResource(Res.string.quick_menu); val starText = stringResource(Res.string.star_on)
    val reachable = c.phone.isNotBlank()
    val large = io.github.vedarathna.sociallink.ui.kit.roomy
    Swipes(modifier.padding(horizontal = if (flush) 4.dp else 10.dp, vertical = 4.dp), if (reachable) Swipe(callIcon, callText, call) else null, Swipe(Icons.Rounded.Check, logText, log)) { Row(
        Modifier.pressed(taps, 0.985f).fillMaxWidth().clip(MaterialTheme.shapes.medium)
            .drawBehind {
                drawRect(track)
                val w = size.width * full
                if (w > 0f) drawRoundRect(fill, Offset(if (rtl) size.width - w else 0f, 0f), Size(w, size.height), CornerRadius(16.dp.toPx()))
            }
            .combinedClickable(taps, ripple(), onLongClickLabel = quickText, onLongClick = { nav.quick = c.id }, onClick = onClick)
            // A mouse opens the quick menu with its right button. In a large window the person who is open has an outline.
            .then(if (large) Modifier.rightClick { nav.quick = c.id } else Modifier)
            .then(if (chosen) Modifier.border(3.dp, if (late) own else colors.primary, MaterialTheme.shapes.medium).semantics { selected = true } else Modifier)
            .semantics { customActions = listOfNotNull(if (reachable) CustomAccessibilityAction(callText) { call(); true } else null, CustomAccessibilityAction(logText) { log(); true }) }
            .heightIn(min = 64.dp).padding(start = 12.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp).semantics { stateDescription = said }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium, color = ink, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (c.star) Icon(Icons.Rounded.Star, starText, Modifier.padding(start = 6.dp).size(16.dp), tint = ink)
            }
            Text(detail ?: sinceTalk(c), style = if (late) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium, color = if (late) ink.copy(alpha = 0.82f) else colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        // On a narrow phone or with large text the name needs the room more than the photo.
        val roomy = windowWidth >= 360 && LocalDensity.current.fontScale <= 1.3f
        if (roomy || (menu == null && !late)) photoOf(c)?.let { Spacer(Modifier.width(8.dp)); it(); Spacer(Modifier.width(8.dp)) }
        if (menu != null) CompositionLocalProvider(LocalContentColor provides ink) { menu() }
        if (late && c.phone.isNotBlank()) ActionTile(callIcon, stringResource(Res.string.call_name, c.name), fill = own, ink = BlockInk, onClick = call)
    } }
}

class Swipe(val icon: ImageVector, val label: String, val run: () -> Unit)

/**
 * Lets a row be pulled sideways to do something: [right] when it is pulled to the right, [left] when it is pulled to the left.
 * The row always comes back. A buzz and a stronger colour say when letting go will do it.
 */
@Composable
fun Swipes(modifier: Modifier, right: Swipe?, left: Swipe, shape: androidx.compose.ui.graphics.Shape = MaterialTheme.shapes.medium, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    val shift = remember { Animatable(0f) }
    val density = LocalDensity.current
    val enough = with(density) { 88.dp.toPx() }
    val most = with(density) { 120.dp.toPx() }
    var armed by remember { mutableStateOf(false) }
    val now by rememberUpdatedState(right to left)
    val drag = rememberDraggableState { by ->
        val next = (shift.value + by).coerceIn(-most, if (now.first == null) 0f else most)
        if ((abs(next) >= enough) != armed) { armed = !armed; buzz.tick() }
        scope.launch { shift.snapTo(next) }
    }
    Box(modifier.fillMaxWidth().clip(shape).draggable(drag, Orientation.Horizontal, onDragStopped = {
        val act = if (!armed) null else if (shift.value > 0) now.first else now.second
        armed = false
        act?.run?.invoke()
        shift.animateTo(0f, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow))
    }), propagateMinConstraints = true) {
        val side = if (shift.value > 0) right else if (shift.value < 0) left else null
        if (side != null) Row(
            Modifier.matchParentSize().clip(shape).background(if (armed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 16.dp).clearAndSetSemantics {},
            if (side === right) Arrangement.Absolute.Left else Arrangement.Absolute.Right, Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(LocalContentColor provides if (armed) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer) {
                Column(Modifier.width(80.dp), horizontalAlignment = Alignment.CenterHorizontally) { Icon(side.icon, null); Text(side.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
        Box(Modifier.absoluteOffset { IntOffset(shift.value.roundToInt(), 0) }, propagateMinConstraints = true) { content() }
    }
}

/** Says why a call or message could not be opened. */
fun Nav.report(result: ContactResult) = when (result) {
    ContactResult.OPENED -> Unit
    ContactResult.NO_APP -> say(text(Res.string.no_app))
    ContactResult.UNCLEAR_NUMBER -> say(text(Res.string.unclear_number))
}

/** One person's days as a bar. Past the goal, the goal becomes a line and the days after it get the colour of "time to call". [color] is that of the person's group. */
@Composable
fun GoalBar(days: Int, goal: Int, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primaryContainer, over: Color = MaterialTheme.colorScheme.tertiaryContainer) {
    val colors = MaterialTheme.colorScheme
    val late = days > goal
    // The bar fills when the page opens, and again when a talk is logged.
    var ready by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { ready = true }
    val part by animateFloatAsState(if (!ready) 0f else if (late) goal.toFloat() / days else days.toFloat() / goal, tween(500), label = "goal")
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Spacer(modifier.fillMaxWidth().height(20.dp).clip(MaterialTheme.shapes.medium).drawBehind {
        drawRect(if (late) over else colors.surfaceVariant)
        val w = size.width * part
        val x = if (rtl) size.width - w else 0f
        if (late) {
            drawRect(color, Offset(x, 0f), Size(w, size.height))
            val line = 3.dp.toPx()
            drawRect(colors.background, Offset(((if (rtl) size.width - w else w) - line / 2).coerceIn(0f, size.width - line), 0f), Size(line, size.height))
        } else drawRoundRect(color, Offset(x, 0f), Size(w, size.height), CornerRadius(16.dp.toPx()))
    })
}
