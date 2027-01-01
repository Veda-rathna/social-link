package io.github.vedarathna.sociallink.desktop

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.platform.CrashFile
import io.github.vedarathna.sociallink.platform.Crypto
import io.github.vedarathna.sociallink.work.AppLock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The PIN, the password on backup files, and the report after a crash. */
class LockTest {
    @get:Rule val tmp = TemporaryFolder()
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun json(s: String) = AppJson.parseToJsonElement(s).jsonObject

    /** The answers are those of RFC 4231 and of the well-known PBKDF2-HMAC-SHA256 test, so every device opens what another one locked. */
    @Test fun sameAsEverywhere() {
        assertEquals("5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843", hex(Crypto.hmac("Jefe".toByteArray(), "what do ya want for nothing?".toByteArray())))
        assertEquals("c5e478d59288c841aa530db6845c4c8d962893a001ce4e11a4963873aa98134a", hex(Crypto.stretch("password", "salt".toByteArray(), 4096)))
    }

    @Test fun backupNeedsItsPassword() {
        val text = """{"app":"social-link","items":[{"id":"a","name":"Meena மீனா"}]}"""
        val locked = lockBackup(text, "correct horse", rounds = 1000)
        assertFalse("no name can be read", "Meena" in locked)
        val file = json(locked)
        assertTrue(isLocked(file)); assertFalse(isLocked(json(text)))
        assertEquals(text, openBackup(file, "correct horse"))
        assertNull(openBackup(file, "correct horse ")); assertNull(openBackup(file, ""))
        assertNotEquals("the same file never looks the same", locked, lockBackup(text, "correct horse", rounds = 1000))
    }
    @Test fun changedBackupIsRefused() {
        val file = json(lockBackup("""{"items":[]}""", "correct horse", rounds = 1000))
        fun flip(s: String) = (if (s[0] == 'A') "B" else "A") + s.drop(1)
        for (part in listOf("salt", "iv", "data", "seal")) assertNull(part, openBackup(file.edit(part to flip(file.str(part))), "correct horse"))
        assertNull(openBackup(file.edit("rounds" to 999), "correct horse")); assertNull("a file cannot ask for hours of work", openBackup(file.edit("rounds" to 2_000_000_000), "correct horse"))
        assertNull(openBackup(JsonObject(emptyMap()).edit("locked" to 1), "correct horse"))
    }

    private fun prefs() = Prefs(PreferenceDataStoreFactory.create { File(tmp.newFolder(), "p.preferences_pb") }, NoVault, "91")

    @Test fun pinOpensAndTimeCloses() = runBlocking {
        var now = 1_000_000L
        val prefs = prefs()
        suspend fun shut(l: AppLock) = l.isShut(prefs.flow.first())
        val lock = AppLock(prefs) { now }
        assertFalse("open without a PIN", shut(lock))
        lock.setPin("2580")
        assertFalse("the person who set it goes on", shut(lock))
        assertFalse("the PIN itself is not kept", "2580" in prefs.flow.first().lock)
        lock.leave(); now += 59_000; lock.back(); assertFalse("back soon", shut(lock))
        lock.leave(); now += 61_000; lock.back(); assertTrue("after a minute", shut(lock))
        assertFalse(lock.tryPin("0000")); assertTrue(shut(lock))
        assertTrue(lock.tryPin("2580")); assertFalse(shut(lock))
        lock.leave(); now -= 500_000; lock.back(); assertTrue("a clock turned back", shut(lock))
        assertTrue("the next start asks again", shut(AppLock(prefs) { now }))
        lock.remove(); assertFalse(shut(lock))
    }
    @Test fun guessingGetsSlow() = runBlocking {
        var now = 1_000_000L
        val prefs = prefs()
        val lock = AppLock(prefs) { now }
        lock.setPin("2580")
        repeat(5) { assertFalse(lock.tryPin("1111")) }
        assertFalse("even the right one has to wait", lock.tryPin("2580"))
        now += 30_001
        assertFalse(lock.tryPin("1111"))
        assertEquals("twice as long", 60_000L, prefs.flow.first().lockUntil - now)
        now += 60_001
        assertTrue(lock.tryPin("2580")); assertEquals(0, prefs.flow.first().lockFails)
    }

    @Test fun crashReportHasNoWordsOfThePerson() {
        val file = CrashFile(File(tmp.root, "crash.txt").path)
        val before = Thread.getDefaultUncaughtExceptionHandler()
        var passedOn = false
        try {
            Thread.setDefaultUncaughtExceptionHandler { _, _ -> passedOn = true }
            file.watch("1.2.3", "Test 1")
            Thread { throw IllegalStateException("Meena 98400 11111\n at Meena(home)", RuntimeException("Meena again")) }.apply { start(); join() }
        } finally { Thread.setDefaultUncaughtExceptionHandler(before) }
        val text = file.read()!!
        assertTrue("the system still hears of it", passedOn)
        assertFalse(text, "Meena" in text || "98400" in text)
        assertTrue(text, text.startsWith("Social Link 1.2.3, Test 1") && "IllegalStateException" in text && "Caused by RuntimeException" in text && "LockTest" in text)
        file.clear(); assertNull(file.read())
    }
}
