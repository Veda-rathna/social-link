package io.github.vedarathna.sociallink.desktop.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.*
import java.util.Base64

/** Pictures larger than this are not opened: a small file can claim a size that fills the memory. */
internal const val MAX_PIXELS = 100_000_000L
private const val MAX_SIDE = 30_000
private val KINDS = setOf(EncodedImageFormat.JPEG, EncodedImageFormat.PNG, EncodedImageFormat.WEBP, EncodedImageFormat.GIF, EncodedImageFormat.BMP)

/** A picture as a square of 192 px, as on Android. [many] makes it a little smaller, for a whole phone book. Null when unreadable. */
fun personPhoto(bytes: ByteArray, many: Boolean = false): String? = shrink(bytes, if (many) 160 else 192, square = true, maxChars = if (many) 7_000 else 10_000)

/** At most 1080 px on the long side for a memory. */
fun memoryPhoto(bytes: ByteArray): String? = shrink(bytes, 1080, square = false, maxChars = 90_000)

/** A picture turned the right way up and less than twice [size] px on the long side. */
fun loadPicture(bytes: ByteArray, size: Int): ImageBitmap? = runCatching {
    var img = decodeUpright(bytes, size.coerceAtLeast(1), square = false)!!
    val max = maxOf(img.width, img.height); val d = Integer.highestOneBit(maxOf(1, max / size.coerceAtLeast(1)))
    if (d > 1) img = scaled(img, img.width / d, img.height / d, null)
    img.toComposeImageBitmap()
}.getOrNull()

/** The picture upright, as PNG, at full size. */
internal fun pngOf(bytes: ByteArray): ByteArray? = runCatching { decodeUpright(bytes, MAX_SIDE, square = false)?.encodeToData(EncodedImageFormat.PNG, 100)?.bytes }.getOrNull()

/** Reads the picture and turns it as its EXIF data says. JPEGs are read at reduced size where that keeps [size]. */
private fun decodeUpright(bytes: ByteArray, size: Int, square: Boolean): Image? {
    if (bytes.isEmpty()) return null
    Data.makeFromBytes(bytes).use { data ->
        Codec.makeFromData(data).use { codec ->
            if (codec.encodedImageFormat !in KINDS) return null
            val w = codec.width; val h = codec.height
            if (w !in 1..MAX_SIDE || h !in 1..MAX_SIDE || w.toLong() * h > MAX_PIXELS) return null
            val side = if (square) minOf(w, h) else maxOf(w, h)
            val small = if (codec.encodedImageFormat != EncodedImageFormat.JPEG) null else listOf(8, 4, 2).filter { side / it >= size }.firstNotNullOfOrNull { d ->
                runCatching {
                    Bitmap().apply { check(allocPixels(codec.imageInfo.withWidthHeight((w + d - 1) / d, (h + d - 1) / d))); codec.readPixels(this) }
                }.getOrNull()
            }
            val bmp = small ?: codec.readPixels()
            val img = Image.makeFromBitmap(bmp.setImmutable())
            return upright(img, codec.encodedOrigin)
        }
    }
}

/** The eight ways a camera can store a picture, mirrored ones included. */
private fun upright(img: Image, origin: EncodedOrigin): Image {
    if (origin == EncodedOrigin.TOP_LEFT || origin == EncodedOrigin.UNUSED) return img
    val turned = origin.swapsWidthHeight()
    val w = if (turned) img.height else img.width; val h = if (turned) img.width else img.height
    return draw(w, h, null) { c ->
        val x = w.toFloat(); val y = h.toFloat()
        when (origin) {
            EncodedOrigin.TOP_RIGHT -> { c.translate(x, 0f); c.scale(-1f, 1f) }
            EncodedOrigin.BOTTOM_RIGHT -> { c.translate(x, y); c.scale(-1f, -1f) }
            EncodedOrigin.BOTTOM_LEFT -> { c.translate(0f, y); c.scale(1f, -1f) }
            EncodedOrigin.LEFT_TOP -> { c.rotate(90f); c.scale(1f, -1f) }
            EncodedOrigin.RIGHT_TOP -> { c.translate(x, 0f); c.rotate(90f) }
            EncodedOrigin.RIGHT_BOTTOM -> { c.translate(x, y); c.rotate(90f); c.scale(-1f, 1f) }
            EncodedOrigin.LEFT_BOTTOM -> { c.translate(0f, y); c.rotate(-90f) }
            EncodedOrigin.TOP_LEFT, EncodedOrigin.UNUSED -> {}
        }
        c.drawImage(img, 0f, 0f)
    }
}

/** A new sRGB picture, so that wide-colour photos keep their colours. [back] fills what is see-through. */
private fun draw(w: Int, h: Int, back: Int?, paint: (Canvas) -> Unit): Image =
    Surface.makeRaster(ImageInfo(w, h, ColorType.N32, ColorAlphaType.PREMUL, ColorSpace.sRGB)).use { s ->
        s.canvas.clear(back ?: 0)
        paint(s.canvas)
        s.makeImageSnapshot()
    }

/** Halves in steps before the last one, so that no pixel is skipped. */
private fun scaled(src: Image, w: Int, h: Int, back: Int?, from: Rect = Rect.makeWH(src.width.toFloat(), src.height.toFloat())): Image {
    val tw = w.coerceAtLeast(1); val th = h.coerceAtLeast(1)
    var img = src; var part = from
    while (part.width >= tw * 2 && part.height >= th * 2) {
        val nw = (part.width / 2).toInt(); val nh = (part.height / 2).toInt()
        val at = img; val p = part
        img = draw(nw, nh, back) { it.drawImageRect(at, p, Rect.makeWH(nw.toFloat(), nh.toFloat()), FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE), null, true) }
        part = Rect.makeWH(nw.toFloat(), nh.toFloat())
    }
    val at = img; val p = part
    val how: SamplingMode = if (p.width == tw.toFloat() && p.height == th.toFloat()) SamplingMode.DEFAULT else SamplingMode.MITCHELL
    return draw(tw, th, back) { it.drawImageRect(at, p, Rect.makeWH(tw.toFloat(), th.toFloat()), how, null, true) }
}

private fun shrink(bytes: ByteArray, size: Int, square: Boolean, maxChars: Int): String? = runCatching {
    val src = decodeUpright(bytes, size, square) ?: return null
    val white = 0xFFFFFFFF.toInt()
    var img = if (square) {
        // In a tall photo the face is above the middle.
        val s = minOf(src.width, src.height); val out = minOf(s, size)
        val x = ((src.width - s) / 2).toFloat(); val y = ((src.height - s) / 3).toFloat()
        scaled(src, out, out, white, Rect.makeXYWH(x, y, s.toFloat(), s.toFloat()))
    } else {
        val max = maxOf(src.width, src.height); val out = minOf(max, size)
        scaled(src, (src.width.toLong() * out / max).toInt(), (src.height.toLong() * out / max).toInt(), white)
    }
    var quality = 85
    while (true) {
        val out = img.encodeToData(EncodedImageFormat.WEBP, quality)!!
        val s = "data:image/webp;base64," + Base64.getEncoder().encodeToString(out.bytes)
        if (s.length <= maxChars) return s
        if (quality > 45) quality -= 15 else img = scaled(img, img.width * 3 / 4, img.height * 3 / 4, white)
    }
    @Suppress("UNREACHABLE_CODE") null
}.getOrNull()
