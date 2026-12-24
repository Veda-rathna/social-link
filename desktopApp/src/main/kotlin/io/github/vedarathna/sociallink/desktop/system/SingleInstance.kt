package io.github.vedarathna.sociallink.desktop.system

import com.sun.jna.Native
import com.sun.jna.win32.StdCallLibrary
import io.github.vedarathna.sociallink.desktop.Os
import java.awt.Desktop
import java.awt.desktop.AppReopenedListener
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileChannel
import java.nio.channels.OverlappingFileLockException
import java.nio.file.StandardOpenOption
import kotlin.concurrent.thread

/**
 * Keeps one copy of the program running for a data folder. The system frees the lock when the program ends in any way,
 * so a crash leaves nothing behind that matters. A second start finds the first through a file with a port and a secret.
 */
class SingleInstance(private val dir: File, private val wait: Long = 5000) : AutoCloseable {
    private val info = File(dir, "instance")
    private var lock: FileChannel? = null
    private var server: ServerSocket? = null

    /**
     * True when this is the first: [onArgs] then gets the arguments of every later start, on another thread, to be read
     * with [readArgs]. False when [args] went to the first, or it did not answer: then this program should end.
     */
    fun start(args: List<String>, onArgs: (List<String>) -> Unit): Boolean {
        dir.mkdirs()
        val until = System.nanoTime() + wait * 1_000_000
        do {
            if (takeLock()) { runCatching { listen(onArgs) }.onFailure { System.err.println("Later starts cannot be answered: $it") }; return true }
            // The first may be just starting, or just ending.
            if (runCatching { hand(args) }.getOrDefault(false)) return false
            Thread.sleep(100)
        } while (System.nanoTime() < until)
        return false
    }

    override fun close() {
        if (server != null) info.delete()
        runCatching { server?.close() }; runCatching { lock?.close() }
        server = null; lock = null
    }

    private fun takeLock(): Boolean {
        val channel = try { FileChannel.open(File(dir, "instance.lock").toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE) } catch (e: IOException) { return !info.exists() }
        val mine = try { channel.tryLock() != null } catch (e: OverlappingFileLockException) { false }
            // A folder on some network drives has no locks. Better two copies than none.
            catch (e: IOException) { true }
        if (mine) lock = channel else channel.close()
        return mine
    }

    private fun listen(onArgs: (List<String>) -> Unit) {
        info.delete()
        val secret = randomKey(SECRET / 2)
        val s = ServerSocket(0, 20, InetAddress.getLoopbackAddress())
        server = s
        thread(isDaemon = true, name = "later starts") {
            while (!s.isClosed) {
                val c = try { s.accept() } catch (e: IOException) { if (s.isClosed) break; Thread.sleep(200); continue }
                thread(isDaemon = true, name = "later start") { runCatching { c.use { receive(it, secret) } }.getOrNull()?.let { a -> runCatching { onArgs(a) }.onFailure(Throwable::printStackTrace) } }
            }
        }
        writePrivate(info, "${s.localPort} $secret ${ProcessHandle.current().pid()}")
    }

    private fun receive(c: Socket, secret: String): List<String>? {
        c.soTimeout = 3000
        val input = DataInputStream(c.getInputStream())
        // Any program on this computer, and any web page, can connect. Only this user can read the secret.
        if (!sameText(String(ByteArray(SECRET).also(input::readFully), Charsets.ISO_8859_1), secret)) return null
        val count = input.readInt()
        if (count !in 0..1000) return null
        val args = List(count) { val n = input.readInt(); if (n !in 0..100_000) return null; String(ByteArray(n).also(input::readFully)) }
        c.getOutputStream().write(OK)
        return args
    }

    private fun hand(args: List<String>): Boolean {
        val (port, secret, pid) = info.readText().trim().split(' ')
        // Windows lets a program come to the front only when the one the user just started allows it.
        if (Os.current == Os.WINDOWS) runCatching { Native.load("user32", Front::class.java).AllowSetForegroundWindow(pid.toInt()) }
        Socket().use { c ->
            c.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port.toInt()), 1000)
            c.soTimeout = 3000
            val out = DataOutputStream(c.getOutputStream().buffered())
            out.writeBytes(secret)
            out.writeInt(args.size.coerceAtMost(1000))
            // The first runs in another folder, so a file needs its whole path.
            for (a in args.take(1000)) { val b = (if (!a.startsWith("-") && !AppLink.isUri(a) && File(a).isFile) File(a).absolutePath else a).toByteArray(); out.writeInt(b.size); out.write(b) }
            out.flush()
            return c.getInputStream().read() == OK
        }
    }

    interface Front : StdCallLibrary { @Suppress("FunctionName") fun AllowSetForegroundWindow(pid: Int): Boolean }

    private companion object { const val SECRET = 64; const val OK = 1 }
}

/**
 * A Mac does not start the program again: it sends links, files and a click on the Dock icon to the running one.
 * [onArgs] is the same as for [SingleInstance]; a click on the icon comes as no arguments. Call it early in main,
 * so that the link that started the program is not lost. Does nothing on other systems.
 */
fun listenToMac(onArgs: (List<String>) -> Unit) {
    if (Os.current != Os.MAC || !Desktop.isDesktopSupported()) return
    val desktop = Desktop.getDesktop()
    if (desktop.isSupported(Desktop.Action.APP_OPEN_URI)) desktop.setOpenURIHandler { onArgs(listOf(it.uri.toString())) }
    if (desktop.isSupported(Desktop.Action.APP_OPEN_FILE)) desktop.setOpenFileHandler { e -> onArgs(e.files.map { it.path }) }
    if (desktop.isSupported(Desktop.Action.APP_EVENT_REOPENED)) desktop.addAppEventListener(AppReopenedListener { onArgs(emptyList()) })
}
