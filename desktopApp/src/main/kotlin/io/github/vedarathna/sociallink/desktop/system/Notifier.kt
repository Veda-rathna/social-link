package io.github.vedarathna.sociallink.desktop.system

import io.github.vedarathna.sociallink.desktop.Edition
import io.github.vedarathna.sociallink.desktop.Os
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** One notification. A new one with the same [id] replaces the old one. [target] is the link for a click on it, such as "open/today". */
class Note(val id: String, val title: String, val text: String?, val target: String, val actions: List<NoteAction> = emptyList())
class NoteAction(val label: String, val link: String)

/** The small message of an icon in the tray. The owner of the icon shows it, and calls [Notifier.balloonClicked]. */
fun interface Balloon { fun show(title: String, text: String) }

/** One way to show notifications. [show] returns false when it did not work. */
internal interface NoteWay {
    fun show(note: Note): Boolean
    fun cancel(id: String) {}
    fun cancelAll() {}
}

/**
 * Shows notifications in the way of the system. Calls return at once; the work happens on its own thread.
 * [onLink] gets the link of a click or a button, on any thread. On Windows a click starts the program again with the
 * link instead, so there it comes through [SingleInstance]. On a Mac clicks do not come back at all, see [MacNotes].
 */
class Notifier internal constructor(private val ways: List<NoteWay>, private val balloon: BalloonNotes?) {
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "notifications").apply { isDaemon = true } }

    fun show(note: Note) = work { ways.any { way -> runCatching { way.show(note) }.getOrDefault(false) } }
    fun cancel(id: String) = work { ways.forEach { runCatching { it.cancel(id) } } }
    fun cancelAll() = work { ways.forEach { runCatching { it.cancelAll() } } }

    /** The user clicked the message of the tray icon. */
    fun balloonClicked() { balloon?.clicked() }

    /** Lets the notifications that were asked for go out before the program ends. */
    fun close() { worker.shutdown(); worker.awaitTermination(5, TimeUnit.SECONDS) }

    private fun work(block: () -> Unit) { runCatching { worker.execute(block) } }

    companion object {
        /** [key] is [linkKey]. [icon] is a PNG file. Registers the program with Windows when it is installed. */
        fun create(key: String, icon: String? = null, balloon: Balloon? = null, onLink: (String) -> Unit): Notifier {
            val tray = balloon?.let { BalloonNotes(it, onLink) }
            val program = Installed.program
            val own = when (Os.current) {
                Os.WINDOWS -> if (program != null && runCatching { WindowsSetup().register(program, icon) }.isSuccess) listOf(WindowsNotes(key)) else emptyList()
                Os.LINUX -> listOf(LinuxNotes(icon, onLink), NotifySend(icon))
                Os.MAC -> listOf(MacNotes())
            }
            return Notifier(own + listOfNotNull(tray), tray)
        }
    }
}

/** Has room for one message without buttons, and a click opens its target. */
internal class BalloonNotes(private val balloon: Balloon, private val onLink: (String) -> Unit) : NoteWay {
    @Volatile private var last: Note? = null
    override fun show(note: Note): Boolean { last = note; balloon.show(note.title, note.text.orEmpty()); return true }
    override fun cancel(id: String) { if (last?.id == id) last = null }
    override fun cancelAll() { last = null }
    fun clicked() { last?.let { last = null; onLink(it.target) } }
}

/** Runs a program without a shell. True when it ended well. */
internal fun runQuietly(command: List<String>, env: Map<String, String> = emptyMap(), seconds: Long = 20): Boolean {
    val p = ProcessBuilder(command).apply { environment().putAll(env) }.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
    p.outputStream.close()
    if (p.waitFor(seconds, TimeUnit.SECONDS)) return p.exitValue() == 0
    p.destroyForcibly()
    return false
}

/** Text from the user inside XML. Characters that XML cannot hold are left out. */
internal fun xml(text: String): String = buildString {
    text.codePoints().forEach { c ->
        when {
            c == '&'.code -> append("&amp;"); c == '<'.code -> append("&lt;"); c == '>'.code -> append("&gt;")
            c == '"'.code -> append("&quot;"); c == '\''.code -> append("&apos;")
            c == 9 || c == 10 || c == 13 || c in 0x20..0xD7FF || c in 0xE000..0xFFFD || c >= 0x10000 -> appendCodePoint(c)
        }
    }
}

/**
 * Windows toasts through Windows PowerShell, which is part of every Windows and can reach WinRT. The script never
 * changes. The texts travel beside it as Base64 in the environment, so no name can become part of a command.
 */
internal class WindowsNotes(private val key: String, private val run: (List<String>, Map<String, String>) -> Boolean = { c, e -> runQuietly(c, e) }) : NoteWay {
    override fun show(note: Note) = script(SHOW, "SL_TAG" to tag(note.id), "SL_XML" to toast(note, key))
    override fun cancel(id: String) { script(REMOVE, "SL_TAG" to tag(id)) }
    override fun cancelAll() { script(CLEAR) }

    private fun script(text: String, vararg values: Pair<String, String>): Boolean = run(
        listOf((System.getenv("SystemRoot") ?: "C:\\Windows") + "\\System32\\WindowsPowerShell\\v1.0\\powershell.exe",
            "-NoLogo", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-Command", START + text),
        (values.toList() + ("SL_APP" to WindowsSetup.APP_ID)).associate { it.first to Base64.getEncoder().encodeToString(it.second.toByteArray()) },
    )

    companion object {
        // No double quotes in here: Java and PowerShell do not agree on how to pass them.
        private const val START = "\$ErrorActionPreference='Stop';" +
            "function T(\$n){[Text.Encoding]::UTF8.GetString([Convert]::FromBase64String([Environment]::GetEnvironmentVariable(\$n)))};" +
            "[void][Windows.UI.Notifications.ToastNotificationManager,Windows.UI.Notifications,ContentType=WindowsRuntime];" +
            "[void][Windows.Data.Xml.Dom.XmlDocument,Windows.Data.Xml.Dom.XmlDocument,ContentType=WindowsRuntime];"
        private val SHOW = "\$x=[Windows.Data.Xml.Dom.XmlDocument]::new();\$x.LoadXml((T 'SL_XML'));" +
            "\$t=[Windows.UI.Notifications.ToastNotification]::new(\$x);\$t.Tag=(T 'SL_TAG');\$t.Group='$SCHEME';" +
            "[Windows.UI.Notifications.ToastNotificationManager]::CreateToastNotifier((T 'SL_APP')).Show(\$t)"
        private val REMOVE = "[Windows.UI.Notifications.ToastNotificationManager]::History.Remove((T 'SL_TAG'),'$SCHEME',(T 'SL_APP'))"
        private const val CLEAR = "[Windows.UI.Notifications.ToastNotificationManager]::History.Clear((T 'SL_APP'))"

        /** Windows allows only 16 characters in some versions. */
        internal fun tag(id: String) = MessageDigest.getInstance("SHA-256").digest(id.toByteArray()).take(8).joinToString("") { "%02x".format(it) }

        internal fun toast(note: Note, key: String): String {
            fun link(link: String) = xml(AppLink.parse(link)?.uri(key) ?: "$SCHEME:open/today")
            // A toast holds at most 5 KB and shows only a few lines.
            fun line(text: String) = "<text>" + xml(text.take(300)) + "</text>"
            return "<toast activationType=\"protocol\" launch=\"${link(note.target)}\"><visual><binding template=\"ToastGeneric\">" +
                line(note.title) + (note.text?.let(::line) ?: "") + "</binding></visual>" +
                (if (note.actions.isEmpty()) "" else note.actions.take(5).joinToString("", "<actions>", "</actions>") { "<action activationType=\"protocol\" content=\"${xml(it.label.take(60))}\" arguments=\"${link(it.link)}\"/>" }) + "</toast>"
        }
    }
}

/**
 * Mac notifications through osascript. They appear and stay in the Notification Centre, but under the name of the script
 * runner instead of Social Link, without buttons; a click does not come back to the program (it may open Script Editor),
 * and they cannot be replaced or taken away. More needs UNUserNotificationCenter with a signed program and a native helper.
 */
internal class MacNotes(private val run: (List<String>) -> Boolean = { runQuietly(it) }) : NoteWay {
    override fun show(note: Note) = run(command(note))

    companion object {
        /** The texts are arguments of the script, never part of it. */
        internal fun command(note: Note) = listOf("/usr/bin/osascript", "-e", "on run argv", "-e", "display notification (item 2 of argv) with title (item 1 of argv)", "-e", "end run", "--") +
            (if (note.text.isNullOrEmpty()) listOf(Edition.current.name, note.title) else listOf(note.title, note.text)).map { it.replace("\u0000", "") }
    }
}
