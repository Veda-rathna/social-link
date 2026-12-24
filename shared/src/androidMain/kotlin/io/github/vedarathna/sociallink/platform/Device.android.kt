package io.github.vedarathna.sociallink.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Build
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream

actual fun warn(text: String, e: Throwable?) { Log.w("SocialLink", text, e) }

/** WebP is about a third smaller than JPEG. */
@Suppress("DEPRECATION") private val WEBP = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP

actual class Picture(val bitmap: Bitmap) {
    actual val width get() = bitmap.width
    actual val height get() = bitmap.height
    actual fun part(x: Int, y: Int, width: Int, height: Int) = Picture(Bitmap.createBitmap(bitmap, x, y, width, height))
    actual fun scaled(width: Int, height: Int) = Picture(Bitmap.createScaledBitmap(bitmap, width, height, true))
    actual fun webp(quality: Int): ByteArray = ByteArrayOutputStream().also { bitmap.compress(WEBP, quality, it) }.toByteArray()
    actual fun image(): ImageBitmap = bitmap.asImageBitmap()
}

actual fun readPicture(file: ByteArray, size: Int, short: Boolean): Picture? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(file, 0, file.size, o)
    if (o.outWidth <= 0 || o.outHeight <= 0) return null
    val side = if (short) minOf(o.outWidth, o.outHeight) else maxOf(o.outWidth, o.outHeight)
    o.inJustDecodeBounds = false; o.inSampleSize = Integer.highestOneBit(maxOf(1, side / size))
    val b = BitmapFactory.decodeByteArray(file, 0, file.size, o) ?: return null
    val turn = when (runCatching { ExifInterface(file.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f }
    return Picture(if (turn == 0f) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(turn) }, true))
}
