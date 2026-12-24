package io.github.vedarathna.sociallink.desktop.system

import java.io.EOFException
import java.io.IOException
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * A small client for the Linux message bus: calls with answers, and signals. Values are String, Int, Boolean, List,
 * Map (from the bus also Long and Double), and for a variant its type and value as a Pair. [onMessage] gets signals, on the reading thread.
 */
internal class DBus(address: Path, private val onMessage: (Message) -> Unit) : AutoCloseable {
    class Message(val type: Int, val from: String, val member: String, val serial: Int, val sender: String, val body: List<Any?>)

    private val channel = SocketChannel.open(StandardProtocolFamily.UNIX)
    private val waiting = ConcurrentHashMap<Int, CompletableFuture<List<Any?>>>()
    private var serial = 0
    @Volatile var open = true; private set

    init {
        try {
            channel.connect(UnixDomainSocketAddress.of(address))
            val user = Files.getAttribute(Path.of("/proc/self"), "unix:uid").toString()
            write("\u0000AUTH EXTERNAL ${user.toByteArray().joinToString("") { "%02x".format(it) }}\r\n".toByteArray())
            val answer = line()
            if (!answer.startsWith("OK")) throw IOException("The bus said no: $answer")
            write("BEGIN\r\n".toByteArray())
            Thread(::listen, "d-bus").apply { isDaemon = true }.start()
            call(NAME, "/org/freedesktop/DBus", NAME, "Hello")
        } catch (e: Throwable) { close(); throw e }
    }

    /** Calls a method and waits for its answer. */
    fun call(to: String, path: String, from: String, member: String, signature: String = "", vararg args: Any): List<Any?> {
        val answer = CompletableFuture<List<Any?>>()
        val number = send(1, signature, args.toList(), answer, 1 to ("o" to path), 2 to ("s" to from), 3 to ("s" to member), 6 to ("s" to to))
        return try { answer.get(5, TimeUnit.SECONDS) } finally { waiting.remove(number) }
    }

    @Synchronized
    internal fun send(type: Int, signature: String, args: List<Any>, answer: CompletableFuture<List<Any?>>?, vararg fields: Pair<Int, Pair<String, Any>>): Int {
        val number = ++serial
        val body = Out().apply { var at = 0; for (a in args) { val end = typeEnd(signature, at); put(signature.substring(at, end), a); at = end } }.bytes()
        val head = Out().apply {
            put("y", 'l'.code); put("y", type); put("y", 0); put("y", 1); put("u", body.size); put("u", number)
            put("a(yv)", (fields.toList() + listOfNotNull(if (signature.isEmpty()) null else 8 to ("g" to signature))).map { listOf(it.first, it.second) })
            align(8)
        }.bytes()
        if (answer != null) { waiting[number] = answer; if (!open) answer.completeExceptionally(IOException("The bus is closed")) }
        write(head + body)
        return number
    }

    override fun close() {
        open = false
        runCatching { channel.close() }
        waiting.values.forEach { it.completeExceptionally(IOException("The bus is closed")) }
    }

    private fun write(bytes: ByteArray) { val b = ByteBuffer.wrap(bytes); while (b.hasRemaining()) channel.write(b) }
    private fun read(size: Int): ByteArray { val b = ByteBuffer.allocate(size); while (b.hasRemaining()) if (channel.read(b) < 0) throw EOFException(); return b.array() }
    private fun line(): String { val s = StringBuilder(); while (!s.endsWith("\r\n")) { if (s.length > 1000) throw IOException("Not a bus"); s.append(read(1)[0].toInt().toChar()) }; return s.trim().toString() }

    private fun listen() {
        try { while (open) receive() } catch (e: Exception) { if (open) System.err.println("Bus closed: $e") } finally { close() }
    }

    private fun receive() {
        val start = read(16)
        val order = if (start[0] == 'l'.code.toByte()) ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN
        val numbers = ByteBuffer.wrap(start).order(order)
        val bodySize = numbers.getInt(4).toLong(); val fieldSize = numbers.getInt(12).toLong()
        if (bodySize !in 0..MOST || fieldSize !in 0..MOST) throw IOException("Message too big")
        // The fields begin at 16 and end on a multiple of 8.
        val head = read((fieldSize.toInt() + 7) / 8 * 8)
        val body = read(bodySize.toInt())
        // Their size stands at 12, so 4 more bytes keep the steps of 8.
        val fields = (In(start.copyOfRange(12, 16) + ByteArray(4) + head, order).value("a(yv)") as List<*>).associate { f -> (f as List<*>)[0] as Int to (f[1] as Pair<*, *>).second }
        val signature = fields[8] as? String ?: ""
        val input = In(body, order)
        val values = ArrayList<Any?>()
        var at = 0
        while (at < signature.length) { val end = typeEnd(signature, at); values += input.value(signature.substring(at, end)); at = end }
        val answered = (fields[5] as? Int)?.let { waiting.remove(it) }
        when (val type = start[1].toInt()) {
            2 -> answered?.complete(values)
            3 -> answered?.completeExceptionally(IOException("${fields[4]}: ${values.firstOrNull()}"))
            else -> runCatching { onMessage(Message(type, fields[2] as? String ?: "", fields[3] as? String ?: "", numbers.getInt(8), fields[7] as? String ?: "", values)) }.onFailure(Throwable::printStackTrace)
        }
    }

    /** Writes values in the bus's form. Each one begins on a multiple of its own size. */
    internal class Out {
        private var data = ByteBuffer.allocate(256).order(ByteOrder.LITTLE_ENDIAN)
        private fun room(n: Int) { if (data.remaining() < n) data = ByteBuffer.allocate((data.position() + n) * 2).order(ByteOrder.LITTLE_ENDIAN).also { it.put(data.flip()) } }
        fun align(n: Int) { room(n); while (data.position() % n != 0) data.put(0) }
        fun bytes(): ByteArray = data.array().copyOf(data.position())

        fun put(type: String, value: Any?) {
            align(alignment(type[0]))
            room(8)
            when (type[0]) {
                'y' -> data.put((value as Int).toByte())
                'b' -> data.putInt(if (value as Boolean) 1 else 0)
                'i', 'u' -> data.putInt(value as Int)
                // The bus closes the connection on a zero character.
                's', 'o' -> { val b = (value as String).replace("\u0000", "").toByteArray(); data.putInt(b.size); room(b.size + 1); data.put(b).put(0) }
                'g' -> { val b = (value as String).toByteArray(); room(b.size + 2); data.put(b.size.toByte()).put(b).put(0) }
                'v' -> { val (t, v) = value as Pair<*, *>; put("g", t); put(t as String, v) }
                '(' -> { var at = 1; for (v in value as List<*>) { val end = typeEnd(type, at); put(type.substring(at, end), v); at = end } }
                'a' -> {
                    val sizeAt = data.position(); data.putInt(0)
                    align(alignment(type[1])); val start = data.position()
                    if (type[1] == '{') { val k = type.substring(2, 3); val v = type.substring(3, type.length - 1); for ((a, b) in value as Map<*, *>) { align(8); put(k, a); put(v, b) } }
                    else for (v in value as List<*>) put(type.substring(1), v)
                    data.putInt(sizeAt, data.position() - start)
                }
                else -> error("Type $type")
            }
        }
    }

    /** Reads values. The bytes have to begin on a multiple of 8 in the message. */
    internal class In(bytes: ByteArray, order: ByteOrder) {
        private val data = ByteBuffer.wrap(bytes).order(order)
        private fun align(n: Int) { data.position((data.position() + n - 1) / n * n) }
        private fun text(size: Int): String { val b = ByteArray(size.also { if (it !in 0..data.remaining()) throw IOException("Broken message") }); data.get(b); data.get(); return String(b) }

        fun value(type: String): Any? {
            align(alignment(type[0]))
            return when (type[0]) {
                'y' -> data.get().toInt() and 0xFF
                'b' -> data.getInt() != 0
                'n' -> data.getShort().toInt()
                'q' -> data.getShort().toInt() and 0xFFFF
                'i', 'u', 'h' -> data.getInt()
                'x', 't' -> data.getLong()
                'd' -> data.getDouble()
                's', 'o' -> text(data.getInt())
                'g' -> text(data.get().toInt() and 0xFF)
                'v' -> { val t = value("g") as String; t to value(t) }
                '(' -> { val all = ArrayList<Any?>(); var at = 1; while (type[at] != ')') { val end = typeEnd(type, at); all += value(type.substring(at, end)); at = end }; all }
                'a' -> {
                    val size = data.getInt()
                    align(alignment(type[1]))
                    val end = data.position() + size
                    if (size < 0 || end > data.limit()) throw IOException("Broken message")
                    if (type[1] == '{') buildMap { while (data.position() < end) { align(8); val k = value(type.substring(2, 3)); put(k, value(type.substring(3, type.length - 1))) } }
                    else buildList { while (data.position() < end) add(value(type.substring(1))) }
                }
                else -> throw IOException("Type $type")
            }
        }
    }

    companion object {
        const val NAME = "org.freedesktop.DBus"
        const val SIGNAL = 4
        private const val MOST = 16_000_000L

        /** The bus of this user's desktop. Fails when there is none, or when its address is one that Java cannot use. */
        fun session(onMessage: (Message) -> Unit): DBus {
            val path = address(System.getenv("DBUS_SESSION_BUS_ADDRESS"), System.getenv("XDG_RUNTIME_DIR")) ?: throw IOException("No bus")
            return DBus(Path.of(path), onMessage)
        }

        internal fun address(address: String?, runtime: String?): String? =
            if (address.isNullOrBlank()) runtime?.ifBlank { null }?.let { "$it/bus" }
            else address.split(';').firstNotNullOfOrNull { a -> if (a.startsWith("unix:")) a.removePrefix("unix:").split(',').find { it.startsWith("path=") }?.removePrefix("path=") else null }
                ?.let { URLDecoder.decode(it.replace("+", "%2B"), Charsets.UTF_8) }

        private fun alignment(type: Char) = when (type) { 'y', 'g', 'v' -> 1; 'n', 'q' -> 2; 'x', 't', 'd', '(', '{' -> 8; else -> 4 }

        /** Where the one whole type that begins at [at] ends. */
        internal fun typeEnd(signature: String, at: Int): Int = when (signature[at]) {
            'a' -> typeEnd(signature, at + 1)
            '(', '{' -> { var i = at + 1; while (signature[i] != ')' && signature[i] != '}') i = typeEnd(signature, i); i + 1 }
            else -> at + 1
        }
    }
}
