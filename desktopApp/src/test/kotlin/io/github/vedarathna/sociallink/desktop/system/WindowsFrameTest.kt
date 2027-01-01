package io.github.vedarathna.sociallink.desktop.system

import org.junit.Assert.assertEquals
import org.junit.Test

/** Which part of our own title bar a point of the screen is. Taking over a real window is checked by ci/desktop-windows.ps1. */
class WindowsFrameTest {
    // A window from 100, 100 to 1100, 800 with an edge of 8 and buttons of 46.
    private fun part(x: Int, y: Int, maximized: Boolean = false, rect: IntArray = intArrayOf(100, 100, 1100, 800)) = WindowsFrame.partOfBar(x, y, rect, 8, maximized, 46).toInt()

    @Test fun theButtonsAreAtTheRight() {
        assertEquals(WindowsFrame.CLOSE, part(1091, 120)); assertEquals(WindowsFrame.CLOSE, part(1046, 120))
        assertEquals(WindowsFrame.MAXIMIZE, part(1045, 120)); assertEquals(WindowsFrame.MINIMIZE, part(999, 120))
        assertEquals(2, part(953, 120)); assertEquals(2, part(300, 130))
    }

    @Test fun theEdgesStillResize() {
        assertEquals(12, part(500, 101)); assertEquals(13, part(101, 101)); assertEquals(14, part(1099, 101))
        assertEquals(10, part(101, 120)); assertEquals(11, part(1095, 120))
    }

    @Test fun aMaximizedWindowHasItsButtonsInTheCornerOfTheScreen() {
        // Windows puts the edges of a maximised window outside the screen.
        val full = intArrayOf(-8, -8, 1928, 1048)
        assertEquals(WindowsFrame.CLOSE, part(1919, 0, true, full)); assertEquals(2, part(0, 0, true, full)); assertEquals(WindowsFrame.MAXIMIZE, part(1870, 5, true, full))
    }
}
