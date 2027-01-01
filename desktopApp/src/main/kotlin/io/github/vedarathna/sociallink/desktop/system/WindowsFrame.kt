package io.github.vedarathna.sociallink.desktop.system

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.win32.StdCallLibrary
import io.github.vedarathna.sociallink.platform.warn
import javax.swing.SwingUtilities

/**
 * Lets the program draw the title bar of its window on Windows, so that the bar has the colours of the page.
 *
 * The window stays a normal one: Windows still moves, resizes, snaps and animates it, and shows its shadow. Only the strip with the title is taken away (WM_NCCALCSIZE),
 * and the program says which point of the page is the title, and which are the three buttons (WM_NCHITTEST). Windows 11 then also offers its snap layouts on the middle button.
 */
class WindowsFrame private constructor(private val window: Long) {
    /** The button under the mouse: [MINIMIZE], [MAXIMIZE], [CLOSE] or 0. */
    var hover by mutableIntStateOf(0); private set
    var pressed by mutableIntStateOf(0); private set
    var maximized by mutableStateOf(false); private set
    var active by mutableStateOf(true); private set

    /** The height of the bar and the width of one button, in pixels of the screen. */
    @Volatile var bar = 0
    @Volatile var button = 0

    private val before = user.GetWindowLongPtrW(window, WNDPROC)
    /** The parts inside the window, such as the one Compose draws on, with what they did before. They have to let the mouse through to the title. */
    private val parts = java.util.concurrent.ConcurrentHashMap<Long, Long>()

    // Windows calls these for as long as the program runs, so they must stay referenced.
    private val onWindow = Proc { h, msg, w, l -> runCatching { window(h, msg, w, l) }.getOrElse { user.CallWindowProcW(before, h, msg, w, l) } }
    private val onPart = Proc { h, msg, w, l ->
        if (msg == NCHITTEST && inBar(high(l))) TRANSPARENT else user.CallWindowProcW(parts[h] ?: 0, h, msg, w, l)
    }

    private fun start() {
        user.SetWindowLongPtrW(window, WNDPROC, onWindow)
        refresh()
        adopt()
    }

    /** Makes Windows ask again how large the page is. */
    private fun refresh() { user.SetWindowPos(window, 0, 0, 0, 0, 0, FRAMECHANGED or NOSIZE or NOMOVE or NOZORDER or NOACTIVATE) }

    /** Takes in parts that were added to the window. */
    fun adopt() {
        user.EnumChildWindows(window, Each { h, _ ->
            if (!parts.containsKey(h)) { parts[h] = user.GetWindowLongPtrW(h, WNDPROC); user.SetWindowLongPtrW(h, WNDPROC, onPart) }
            true
        }, 0)
    }

    fun press(button: Int) {
        val command = when (button) { MINIMIZE -> 0xF020L; MAXIMIZE -> if (user.IsZoomed(window)) 0xF120L else 0xF030L; CLOSE -> 0xF060L; else -> return }
        user.PostMessageW(window, SYSCOMMAND, command, 0)
    }

    /** How thick the edge is with which a window is resized. A maximised window has it outside the screen. */
    private fun edge(): Int = user.GetDpiForWindow(window).let { user.GetSystemMetricsForDpi(33, it) + user.GetSystemMetricsForDpi(92, it) }
    private fun rect() = Memory(16).also { user.GetWindowRect(window, it) }.getIntArray(0, 4)
    private fun top() = rect()[1] + if (user.IsZoomed(window)) edge() else 0
    private fun inBar(y: Int) = bar > 0 && y < top() + bar

    private fun window(h: Long, msg: Int, w: Long, l: Long): Long {
        when (msg) {
            NCCALCSIZE -> {
                // The system takes off its title and its edges. The top is put back to where the window starts.
                val area = Pointer(l)
                val top = area.getInt(4)
                val answer = user.CallWindowProcW(before, h, msg, w, l)
                area.setInt(4, top + if (user.IsZoomed(h)) edge() else 0)
                return answer
            }
            NCHITTEST -> return where(low(l), high(l)) ?: user.CallWindowProcW(before, h, msg, w, l).let { if (it in TITLE_PARTS) CLIENT else it }
            NCMOUSEMOVE -> { over(w.toInt()); track(h) }
            NCMOUSELEAVE -> { over(0); show { pressed = 0 } }
            NCLBUTTONDOWN, NCLBUTTONDBLCLK -> if (w.toInt() in BUTTONS) { show { pressed = w.toInt() }; down = w.toInt(); return 0 }
            NCLBUTTONUP -> if (w.toInt() in BUTTONS) { if (down == w.toInt()) press(down); down = 0; show { pressed = 0 }; return 0 }
            NCACTIVATE -> { val on = w != 0L; show { active = on } }
            SIZE -> { val max = w == 2L; over(0); show { maximized = max }; adopt() }
        }
        return user.CallWindowProcW(before, h, msg, w, l)
    }

    private var down = 0
    private var last = 0
    private fun over(code: Int) { val b = if (code in BUTTONS) code else 0; if (b != last) { last = b; show { hover = b; if (b == 0) pressed = 0 } } }

    /** What a point of the screen is, when it is in the bar. */
    private fun where(x: Int, y: Int): Long? {
        if (!inBar(y)) return null
        return partOfBar(x, y, rect(), edge(), user.IsZoomed(window), button)
    }

    /** Asks to hear when the mouse leaves the bar. */
    private fun track(h: Long) { user.TrackMouseEvent(Memory(24).apply { clear(); setInt(0, 24); setInt(4, 0x2 or 0x10); setLong(8, h) }) }

    /** This runs on the thread of the window; what the page shows changes on its own. */
    private fun show(change: () -> Unit) = SwingUtilities.invokeLater(change)

    companion object {
        const val MINIMIZE = 8; const val MAXIMIZE = 9; const val CLOSE = 20
        private val BUTTONS = setOf(MINIMIZE, MAXIMIZE, CLOSE)
        private const val WNDPROC = -4
        private const val SIZE = 0x5; private const val NCCALCSIZE = 0x83; private const val NCHITTEST = 0x84; private const val NCACTIVATE = 0x86
        private const val NCMOUSEMOVE = 0xA0; private const val NCLBUTTONDOWN = 0xA1; private const val NCLBUTTONUP = 0xA2; private const val NCLBUTTONDBLCLK = 0xA3
        private const val SYSCOMMAND = 0x112; private const val NCMOUSELEAVE = 0x2A2
        private const val TRANSPARENT = -1L; private const val CLIENT = 1L; private const val CAPTION = 2L
        private const val LEFT = 10L; private const val RIGHT = 11L; private const val TOP = 12L; private const val TOPLEFT = 13L; private const val TOPRIGHT = 14L
        /** What Windows still takes for its own title, menu and buttons below our bar. */
        private val TITLE_PARTS = setOf(CAPTION, 3L, 5L, TOP, MINIMIZE.toLong(), MAXIMIZE.toLong(), CLOSE.toLong(), 21L)
        private const val FRAMECHANGED = 0x20; private const val NOSIZE = 0x1; private const val NOMOVE = 0x2; private const val NOZORDER = 0x4; private const val NOACTIVATE = 0x10

        private val user: User by lazy { Native.load("user32", User::class.java) }

        private fun low(l: Long) = l.toShort().toInt()
        private fun high(l: Long) = (l shr 16).toShort().toInt()

        /** [rect] is the window with its edges: left, top, right, bottom. */
        internal fun partOfBar(x: Int, y: Int, rect: IntArray, edge: Int, maximized: Boolean, button: Int): Long {
            val (left, top, right) = rect
            if (!maximized) {
                val high = y < top + edge
                if (x < left + edge) return if (high) TOPLEFT else LEFT
                if (x >= right - edge) return if (high) TOPRIGHT else RIGHT
                // Half the edge is enough to take hold of, and leaves more of the buttons.
                if (y < top + edge / 2) return TOP
            }
            if (button <= 0) return CAPTION
            val fromRight = right - edge - x
            return when { fromRight <= 0 -> if (maximized) CLOSE.toLong() else RIGHT; fromRight <= button -> CLOSE.toLong(); fromRight <= button * 2 -> MAXIMIZE.toLong(); fromRight <= button * 3 -> MINIMIZE.toLong(); else -> CAPTION }
        }

        /** Takes over the title of the window with this handle, or returns null where that does not work. The system's own title then stays. */
        fun take(handle: Long): WindowsFrame? = runCatching { user.GetDpiForWindow(handle); WindowsFrame(handle).also { it.start() } }.onFailure { warn("The title bar stays as it is", it) }.getOrNull()

        /** Gives the frame around a window, and the system's title bar where it is still there, the colours of the page. Windows 10 only knows light and dark. */
        fun paint(handle: Long, dark: Boolean, page: Int) {
            runCatching {
                val dwm = Native.load("dwmapi", Dwm::class.java)
                fun set(what: Int, value: Int) = dwm.DwmSetWindowAttribute(handle, what, Memory(4).apply { setInt(0, value) }, 4)
                set(20, if (dark) 1 else 0)
                // Windows wants blue, green, red.
                set(35, (page and 0xFF shl 16) or (page and 0xFF00) or (page shr 16 and 0xFF))
            }.onFailure { warn("The frame keeps its colour", it) }
        }

        /** False when the person turned off animations in the settings of Windows. */
        fun animations(): Boolean = runCatching { Memory(4).let { m -> m.setInt(0, 1); user.SystemParametersInfoW(0x1042, 0, m, 0); m.getInt(0) != 0 } }.getOrDefault(true)
    }

    @Suppress("FunctionName")
    private interface User : StdCallLibrary {
        fun GetWindowLongPtrW(h: Long, what: Int): Long
        fun SetWindowLongPtrW(h: Long, what: Int, proc: Proc): Long
        fun CallWindowProcW(proc: Long, h: Long, msg: Int, w: Long, l: Long): Long
        fun PostMessageW(h: Long, msg: Int, w: Long, l: Long): Boolean
        fun SetWindowPos(h: Long, after: Long, x: Int, y: Int, cx: Int, cy: Int, flags: Int): Boolean
        fun EnumChildWindows(h: Long, each: Each, l: Long): Boolean
        fun GetWindowRect(h: Long, rect: Pointer): Boolean
        fun IsZoomed(h: Long): Boolean
        fun GetDpiForWindow(h: Long): Int
        fun GetSystemMetricsForDpi(what: Int, dpi: Int): Int
        fun TrackMouseEvent(event: Pointer): Boolean
        fun SystemParametersInfoW(what: Int, n: Int, value: Pointer, ini: Int): Boolean
    }

    @Suppress("FunctionName")
    private interface Dwm : Library { fun DwmSetWindowAttribute(h: Long, what: Int, value: Pointer, size: Int): Int }

    private fun interface Proc : StdCallLibrary.StdCallCallback { fun callback(h: Long, msg: Int, w: Long, l: Long): Long }
    private fun interface Each : StdCallLibrary.StdCallCallback { fun callback(h: Long, l: Long): Boolean }
}
