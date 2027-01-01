package io.github.vedarathna.sociallink.desktop.system

import io.github.vedarathna.sociallink.desktop.Edition

/**
 * Desktop notifications of Linux with buttons, over D-Bus. The program talks to the bus itself: desktops send a click
 * only to the connection that made the notification, so that one has to stay open, which gdbus cannot do and
 * notify-send can do only in newer versions.
 */
internal class LinuxNotes(private val icon: String?, private val onLink: (String) -> Unit, private val connect: ((DBus.Message) -> Unit) -> DBus = { DBus.session(it) }) : NoteWay {
    private var bus: DBus? = null
    private var able: List<*> = emptyList<String>()
    /** Note id to its number on the desktop. Old ones may be closed already; that does no harm. */
    private val shown = LinkedHashMap<String, Pair<Int, Note>>()

    private fun bus(): DBus = bus?.takeIf { it.open } ?: connect(::signal).also { b ->
        synchronized(shown) { shown.clear() }
        try {
            b.call(DBus.NAME, "/org/freedesktop/DBus", DBus.NAME, "AddMatch", "s", "type='signal',interface='$NAME',member='ActionInvoked'")
            able = b.call(NAME, PATH, NAME, "GetCapabilities").firstOrNull() as? List<*> ?: emptyList<String>()
        } catch (e: Exception) { b.close(); throw e }
        bus = b
    }

    override fun show(note: Note): Boolean {
        val b = bus()
        val old = synchronized(shown) { shown[note.id]?.first } ?: 0
        val buttons = if ("actions" in able) listOf("default", "Open") + note.actions.flatMapIndexed { i, a -> listOf("a$i", a.label) } else emptyList()
        val number = b.call(NAME, PATH, NAME, "Notify", "susssasa{sv}i", Edition.current.name, old, icon.orEmpty(), note.title,
            body(note.text.orEmpty(), "body-markup" in able), buttons, mapOf("urgency" to ("y" to 1)), -1).first() as Int
        synchronized(shown) {
            shown.remove(note.id); shown[note.id] = number to note
            while (shown.size > 100) shown.remove(shown.keys.first())
        }
        return true
    }

    override fun cancel(id: String) { synchronized(shown) { shown.remove(id) }?.let { close(it.first) } }
    override fun cancelAll() { synchronized(shown) { shown.values.map { it.first }.also { shown.clear() } }.forEach(::close) }
    private fun close(number: Int) { runCatching { bus?.takeIf { it.open }?.call(NAME, PATH, NAME, "CloseNotification", "u", number) } }

    private fun signal(m: DBus.Message) {
        if (m.type != DBus.SIGNAL || m.from != NAME || m.member != "ActionInvoked") return
        val number = m.body.getOrNull(0) as? Int ?: return
        val action = m.body.getOrNull(1) as? String ?: return
        val note = synchronized(shown) { shown.values.find { it.first == number }?.second?.takeIf { shown.remove(it.id) != null } } ?: return
        onLink(if (action == "default") note.target else note.actions.getOrNull(action.removePrefix("a").toIntOrNull() ?: -1)?.link ?: return)
    }

    companion object {
        const val NAME = "org.freedesktop.Notifications"
        const val PATH = "/org/freedesktop/Notifications"
        /** Many desktops read simple HTML in the text. */
        internal fun body(text: String, markup: Boolean) = if (markup) text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") else text
    }
}

/** For a desktop whose bus Java cannot reach. Shows the text only, and a click does nothing. */
internal class NotifySend(private val icon: String?, private val run: (List<String>) -> Boolean = { runQuietly(it, seconds = 5) }) : NoteWay {
    override fun show(note: Note) = run(command(note, icon))

    companion object {
        internal fun command(note: Note, icon: String?) = listOf("notify-send", "--app-name=Social Link") + listOfNotNull(icon?.let { "--icon=$it" }) +
            (listOf("--", note.title) + listOfNotNull(note.text?.let { LinuxNotes.body(it, true) })).map { it.replace("\u0000", "") }
    }
}
