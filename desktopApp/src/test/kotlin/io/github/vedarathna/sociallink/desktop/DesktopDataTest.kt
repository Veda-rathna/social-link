package io.github.vedarathna.sociallink.desktop

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import io.github.vedarathna.sociallink.data.*
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.Rectangle
import java.io.File

class DesktopDataTest {
    @get:Rule val tmp = TemporaryFolder()
    private val card = "BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Meena Kumar\r\nTEL:+91 98400 11111\r\nEND:VCARD\r\nBEGIN:VCARD\r\nVERSION:3.0\r\nFN:arun\r\nTEL:98400 22222\r\nEND:VCARD\r\n"

    @Test fun contactsStayAfterAnEmptyFile() = runBlocking {
        val dir = File(tmp.root, "contacts")
        val c = ContactFile(dir)
        assertFalse(c.allowed())
        assertEquals(2, c.take("people.vcf", card.toByteArray()))
        assertEquals(0, c.take("other.csv", "nothing here".toByteArray()))
        assertEquals(listOf("arun", "Meena Kumar"), c.read().map { it.name })
        assertEquals("the next start reads the same file", 2, ContactFile(dir).read().size)
        c.clear()
        assertFalse(c.allowed()); assertTrue(c.read().isEmpty())
    }

    private class Web(var answer: () -> HttpAnswer) : Http {
        val asked = ArrayList<String>()
        override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?, once: Boolean): HttpAnswer { asked += url; return answer() }
    }
    private fun ics(title: String) = "BEGIN:VCALENDAR\r\nVERSION:2.0\r\nX-WR-CALNAME:Work\r\nBEGIN:VEVENT\r\nUID:1\r\nDTSTART:20261224T100000\r\nDTEND:20261224T110000\r\nSUMMARY:$title\r\nEND:VEVENT\r\nEND:VCALENDAR\r\n"
    private val day = LocalDate(2026, 12, 24)

    @Test fun calendarsComeFromTheWebAndStayWithoutIt() = runBlocking {
        val web = Web { HttpAnswer(200, ics("Plan").toByteArray()) }
        val dir = File(tmp.root, "calendars")
        val c = FileCalendars(dir, web)
        assertFalse("an open address is refused", c.addAddress("http://example.com/a.ics"))
        assertTrue(web.asked.isEmpty())
        assertTrue(c.addAddress(" webcal://example.com/a.ics "))
        assertEquals("https://example.com/a.ics", web.asked.single())
        assertEquals("Work", c.all.single().name)
        assertEquals(listOf("Plan"), c.events(day, day, emptySet()).map { it.title })
        web.answer = { HttpAnswer(200, ics("New plan").toByteArray()) }
        c.refresh(after = -1)
        assertEquals("New plan", c.events(day, day, emptySet()).single().title)
        web.answer = { throw NetError.offline() }
        c.refresh(after = -1)
        web.answer = { HttpAnswer(200, "<html>Sign in</html>".toByteArray()) }
        c.refresh(after = -1)
        assertEquals("New plan", FileCalendars(dir, web).events(day, day, emptySet()).single().title)
        assertTrue(c.events(day, day, setOf(c.all.single().id)).isEmpty())
        c.clear()
        assertFalse(FileCalendars(dir, web).allowed())
        assertEquals(emptyList<File>(), dir.listFiles().orEmpty().toList())
    }

    @Test fun windowComesBackWhereItWasButNeverOffTheScreen() {
        val file = File(tmp.root, "window.properties")
        val screen = Rectangle(0, 0, 1920, 1080); val second = Rectangle(1920, 0, 1920, 1080)
        WindowMemory(file).keep(WindowState(position = WindowPosition(2100.dp, 50.dp), size = DpSize(1000.dp, 700.dp)))
        val m = WindowMemory(file)
        assertEquals(WindowPosition(2100.dp, 50.dp), m.state(listOf(screen, second)).position)
        assertFalse("the second screen is gone", m.state(listOf(screen)).position.isSpecified)
        assertEquals(DpSize(1000.dp, 700.dp), m.state(listOf(screen)).size)
        m.keep(WindowState(WindowPlacement.Maximized))
        val again = WindowMemory(file).state(listOf(screen, second))
        assertEquals(WindowPlacement.Maximized, again.placement)
        assertEquals("the size for later is kept", DpSize(1000.dp, 700.dp), again.size)
        file.writeText("width=nonsense\nx=NaN")
        assertEquals(DpSize(1240.dp, 820.dp), WindowMemory(file).state(listOf(screen)).size)
    }
}
