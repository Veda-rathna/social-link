package io.github.vedarathna.sociallink.ui.kit

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.ui.theme.BarlowCondensed
import kotlinx.coroutines.launch
import kotlin.math.pow
import io.github.vedarathna.sociallink.ui.theme.Water

/** A box that leans forward: the top edge sits [lean] further right than the bottom edge, whatever the height. */
data class Slant(val lean: Dp = 14.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Generic(slant(size, with(density) { lean.toPx() }))
}

internal fun slant(size: Size, lean: Float) = Path().apply { moveTo(lean, 0f); lineTo(size.width, 0f); lineTo(size.width - lean, size.height); lineTo(0f, size.height); close() }

/** The coloured edge on the left of a leaning card. Use it after clipping to the same [lean]. */
fun Modifier.edge(color: Color, lean: Dp, wide: Dp = 5.dp) = drawBehind {
    val l = lean.toPx(); val w = wide.toPx()
    drawPath(Path().apply { moveTo(l, 0f); lineTo(l + w, 0f); lineTo(w, size.height); lineTo(0f, size.height); close() }, color)
}

/** A flat shadow of solid colour behind a leaning box. Use it before clipping. */
fun Modifier.slab(color: Color, lean: Dp, right: Dp = 5.dp, down: Dp = 5.dp) = drawBehind {
    translate(right.toPx(), down.toPx()) { drawPath(slant(size, lean.toPx()), color) }
}

/** Large faint letters or numbers behind the content: along the top, or in the bottom right corner where a card has buttons and not text. They are decoration and are never read aloud. */
@Composable
fun Modifier.ghost(text: String, color: Color, size: Dp = 96.dp, alignEnd: Boolean = true, up: Dp = 0.dp): Modifier {
    val measurer = rememberTextMeasurer()
    val motion = remember { Animatable(0f) }
    LaunchedEffect(text) { motion.animateTo(1f, tween(620, easing = SwiftOut)) }
    return drawBehind {
        // Sized in dp, so it doesn't grow over the content when the person uses large text.
        val style = TextStyle(color = color, fontFamily = BarlowCondensed, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = size.toSp())
        val laid = measurer.measure(text, style, softWrap = false, maxLines = 1)
        val x = if (alignEnd) this.size.width - laid.size.width - 14.dp.toPx() else 0f
        val y = if (alignEnd) this.size.height - laid.size.height + 8.dp.toPx() else -up.toPx()
        drawText(laid, topLeft = Offset(x + (1 - motion.value) * (if (alignEnd) 60 else -90).dp.toPx(), y), alpha = motion.value.coerceIn(0f, 1f))
    }
}

/** Text boxes and chips are ink, so nothing drifting behind them gets in the way of reading. */
@Composable
fun boxColors() = Water.Ink.copy(alpha = 0.62f).let { OutlinedTextFieldDefaults.colors(focusedContainerColor = Water.Ink.copy(alpha = 0.85f), unfocusedContainerColor = it, errorContainerColor = it, disabledContainerColor = it) }

@Composable
fun chipColors() = FilterChipDefaults.filterChipColors(containerColor = Water.Ink.copy(alpha = 0.62f), labelColor = Water.Foam)

val SwiftOut = CubicBezierEasing(.2f, .8f, .2f, 1f)

/** Counts what has come in on one screen, so rows arrive one after another when it opens. */
class Entrance {
    private val opened = System.nanoTime()
    private var n = 0
    /** Each gap is shorter than the one before, so the rows read as one wave: 0, 48, 86, 117 and so on, never past 240 ms. */
    internal fun delay(): Int = if (System.nanoTime() - opened > 700_000_000L) 0 else (240 * (1 - .8f.pow(n++))).toInt()
}

val LocalEntrance = compositionLocalOf<Entrance?> { null }

/** Gives a screen or sheet its own order of arrival. With [play] off everything is simply there, for a screen that was already seen. */
@Composable
fun Stage(play: Boolean = true, content: @Composable () -> Unit) = CompositionLocalProvider(LocalEntrance provides remember { if (play) Entrance() else null }, content = content)

/** Slides in from the left and fades in, once. Does nothing outside a [Stage]. */
@Composable
fun Modifier.entrance(from: Dp = (-46).dp): Modifier {
    val stage = LocalEntrance.current ?: return this
    val moving = LocalMotion.current
    val at = remember { Animatable(0f) }
    LaunchedEffect(Unit) { at.animateTo(1f, tween(320, if (moving) stage.delay() else 0, SwiftOut)) }
    return graphicsLayer { if (moving) translationX = (1 - at.value) * from.toPx(); alpha = at.value }
}

/** Appears almost full size and settles with a little overshoot. */
@Composable
fun Modifier.popIn(delay: Int = 0): Modifier {
    val at = remember { Animatable(.82f) }
    val seen = remember { Animatable(0f) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(delay.toLong()); launch { seen.animateTo(1f, tween(120)) }; at.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)) }
    return graphicsLayer { scaleX = at.value; scaleY = at.value; alpha = seen.value }
}

/** Dips at once when pressed and springs back when let go. */
@Composable
fun Modifier.press(source: InteractionSource, amount: Float = .94f): Modifier {
    val down by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (down) amount else 1f, if (down) tween(90, easing = SwiftOut) else spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "press")
    return graphicsLayer { scaleX = s; scaleY = s; translationX = (1 - s) * 90.dp.toPx() }
}

/** A slow up and down, for the icon on an empty screen. Still when animations are off. */
@Composable
fun Modifier.bob(): Modifier {
    if (!LocalMotion.current) return this
    val t = rememberInfiniteTransition(label = "bob")
    val y by t.animateFloat(-5f, 5f, infiniteRepeatable(tween(1700), RepeatMode.Reverse), label = "bob")
    return graphicsLayer { translationY = y.dp.toPx(); rotationZ = y * .5f }
}

/** Where shared pictures are drawn while they fly from one screen to the next. Null where nothing flies. */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalFlight = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** The same picture on two screens has the same [key], and moves and grows from one place to the other. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.flies(key: String?): Modifier {
    val scope = LocalFlight.current
    if (key == null || scope == null || !LocalMotion.current) return this
    return with(scope) {
        this@flies.sharedBounds(rememberSharedContentState(key), LocalNavAnimatedContentScope.current, enter = fadeIn(tween(160)), exit = fadeOut(tween(160)),
            boundsTransform = { _, _ -> spring(.78f, Spring.StiffnessMediumLow, Rect.VisibilityThreshold) }, resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.Fit))
    }
}
