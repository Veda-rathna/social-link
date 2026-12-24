package io.github.vedarathna.sociallink.desktop.system

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.InetAddress
import java.net.Socket
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class SingleInstanceTest {
    @get:Rule val folder = TemporaryFolder()
    private val got = LinkedBlockingQueue<List<String>>()
    private fun next() = got.poll(5, TimeUnit.SECONDS)

    @Test fun theSecondHandsOverItsArguments() {
        SingleInstance(folder.root).use { first ->
            assertTrue(first.start(emptyList()) { got += it })
            val second = SingleInstance(folder.root)
            assertFalse(second.start(listOf("sociallink:open/person/x", "naïve 😀", "")) { fail() })
            assertEquals(listOf("sociallink:open/person/x", "naïve 😀", ""), next())
            second.close()
            assertFalse(SingleInstance(folder.root).start(emptyList()) { fail() })
            assertEquals(emptyList<String>(), next())
        }
        SingleInstance(folder.root).use { assertTrue(it.start(emptyList()) {}) }
    }

    @Test fun aCrashLeavesNothingInTheWay() {
        folder.root.resolve("instance").writeText("1 ${"0".repeat(64)} 1")
        folder.root.resolve("instance.lock").writeText("")
        SingleInstance(folder.root).use { first ->
            assertTrue(first.start(emptyList()) { got += it })
            assertFalse(SingleInstance(folder.root).start(listOf("a")) {})
            assertEquals(listOf("a"), next())
        }
    }

    @Test fun aFailingReceiverStillGetsTheNext() {
        SingleInstance(folder.root).use { first ->
            first.start(emptyList()) { got += it; if (it == listOf("a")) error("test") }
            for (a in listOf("a", "b")) { assertFalse(SingleInstance(folder.root).start(listOf(a)) {}); assertEquals(listOf(a), next()) }
        }
    }

    @Test fun strangersAreNotHeard() {
        SingleInstance(folder.root).use { first ->
            first.start(emptyList()) { got += it }
            val info = folder.root.resolve("instance")
            runCatching { Files.getPosixFilePermissions(info.toPath()) }.onSuccess { assertEquals(setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE), it) }
            Socket(InetAddress.getLoopbackAddress(), info.readText().substringBefore(' ').toInt()).use { s ->
                s.soTimeout = 5000
                s.getOutputStream().write(("POST / HTTP/1.1\r\nHost: x\r\n\r\n" + "x".repeat(100)).toByteArray())
                assertNotEquals(1, runCatching { s.getInputStream().read() }.getOrDefault(-1))
            }
            assertNull(got.poll(200, TimeUnit.MILLISECONDS))
        }
    }

    @Test fun gettingNoAnswerEnds() {
        SingleInstance(folder.root).use { first ->
            first.start(emptyList()) { got += it }
            folder.root.resolve("instance").delete()
            assertFalse(SingleInstance(folder.root, wait = 300).start(listOf("a")) { fail() })
        }
    }
}
