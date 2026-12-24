package io.github.vedarathna.sociallink.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.EncodedOrigin
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.MipmapMode

private val SMOOTH: SamplingMode = FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)

actual class Picture(val skia: Image) {
    actual val width get() = skia.width
    actual val height get() = skia.height
    actual fun part(x: Int, y: Int, width: Int, height: Int) = draw(width, height) {
        it.drawImageRect(skia, Rect.makeXYWH(x.toFloat(), y.toFloat(), width.toFloat(), height.toFloat()), Rect.makeWH(width.toFloat(), height.toFloat()))
    }
    actual fun scaled(width: Int, height: Int) = draw(width, height) {
        it.drawImageRect(skia, Rect.makeWH(skia.width.toFloat(), skia.height.toFloat()), Rect.makeWH(width.toFloat(), height.toFloat()), SMOOTH, null, true)
    }
    actual fun webp(quality: Int): ByteArray = checkNotNull(skia.encodeToData(EncodedImageFormat.WEBP, quality)) { "No WebP here" }.bytes
    actual fun image(): ImageBitmap = skia.toComposeImageBitmap()
}

private fun draw(width: Int, height: Int, block: (Canvas) -> Unit): Picture {
    val b = Bitmap().apply { allocN32Pixels(width, height) }
    block(Canvas(b)); b.setImmutable()
    return Picture(Image.makeFromBitmap(b))
}

actual fun readPicture(file: ByteArray, size: Int, short: Boolean): Picture? = runCatching {
    val codec = Codec.makeFromData(Data.makeFromBytes(file))
    val image = Image.makeFromEncoded(file)
    val o = codec.encodedOrigin
    if (o == EncodedOrigin.TOP_LEFT) return@runCatching Picture(image)
    // The camera saved it lying on its side or mirrored: draw it once more the right way up.
    val turned = o.swapsWidthHeight()
    val w = if (turned) image.height else image.width
    val h = if (turned) image.width else image.height
    draw(w, h) { it.concat(o.toMatrix(w, h)); it.drawImage(image, 0f, 0f) }
}.getOrNull()
