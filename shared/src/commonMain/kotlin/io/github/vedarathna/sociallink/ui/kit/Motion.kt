package io.github.vedarathna.sociallink.ui.kit

import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * How the app answers a touch: a button gives a little, a choice ticks, and what it changes moves into place.
 * Everything is short, and stops moving when animations are off in the phone's settings.
 */

/** Gets a little smaller while it is pressed. */
@Composable
fun Modifier.pressed(source: InteractionSource, to: Float = 0.96f): Modifier {
    val down by source.collectIsPressedAsState()
    val size = animateFloatAsState(if (down) to else 1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium), label = "press")
    return graphicsLayer { scaleX = size.value; scaleY = size.value }
}

/** The short buzz of a choice, and of a switch going on or off. */
class Buzz(private val send: (HapticFeedbackType) -> Unit) {
    fun tick() = send(HapticFeedbackType.SegmentTick)
    fun switch(on: Boolean) = send(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
}

@Composable
fun rememberBuzz(): Buzz { val h = LocalHapticFeedback.current; return remember(h) { Buzz(h::performHapticFeedback) } }

/** Fields that open below the choice that needs them. */
@Composable
fun Reveal(visible: Boolean, modifier: Modifier = Modifier, gap: Dp = 12.dp, content: @Composable ColumnScope.() -> Unit) =
    AnimatedVisibility(visible, modifier, enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(200, 60)), exit = shrinkVertically(tween(200)) + fadeOut(tween(120))) {
        Column(verticalArrangement = Arrangement.spacedBy(gap), content = content)
    }
