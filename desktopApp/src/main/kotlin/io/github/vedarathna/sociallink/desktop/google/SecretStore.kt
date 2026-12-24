package io.github.vedarathna.sociallink.desktop.google

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Crypt32Util
import com.sun.jna.ptr.PointerByReference
import io.github.vedarathna.sociallink.desktop.Os
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions
import java.util.concurrent.TimeUnit

/** Keeps small secrets in the place this computer has for them. The calls wait, and throw [IOException] when that place cannot be used. Nothing is ever logged. */
interface SecretStore {
    /** Null when there is none. */
    fun get(key: String): String?
    fun set(key: String, value: String)
    /** One that is already gone is fine. */
    fun remove(key: String)

    companion object {
        /** The store for this computer. [dir] is the app's data folder, [service] the name the secrets have in the system's own list. */
        fun system(dir: File, service: String = "Social Link"): SecretStore = when (Os.current) {
            Os.WINDOWS -> FileSecrets(dir, seal = { Dpapi.seal(it) }, open = { Dpapi.open(it) })
            Os.MAC -> KeychainSecrets(service)
            Os.LINUX -> LinuxSecrets(service, FileSecrets(dir))
        }
    }
}

/** For tests: forgets everything when the program ends. */
class MemorySecrets : SecretStore {
    private val map = java.util.concurrent.ConcurrentHashMap<String, String>()
    override fun get(key: String): String? = map[key]
    override fun set(key: String, value: String) { map[key] = value }
    override fun remove(key: String) { map.remove(key) }
}

/** One file for each secret that only this user of the computer can read, sealed by [seal] where the system offers that. */
internal class FileSecrets(private val dir: File, private val seal: (ByteArray) -> ByteArray = { it }, private val open: (ByteArray) -> ByteArray = { it }) : SecretStore {
    private fun file(key: String): File { require(key.all { it in 'a'..'z' }); return File(dir, "$key.secret") }

    /** A file that cannot be opened any more (from another computer or user) counts as none. */
    override fun get(key: String): String? {
        val f = file(key)
        if (!f.exists()) return null
        val bytes = f.readBytes()
        return runCatching { open(bytes).decodeToString() }.getOrNull()?.ifEmpty { null }
    }

    override fun set(key: String, value: String) {
        val sealed = seal(value.toByteArray())
        dir.mkdirs()
        // The new file has its permissions from the first moment, and takes the place of the old one in a single step.
        val posix = "posix" in dir.toPath().fileSystem.supportedFileAttributeViews()
        val own = if (posix) arrayOf(PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"))) else emptyArray()
        val new = Files.createTempFile(dir.toPath(), key, ".new", *own)
        try { Files.write(new, sealed); Files.move(new, file(key).toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING) } finally { Files.deleteIfExists(new) }
    }

    override fun remove(key: String) { Files.deleteIfExists(file(key).toPath()) }
}

/** Windows seals the bytes for the signed-in Windows user. */
private object Dpapi {
    private const val NO_WINDOWS = 1 // CRYPTPROTECT_UI_FORBIDDEN
    fun seal(b: ByteArray): ByteArray = try { Crypt32Util.cryptProtectData(b, NO_WINDOWS) } catch (e: RuntimeException) { throw IOException("Windows did not seal the secret", e) }
    fun open(b: ByteArray): ByteArray = Crypt32Util.cryptUnprotectData(b, NO_WINDOWS)
}

/**
 * The Secret Service (GNOME Keyring, KWallet) through the program secret-tool, which gets the secret on its input and never on the command line.
 * When it is missing or does not work the secret goes into [file]. A file is only there when the keyring failed at the last [set], so it is read first.
 */
internal class LinuxSecrets(private val service: String, private val file: SecretStore, private val tool: String = "secret-tool") : SecretStore {
    private class Result(val code: Int, val out: String, val error: String)

    override fun get(key: String): String? = file.get(key) ?: find(key)

    private fun find(key: String): String? {
        val r = run(null, "lookup", key) ?: return null
        // Not found is a quiet 1. With words it is a locked or missing keyring.
        if (r.code != 0 && r.error.isNotBlank()) throw IOException("The keyring did not open")
        return r.out.ifEmpty { null }?.takeIf { r.code == 0 }
    }

    override fun set(key: String, value: String) {
        val kept = run(value, "store", key)?.code == 0 && runCatching { find(key) }.getOrNull() == value
        if (kept) file.remove(key) else file.set(key, value)
    }

    override fun remove(key: String) {
        val inFile = file.get(key) != null
        file.remove(key)
        val r = run(null, "clear", key) ?: return
        if (!inFile && r.code != 0 && r.error.isNotBlank()) throw IOException("The keyring did not open")
    }

    /** Null when the program is not installed. */
    private fun run(input: String?, what: String, key: String): Result? {
        val label = if (what == "store") listOf("--label=$service") else emptyList()
        val p = try { ProcessBuilder(listOf(tool, what) + label + listOf("service", service, "account", key)).start() } catch (_: IOException) { return null }
        try {
            // It can end without reading, then its answer says why.
            try { p.outputStream.use { o -> if (input != null) o.write(input.toByteArray()) } } catch (_: IOException) { }
            // Long enough to type the password of a locked keyring.
            if (!p.waitFor(60, TimeUnit.SECONDS)) throw IOException("The keyring did not answer")
            return Result(p.exitValue(), p.inputStream.readBytes().decodeToString().removeSuffix("\n"), p.errorStream.readBytes().decodeToString())
        } finally { p.destroyForcibly() }
    }
}

/** The person's Keychain on a Mac, through Apple's Security framework. */
internal class KeychainSecrets(private val service: String) : SecretStore {
    @Suppress("FunctionName")
    internal interface CoreFoundation : Library {
        fun CFStringCreateWithCharacters(allocator: Pointer?, chars: CharArray, length: Long): Pointer?
        fun CFDataCreate(allocator: Pointer?, bytes: ByteArray, length: Long): Pointer?
        fun CFDataGetLength(data: Pointer): Long
        fun CFDataGetBytePtr(data: Pointer): Pointer?
        fun CFDictionaryCreateMutable(allocator: Pointer?, capacity: Long, keys: Pointer, values: Pointer): Pointer?
        fun CFDictionarySetValue(dictionary: Pointer, key: Pointer, value: Pointer)
        fun CFRelease(thing: Pointer)
    }

    @Suppress("FunctionName")
    internal interface Security : Library {
        fun SecItemCopyMatching(query: Pointer, result: PointerByReference): Int
        fun SecItemAdd(item: Pointer, result: Pointer?): Int
        fun SecItemUpdate(query: Pointer, changes: Pointer): Int
        fun SecItemDelete(query: Pointer): Int
    }

    /** Loaded at the first use, and only on a Mac. */
    private object Mac {
        val cf: CoreFoundation = Native.load("CoreFoundation", CoreFoundation::class.java)
        val sec: Security = Native.load("Security", Security::class.java)
        private val cfNames = NativeLibrary.getInstance("CoreFoundation")
        private val secNames = NativeLibrary.getInstance("Security")
        val keys: Pointer = cfNames.getGlobalVariableAddress("kCFTypeDictionaryKeyCallBacks")
        val values: Pointer = cfNames.getGlobalVariableAddress("kCFTypeDictionaryValueCallBacks")
        val yes: Pointer = cfNames.getGlobalVariableAddress("kCFBooleanTrue").getPointer(0)
        fun name(s: String): Pointer = secNames.getGlobalVariableAddress(s).getPointer(0)
    }

    /** Everything made here is released at the end of [work]. */
    private class Bag {
        private val made = ArrayList<Pointer>()
        private fun keep(p: Pointer?): Pointer = (p ?: throw IOException("The Keychain is out of memory")).also { made += it }
        fun text(s: String) = keep(Mac.cf.CFStringCreateWithCharacters(null, s.toCharArray(), s.length.toLong()))
        fun data(b: ByteArray) = keep(Mac.cf.CFDataCreate(null, b, b.size.toLong()))
        fun map(vararg entries: Pair<String, Pointer>): Pointer {
            val d = keep(Mac.cf.CFDictionaryCreateMutable(null, 0, Mac.keys, Mac.values))
            for ((k, v) in entries) Mac.cf.CFDictionarySetValue(d, Mac.name(k), v)
            return d
        }
        fun taken(p: Pointer) = keep(p)
        fun release() = made.asReversed().forEach { Mac.cf.CFRelease(it) }
    }

    private fun <T> work(block: Bag.() -> T): T {
        val bag = Bag()
        try { return bag.block() } catch (e: LinkageError) { throw IOException("The Keychain could not be reached", e) } finally { bag.release() }
    }

    private fun Bag.item(key: String) = arrayOf("kSecClass" to Mac.name("kSecClassGenericPassword"), "kSecAttrService" to text(service), "kSecAttrAccount" to text(key))
    private fun check(code: Int, vararg fine: Int) { if (code != 0 && code !in fine) throw IOException("The Keychain answered $code") }

    override fun get(key: String): String? = work {
        val out = PointerByReference()
        val code = Mac.sec.SecItemCopyMatching(map(*item(key), "kSecReturnData" to Mac.yes), out)
        check(code, NOT_FOUND)
        if (code == NOT_FOUND) return@work null
        val data = taken(out.value ?: return@work null)
        val size = Mac.cf.CFDataGetLength(data).toInt()
        if (size == 0) null else Mac.cf.CFDataGetBytePtr(data)?.getByteArray(0, size)?.decodeToString()
    }

    override fun set(key: String, value: String) = work {
        val data = "kSecValueData" to data(value.toByteArray())
        val code = Mac.sec.SecItemUpdate(map(*item(key)), map(data))
        check(code, NOT_FOUND)
        if (code == NOT_FOUND) check(Mac.sec.SecItemAdd(map(*item(key), data), null))
    }

    override fun remove(key: String) = work { check(Mac.sec.SecItemDelete(map(*item(key))), NOT_FOUND) }

    private companion object { const val NOT_FOUND = -25300 } // errSecItemNotFound
}
