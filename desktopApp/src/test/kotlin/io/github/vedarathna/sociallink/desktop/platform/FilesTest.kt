package io.github.vedarathna.sociallink.desktop.platform

import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.datatransfer.Clipboard
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.image.BufferedImage
import java.io.File

private class Holds(private vararg val items: Pair<DataFlavor, Any>) : Transferable {
    override fun getTransferDataFlavors() = items.map { it.first }.toTypedArray()
    override fun isDataFlavorSupported(f: DataFlavor) = items.any { it.first == f }
    override fun getTransferData(f: DataFlavor): Any = items.first { it.first == f }.second
}

private val html = DataFlavor("text/html;class=java.lang.String")
private val uris = DataFlavor("text/uri-list;class=java.lang.String")

class FilesTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun savesAndReplaces() {
        val f = File(tmp.root, "a.json")
        assertTrue(write(f, "one".toByteArray())); assertEquals("one", f.readText())
        assertTrue(write(f, "two".toByteArray())); assertEquals("two", f.readText())
        assertEquals(listOf("a.json"), tmp.root.list()!!.toList())
    }

    @Test fun aFailureLeavesNothingBehind() {
        assertFalse(write(File(tmp.root, "no/such/a.json"), ByteArray(3)))
        val dir = tmp.newFolder("taken.json"); File(dir, "x").writeText("kept")
        assertFalse(write(dir, ByteArray(3))); assertEquals("kept", File(dir, "x").readText())
        assertEquals(listOf("taken.json"), tmp.root.list()!!.toList())
    }

    @Test fun replacesWhatALinkPointsTo() {
        val real = tmp.newFile("real.json"); val link = File(tmp.root, "link.json")
        java.nio.file.Files.createSymbolicLink(link.toPath(), real.toPath())
        assertTrue(write(link, "new".toByteArray()))
        assertTrue(java.nio.file.Files.isSymbolicLink(link.toPath())); assertEquals("new", real.readText())
    }

    @Test fun addsTheExtension() {
        assertEquals("b.json", withExtension(File(tmp.root, "b"), "json").name)
        assertEquals("b.JSON", withExtension(File(tmp.root, "b.JSON"), "json").name)
        assertEquals("b.txt.json", withExtension(File(tmp.root, "b.txt"), "json").name)
        assertEquals("b", withExtension(File(tmp.root, "b"), "").name)
        // The dialog did not ask about "c.json", so it stays.
        tmp.newFile("c.json")
        assertEquals("c (1).json", withExtension(File(tmp.root, "c"), "json").name)
    }

    @Test fun makesNamesSafe() {
        assertEquals("_.._etc_passwd", safeName("../../etc/passwd"))
        assertEquals("a_b_c_.vcf", safeName("a\\b:c\n.vcf"))
        assertEquals("_CON.txt", safeName("CON.txt"))
        assertEquals("file", safeName(" .. "))
        assertTrue(safeName("x".repeat(500) + ".json").let { it.length <= 120 && it.endsWith(".json") })
    }

    @Test fun limitsReading() {
        val f = tmp.newFile("big"); f.writeBytes(ByteArray(100))
        assertEquals(100, readUpTo(f, 100)!!.size); assertNull(readUpTo(f, 99))
        assertNull(readUpTo(tmp.root, 99)); assertNull(readUpTo(File(tmp.root, "none"), 99))
        assertNull(ByteArray(10).inputStream().readUpTo(9))
        java.io.RandomAccessFile(f, "rw").use { it.setLength(MAX_FILE + 1L) }
        assertEquals(0, readAll(listOf(f)).single().bytes.size)
    }

    @Test fun dialogTitlesAndNamesStayOneArgument() {
        val title = "--save \$(x) ; \"q\""
        val z = dialogCommand("/usr/bin/zenity", "zenity", title, listOf("json"), false, "--help.json", "/home/a")
        assertTrue("--title=$title" in z); assertTrue("--filename=/home/a/--help.json" in z); assertTrue("--save" in z)
        val k = dialogCommand("/usr/bin/kdialog", "kdialog", title, listOf("png"), true, null, "/home/a")
        assertEquals(listOf("/usr/bin/kdialog", "--title", title, "--multiple", "--separate-output", "--getopenfilename", "/home/a", "*.png *.PNG"), k)
    }

    @Test fun readsDialogAnswers() {
        assumeTrue("These dialogs are only used on Linux", File("/bin/sh").exists())
        assertEquals(listOf(File("/a b"), File("/c")), run(listOf("/bin/sh", "-c", "printf '/a b\\n/c\\n'")))
        assertEquals(emptyList<File>(), run(listOf("/bin/sh", "-c", "exit 1")))
        assertNull(run(listOf("/bin/sh", "-c", "exit 255"))); assertNull(run(listOf("/no/such/program")))
    }

    @Test fun takesDrops() {
        val f = tmp.newFile("p 1.png"); f.writeText("abc")
        fun get(t: Transferable) = dropped(t)?.invoke()
        assertEquals("abc", get(Holds(DataFlavor.javaFileListFlavor to listOf(f)))!!.single().bytes.decodeToString())
        assertEquals("p 1.png", get(Holds(uris to "# from a file manager\r\n${f.toURI()}\r\n"))!!.single().name)
        val inline = get(Holds(html to "<img src=\"data:image/jpeg;base64,YWJj\">"))!!.single()
        assertEquals("picture.jpg", inline.name); assertEquals("abc", inline.bytes.decodeToString())
        val drawn = get(Holds(DataFlavor.imageFlavor to BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB)))!!.single()
        assertNotNull(memoryPhoto(drawn.bytes))
        // Web addresses are not downloaded, and text is not taken.
        assertNull(get(Holds(uris to "https://example.com/a.png", html to "<img src=\"https://example.com/a.png\">")))
        assertFalse(mayDrop(java.awt.datatransfer.StringSelection("hello")))
        assertTrue(mayDrop(Holds(html to "")))
    }

    @Test fun clipboard() {
        val c = Clipboard("test")
        assertNull(clipboardText(c)); assertNull(clipboardPicture(c))
        assertTrue(copyText("Zoë 👋", c)); assertEquals("Zoë 👋", clipboardText(c)); assertNull(clipboardPicture(c))
        c.setContents(Holds(DataFlavor.imageFlavor to BufferedImage(3, 2, BufferedImage.TYPE_INT_ARGB)), null)
        val png = clipboardPicture(c)!!
        assertEquals("PNG", png.decodeToString(1, 4)); assertNotNull(personPhoto(png))
        val f = tmp.newFile("x.png"); f.writeBytes(png)
        c.setContents(Holds(DataFlavor.javaFileListFlavor to listOf(f)), null)
        assertArrayEquals(png, clipboardPicture(c))
        f.writeText("not a picture"); assertNull(clipboardPicture(c))
    }
}

class DropModifierTest {
    @Test fun composes() {
        val scene = androidx.compose.ui.ImageComposeScene(100, 100) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.dropFiles({}, {})) }
        try { scene.render() } finally { scene.close() }
    }
}
