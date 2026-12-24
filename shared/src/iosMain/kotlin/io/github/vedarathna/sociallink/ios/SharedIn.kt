@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.vedarathna.sociallink.ios

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import platform.Foundation.NSBundle
import platform.Foundation.NSFileManager
import platform.Foundation.NSPropertyListSerialization
import platform.Foundation.NSURL
import platform.Foundation.writeToURL

/** Something another app sent with its Share button. One of the three is set. */
class SharedContent(val text: String = "", val image: ByteArray? = null, val vcard: String? = null)

/**
 * The folder the app shares with its share extension and widget. Their Swift twin is iosApp/Shared/AppGroup.swift; both must pick the same group.
 * Tools that sign the app for another Apple account rename the group, so the profile they put into the app tells its new name.
 */
object AppGroup {
    private const val ID = "group.io.github.vedarathna.sociallink"
    private const val MAX_JSON = 8_000_000L
    private const val MAX_IMAGE = 40_000_000L
    private const val MAX_TEXT = 2000
    private const val MAX_PROFILE = 5_000_000L
    private const val MAX_CARD = 2_000_000
    private val files get() = NSFileManager.defaultManager

    private fun container(): NSURL? {
        val granted = readFile("${NSBundle.mainBundle.bundlePath}/embedded.mobileprovision", MAX_PROFILE)?.let(::profileGroups).orEmpty()
        return (listOf(ID) + granted.distinct().sorted()).filter { '*' !in it }.firstNotNullOfOrNull { files.containerURLForSecurityApplicationGroupIdentifier(it) }
    }

    /**
     * What the share extension left, once: the files are deleted. Null when there is nothing this app can use.
     * The extension writes the JSON file last, so without one nothing is touched.
     */
    fun takeShared(): SharedContent? {
        val folder = container()?.URLByAppendingPathComponent("shared")?.path ?: return null
        val names = files.contentsOfDirectoryAtPath(folder, null)?.filterIsInstance<String>() ?: return null
        val manifest = names.firstOrNull { it.endsWith(".json") } ?: return null
        try {
            val bytes = readFile("$folder/$manifest", MAX_JSON) ?: return null
            val json = runCatching { Json.parseToJsonElement(bytes.decodeToString()) as? JsonObject }.getOrNull() ?: return null
            fun field(name: String) = (json[name] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()
            // Only a plain name from this folder: never a path that leads elsewhere.
            val picture = field("image").takeIf { it.isNotEmpty() && '/' !in it && !it.startsWith(".") && it != manifest }
            val image = picture?.let { readFile("$folder/$it", MAX_IMAGE) }
            val card = field("vcard").take(MAX_CARD)
            val text = field("text").take(MAX_TEXT)
            return when {
                image != null -> SharedContent(image = image)
                card.isNotEmpty() -> SharedContent(vcard = card)
                text.isNotEmpty() -> SharedContent(text = text)
                else -> null
            }
        } finally {
            names.forEach { files.removeItemAtPath("$folder/$it", null) }
        }
    }

    /** Leaves what the widget shows. The widget never sees a half-written file. */
    fun writeWidget(json: String): Boolean {
        val url = container()?.URLByAppendingPathComponent("widget.json") ?: return false
        return json.encodeToByteArray().toNSData().writeToURL(url, true)
    }
}

/** The app groups a provisioning profile grants. The profile is a signed envelope around a property list. */
internal fun profileGroups(profile: ByteArray): List<String> {
    // One character per byte, so that the signature around the list does no harm.
    val text = profile.joinToString("") { (it.toInt() and 0xFF).toChar().toString() }
    val start = text.indexOf("<?xml")
    val end = if (start < 0) -1 else text.indexOf("</plist>", start)
    if (end < 0) return emptyList()
    val list = NSPropertyListSerialization.propertyListWithData(profile.copyOfRange(start, end + "</plist>".length).toNSData(), 0u, null, null) as? Map<*, *>
    val rights = list?.get("Entitlements") as? Map<*, *>
    return (rights?.get("com.apple.security.application-groups") as? List<*>)?.filterIsInstance<String>().orEmpty()
}
