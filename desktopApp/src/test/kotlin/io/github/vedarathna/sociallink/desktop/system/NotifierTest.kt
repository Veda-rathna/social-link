package io.github.vedarathna.sociallink.desktop.system

import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.ByteOrder
import java.util.Base64
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory

internal class FakeRegistry : Registry {
    val all = HashMap<Pair<String, String>, Any>()
    var writes = 0
    override fun get(path: String, name: String) = all[path to name]
    override fun set(path: String, name: String, value: String) { all[path to name] = value; writes++ }
    override fun remove(path: String, name: String) { all.remove(path to name) }
    override fun removeAll(path: String) { all.keys.removeIf { it.first == path || it.first.startsWith("$path\\") } }
}

class NotifierTest {
    @get:Rule val folder = TemporaryFolder()
    private val evil = "O'Neil \"</text><b>\" & \$(calc) `x` %PATH% \u0001 \uD800 😀 नमस्ते"
    private val note = Note("d1", evil, "$evil\nmore", "open/person/c_1", listOf(NoteAction("Done & \"out\"", "done/c_1|bday|2026"), NoteAction("Later", "later/c_1")))

    @Test fun toastHoldsAnyName() {
        val text = WindowsNotes.toast(note, "KEY")
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(text.byteInputStream())
        val clean = evil.replace("\u0001", "").replace("\uD800", "")
        assertEquals(clean, doc.getElementsByTagName("text").item(0).textContent)
        assertEquals("$clean\nmore", doc.getElementsByTagName("text").item(1).textContent)
        assertEquals("sociallink:open/person/c_1", doc.documentElement.getAttribute("launch"))
        val action = doc.getElementsByTagName("action").item(0).attributes
        assertEquals("sociallink:done/c_1%7Cbday%7C2026?k=KEY", action.getNamedItem("arguments").nodeValue)
        assertEquals("Done & \"out\"", action.getNamedItem("content").nodeValue)
        assertFalse("<actions" in WindowsNotes.toast(Note("a", "b", null, "open/today"), "KEY"))
    }

    @Test fun commandForWindowsNeverHasTheText() {
        val runs = ArrayList<Pair<List<String>, Map<String, String>>>()
        val way = WindowsNotes("KEY") { c, e -> runs += c to e; true }
        assertTrue(way.show(note)); way.show(Note("x", "y", null, "open/today")); way.cancel("d1")
        assertEquals(runs[0].first, runs[1].first)
        assertTrue(runs.all { (c, _) -> c.none { '"' in it } })
        val values = runs[0].second.mapValues { String(Base64.getDecoder().decode(it.value)) }
        assertEquals(WindowsNotes.toast(note, "KEY"), values["SL_XML"])
        assertEquals(16, values["SL_TAG"]!!.length)
        assertEquals(runs[0].second["SL_TAG"], runs[2].second["SL_TAG"])
    }

    @Test fun windowsIsToldOnce() {
        val r = FakeRegistry()
        WindowsSetup(r).register("C:\\Program Files\\Social Link\\Social Link.exe", "C:\\icon.png")
        assertEquals("\"C:\\Program Files\\Social Link\\Social Link.exe\" \"%1\"", r.all["Software\\Classes\\sociallink\\shell\\open\\command" to ""])
        assertEquals("", r.all["Software\\Classes\\sociallink" to "URL Protocol"])
        val writes = r.writes
        WindowsSetup(r).register("C:\\Program Files\\Social Link\\Social Link.exe", "C:\\icon.png")
        assertEquals(writes, r.writes)
        WindowsSetup(r).unregister()
        assertTrue(r.all.isEmpty())
    }

    @Test fun textIsNeverAnOptionOrPartOfAScript() {
        val n = Note("a", "-e do shell script", "--help <b>&", "open/today")
        assertEquals(listOf("--", "-e do shell script", "--help <b>&"), MacNotes.command(n).takeLast(3))
        assertEquals(listOf("--", "-e do shell script", "--help &lt;b&gt;&amp;"), NotifySend.command(n, "/i.png").takeLast(3))
        assertEquals(listOf("--", "Social Link", "Hello"), MacNotes.command(Note("a", "Hello", null, "open/today")).takeLast(3))
    }

    @Test fun theNextWayIsUsedWhenOneFails() {
        val seen = LinkedBlockingQueue<String>(); val links = ArrayList<String>()
        val tray = BalloonNotes({ title, _ -> seen += title }, { links += it })
        val broken = object : NoteWay { override fun show(note: Note): Boolean = error("no") }
        val no = object : NoteWay { override fun show(note: Note) = false }
        val n = Notifier(listOf(broken, no, tray), tray)
        n.show(Note("a", "Hello", null, "open/today"))
        assertEquals("Hello", seen.poll(5, TimeUnit.SECONDS))
        n.balloonClicked(); n.balloonClicked()
        assertEquals(listOf("open/today"), links)
        n.close(); n.show(note)
    }

    @Test fun busValuesComeBack() {
        val type = "(ya{sv}asbg(su))"
        val value = listOf(7, mapOf("a" to ("i" to -1), "b" to ("as" to listOf("x", "é"))), emptyList<String>(), true, "a{sv}", listOf("t", 9))
        val bytes = DBus.Out().apply { put(type, value) }.bytes()
        assertEquals(value, DBus.In(bytes, ByteOrder.LITTLE_ENDIAN).value(type))
        assertEquals(6, DBus.typeEnd("a{sv}i", 5)); assertEquals(5, DBus.typeEnd("a{sv}i", 0))
        assertEquals("/run/user/1/bus", DBus.address("unix:path=/run/user/1/bus,guid=3", null))
        assertEquals("/a b", DBus.address("unix:abstract=/x;unix:path=/a%20b", null))
        assertNull(DBus.address("unix:abstract=/tmp/x", "/run/user/1"))
        assertEquals("/run/user/1/bus", DBus.address(null, "/run/user/1"))
    }

    /** With a real bus and a pretend desktop. */
    @Test fun linuxNotesOverARealBus() {
        val socket = folder.root.resolve("bus")
        val daemon = runCatching { ProcessBuilder("dbus-daemon", "--session", "--nofork", "--address=unix:path=$socket").redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start() }.getOrNull()
        assumeTrue("needs dbus-daemon", daemon != null)
        try {
            for (i in 1..100) if (!socket.exists()) Thread.sleep(50)
            val calls = LinkedBlockingQueue<DBus.Message>()
            var last = 41
            lateinit var desktop: DBus
            desktop = DBus(socket.toPath()) { m ->
                if (m.type == 1) {
                    calls += m
                    val (type, answer) = when (m.member) { "GetCapabilities" -> "as" to listOf(listOf("actions", "body-markup")); "Notify" -> "u" to listOf(if (m.body[1] == 0) ++last else m.body[1]!!); else -> "" to emptyList() }
                    desktop.send(2, type, answer, null, 5 to ("u" to m.serial), 6 to ("s" to m.sender))
                }
            }
            desktop.call(DBus.NAME, "/org/freedesktop/DBus", DBus.NAME, "RequestName", "su", LinuxNotes.NAME, 0)
            val links = LinkedBlockingQueue<String>()
            val way = LinuxNotes("/icon.png", { links += it }) { DBus(socket.toPath(), it) }
            fun click(number: Int, action: String) = desktop.send(4, "us", listOf(number, action), null, 1 to ("o" to LinuxNotes.PATH), 2 to ("s" to LinuxNotes.NAME), 3 to ("s" to "ActionInvoked"))
            fun next(name: String): DBus.Message { while (true) { val m = calls.poll(5, TimeUnit.SECONDS)!!; if (m.member == name) return m } }

            assertTrue(way.show(note))
            val body = next("Notify").body
            assertEquals(evil.replace("\uD800", "?"), body[3])
            assertTrue((body[4] as String).contains("&lt;/text&gt;&lt;b&gt;") && (body[4] as String).contains("&amp;"))
            assertEquals(listOf("default", "Open", "a0", "Done & \"out\"", "a1", "Later"), body[5])
            way.show(note)
            assertEquals(42, next("Notify").body[1])
            click(42, "a9"); click(7, "a0")
            // A strange button only takes the note away, and each note answers once.
            assertNull(links.poll(200, TimeUnit.MILLISECONDS))
            way.show(note); way.show(Note("n2", "Two", null, "open/today", listOf(NoteAction("Later", "later/c_2"))))
            click(43, "a0"); click(43, "a0"); click(44, "default")
            assertEquals("done/c_1|bday|2026", links.poll(5, TimeUnit.SECONDS)); assertEquals("open/today", links.poll(5, TimeUnit.SECONDS))
            assertNull(links.poll(200, TimeUnit.MILLISECONDS))
            way.show(Note("n3", "Three", null, "open/person/c_3")); way.cancel("n3")
            next("CloseNotification")
            way.cancelAll()
        } finally { daemon!!.destroy() }
    }
}
