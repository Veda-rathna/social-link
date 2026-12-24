package io.github.vedarathna.sociallink.ui.kit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.platform.PickedFile
import io.github.vedarathna.sociallink.platform.readPicture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.io.encoding.Base64

/** Pictures that were shown lately, up to 24 MB. Only used on the main thread. */
private object Cache {
    private const val MOST = 24 * 1024 * 1024
    private val kept = LinkedHashMap<String, ImageBitmap>()
    private var size = 0
    private fun bytes(i: ImageBitmap) = i.width * i.height * 4
    operator fun get(key: String): ImageBitmap? = kept.remove(key)?.also { kept[key] = it }
    operator fun set(key: String, image: ImageBitmap) {
        kept.remove(key)?.let { size -= bytes(it) }
        kept[key] = image; size += bytes(image)
        while (size > MOST && kept.size > 1) kept.remove(kept.keys.first())?.let { size -= bytes(it) }
    }
}
private fun keyOf(s: String) = s.length.toString() + ":" + s.hashCode()

/** Turns a saved "data:image/..." text into a picture. Null while loading, or when there is none. */
@Composable
fun rememberPhoto(data: String): ImageBitmap? {
    if (!data.startsWith("data:image/")) return null
    val img by produceState(Cache[keyOf(data)], data) {
        val key = keyOf(data)
        value = Cache[key] ?: withContext(Dispatchers.Default) { decode(data) }?.also { Cache[key] = it }
    }
    return img
}

private fun decode(data: String): ImageBitmap? = runCatching { readPicture(Base64.Mime.decode(data.substringAfter("base64,")), Int.MAX_VALUE)?.image() }.getOrNull()

/** A picture file as the text that records keep. */
fun photoText(webp: ByteArray): String = "data:image/webp;base64," + Base64.encode(webp)

/*
 * Every save to Google Drive holds all photos, so they are kept small: a few hundred people with a photo take about 2 MB.
 */
/** Makes a picked photo a square of 192 px. [many] makes it a little smaller, for bringing in a whole phone book. Null when it cannot be read. */
suspend fun personPhoto(file: ByteArray?, many: Boolean = false): String? = shrink(file, if (many) 160 else 192, square = true, maxChars = if (many) 7_000 else 10_000)
suspend fun personPhoto(file: PickedFile): String? = personPhoto(contentOf(file))
/** At most 1080 px on the long side for a memory. */
suspend fun memoryPhoto(file: PickedFile): String? = shrink(contentOf(file), 1080, square = false, maxChars = 90_000)

/** The content of [file], read in the background. */
suspend fun contentOf(file: PickedFile): ByteArray? = withContext(Dispatchers.Default) { runCatching { file.read() }.getOrNull() }

/** The most that all photos together may take, in characters. */
const val PHOTO_ROOM = 3_400_000
/** False when one more photo would make every save to Google Drive slow. */
fun Snapshot.hasRoomFor(photo: String, instead: String = "") = photo.length <= instead.length || photoSize - instead.length + photo.length <= PHOTO_ROOM

private suspend fun shrink(file: ByteArray?, size: Int, square: Boolean, maxChars: Int): String? = if (file == null) null else withContext(Dispatchers.Default) {
    runCatching {
        var p = readPicture(file, size, short = square) ?: return@runCatching null
        if (square) {
            // In a tall photo the face is above the middle.
            val s = minOf(p.width, p.height); p = p.part((p.width - s) / 2, (p.height - s) / 3, s, s)
        }
        val k = size.toFloat() / maxOf(p.width, p.height)
        if (k < 1) p = p.scaled((p.width * k).toInt().coerceAtLeast(1), (p.height * k).toInt().coerceAtLeast(1))
        var quality = 85
        var text = photoText(p.webp(quality))
        while (text.length > maxChars) {
            if (quality > 45) quality -= 15 else p = p.scaled((p.width * 3 / 4).coerceAtLeast(1), (p.height * 3 / 4).coerceAtLeast(1))
            text = photoText(p.webp(quality))
        }
        text
    }.getOrNull()
}
