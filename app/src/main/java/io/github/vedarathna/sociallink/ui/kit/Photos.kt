package io.github.vedarathna.sociallink.ui.kit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private val cache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) { override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4 }
private fun keyOf(s: String) = s.length.toString() + ":" + s.hashCode()

/** Turns a saved "data:image/..." text into a picture. Null while loading, or when there is none. */
@Composable
fun rememberPhoto(data: String): ImageBitmap? {
    if (!data.startsWith("data:image/")) return null
    val img by produceState(cache.get(keyOf(data)), data) { if (value == null || cache.get(keyOf(data)) == null) value = withContext(Dispatchers.Default) { decode(data) } }
    return img
}

private fun decode(data: String): ImageBitmap? = runCatching {
    val b = Base64.decode(data.substringAfter("base64,"), Base64.DEFAULT)
    BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap()?.also { cache.put(keyOf(data), it) }
}.getOrNull()

/** Reads a picked photo and makes it small enough for one record: a 320 px square for a person. */
suspend fun personPhoto(context: Context, uri: Uri): String? = shrink(context, uri, 320, square = true, maxChars = 60_000)
/** At most 1280 px on the long side for a memory. */
suspend fun memoryPhoto(context: Context, uri: Uri): String? = shrink(context, uri, 1280, square = false, maxChars = 220_000)

/** A picked or taken picture, turned the right way up and less than twice [size] px on the long side. */
suspend fun loadPicture(context: Context, uri: Uri, size: Int): Bitmap? = withContext(Dispatchers.IO) { runCatching { decodeUpright(context, uri, size, square = false) }.getOrNull() }

/** Reads the picture at reduced size to save memory. With [square] the short side stays at least [size]. */
private fun decodeUpright(context: Context, uri: Uri, size: Int, square: Boolean): Bitmap {
    val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    val small = minOf(o.outWidth, o.outHeight); val large = maxOf(o.outWidth, o.outHeight)
    o.inJustDecodeBounds = false; o.inSampleSize = Integer.highestOneBit(maxOf(1, (if (square) small else large) / size))
    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)!!
    val turn = when (android.media.ExifInterface(bytes.inputStream()).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f }
    return if (turn == 0f) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(turn) }, true)
}

private suspend fun shrink(context: Context, uri: Uri, size: Int, square: Boolean, maxChars: Int): String? = withContext(Dispatchers.IO) {
    runCatching {
        var bmp = decodeUpright(context, uri, size, square)
        if (square) { val s = minOf(bmp.width, bmp.height); bmp = Bitmap.createBitmap(bmp, (bmp.width - s) / 2, (bmp.height - s) / 2, s, s) }
        val k = size.toFloat() / maxOf(bmp.width, bmp.height)
        if (k < 1) bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt().coerceAtLeast(1), (bmp.height * k).toInt().coerceAtLeast(1), true)
        var quality = 85
        while (true) {
            val out = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, quality, it) }
            val s = "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            if (s.length <= maxChars) return@runCatching s
            if (quality > 45) quality -= 15 else bmp = Bitmap.createScaledBitmap(bmp, bmp.width * 3 / 4, bmp.height * 3 / 4, true)
        }
        @Suppress("UNREACHABLE_CODE") null
    }.getOrNull()
}
