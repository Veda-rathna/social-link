package io.github.vedarathna.sociallink.desktop.system

import io.github.vedarathna.sociallink.desktop.Edition
import io.github.vedarathna.sociallink.desktop.Os
import java.io.File
import java.net.URI
import java.net.URLDecoder
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.security.SecureRandom

// Links such as "open/person/x" or "done/x" inside the program, and "sociallink:done/x?k=..." outside it.

val SCHEME = Edition.current.scheme

/** What a link can ask for. Any web page can start a link, so one that is not [safe] works only with the key of this installation. */
enum class Verb(val word: String, val safe: Boolean, internal val rest: Regex) {
    /** Only shows a screen. */
    OPEN("open", true, Regex("today|people|calendar|(person|event)/$ID|add/(talk|note|reminder|person)|connect\\?files=$FILE,$FILE")),
    /** Start another program, and make the app ask afterwards how it went. */
    CALL("call", false, Regex(ID)),
    WISH("wish", false, Regex("$ID/$ID")),
    /** Change data. */
    DONE("done", false, Regex(ID)),
    LATER("later", false, Regex(ID)),
    REMIND_DONE("remindDone", false, Regex(ID)),
    REMIND_TOMORROW("remindTomorrow", false, Regex(ID)),
}

/** The keys of dates have "|" in them. */
private const val ID = "[A-Za-z0-9_.|@-]{1,120}"

/** The id of a file in Google Drive. */
private const val FILE = "[A-Za-z0-9_-]{5,120}"

/** A link that was checked. [rest] is "person/x" for "open/person/x", and the id for the other verbs. */
data class AppLink(val verb: Verb, val rest: String) {
    override fun toString() = "${verb.word}/$rest"

    companion object {
        /** Reads a link of the program itself, such as "done/x". Null when it is not exactly right. */
        fun parse(link: String): AppLink? {
            val verb = Verb.entries.find { it.word == link.substringBefore('/') } ?: return null
            return AppLink(verb, link.substringAfter('/', "")).takeIf { verb.rest.matches(it.rest) }
        }

        /** Reads "sociallink:..." from outside. Null when it is not exactly right, or needs the key and does not have it. */
        fun fromUri(uri: String, key: String): AppLink? {
            if (uri.length > 600 || !isUri(uri)) return null
            // Lifora writes "sociallink://open/...", as on a phone. That form only ever shows a screen.
            val outside = uri.startsWith("//", SCHEME.length + 1)
            val body = uri.substring(SCHEME.length + 1).removePrefix("//")
            val path = body.substringBefore('?')
            if (path == "open/connect") return parse(body.replace("%2C", ","))
            // A "+" would become a space, and no id has one.
            if (!Regex("([A-Za-z0-9_.@|/-]|%[0-9A-Fa-f]{2})+").matches(path)) return null
            val link = parse(URLDecoder.decode(path, Charsets.UTF_8)) ?: return null
            val given = body.substringAfter('?', "")
            if (given.isNotEmpty() && !given.startsWith("k=")) return null
            return link.takeIf { it.verb.safe || !outside && key.isNotEmpty() && sameText(given.removePrefix("k="), key) }
        }

        fun isUri(text: String) = text.startsWith("$SCHEME:", ignoreCase = true)
    }

    /** The link for the world outside the program. */
    fun uri(key: String) = "$SCHEME:" + toString().replace("|", "%7C") + if (verb.safe) "" else "?k=$key"
}

internal fun sameText(a: String, b: String) = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

internal fun randomKey(bytes: Int = 24) = ByteArray(bytes).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }

/** Writes a file that only this user can read. On Windows the user's own data folder already sees to that. */
internal fun writePrivate(file: File, text: String) {
    file.absoluteFile.parentFile.mkdirs()
    // On Linux and Mac a temporary file is made with access for its owner only.
    val temp = Files.createTempFile(file.absoluteFile.parentFile.toPath(), file.name, ".tmp")
    try { Files.writeString(temp, text); Files.move(temp, file.toPath(), StandardCopyOption.REPLACE_EXISTING) } finally { Files.deleteIfExists(temp) }
}

/** The random key of this installation, made on first use. It proves that a link was made by this program. */
fun linkKey(dir: File): String {
    val file = File(dir, "link.key")
    runCatching { file.readText().trim() }.getOrNull()?.takeIf { Regex("[0-9a-f]{48}").matches(it) }?.let { return it }
    return randomKey().also { writePrivate(file, it) }
}

/** What the program was started with, or what a second start handed over. */
class Opened(val link: AppLink?, val files: List<File>, val front: Boolean)

const val HIDDEN = "--hidden"

/** Reads the arguments of a start. Everything unknown is ignored. */
fun readArgs(args: List<String>, key: String): Opened {
    // A link comes alone. A page could put a quote in its link and so add arguments of its own, such as a file.
    args.find { AppLink.isUri(it) }?.let { uri ->
        val link = AppLink.fromUri(uri, key)
        return Opened(link, emptyList(), link?.verb == Verb.OPEN)
    }
    val files = args.mapNotNull { a -> if (a.startsWith("file:")) runCatching { File(URI(a)) }.getOrNull() else File(a) }
        .filter { it.extension.lowercase() in setOf("vcf", "csv") && it.isFile }.map { it.absoluteFile }.distinct().take(50)
    return Opened(null, files, HIDDEN !in args)
}

/** The installed program. */
object Installed {
    /** The file that starts it, or null when it runs from Gradle or an IDE. */
    val program: String? by lazy { program(Os.current, System.getProperty("jpackage.app-path"), System.getenv()) }

    /** An AppImage runs from a folder that is gone after it ends, so its own file is the one to start. */
    internal fun program(os: Os, path: String?, env: Map<String, String>): String? =
        path?.ifBlank { null }?.let { (if (os == Os.LINUX) env["APPIMAGE"]?.ifBlank { null } else null) ?: it }
}
