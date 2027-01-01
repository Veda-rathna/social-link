package io.github.vedarathna.sociallink.ui.kit

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.vedarathna.sociallink.ui.nav.LocalApp

/*
 * How the app uses a large window. Everything here is only for computers, in windows of 900 dp and more; phones and tablets keep their own layout.
 *
 * Spacing in a large window: 20 dp around a page, and 12 dp between blocks, next to each other and below each other.
 * The title of a page starts where its cards start.
 */

/** A computer's window with room for a side bar and columns next to each other. */
val roomy: Boolean @Composable get() = !LocalApp.current.platform.features.touch && windowWidth >= 900 && LocalDensity.current.fontScale <= 1.3f

/** The space around a page. */
val pageMargin: Dp @Composable get() = if (roomy) 20.dp else 12.dp
/** The space at the start and the end of a page where the two differ: a list and the page beside it make one gap between columns. */
val LocalPageMargins = staticCompositionLocalOf<Pair<Dp, Dp>?> { null }
val pageStart: Dp @Composable get() = LocalPageMargins.current?.first ?: pageMargin
val pageEnd: Dp @Composable get() = LocalPageMargins.current?.second ?: pageMargin

/** True while a list and what was chosen from it are next to each other, as for a person beside the people, or a setting beside the menu. */
val LocalBeside = staticCompositionLocalOf { false }
/** True for a page beside a list that was opened from that list. It has a cross to close it in place of an arrow back. */
val LocalCloses = staticCompositionLocalOf { false }

/** How wide the side bar of a large window is, and the list beside something chosen from it. */
val SideBarWidth = 232.dp
val ListWidth = 416.dp

/** The width there is for a page, in dp, margins included. */
val pageRoom: Float @Composable get() = windowWidth - (if (roomy) SideBarWidth.value else 0f) - (if (LocalBeside.current) ListWidth.value else 0f)

/** How many columns of rows fit on a page. Always one on a phone. */
val pageColumns: Int @Composable get() = if (!roomy) 1 else ((pageRoom - 64) / 400).toInt().coerceIn(1, 3)

/** The program's own title bar, drawn in the top [height] of the window, above everything else. Null where the system draws one. */
class TitleBar(val height: Dp, val content: @Composable TitleBar.() -> Unit) {
    /** False while the side bar next to it says the name in large letters. */
    var named by mutableStateOf(true)
}
val LocalTitleBar = staticCompositionLocalOf<TitleBar?> { null }
/** What the title bar takes from the height of the window. */
val titleBarHeight: Dp @Composable get() = LocalTitleBar.current?.height ?: 0.dp
/** The space between two columns of a page. */
val ColumnGap = 12.dp
/** How wide a page gets: settings and other single columns, and pages with two columns. */
val OneColumn = 720.dp
private val BesideColumn = 840.dp
val TwoColumns = 1160.dp
val ThreeColumns = 1720.dp

/** How wide the page is that is drawn now. [ScreenBar] keeps to it, so the title lines up with what is below it. */
val LocalPageWidth = compositionLocalOf { OneColumn }

/** Lets [content] be a page of [width], with its title in line. */
@Composable
fun Page(width: Dp, content: @Composable () -> Unit) = CompositionLocalProvider(LocalPageWidth provides width, content = content)

/** The page itself, never wider than [LocalPageWidth], margins included. Goes with [pageSide]. */
@Composable
fun Modifier.pageWidth(): Modifier = widthIn(max = if (roomy) LocalPageWidth.current.let { if (it == OneColumn && LocalBeside.current) BesideColumn else it } + pageStart + pageEnd else MaxContentWidth)

/** A page is in the middle of a large window. Beside a list all pages start at the same place, next to it. */
val pageSide: Alignment.Horizontal @Composable get() = if (LocalBeside.current) Alignment.Start else Alignment.CenterHorizontally

/** The padding of a list on a page. */
@Composable
fun pagePadding(bottom: Dp = EndSpace) = PaddingValues(start = pageStart, end = pageEnd, top = if (roomy) 8.dp else 4.dp, bottom = if (roomy) 32.dp else bottom)

/** Lists next to each other, each with its own scrolling. They come in one after the other. */
@Composable
fun Lists(vararg lists: LazyListScope.() -> Unit, firstShare: Float = 1f, topOnTap: Boolean = false) =
    Row(Modifier.fillMaxWidth().wrapContentWidth(pageSide).pageWidth().fillMaxSize().padding(start = pageStart, end = pageEnd), horizontalArrangement = Arrangement.spacedBy(ColumnGap)) {
        lists.forEachIndexed { i, list ->
            val state = rememberLazyListState()
            if (topOnTap) TopOnTabTap(state)
            Box(Modifier.weight(if (i == 0) firstShare else 1f).fillMaxHeight().rise(i)) {
                LazyColumn(Modifier.fillMaxSize(), state, contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp), content = list)
                ScrollBar(state, Modifier.align(Alignment.CenterEnd).offset(x = 14.dp))
            }
        }
    }

/**
 * Two parts of a page next to each other. They are as high as [main], or as high as [side] when that needs more, so a block beside a list ends where the list ends.
 * [share] is the part of the width that [main] gets, and [mainFirst] puts it at the start.
 */
@Composable
fun SideBySide(share: Float, mainFirst: Boolean, modifier: Modifier = Modifier, main: @Composable () -> Unit, side: @Composable () -> Unit) =
    Layout({ Box(propagateMinConstraints = true) { main() }; Box(propagateMinConstraints = true) { side() } }, modifier.fillMaxWidth()) { (a, b), limits ->
        val gap = ColumnGap.roundToPx()
        val wide = ((limits.maxWidth - gap) * share).roundToInt()
        val first = a.measure(Constraints.fixedWidth(wide))
        val second = b.measure(Constraints(limits.maxWidth - gap - wide, limits.maxWidth - gap - wide, first.height))
        layout(limits.maxWidth, maxOf(first.height, second.height)) {
            first.placeRelative(if (mainFirst) 0 else second.width + gap, 0)
            second.placeRelative(if (mainFirst) first.width + gap else 0, 0)
        }
    }

/** Something that opens over the page: a sheet from the bottom on a phone, a window in the middle on a computer. [content] has no side padding of its own. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Overlay(onClose: () -> Unit, width: Dp = 520.dp, full: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    if (!roomy) { ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = full), content = content); return }
    val high = windowHeight.dp - 64.dp
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(32.dp).popIn().widthIn(max = width).fillMaxWidth().heightIn(max = high), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 12.dp) {
            Column(Modifier.padding(horizontal = 8.dp).padding(top = 24.dp, bottom = 8.dp), content = content)
        }
    }
}

/** Does [onClick] for the right button of a mouse. */
fun Modifier.rightClick(onClick: () -> Unit): Modifier = pointerInput(onClick) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Main)
            if (e.type == PointerEventType.Press && e.buttons.isSecondaryPressed) { e.changes.forEach { it.consume() }; onClick() }
        }
    }
}

/** The bar at the side of a list that a mouse can drag. Only on a computer. */
@Composable expect fun ScrollBar(state: LazyListState, modifier: Modifier = Modifier)
@Composable expect fun ScrollBar(state: ScrollState, modifier: Modifier = Modifier)
