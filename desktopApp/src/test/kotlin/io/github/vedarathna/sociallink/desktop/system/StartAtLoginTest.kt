package io.github.vedarathna.sociallink.desktop.system

import io.github.vedarathna.sociallink.desktop.Os
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import javax.xml.parsers.DocumentBuilderFactory

class StartAtLoginTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun onlyWhenInstalled() {
        val s = StartAtLogin(Os.LINUX, null, folder.root.path, emptyMap())
        assertFalse(s.available); assertFalse(s.set(true)); assertFalse(s.get())
        assertTrue(folder.root.list()!!.isEmpty())
    }

    @Test fun linux() {
        val s = StartAtLogin(Os.LINUX, "/opt/social-link/bin/Social Link", folder.root.path, emptyMap())
        assertFalse(s.get()); assertTrue(s.set(true)); assertTrue(s.get())
        val file = folder.root.resolve(".config/autostart/social-link.desktop")
        assertTrue("Exec=\"/opt/social-link/bin/Social Link\" --hidden\n" in file.readText())
        file.appendText("Hidden=true\n"); assertFalse(s.get())
        assertTrue(s.set(false)); assertFalse(file.exists()); assertTrue(s.set(false))
        assertTrue("Exec=\"/a\\\\\$b/100%%\\\\\"\" --hidden\n" in StartAtLogin.desktopFile("/a\$b/100%\""))
        val other = folder.newFolder("cfg")
        StartAtLogin(Os.LINUX, "/x", folder.root.path, mapOf("XDG_CONFIG_HOME" to other.path)).set(true)
        assertTrue(other.resolve("autostart/social-link.desktop").exists())
    }

    @Test fun mac() {
        val s = StartAtLogin(Os.MAC, "/Applications/A & B.app/Contents/MacOS/Social Link", folder.root.path, emptyMap())
        assertTrue(s.set(true)); assertTrue(s.get())
        val text = folder.root.resolve("Library/LaunchAgents/io.github.vedarathna.sociallink.plist").readText()
        val factory = DocumentBuilderFactory.newInstance().apply { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        val array = factory.newDocumentBuilder().parse(text.byteInputStream()).getElementsByTagName("array").item(0).childNodes
        assertEquals(listOf("/Applications/A & B.app/Contents/MacOS/Social Link", "--hidden"), (0 until array.length).map { array.item(it).textContent })
        assertTrue(s.set(false)); assertFalse(s.get())
    }

    @Test fun windows() {
        val r = FakeRegistry()
        val s = StartAtLogin(Os.WINDOWS, "C:\\Social Link\\Social Link.exe", folder.root.path, emptyMap(), r)
        assertFalse(s.get()); assertTrue(s.set(true)); assertTrue(s.get())
        assertEquals("\"C:\\Social Link\\Social Link.exe\" --hidden", r.all[StartAtLogin.RUN to "Social Link"])
        r.all[StartAtLogin.APPROVED to "Social Link"] = byteArrayOf(3, 0, 0); assertFalse(s.get())
        s.set(true); assertTrue(s.get())
        r.all[StartAtLogin.APPROVED to "Social Link"] = byteArrayOf(2, 0, 0); assertTrue(s.get())
        s.set(false); assertTrue(r.all.isEmpty())
    }
}
