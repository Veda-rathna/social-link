package io.github.vedarathna.sociallink.ios

import platform.Foundation.NSURLComponents

/**
 * Where a link, the widget or a home screen quick action asks to go: "today", "person/<id>", "event/<id>" or
 * "add/<what>". Any other app can open a link, so only these shapes pass.
 */
object DeepLink {
    private val adds = setOf("add/talk", "add/note", "add/reminder", "add/person")

    /** The target of "sociallink://open/<target>", or null. */
    fun parse(url: String): String? {
        val parts = NSURLComponents.componentsWithString(url) ?: return null
        if (parts.scheme?.lowercase() != "sociallink" || parts.host != "open" || parts.query != null || parts.fragment != null) return null
        return target(parts.path?.removePrefix("/") ?: return null)
    }

    /** The target of a quick action, whose type is the target itself. */
    fun quickAction(type: String): String? = type.takeIf { it in adds }

    private fun target(path: String): String? {
        if (path == "today" || path in adds) return path
        val (kind, id) = path.split('/').takeIf { it.size == 2 } ?: return null
        return path.takeIf { (kind == "person" || kind == "event") && id.length in 1..200 && id.none { it.isWhitespace() || it.isISOControl() } }
    }
}
