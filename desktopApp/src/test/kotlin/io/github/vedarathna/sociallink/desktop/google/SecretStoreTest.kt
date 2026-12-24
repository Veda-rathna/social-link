package io.github.vedarathna.sociallink.desktop.google

import io.github.vedarathna.sociallink.desktop.Os
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions

class SecretStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val dir get() = File(folder.root, "data")
    private val value = "{\"refresh\":\"1//0g-ü \$x 'y'\"}"

    private fun roundTrip(s: SecretStore) {
        s.remove("test"); assertNull(s.get("test"))
        s.set("test", "old"); s.set("test", value); assertEquals(value, s.get("test"))
        s.remove("test"); s.remove("test"); assertNull(s.get("test"))
    }

    /** Runs the real place for secrets where the tests run on Windows or a Mac. */
    @Test fun `the store of this computer`() {
        assumeTrue(Os.current != Os.LINUX)
        roundTrip(SecretStore.system(dir, "Social Link test"))
    }

    @Test fun `windows files are sealed`() {
        assumeTrue(Os.current == Os.WINDOWS)
        val s = SecretStore.system(dir); s.set("test", value)
        assertFalse("refresh" in File(dir, "test.secret").readBytes().decodeToString())
        File(dir, "test.secret").writeText("broken"); assertNull(s.get("test"))
    }

    @Test fun `memory and file`() { roundTrip(MemorySecrets()); roundTrip(FileSecrets(dir)) }

    @Test fun `only the person can read the file`() {
        assumeTrue(Os.current != Os.WINDOWS)
        val f = File(dir, "test.secret"); dir.mkdirs(); f.writeText("old"); f.setReadable(true, false)
        FileSecrets(dir).set("test", value)
        assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(f.toPath())))
        assertEquals(listOf("test.secret"), dir.list()!!.toList())
        assertThrows(IllegalArgumentException::class.java) { FileSecrets(dir).get("../x") }
    }

    /** A pretend secret-tool that keeps the secret in a file and writes down its command lines. */
    private fun tool(body: String? = null): String {
        val kept = File(folder.root, "ring"); val log = File(folder.root, "log")
        return File(folder.root, "secret-tool").apply {
            writeText("#!/bin/sh\necho \"\$@\" >> '$log'\n" + (body ?: "case \"\$1\" in\nstore) cat > '$kept';;\nlookup) [ -f '$kept' ] && cat '$kept';;\nclear) rm -f '$kept';;\nesac\n"))
            setExecutable(true)
        }.path
    }

    @Test fun `linux keyring`() {
        assumeTrue(Os.current == Os.LINUX)
        val s = LinuxSecrets("Social Link", FileSecrets(dir), tool())
        roundTrip(s)
        s.set("test", value)
        assertFalse("no file when the keyring works", File(dir, "test.secret").exists())
        val lines = File(folder.root, "log").readText()
        assertTrue("store --label=Social Link service Social Link account test" in lines); assertFalse("refresh" in lines)
    }

    @Test fun `linux without a keyring`() {
        assumeTrue(Os.current == Os.LINUX)
        roundTrip(LinuxSecrets("Social Link", FileSecrets(dir), "/no/such/secret-tool"))
        val broken = LinuxSecrets("Social Link", FileSecrets(dir), tool("echo 'Cannot autolaunch D-Bus' >&2; exit 1"))
        broken.set("test", value); broken.remove("test"); assertFalse(File(dir, "test.secret").exists())
        broken.set("test", value); assertEquals(value, broken.get("test")); assertTrue(File(dir, "test.secret").exists())
        // The keyring works again: the next secret moves there, and the file goes.
        val back = LinuxSecrets("Social Link", FileSecrets(dir), tool())
        assertEquals(value, back.get("test")); back.set("test", "new")
        assertFalse(File(dir, "test.secret").exists()); assertEquals("new", back.get("test"))
        // A locked keyring is not the same as no secret.
        assertThrows(IOException::class.java) { LinuxSecrets("Social Link", FileSecrets(dir), tool("echo locked >&2; exit 1")).get("test") }
    }
}
