package io.github.vedarathna.sociallink.ui.more

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.ui.kit.roomy

/*
 * Small differences of the settings and first-use screens in a large window. On a phone each gives the usual phone layout.
 */

/** A button as wide as the screen on a phone. In a large window it is not stretched. */
@Composable
internal fun Modifier.buttonWidth(): Modifier = if (roomy) widthIn(min = 200.dp) else fillMaxWidth()

/** The button that ends a form or a window: at its right side in a large window, and at least [min] wide there. */
@Composable
internal fun Modifier.endButton(min: Dp = 160.dp): Modifier = if (roomy) fillMaxWidth().wrapContentWidth(Alignment.End).widthIn(min = min) else fillMaxWidth()

/** Buttons that belong together: below each other on a phone, next to each other in a large window. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Buttons(content: @Composable () -> Unit) {
    if (roomy) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
}

/** How far in a text between cards starts. In a large window it lines up with the text in the cards. */
internal val textEdge: Dp @Composable get() = if (roomy) 16.dp else 8.dp
