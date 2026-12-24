package io.github.vedarathna.sociallink.desktop

import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import io.github.vedarathna.sociallink.desktop.system.writePrivate
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Toolkit
import java.io.File
import java.util.Properties

/** Where the window was, and the choices that belong to this window. */
class WindowMemory(private val file: File) {
    private val all = Properties().apply { runCatching { file.reader().use(::load) } }
    private fun number(name: String) = all.getProperty(name)?.toFloatOrNull()?.takeIf { it.isFinite() }
    private fun put(vararg values: Pair<String, Any>) {
        if (values.all { (k, v) -> all.getProperty(k) == v.toString() }) return
        for ((k, v) in values) all.setProperty(k, v.toString())
        runCatching { writePrivate(file, all.entries.joinToString("\n") { "${it.key}=${it.value}" }) }
    }

    /** Null = the person has not chosen. */
    var keepRunning: Boolean?
        get() = all.getProperty("keepRunning")?.toBooleanStrictOrNull()
        set(v) = put("keepRunning" to (v ?: return))
    /** The person was told that the program runs on after the window is closed. */
    var told: Boolean
        get() = all.getProperty("told") == "true"
        set(v) = put("told" to v)

    fun state(screens: List<Rectangle> = screens()): WindowState {
        val main = screens.firstOrNull() ?: Rectangle(0, 0, 1280, 800)
        val w = (number("width") ?: 1240f).coerceIn(420f, maxOf(420f, main.width.toFloat()))
        val h = (number("height") ?: 820f).coerceIn(560f, maxOf(560f, main.height.toFloat()))
        val x = number("x"); val y = number("y")
        // The screen it was on may be gone. The title has to be where the person can take hold of it.
        val seen = x != null && y != null && screens.any { it.intersects(Rectangle(x.toInt() + 40, y.toInt(), (w - 80).toInt(), 40)) }
        return WindowState(if (all.getProperty("max") == "true") WindowPlacement.Maximized else WindowPlacement.Floating, position = if (seen) WindowPosition(x!!.dp, y!!.dp) else WindowPosition(Alignment.Center), size = DpSize(w.dp, h.dp))
    }

    fun keep(s: WindowState) {
        if (s.isMinimized || s.placement == WindowPlacement.Fullscreen) return
        if (s.placement == WindowPlacement.Maximized) { put("max" to true); return }
        put("max" to false, "width" to s.size.width.value, "height" to s.size.height.value)
        if (s.position.isSpecified) put("x" to s.position.x.value, "y" to s.position.y.value)
    }

    private companion object {
        /** The screens without the taskbar, dock or menu bar. */
        fun screens(): List<Rectangle> = runCatching {
            val e = GraphicsEnvironment.getLocalGraphicsEnvironment()
            (listOf(e.defaultScreenDevice) + e.screenDevices).distinct().map { d ->
                val edge = Toolkit.getDefaultToolkit().getScreenInsets(d.defaultConfiguration)
                d.defaultConfiguration.bounds.apply { x += edge.left; y += edge.top; width -= edge.left + edge.right; height -= edge.top + edge.bottom }
            }
        }.getOrDefault(emptyList())
    }
}
