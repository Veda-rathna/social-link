package io.github.vedarathna.sociallink.desktop.platform

import io.github.vedarathna.sociallink.desktop.Os
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/** The most one opened file may hold, and all files opened or dropped at once. */
const val MAX_FILE = 50_000_000
private const val MAX_ALL = 200_000_000L
private const val MAX_COUNT = 200

/** A file the person chose. [bytes] is empty when it could not be read or is larger than [MAX_FILE]. */
class PickedFile(val name: String, val bytes: ByteArray)

enum class SaveResult { SAVED, CANCELLED, FAILED }

/** Asks for one file. Null when the person cancels. [extensions] such as "json", without a dot. */
suspend fun pickFile(window: java.awt.Window?, title: String, extensions: List<String>): PickedFile? {
    val f = choose(window, title, extensions, multiple = false, save = null).firstOrNull() ?: return null
    return withContext(Dispatchers.IO) { readAll(listOf(f)).first() }
}

/** Asks for any number of files. Empty when the person cancels. */
suspend fun pickFiles(window: java.awt.Window?, title: String, extensions: List<String>): List<PickedFile> {
    val files = choose(window, title, extensions, multiple = true, save = null)
    return withContext(Dispatchers.IO) { readAll(files) }
}

/** Asks where to save. The extension of [suggestedName] is added when the person leaves it out. */
suspend fun saveFile(window: java.awt.Window?, title: String, suggestedName: String, bytes: ByteArray): SaveResult {
    val name = safeName(suggestedName)
    val ext = name.substringAfterLast('.', "")
    val chosen = runCatching { choose(window, title, listOfNotNull(ext.ifEmpty { null }), multiple = false, save = name).firstOrNull() }
        .getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it else return SaveResult.FAILED } ?: return SaveResult.CANCELLED
    return withContext(Dispatchers.IO) { if (write(withExtension(chosen, ext), bytes)) SaveResult.SAVED else SaveResult.FAILED }
}

internal fun readAll(files: List<File>): List<PickedFile> {
    var left = MAX_ALL
    return files.take(MAX_COUNT).map { f ->
        val b = readUpTo(f, minOf(MAX_FILE.toLong(), left).toInt()) ?: ByteArray(0)
        left -= b.size
        PickedFile(f.name, b)
    }
}

/** Null when the file cannot be read or holds more than [max] bytes. Only real files: a pipe could block forever. */
internal fun readUpTo(f: File, max: Int): ByteArray? = runCatching {
    if (!f.isFile || f.length() > max) return null
    f.inputStream().use { it.readUpTo(max) }
}.getOrNull()

internal fun java.io.InputStream.readUpTo(max: Int): ByteArray? {
    val out = ByteArrayOutputStream(); val part = ByteArray(64 * 1024)
    while (true) { val n = read(part); if (n < 0) return out.toByteArray(); if (out.size() + n > max) return null; out.write(part, 0, n) }
}

/** A suggested name may come from a person's name: no folders, no characters a computer refuses. */
internal fun safeName(name: String): String {
    val n = name.map { if (it.isISOControl() || it in "<>:\"/\\|?*") '_' else it }.joinToString("").trim().trimStart('.', ' ').trimEnd('.', ' ')
    val reserved = Regex("(?i)(con|prn|aux|nul|com[0-9]|lpt[0-9])(\\..*)?")
    val ok = if (reserved.matches(n)) "_$n" else n
    if (ok.length <= 120) return ok.ifEmpty { "file" }
    val ext = ok.substringAfterLast('.', "").take(10)
    return ok.take(110) + if (ext.isEmpty()) "" else ".$ext"
}

/** Adds ".[ext]" when it is missing. The dialog did not ask about that new name, so an existing file is never replaced by it. */
internal fun withExtension(f: File, ext: String): File {
    if (ext.isEmpty() || f.name.endsWith(".$ext", ignoreCase = true)) return f
    val base = f.name.trimEnd('.')
    var out = File(f.absoluteFile.parentFile, "$base.$ext")
    var i = 1
    while (out.exists()) out = File(f.absoluteFile.parentFile, "$base (${i++}).$ext")
    return out
}

/** Writes beside the file first and then moves it over, so that a failure never leaves half a file. */
internal fun write(target: File, bytes: ByteArray): Boolean {
    var temp: Path? = null
    return try {
        val to = target.toPath().toAbsolutePath().let { if (Files.exists(it)) it.toRealPath() else it }
        if (Files.isDirectory(to)) return false
        val t = Files.createTempFile(to.parent, ".social-link-", ".part").also { temp = it }
        java.io.FileOutputStream(t.toFile()).use { it.write(bytes); it.fd.sync() }
        // Keeps who may read the file, where the system knows that.
        try { if (Files.exists(to)) Files.setPosixFilePermissions(t, Files.getPosixFilePermissions(to)) } catch (e: Exception) {}
        try { Files.move(t, to, ATOMIC_MOVE, REPLACE_EXISTING) } catch (e: AtomicMoveNotSupportedException) { Files.move(t, to, REPLACE_EXISTING) }
        true
    } catch (e: Exception) {
        false
    } finally {
        temp?.toFile()?.delete()
    }
}

/** The files chosen in a native dialog. With [save], that is the suggested name and one file comes back. */
private suspend fun choose(window: java.awt.Window?, title: String, extensions: List<String>, multiple: Boolean, save: String?): List<File> {
    val ext = extensions.map { it.removePrefix(".").lowercase() }.filter { it.matches(Regex("[a-z0-9]+")) }
    if (Os.current == Os.LINUX) {
        val home = System.getProperty("user.home")
        for (tool in listOf("zenity", "kdialog")) {
            val path = onPath(tool) ?: continue
            val done = withContext(Dispatchers.IO) { run(dialogCommand(path, tool, title, ext, multiple, save, home)) }
            if (done != null) return done
        }
    }
    return withContext(Dispatchers.Swing) { awtDialog(window, title, ext, multiple, save) }
}

internal fun onPath(name: String): String? =
    System.getenv("PATH").orEmpty().split(File.pathSeparatorChar).filter { it.startsWith("/") }.map { File(it, name) }.firstOrNull { it.isFile && it.canExecute() }?.path

internal fun dialogCommand(path: String, tool: String, title: String, ext: List<String>, multiple: Boolean, save: String?, home: String): List<String> {
    // Capital letters too: cameras write "IMG.JPG".
    val patterns = ext.flatMap { listOf("*.$it", "*.${it.uppercase()}") }.joinToString(" ")
    return if (tool == "zenity") buildList {
        add(path); add("--file-selection"); add("--title=$title")
        if (save != null) { add("--save"); add("--confirm-overwrite"); add("--filename=$home/$save") }
        if (multiple) { add("--multiple"); add("--separator=\n") }
        if (ext.isNotEmpty()) { add("--file-filter=${ext.joinToString(", ") { "*.$it" }} | $patterns"); add("--file-filter=* | *") }
    } else buildList {
        add(path); add("--title"); add(title)
        if (multiple) { add("--multiple"); add("--separate-output") }
        add(if (save != null) "--getsavefilename" else "--getopenfilename")
        add(if (save != null) "$home/$save" else home)
        if (ext.isNotEmpty()) add(patterns)
    }
}

/** Null when the program could not show a dialog; empty when the person cancelled. */
internal fun run(command: List<String>): List<File>? = runCatching {
    val p = ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start()
    val out = p.inputStream.use { it.readBytes() }.decodeToString()
    when (p.waitFor()) {
        0 -> out.split('\n').filter { it.startsWith("/") }.map(::File)
        1 -> emptyList()
        else -> null
    }
}.getOrNull()

private fun awtDialog(window: java.awt.Window?, title: String, ext: List<String>, multiple: Boolean, save: String?): List<File> {
    val mode = if (save != null) FileDialog.SAVE else FileDialog.LOAD
    val d = if (window is java.awt.Dialog) FileDialog(window, title, mode) else FileDialog(window as? java.awt.Frame, title, mode)
    d.isMultipleMode = multiple
    if (save != null) d.file = save
    else if (ext.isNotEmpty()) {
        // Windows ignores the filter but reads a pattern as the file name.
        if (Os.current == Os.WINDOWS) d.file = ext.joinToString(";") { "*.$it" }
        else d.setFilenameFilter { _, name -> name.substringAfterLast('.', "").lowercase() in ext }
    }
    return try {
        d.isVisible = true
        d.files.toList()
    } finally {
        d.dispose()
    }
}
