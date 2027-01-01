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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.unit.Constraints
import io.github.vedarathna.sociallink.ui.nav.LocalApp
import kotlinx.coroutines.launch
import kotlin.time.TimeSource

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

/**
 * Set by the desktop program when the person turned animations off in the system. Android stops them by itself.
 * Nothing then moves into place by itself; colours still change softly.
 */
var calmMotion = false

/** Pages of the desktop program come into place when they open. Phones have their own movement between screens. */
val lively: Boolean @Composable get() = !calmMotion && !LocalApp.current.platform.features.touch

/** When the page that is drawn now was opened. What comes into view later, by scrolling, is simply there. */
class PageOpened { private val at = TimeSource.Monotonic.markNow(); val now get() = at.elapsedNow().inWholeMilliseconds < 600 }
val LocalPageOpened = staticCompositionLocalOf<PageOpened?> { null }

/** True for something drawn for the first time as its page opens. */
@Composable
fun rememberArrives(): Boolean { val page = LocalPageOpened.current; val on = lively; return remember { on && page != null && page.now } }

/** Comes up into place, a moment later for a higher [order], when its page opens. */
@Composable
fun Modifier.rise(order: Int = 0): Modifier = if (rememberArrives()) this then Arrive(order.coerceIn(0, 8) * 45, 18.dp, 1f) else this

/** Grows into place, for a window over the page. */
@Composable
fun Modifier.popIn(): Modifier { val on = lively; return if (remember { on }) this then Arrive(0, 8.dp, 0.96f) else this }

/** Fades in while it moves up by [from] and grows from [small]. Only drawing changes, so nothing is measured again. */
private data class Arrive(val wait: Int, val from: Dp, val small: Float) : ModifierNodeElement<ArriveNode>() {
    override fun create() = ArriveNode(wait, from, small)
    override fun update(node: ArriveNode) {}
}

private class ArriveNode(val wait: Int, val from: Dp, val small: Float) : Modifier.Node(), LayoutModifierNode {
    private val part = Animatable(0f)
    override fun onAttach() { if (part.value < 1f) coroutineScope.launch { part.animateTo(1f, tween(320, wait, LinearOutSlowInEasing)) } }
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val p = measurable.measure(constraints)
        return layout(p.width, p.height) {
            p.placeWithLayer(0, 0) {
                val now = part.value
                alpha = now; translationY = (1 - now) * from.toPx(); scaleX = small + (1 - small) * now; scaleY = scaleX
            }
        }
    }
}
