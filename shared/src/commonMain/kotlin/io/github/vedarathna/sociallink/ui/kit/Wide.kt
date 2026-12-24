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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.vedarathna.sociallink.ui.nav.LocalApp

/*
 * How the app uses a large window. Everything here is only for computers, in windows of 900 dp and more; phones and tablets keep their own layout.
 *
 * Spacing in a large window: 32 dp around a page, 24 dp between columns and between the title and the cards, CardGap between cards.
 * The title of a page starts where its cards start.
 */

/** A computer's window with room for a side bar and columns next to each other. */
val roomy: Boolean @Composable get() = !LocalApp.current.platform.features.touch && windowWidth >= 900 && LocalDensity.current.fontScale <= 1.3f

/** The space around a page. */
val pageMargin: Dp @Composable get() = if (roomy) 32.dp else 12.dp
/** The space between two columns of a page. */
val ColumnGap = 24.dp
/** How wide a page gets: settings and other single columns, and pages with two columns. */
val OneColumn = 720.dp
val TwoColumns = 1160.dp

/** How wide the page is that is drawn now. [ScreenBar] keeps to it, so the title lines up with what is below it. */
val LocalPageWidth = compositionLocalOf { OneColumn }

/** Lets [content] be a page of [width], with its title in line. */
@Composable
fun Page(width: Dp, content: @Composable () -> Unit) = CompositionLocalProvider(LocalPageWidth provides width, content = content)

/** The page itself: in the middle of a large window and never wider than [LocalPageWidth], margins included. */
@Composable
fun Modifier.pageWidth(): Modifier = widthIn(max = if (roomy) LocalPageWidth.current + pageMargin * 2 else MaxContentWidth)

/** The padding of a list on a page. */
@Composable
fun pagePadding(bottom: Dp = EndSpace) = PaddingValues(start = pageMargin, end = pageMargin, top = if (roomy) 8.dp else 4.dp, bottom = if (roomy) 32.dp else bottom)

/** Two lists next to each other, each with its own scrolling, for a page of width [TwoColumns]. */
@Composable
fun TwoLists(left: LazyListScope.() -> Unit, right: LazyListScope.() -> Unit, leftState: LazyListState = rememberLazyListState(), rightState: LazyListState = rememberLazyListState(), leftShare: Float = 1f) =
    Row(Modifier.pageWidth().fillMaxSize().padding(horizontal = pageMargin), horizontalArrangement = Arrangement.spacedBy(ColumnGap)) {
        for ((state, list, share) in listOf(Triple(leftState, left, leftShare), Triple(rightState, right, 1f))) Box(Modifier.weight(share).fillMaxHeight()) {
            LazyColumn(Modifier.fillMaxSize(), state, contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp), content = list)
            ScrollBar(state, Modifier.align(Alignment.CenterEnd).offset(x = 14.dp))
        }
    }

/** Something that opens over the page: a sheet from the bottom on a phone, a window in the middle on a computer. [content] has no side padding of its own. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Overlay(onClose: () -> Unit, width: Dp = 520.dp, full: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    if (!roomy) { ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = full), content = content); return }
    val high = windowHeight.dp - 64.dp
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(32.dp).widthIn(max = width).fillMaxWidth().heightIn(max = high), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 12.dp) {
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
