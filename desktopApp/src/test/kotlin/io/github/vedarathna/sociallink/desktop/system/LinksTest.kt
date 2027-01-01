package io.github.vedarathna.sociallink.desktop.system

import io.github.vedarathna.sociallink.desktop.Os
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission

class LinksTest {
    @get:Rule val folder = TemporaryFolder()
    private val key = "a1".repeat(24)

    @Test fun everyLinkOfTheProgramComesBackFromOutside() {
        for (l in listOf("open/today", "open/person/c_abc12", "open/event/demo_x", "open/add/note", "call/c_1", "wish/c_1/bday", "done/c_1|bday|2026", "later/c_1", "remindDone/e_1", "remindTomorrow/e_1")) {
            val link = AppLink.parse(l)
            assertNotNull(l, link)
            assertEquals(link, AppLink.fromUri(link!!.uri(key), key))
            assertEquals(l, link.toString())
        }
        assertEquals("sociallink:open/today", AppLink.parse("open/today")!!.uri(key))
    }

    @Test fun onlyShowingAScreenWorksWithoutTheKey() {
        assertEquals(setOf(Verb.OPEN), Verb.entries.filter { it.safe }.toSet())
        assertNotNull(AppLink.fromUri("SocialLink:open/person/c_1", key))
        for (l in listOf("call/c_1", "wish/c_1/bday", "done/c_1", "later/c_1", "remindDone/e_1", "remindTomorrow/e_1"))
            for (end in listOf("", "?k=", "?k=" + "b".repeat(48), "?$key", "?x=$key")) assertNull(l + end, AppLink.fromUri("sociallink:$l$end", key))
        assertNull(AppLink.fromUri("sociallink:done/c_1?k=", ""))
    }

    @Test fun strangeLinksAreIgnored() {
        for (u in listOf("sociallink:", "sociallink:open", "sociallink:open/", "sociallink:open/person/", "sociallink:open/person/a/b", "sociallink:open/person/a b", "sociallink:open/person/a%20b",
            "sociallink:open/person/%2e%2e%2fx", "sociallink:open/person/a%00", "sociallink:open/person/a%", "sociallink:open/person/é", "sociallink:open/person/a+b", "sociallink:open/today?x=1", "sociallink:open/today#x",
            "sociallink:delete/x", "sociallink:OPEN/today", "sociallink:open/settings", "http:open/today", "sociallink:open/today\n", "sociallink:open/person/" + "a".repeat(121)))
            assertNull(u, AppLink.fromUri(u, key))
    }

    @Test fun linksFromLiforaShowAScreen() {
        assertEquals("open/person/c_1", AppLink.fromUri("sociallink://open/person/c_1", key).toString())
        assertEquals("open/connect?files=1AbC_d-9,2xyzZ", AppLink.fromUri("sociallink://open/connect?files=1AbC_d-9%2C2xyzZ", key).toString())
        for (u in listOf("sociallink://open/connect", "sociallink://open/connect?files=1AbCd", "sociallink://open/connect?files=1AbCd,2/yz5", "sociallink://open/connect?files=1AbCd,2xyzZ,3xyzZ",
            "sociallink://open/connect?files=1AbCd,2xyzZ&k=$key", "sociallink://done/c_1?k=$key", "sociallink-test://open/today")) assertNull(u, AppLink.fromUri(u, key))
    }

    @Test fun argumentsOfAStart() {
        val vcf = folder.newFile("My people.VCF"); val csv = folder.newFile("a.csv"); val exe = folder.newFile("a.exe")
        val files = readArgs(listOf(vcf.path, csv.toURI().toString(), exe.path, vcf.path, "missing.vcf", "--odd"), key)
        assertEquals(listOf(vcf, csv).map { it.absoluteFile }, files.files)
        assertTrue(files.front); assertNull(files.link)
        assertFalse(readArgs(listOf("--hidden"), key).front)
        assertTrue(readArgs(emptyList(), key).front)
        val link = readArgs(listOf("sociallink:open/today"), key)
        assertEquals("open/today", link.link.toString()); assertTrue(link.front)
        assertFalse(readArgs(listOf("sociallink:done/x?k=$key"), key).front)
        // A page that breaks out of the quotes cannot add a file, and a bad link does nothing at all.
        val bad = readArgs(listOf("sociallink:x", vcf.path), key)
        assertTrue(bad.files.isEmpty()); assertNull(bad.link); assertFalse(bad.front)
    }

    @Test fun theKeyStaysAndIsPrivate() {
        val key = linkKey(folder.root)
        assertEquals(48, key.length)
        assertEquals(key, linkKey(folder.root))
        val file = folder.root.resolve("link.key")
        if (Os.current != Os.WINDOWS) assertEquals(setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE), Files.getPosixFilePermissions(file.toPath()))
        file.writeText("broken")
        assertNotEquals("broken", linkKey(folder.root))
        assertEquals(1, folder.root.list()!!.size)
    }

    @Test fun placeOfTheProgram() {
        assertNull(Installed.program(Os.LINUX, null, mapOf("APPIMAGE" to "/x")))
        assertEquals("/a/Social Link.AppImage", Installed.program(Os.LINUX, "/tmp/.mount/bin/Social Link", mapOf("APPIMAGE" to "/a/Social Link.AppImage")))
        assertEquals("C:\\x.exe", Installed.program(Os.WINDOWS, "C:\\x.exe", mapOf("APPIMAGE" to "/x")))
    }
}
