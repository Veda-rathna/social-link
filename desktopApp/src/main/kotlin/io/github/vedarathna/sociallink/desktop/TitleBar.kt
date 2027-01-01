package io.github.vedarathna.sociallink.desktop

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.desktop.system.WindowsFrame
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.ui.kit.TitleBar
import io.github.vedarathna.sociallink.ui.kit.stringResource
import io.github.vedarathna.sociallink.ui.kit.windowColors
import kotlinx.coroutines.delay
import java.awt.event.HierarchyEvent
import java.awt.event.HierarchyListener

private val BarHeight = 40.dp
private val ButtonWidth = 46.dp

/**
 * The title of the window in the colours of the page.
 * On Windows the program draws it itself, and this returns it. A Mac lets the page's colour through its own bar. On Linux the desktop draws it, and this is null.
 */
@Composable
internal fun titleBar(window: ComposeWindow, icon: Painter): TitleBar? {
    var frame by remember { mutableStateOf<WindowsFrame?>(null) }
    DisposableEffect(window) {
        var colors: Pair<Boolean, Int>? = null
        fun paint() {
            val (dark, page) = colors ?: return
            if (Os.current == Os.WINDOWS && window.isDisplayable) WindowsFrame.paint(window.windowHandle, dark, page)
            if (Os.current == Os.MAC) {
                window.rootPane.putClientProperty("apple.awt.windowAppearance", if (dark) "NSAppearanceNameDarkAqua" else "NSAppearanceNameAqua")
                window.background = java.awt.Color(page)
            }
        }
        // The system window is made just before it is shown. Its title is taken over then, so the old one is never seen.
        fun made() {
            if (!window.isDisplayable) return
            if (Os.current == Os.WINDOWS && frame == null) frame = WindowsFrame.take(window.windowHandle)
            paint()
        }
        if (Os.current == Os.MAC) {
            window.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
            // The side bar says the name.
            window.rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
        }
        windowColors = { dark, page -> colors = dark to page.toArgb(); paint() }
        val listen = HierarchyListener { e -> if (e.changeFlags and HierarchyEvent.DISPLAYABILITY_CHANGED.toLong() != 0L) made() }
        window.addHierarchyListener(listen)
        made()
        onDispose { window.removeHierarchyListener(listen); windowColors = { _, _ -> } }
    }
    val f = frame ?: return null
    val density = LocalDensity.current
    SideEffect { with(density) { f.bar = BarHeight.roundToPx(); f.button = ButtonWidth.roundToPx() } }
    // What Compose draws on is added to the window a moment after the window itself.
    LaunchedEffect(f) { repeat(20) { f.adopt(); delay(250) } }
    return remember(f, icon) { TitleBar(BarHeight) { Bar(f, icon, named) } }
}

@Composable
private fun Bar(f: WindowsFrame, icon: Painter, named: Boolean) = Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
    val quiet = Modifier.graphicsLayer { alpha = if (f.active) 1f else 0.55f }
    if (!named) Spacer(Modifier.weight(1f))
    else Image(icon, null, quiet.padding(start = 18.dp).size(20.dp))
    if (named) Text(Edition.current.name, quiet.padding(start = 10.dp).weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
    SystemButton(f, WindowsFrame.MINIMIZE, stringResource(Res.string.pc_minimize)) { ink, line -> drawLine(ink, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), line) }
    SystemButton(f, WindowsFrame.MAXIMIZE, stringResource(if (f.maximized) Res.string.pc_restore else Res.string.pc_maximize)) { ink, line ->
        if (!f.maximized) drawRect(ink, style = Stroke(line)) else {
            val step = size.width * 0.22f
            drawRect(ink, Offset(0f, step), Size(size.width - step, size.height - step), style = Stroke(line))
            drawLine(ink, Offset(step, 0f), Offset(size.width, 0f), line); drawLine(ink, Offset(size.width, 0f), Offset(size.width, size.height - step), line)
            drawLine(ink, Offset(step, 0f), Offset(step, step), line); drawLine(ink, Offset(size.width, size.height - step), Offset(size.width - step, size.height - step), line)
        }
    }
    SystemButton(f, WindowsFrame.CLOSE, stringResource(Res.string.close)) { ink, line -> drawLine(ink, Offset.Zero, Offset(size.width, size.height), line); drawLine(ink, Offset(size.width, 0f), Offset(0f, size.height), line) }
}

/** One of the three buttons. Windows tells the frame about the mouse, so this only draws, and answers a screen reader. */
@Composable
private fun SystemButton(f: WindowsFrame, button: Int, label: String, draw: androidx.compose.ui.graphics.drawscope.DrawScope.(Color, Float) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val over = f.hover == button
    val close = button == WindowsFrame.CLOSE
    val fill by animateColorAsState(
        when { !over -> (if (close) CloseRed else colors.onSurface).copy(alpha = 0f); close -> if (f.pressed == button) CloseRed.copy(alpha = 0.8f) else CloseRed; else -> colors.onSurface.copy(alpha = if (f.pressed == button) 0.14f else 0.09f) },
        tween(if (over) 60 else 140), label = "button",
    )
    val ink = if (over && close) Color.White else colors.onSurface.copy(alpha = if (f.active || over) 1f else 0.5f)
    Box(Modifier.width(ButtonWidth).fillMaxHeight().background(fill).semantics { role = Role.Button; contentDescription = label; onClick { f.press(button); true } }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(10.dp)) { draw(ink, 1.dp.toPx()) }
    }
}

private val CloseRed = Color(0xFFC42B1C)
