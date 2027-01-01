package io.github.vedarathna.sociallink.platform

import io.github.vedarathna.sociallink.time.nowMillis
import kotlin.time.Instant
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM

/** The last time the app closed by itself. It stays on the device until the person decides to send it. */
class CrashFile(path: String) {
    private val file = path.toPath()
    fun write(text: String) { runCatching { FileSystem.SYSTEM.write(file) { writeUtf8(text) } } }
    fun read(): String? = runCatching { if (FileSystem.SYSTEM.exists(file)) FileSystem.SYSTEM.read(file) { readUtf8() }.ifBlank { null } else null }.getOrNull()
    fun clear() { runCatching { FileSystem.SYSTEM.delete(file) } }

    /** From now on, writes down what made the app close. */
    fun watch(version: String, system: String) = onCrash { write(crashText(it, version, system)) }
}

/** Calls [save] when the app is about to close because of an error, and then lets it close as usual. */
internal expect fun onCrash(save: (Throwable) -> Unit)

private val frame = Regex("""\s*at (\S+\([^()]*\)|\d+\s.*)""")

/**
 * The kind of error and the places in the program where it happened. The words of an error are left out on purpose:
 * they can hold what the person typed, such as a name or a number.
 */
internal fun crashText(e: Throwable, version: String, system: String): String = buildString {
    appendLine("Social Link $version, $system, ${Instant.fromEpochMilliseconds(nowMillis())}")
    val chain = generateSequence(e) { it.cause }.take(10).toList()
    // The stack holds the words of every error as well, and they may run over several lines.
    val stack = chain.mapNotNull { it.message }.filter { it.isNotBlank() }.sortedByDescending { it.length }.fold(e.stackTraceToString()) { s, words -> s.replace(words, "") }
    chain.take(5).forEachIndexed { i, c -> appendLine((if (i > 0) "Caused by " else "") + (c::class.simpleName ?: "Error")) }
    stack.lines().filter { frame.matches(it) }.take(30).forEach { appendLine("  " + it.trim()) }
}.trim()
