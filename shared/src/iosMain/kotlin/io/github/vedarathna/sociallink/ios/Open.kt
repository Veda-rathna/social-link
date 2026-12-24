package io.github.vedarathna.sociallink.ios

import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenNotificationSettingsURLString
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIDevice

/** Hands calls, messages, mail and links to other apps. Each returns whether something opened. */
object Open {
    /** False on iPad, iPod and the simulator, which have no phone app to dial with. */
    suspend fun canCall(): Boolean = withContext(Dispatchers.Main) {
        UIDevice.currentDevice.model == "iPhone" && NSURL.URLWithString("tel:1")?.let { UIApplication.sharedApplication.canOpenURL(it) } == true
    }

    /** iOS asks before it dials. */
    suspend fun call(number: String): Boolean = dialable(number).let { it.isNotEmpty() && it != "+" && url("tel:$it") }

    /** [digits] is the full international number; [text] is left in the chat, ready to edit. */
    suspend fun whatsApp(digits: String, text: String = ""): Boolean {
        val n = dialable(digits).removePrefix("+")
        return n.isNotEmpty() && url("https://wa.me/$n" + if (text.isEmpty()) "" else "?text=" + encode(text))
    }

    suspend fun email(address: String): Boolean = address.trim().let { it.isNotEmpty() && url("mailto:" + encode(it, keep = "@")) }

    suspend fun appSettings(): Boolean = url(UIApplicationOpenSettingsURLString)

    suspend fun notificationSettings(): Boolean = url(UIApplicationOpenNotificationSettingsURLString)

    suspend fun link(https: String): Boolean = https.startsWith("https://", ignoreCase = true) && url(https)

    private suspend fun url(text: String): Boolean = withContext(Dispatchers.Main) {
        val url = NSURL.URLWithString(text) ?: return@withContext false
        suspendCoroutine { c -> UIApplication.sharedApplication.openURL(url, emptyMap<Any?, Any>()) { c.resume(it) } }
    }
}

/** The digits, in any script, and a leading +. Other signs could make the phone do more than call. */
internal fun dialable(number: String): String {
    val digits = number.mapNotNull { if (it.isDigit()) it.digitToInt() else null }.joinToString("")
    return if (number.trim().startsWith("+")) "+$digits" else digits
}

/** Percent-encodes everything but the characters that are safe anywhere in a URL, and those in [keep]. */
internal fun encode(text: String, keep: String = ""): String = buildString {
    for (byte in text.encodeToByteArray()) {
        val code = byte.toInt() and 0xFF
        val c = code.toChar()
        if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "-._~" || c in keep) append(c)
        else append('%').append(code.toString(16).uppercase().padStart(2, '0'))
    }
}
