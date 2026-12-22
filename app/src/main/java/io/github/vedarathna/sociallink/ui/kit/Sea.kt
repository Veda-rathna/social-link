package io.github.vedarathna.sociallink.ui.kit

import android.content.Context
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.vedarathna.sociallink.ui.theme.Water
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/** False when the person turned animations off in Android, or the battery saver is on. */
val LocalMotion = staticCompositionLocalOf { true }

private fun motionAllowed(context: Context) =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f &&
        context.getSystemService(PowerManager::class.java)?.isPowerSaveMode != true

/** Checked again each time the app comes back to the front. */
@Composable
fun rememberMotion(): Boolean {
    val context = LocalContext.current
    var on by remember { mutableStateOf(motionAllowed(context)) }
    LifecycleResumeEffect(Unit) { on = motionAllowed(context); onPauseOrDispose {} }
    return on
}

private const val TAU = (2 * PI).toFloat()

private class Shard(r: Random) {
    val x = r.nextFloat(); val y = r.nextFloat(); val size = 6 + r.nextFloat() * 20; val fall = .012f + r.nextFloat() * .03f
    val turn = r.nextFloat() * TAU; val spin = (r.nextFloat() - .5f) * .9f; val kind = r.nextFloat()
}

private class Bubble(r: Random) {
    val x = r.nextFloat(); val y = r.nextFloat(); val size = 1.5f + r.nextFloat() * 4.5f; val rise = .02f + r.nextFloat() * .05f; val sway = r.nextFloat() * TAU
}

/** Keeps a drifting thing on the screen: it leaves at one end and comes back at the other. */
private fun wrap(v: Float) = ((v % 1.1f) + 1.1f) % 1.1f - .05f

/**
 * The living water behind every screen: a night gradient, a large blue moon of light, slow rays, wave lines, glassy shards and bubbles.
 * It is drawn about 30 times a second, and stands still when [moving] is false.
 */
@Composable
fun Sea(moving: Boolean, modifier: Modifier = Modifier) {
    val shards = remember { Random(7).let { r -> List(12) { Shard(r) } } }
    val bubbles = remember { Random(11).let { r -> List(16) { Bubble(r) } } }
    var time by remember { mutableFloatStateOf(8f) }
    if (moving) LaunchedEffect(Unit) {
        var last = -1L
        while (true) withInfiniteAnimationFrameMillis { now ->
            if (last < 0) last = now
            if (now - last >= 30) { time += (now - last).coerceAtMost(100) / 1000f; last = now }
        }
    }
    val path = remember { Path() }
    Canvas(modifier.fillMaxSize()) {
        val t = time
        val w = size.width; val h = size.height
        drawRect(Brush.verticalGradient(listOf(Color(0xFF0A2070), Color(0xFF071647), Water.Abyss)))
        val moon = max(w, h) * .42f
        val center = Offset(w * .98f + sin(t * .13f) * 14.dp.toPx(), h * .06f + cos(t * .11f) * 14.dp.toPx())
        drawCircle(Brush.radialGradient(listOf(Color(0xFF2A6BFF), Color(0xFF1347D8), Water.Deep, Color(0x000B2A9E)), center, moon), moon, center, alpha = .62f)
        rays(t, path)
        waves(t, path)
        shards.forEach { shard(it, t, path) }
        val line = Stroke(1.dp.toPx())
        bubbles.forEach { b -> drawCircle(Water.Foam, b.size.dp.toPx(), Offset(w * b.x + sin(t * 1.2f + b.sway) * 10.dp.toPx(), h * wrap(b.y - t * b.rise)), alpha = .34f, style = line) }
    }
}

private fun DrawScope.rays(t: Float, path: Path) {
    val w = size.width; val h = size.height
    for (i in 0 until 5) {
        val x = w * (.12f + i * .24f) + sin(t * .25f + i) * 24.dp.toPx()
        val foot = x - w * .42f + sin(t * .3f + i) * 20.dp.toPx()
        path.rewind()
        path.moveTo(x - 14.dp.toPx(), 0f); path.lineTo(x + 34.dp.toPx(), 0f); path.lineTo(foot + 40.dp.toPx(), h); path.lineTo(foot - 40.dp.toPx(), h); path.close()
        drawPath(path, Water.Cyan, alpha = .055f + .03f * sin(t * .6f + i * 1.7f), blendMode = BlendMode.Plus)
    }
}

private fun DrawScope.waves(t: Float, path: Path) {
    val w = size.width; val h = size.height
    // Fine lines near the top, then two slow bodies of water at the bottom.
    for (k in 0 until 4) {
        path.rewind()
        var x = 0f
        while (x <= w + 24.dp.toPx()) {
            val at = x / density
            val y = h * .13f + (k * 20 + sin(at / 70 + t * .8f + k) * 8 + sin(at / 29 - t * 1.3f) * 3) * density
            if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
            x += 12.dp.toPx()
        }
        drawPath(path, Water.Foam, alpha = .09f, style = Stroke(1.5.dp.toPx()))
    }
    for (k in 0 until 2) {
        path.rewind(); path.moveTo(0f, h)
        var x = 0f
        while (x <= w + 24.dp.toPx()) {
            val at = x / density
            path.lineTo(x, h * (.78f + k * .1f) + (sin(at / 80 + t * (.5f + k * .25f) + k * 2) * 14 + sin(at / 37 - t * .7f) * 5 - at * .06f) * density)
            x += 12.dp.toPx()
        }
        path.lineTo(w + 24.dp.toPx(), h); path.close()
        drawPath(path, if (k == 0) Water.Deep else Water.Ocean, alpha = if (k == 0) .38f else .26f)
    }
}

private fun DrawScope.shard(s: Shard, t: Float, path: Path) {
    val r = s.size.dp.toPx()
    val sway = 12.dp.toPx()
    val glint = max(0f, sin(t * 1.6f + s.kind * 20))
    withTransform({
        translate(size.width * s.x + sin(t * .4f + s.kind * 9) * sway, size.height * wrap(s.y + t * s.fall))
        rotate((s.turn + t * s.spin) * 57.3f, Offset.Zero)
    }) {
        path.rewind(); path.moveTo(0f, -r); path.lineTo(r * .45f, r * .3f); path.lineTo(-r * .35f, r * .6f); path.close()
        drawPath(path, if (s.kind > .8f) Water.Pink else Color(0xFF5FF2FF), alpha = .08f + glint * .15f, blendMode = BlendMode.Plus)
        drawPath(path, Water.Paper, alpha = .14f + glint * .3f, style = Stroke(1.dp.toPx()))
    }
}

/** Rings where the screen is tapped, and a spray of shards when something is finished. */
class Splash {
    internal class Ring(val at: Offset, val life: Animatable<Float, *>)
    internal class Spark(val angle: Float, val speed: Float, val size: Float, val spin: Float)
    internal val rings = mutableStateListOf<Ring>()
    internal var sparks by mutableStateOf<List<Spark>>(emptyList())
    internal var from by mutableStateOf(Offset.Unspecified)
    internal var last = Offset.Unspecified
    internal var bursts by mutableIntStateOf(0)
    internal var touches by mutableIntStateOf(0)

    /** Sprays from the last place that was touched. */
    fun burst() {
        if (last == Offset.Unspecified) return
        val r = Random(bursts)
        sparks = List(22) { Spark(r.nextFloat() * TAU, 60 + r.nextFloat() * 170, 5 + r.nextFloat() * 9, r.nextFloat() * 8 - 4) }
        from = last; bursts++
    }
}

val LocalSplash = staticCompositionLocalOf { Splash() }

/** Draws [splash] over [content] without taking any touches. Nothing is drawn while nothing happens. */
@Composable
fun SplashLayer(splash: Splash, on: Boolean, content: @Composable () -> Unit) {
    val spray = remember { Animatable(1f) }
    LaunchedEffect(splash.bursts) { if (splash.bursts > 0 && on) { spray.snapTo(0f); spray.animateTo(1f, tween(750, easing = LinearEasing)) } }
    LaunchedEffect(splash.touches) {
        if (splash.touches == 0 || !on) return@LaunchedEffect
        val ring = Splash.Ring(splash.last, Animatable(0f))
        splash.rings.add(ring)
        try { ring.life.animateTo(1f, tween(520, easing = LinearEasing)) } finally { splash.rings.remove(ring) }
    }
    val path = remember { Path() }
    Box(Modifier.fillMaxSize().pointerInput(splash) {
        awaitPointerEventScope {
            var tap = false
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                val c = e.changes.first()
                // A ring answers a tap. Scrolling and swiping leave the water alone.
                if (e.type == PointerEventType.Press) { splash.last = c.position; tap = true }
                else if (tap && ((c.position - splash.last).getDistance() > viewConfiguration.touchSlop || e.changes.size > 1)) tap = false
                else if (tap && e.type == PointerEventType.Release) { tap = false; splash.touches++ }
            }
        }
    }) {
        content()
        Canvas(Modifier.matchParentSize()) {
            splash.rings.forEach { ring ->
                val p = ring.life.value
                for (k in 0..1) {
                    val q = p - k * .18f
                    if (q <= 0) continue
                    val rw = q * 130.dp.toPx(); val rh = q * 60.dp.toPx()
                    drawOval(Water.Cyan, Offset(ring.at.x - rw / 2, ring.at.y - rh / 2), Size(rw, rh), alpha = (.55f * (1 - p)).coerceIn(0f, 1f), style = Stroke(2.dp.toPx()))
                }
            }
            val p = spray.value
            if (p < 1f) splash.sparks.forEach { s ->
                val d = s.speed.dp.toPx() * (1 - (1 - p) * (1 - p)); val r = s.size.dp.toPx(); val drop = p * p * 90.dp.toPx()
                withTransform({ translate(splash.from.x + cos(s.angle) * d, splash.from.y + sin(s.angle) * d + drop); rotate(s.spin * p * 90, Offset.Zero) }) {
                    path.rewind(); path.moveTo(0f, -r); path.lineTo(r * .5f, r * .4f); path.lineTo(-r * .4f, r * .3f); path.close()
                    drawPath(path, if (s.size > 11) Water.Pink else if (s.size > 8) Water.Cyan else Water.Paper, alpha = 1 - p)
                }
            }
        }
    }
}

/** Slanted bands of colour that sweep over the screen each time [key] changes: in full the first time, and quickly after that. */
@Composable
fun Wipe(key: Any?, on: Boolean, backwards: Boolean) {
    val at = remember { Animatable(1f) }
    val seen = remember { mutableSetOf<Any?>() }
    LaunchedEffect(key) {
        val opening = seen.isEmpty()
        val fresh = seen.add(key)
        if (on && !opening) { at.snapTo(0f); at.animateTo(1f, tween(if (fresh) 440 else 260, easing = LinearEasing)) }
    }
    val path = remember { Path() }
    Canvas(Modifier.fillMaxSize()) {
        val p = at.value
        if (p >= 1f) return@Canvas
        val w = size.width; val h = size.height; val lean = 90.dp.toPx()
        listOf(Triple(Water.Paper, .10f, 0f), Triple(Water.Cyan, .16f, .13f), Triple(Water.Ocean, .5f, .30f)).forEach { (color, wide, behind) ->
            val head = (p * 2.1f - behind) * (w + lean) - lean / 2
            val tail = head - wide * w
            path.rewind()
            fun x(v: Float) = if (backwards) w - v else v
            path.moveTo(x(tail + lean), 0f); path.lineTo(x(head + lean), 0f); path.lineTo(x(head), h); path.lineTo(x(tail), h); path.close()
            drawPath(path, color, alpha = .92f)
        }
    }
}
