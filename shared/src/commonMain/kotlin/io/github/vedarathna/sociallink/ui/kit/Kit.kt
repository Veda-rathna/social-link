package io.github.vedarathna.sociallink.ui.kit

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.focusable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.time.*
import io.github.vedarathna.sociallink.data.Cat
import io.github.vedarathna.sociallink.data.Contact
import io.github.vedarathna.sociallink.ui.nav.LocalNav
import kotlinx.datetime.LocalDate

/** Space kept at the end of lists, clear of the phone's own buttons. */
val EndSpace = 64.dp
/** The space between two cards. */
val CardGap = 12.dp
/** Text and forms stay readable on tablets. */
val MaxContentWidth = 640.dp

val Cat.color get() = Color(argb)

/**
 * A scrolling screen. [title] is large and bold. Pass [onBack] on every screen that is not one of the four tabs.
 * [content] adds list items; side padding of 16 dp is already applied.
 */
@Composable
fun ListScreen(
    title: String, modifier: Modifier = Modifier, subtitle: String? = null, onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}, state: LazyListState = rememberLazyListState(), content: LazyListScope.() -> Unit,
) = Column(modifier.fillMaxSize()) {
    if (onBack == null) TopOnTabTap(state)
    ScreenBar(title, subtitle, onBack, actions = actions)
    Box(Modifier.fillMaxSize().rise()) {
        LazyColumn(Modifier.fillMaxWidth().wrapContentWidth(pageSide).pageWidth().fillMaxSize(), state, contentPadding = pagePadding(), content = content)
        ScrollBar(state, Modifier.align(Alignment.CenterEnd))
    }
}

/** The bar at the top of a screen. Handles the status bar. */
@Composable
fun ScreenBar(title: String, subtitle: String? = null, onBack: (() -> Unit)? = null, margins: Pair<Dp, Dp>? = null, actions: @Composable RowScope.() -> Unit = {}) {
    // In a large window the bar is as wide as the page below it, and the arrow stands in the margin.
    // [margins] is for a large window where the two sides differ, as for a list beside a person.
    val large = roomy
    val (start, end) = margins ?: (pageStart to pageEnd)
    // Beside the list it was opened from, a page is closed with a cross and not with an arrow.
    val cross = large && onBack != null && LocalCloses.current
    Row((if (large) Modifier.fillMaxWidth().wrapContentWidth(pageSide).pageWidth().padding(start = start, end = end).padding(top = 16.dp) else Modifier).fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = if (large) 0.dp else if (onBack == null) 20.dp else 4.dp, end = if (large) 0.dp else 4.dp).heightIn(min = if (onBack == null) 72.dp else 64.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null && !cross) IconButton(onBack, if (large) Modifier.offset(x = (-12).dp) else Modifier) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.back)) }
        Column(Modifier.weight(1f).padding(vertical = 8.dp, horizontal = if (large || onBack == null) 0.dp else 4.dp)) {
            // The title of a tab gets smaller before it is cut off.
            if (onBack == null) BasicText(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall.copy(color = MaterialTheme.colorScheme.onBackground), maxLines = 1, overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(12.sp, MaterialTheme.typography.displaySmall.fontSize, 1.sp))
            else Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        actions()
        if (cross) CloseButton(onBack)
    }
}

/** Closes what is open beside a list or over the page. */
@Composable
fun CloseButton(onClose: () -> Unit, modifier: Modifier = Modifier) = IconButton(onClose, modifier) { Icon(Icons.Rounded.Close, stringResource(Res.string.close)) }

/** True when a screen is tall enough for a bar with its main button at the bottom, where a thumb reaches. A mouse finds it at the top. */
val roomForBottomButton @Composable get() = windowHeight >= 480 && !roomy

/** Tells the app where a button at the bottom is, so that a message like "Saved" appears above it. */
@Composable
fun Modifier.staysBelowMessages(): Modifier {
    val nav = LocalNav.current
    val key = remember { Any() }
    DisposableEffect(Unit) { onDispose { nav.bottoms.remove(key) } }
    return onGloballyPositioned { nav.bottoms[key] = it.positionInRoot().y }
}

/** Takes a tab's list back to the top when its tab is tapped again. */
@Composable
fun TopOnTabTap(state: LazyListState) {
    val taps = LocalNav.current.topTaps
    val before = remember { taps }
    LaunchedEffect(taps) { if (taps != before) state.animateScrollToItem(0) }
}

/** The main button of a screen in a bar at the bottom. It stays above the keyboard. */
@Composable
fun BottomButton(text: String, onClick: () -> Unit, enabled: Boolean = true) =
    Box(Modifier.staysBelowMessages().fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
        MainButton(text, onClick, Modifier.widthIn(max = MaxContentWidth).fillMaxWidth().heightIn(min = 56.dp), enabled = enabled)
    }

/**
 * A form: close on the left, fields in a scrolling column, and Save at the bottom. On a phone held sideways Save is at the top.
 * In a large window it is a window over the page it was opened from, see FormOverPage.
 */
@Composable
fun FormScreen(title: String, onClose: () -> Unit, onSave: () -> Unit, saveEnabled: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    if (roomy) return FormWindow(title, onClose, onSave, saveEnabled, content)
    Column(Modifier.fillMaxSize().imePadding()) {
        val low = roomForBottomButton
        Row(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(start = 4.dp, end = 12.dp).fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) { Icon(Icons.Rounded.Close, stringResource(Res.string.close)) }
            Text(title, Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() }, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!low) MainButton(stringResource(Res.string.save), onSave, enabled = saveEnabled)
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = MaxContentWidth).fillMaxSize().verticalScrollForm().padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 32.dp).then(if (low) Modifier else Modifier.navigationBarsPadding()), verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
        }
        if (low) BottomButton(stringResource(Res.string.save), onSave, saveEnabled)
    }
}

/** The form of a large window. It is as high as its fields, up to the height of the window, and Escape closes it like the cross does. */
@Composable
private fun FormWindow(title: String, onClose: () -> Unit, onSave: () -> Unit, saveEnabled: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val close by rememberUpdatedState(onClose)
    val focus = remember { FocusRequester() }
    // Keys only arrive where the focus is. A field that takes it by itself keeps it.
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Surface(
        Modifier.padding(32.dp).popIn().widthIn(max = MaxContentWidth).fillMaxWidth().heightIn(max = windowHeight.dp - 64.dp)
            .onKeyEvent { e -> (e.key == Key.Escape && e.type == KeyEventType.KeyDown).also { if (it) close() } }.focusRequester(focus).focusable(),
        shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 12.dp,
    ) {
        Column {
            Row(Modifier.padding(start = 24.dp, end = 12.dp, top = 12.dp).fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                CloseButton(onClose)
            }
            Column(Modifier.weight(1f, fill = false).verticalScrollForm().padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), Arrangement.End) { MainButton(stringResource(Res.string.save), onSave, Modifier.widthIn(min = 160.dp), enabled = saveEnabled) }
        }
    }
}

/** Small heading above a group of rows, with an optional action such as "See all". */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) =
    Row(modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (action != null) TextButton(onAction, Modifier.heightIn(min = 48.dp)) { Text(action) }
    }

/** The one main action on a screen. */
@Composable
fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) =
    PlainButton(text, onClick, modifier, icon, enabled, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)

/** Any other action. */
@Composable
fun SoftButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, danger: Boolean = false, enabled: Boolean = true) =
    PlainButton(text, onClick, modifier, icon, enabled, if (danger) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHighest, if (danger) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface)

@Composable
private fun PlainButton(text: String, onClick: () -> Unit, modifier: Modifier, icon: ImageVector?, enabled: Boolean, fill: Color, ink: Color) {
    val taps = remember { MutableInteractionSource() }
    Button(onClick, modifier.pressed(taps).heightIn(min = 48.dp), enabled, interactionSource = taps, shape = MaterialTheme.shapes.small, colors = ButtonDefaults.buttonColors(fill, ink), elevation = null, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The one action of a row as a square with an icon, so a column of them lines up. Holding it shows [label]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionTile(icon: ImageVector, label: String, strong: Boolean = false, onClick: () -> Unit) {
    val taps = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    TooltipBox(TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above), { PlainTooltip { Text(label) } }, rememberTooltipState()) {
        FilledIconButton(onClick, Modifier.pressed(taps, 0.9f).size(48.dp), shape = MaterialTheme.shapes.small, interactionSource = taps,
            colors = IconButtonDefaults.filledIconButtonColors(if (strong) colors.primary else colors.secondaryContainer, if (strong) colors.onPrimary else colors.onSecondaryContainer)) {
            Icon(icon, label, Modifier.size(22.dp))
        }
    }
}

/** An icon on a quiet square, at the start of a row. */
@Composable
fun IconTile(icon: ImageVector, tint: Color = MaterialTheme.colorScheme.primary) =
    Box(Modifier.size(40.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(22.dp), tint = tint) }

/** A day as a leaf of a calendar, at the start of a row: the number with the month under it. */
@Composable
fun DateTile(d: LocalDate) =
    Column(Modifier.widthIn(min = 48.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 4.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(d.day.toString(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1)
        Text(remember(d) { formatDate(d, "MMM") }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1)
    }

/** True inside a card, where rows keep to the card's own padding. */
private val LocalInCard = compositionLocalOf { false }

/** A plain card that holds things that belong together. */
@Composable
fun Panel(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(16.dp), content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(padding),
) { CompositionLocalProvider(LocalInCard provides true) { content() } }

/** A card with its heading inside. Rows reach the edges of the card, so anything else needs [CardPadding]. */
@Composable
fun TitledPanel(title: String, modifier: Modifier = Modifier, note: String? = null, urgent: Boolean = false, action: String? = null, onAction: () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) =
    Panel(modifier.padding(bottom = CardGap), PaddingValues(bottom = 8.dp)) { CardTitle(title, note, urgent, action, onAction); content() }

val CardPadding = Modifier.padding(horizontal = 16.dp)

/** The heading of a card, with a short count or one action on the right. */
@Composable
fun CardTitle(title: String, note: String? = null, urgent: Boolean = false, action: String? = null, onAction: () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = if (action == null) 16.dp else 4.dp, top = 8.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        if (note != null) Text(note, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.labelLarge, color = if (urgent) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant)
        if (action != null) TextButton(onAction, Modifier.heightIn(min = 48.dp)) { Text(action) }
    }

/**
 * One card made of many list items, so a long card still scrolls smoothly. [title] and [end] are optional first and last parts.
 * With [columns] from [pageColumns] a wide page shows that many rows next to each other.
 */
fun <T> LazyListScope.cardItems(
    name: String, list: List<T>, key: (T) -> String, title: (@Composable () -> Unit)? = null, end: (@Composable () -> Unit)? = null,
    divider: Boolean = true, columns: Int = 1, row: @Composable (T) -> Unit,
) {
    if (columns > 1) return cardItems(name, list.chunked(columns), { key(it.first()) }, title, end, divider) { some ->
        Row(Modifier.fillMaxWidth()) {
            some.forEach { Box(Modifier.weight(1f)) { row(it) } }
            if (some.size < columns) Spacer(Modifier.weight((columns - some.size).toFloat()))
        }
    }
    if (title != null) item("$name:title", "title") { CardPart(true, list.isEmpty() && end == null, Modifier.animateItem()) { title() } }
    itemsIndexed(list, { _, it -> name + ":" + key(it) }, { _, _ -> name.substringBefore(':') }) { i, it ->
        CardPart(i == 0 && title == null, i == list.lastIndex && end == null, Modifier.animateItem()) { if (divider && i > 0) rowDivider(CardPadding); row(it) }
    }
    if (end != null) item("$name:end", "end") { CardPart(title == null && list.isEmpty(), true, Modifier.animateItem()) { end() } }
}

@Composable
private fun CardPart(first: Boolean, last: Boolean, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val round = MaterialTheme.shapes.large
    val none = CornerSize(0)
    val shape = round.copy(if (first) round.topStart else none, if (first) round.topEnd else none, if (last) round.bottomEnd else none, if (last) round.bottomStart else none)
    Column(modifier.fillMaxWidth().padding(bottom = if (last) CardGap else 0.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(top = if (first) 4.dp else 0.dp, bottom = if (last) 8.dp else 0.dp)) {
        CompositionLocalProvider(LocalInCard provides true) { content() }
    }
}

/** The last row of a card that leads to the rest: "14 more, all fine". */
@Composable
fun MoreRow(text: String, onClick: () -> Unit, open: Boolean = false, forward: Boolean = false) {
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "arrow")
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Icon(if (forward) Icons.AutoMirrored.Rounded.KeyboardArrowRight else Icons.Rounded.ExpandMore, null, Modifier.graphicsLayer { rotationZ = turn }, tint = MaterialTheme.colorScheme.primary)
    }
}

/** The + on a page without tabs. The tab bar, and the rail of a tablet, have their own. */
@Composable
fun AddAction() {
    val nav = LocalNav.current
    if (windowWidth < 600) IconButton({ nav.addMenuOpen = true }) { Icon(Icons.Rounded.Add, stringResource(Res.string.add), Modifier.size(28.dp)) }
}

/** Makes something wider than its place by [by] on both sides, so the touch colour of a row has room around the text. */
private fun Modifier.bleed(by: Dp) = layout { measurable, limits ->
    val more = by.roundToPx()
    val p = measurable.measure(limits.copy(minWidth = if (limits.minWidth == limits.maxWidth) limits.maxWidth + more * 2 else limits.minWidth, maxWidth = limits.maxWidth + more * 2))
    layout((p.width - more * 2).coerceAtLeast(0), p.height) { p.placeRelative(-more, 0) }
}

/** A row: optional leading item, title, one line of detail, optional trailing item. At least 56 dp tall. */
@Composable
fun ItemRow(
    title: String, modifier: Modifier = Modifier, detail: String? = null, detailColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: (() -> Unit)? = null, leading: (@Composable () -> Unit)? = null, trailing: (@Composable () -> Unit)? = null, more: String = "",
) {
    val tap = if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)
    val look = if (LocalInCard.current) tap.then(modifier).padding(horizontal = 16.dp) else modifier.bleed(8.dp).clip(MaterialTheme.shapes.medium).then(tap).padding(horizontal = 8.dp)
    Row(look.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) { Box(Modifier.widthIn(min = 32.dp), contentAlignment = Alignment.CenterStart) { leading() }; Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!detail.isNullOrEmpty()) Text(detail, style = MaterialTheme.typography.bodyMedium, color = detailColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (more.isNotEmpty()) Text(more, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) { Spacer(Modifier.width(8.dp)); trailing() }
    }
}

/** The person's photo for the end of a row, or nothing when there is none. At the end, names stay in line with and without photos. */
@Composable
fun photoOf(c: Contact): (@Composable () -> Unit)? = if (c.photo.isEmpty()) null else { { Photo(c) } }

@Composable
fun Photo(c: Contact, size: Dp = 44.dp, modifier: Modifier = Modifier) {
    val photo = rememberPhoto(c.photo) ?: return
    Image(photo, null, modifier.size(size).clip(MaterialTheme.shapes.medium), contentScale = ContentScale.Crop)
}

/** Shown when a list has nothing in it: what belongs here and one way to start. */
@Composable
fun EmptyState(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier, action: String? = null, more: String? = null, onMore: () -> Unit = {}, onAction: () -> Unit = {}) =
    Column(modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(80.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null) { Spacer(Modifier.height(20.dp)); MainButton(action, onAction) }
        if (more != null) { Spacer(Modifier.height(8.dp)); SoftButton(more, onMore) }
    }

/** Asks before something that cannot be undone. Everything else uses Undo instead. */
@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(text) },
    confirmButton = { SoftButton(confirm, onConfirm, danger = true) },
    dismissButton = { TextButton(onDismiss, Modifier.heightIn(min = 48.dp)) { Text(stringResource(Res.string.cancel)) } },
)

@Composable fun rowDivider(modifier: Modifier = Modifier) = HorizontalDivider(modifier, color = MaterialTheme.colorScheme.outlineVariant)
