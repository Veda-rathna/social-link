package io.github.vedarathna.sociallink.desktop.platform

import androidx.compose.ui.graphics.toPixelMap
import org.jetbrains.skia.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64

private const val RED = 0xFFFF0000.toInt()
private const val GREEN = 0xFF00FF00.toInt()
private const val BLUE = 0xFF0000FF.toInt()
private const val BLACK = 0xFF000000.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()

private fun picture(w: Int, h: Int, format: EncodedImageFormat = EncodedImageFormat.PNG, draw: (Canvas) -> Unit): ByteArray =
    Surface.makeRasterN32Premul(w, h).use { s -> draw(s.canvas); s.makeImageSnapshot().encodeToData(format, 95)!!.bytes }

private fun Canvas.box(x: Int, y: Int, w: Int, h: Int, color: Int) { drawRect(Rect.makeXYWH(x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat()), Paint().also { it.color = color }) }

/** Red, green, blue, black: top left, top right, bottom left, bottom right. */
private fun Canvas.quarters(w: Int, h: Int) { box(0, 0, w / 2, h / 2, RED); box(w / 2, 0, w / 2, h / 2, GREEN); box(0, h / 2, w / 2, h / 2, BLUE); box(w / 2, h / 2, w / 2, h / 2, BLACK) }

/** Puts an EXIF block that holds only the orientation right after the start of a JPEG. */
private fun withExif(jpeg: ByteArray, orientation: Int): ByteArray {
    val tiff = byteArrayOf('M'.code.toByte(), 'M'.code.toByte(), 0, 42, 0, 0, 0, 8, 0, 1, 1, 0x12, 0, 3, 0, 0, 0, 1, 0, orientation.toByte(), 0, 0, 0, 0, 0, 0)
    val body = "Exif".toByteArray() + byteArrayOf(0, 0) + tiff
    val out = ByteArrayOutputStream()
    out.write(jpeg, 0, 2); out.write(0xFF); out.write(0xE1); out.write((body.size + 2) shr 8); out.write((body.size + 2) and 0xff); out.write(body); out.write(jpeg, 2, jpeg.size - 2)
    return out.toByteArray()
}

private class Out(val text: String, val bytes: ByteArray) {
    private val image = Image.makeFromEncoded(bytes)
    private val bmp = Bitmap().also { it.allocPixels(ImageInfo.makeN32Premul(image.width, image.height)); image.readPixels(it) }
    val width = image.width; val height = image.height
    fun at(x: Double, y: Double) = bmp.getColor((x * (width - 1)).toInt(), (y * (height - 1)).toInt())
}

private fun out(data: String?): Out {
    assertTrue(data!!.startsWith("data:image/webp;base64,"))
    return Out(data, Base64.getDecoder().decode(data.substringAfter("base64,")))
}

private fun shot(name: String, bytes: ByteArray) { File("build/shots").apply { mkdirs() }.resolve(name).writeBytes(bytes) }

private fun near(want: Int, got: Int) {
    for (shift in listOf(0, 8, 16)) assertTrue("wanted %08x got %08x".format(want, got), kotlin.math.abs((want shr shift and 0xff) - (got shr shift and 0xff)) < 50)
}

class PicturesTest {
    @Test fun allEightOrientations() {
        // What the upright picture shows at its four corners, for each EXIF value, when the stored one is in quarters().
        val want = mapOf(
            1 to listOf(RED, GREEN, BLUE, BLACK), 2 to listOf(GREEN, RED, BLACK, BLUE), 3 to listOf(BLACK, BLUE, GREEN, RED), 4 to listOf(BLUE, BLACK, RED, GREEN),
            5 to listOf(RED, BLUE, GREEN, BLACK), 6 to listOf(BLUE, RED, BLACK, GREEN), 7 to listOf(BLACK, GREEN, BLUE, RED), 8 to listOf(GREEN, BLACK, RED, BLUE),
        )
        val jpeg = picture(400, 200, EncodedImageFormat.JPEG) { it.quarters(400, 200) }
        for ((o, corners) in want) {
            val r = out(memoryPhoto(withExif(jpeg, o)))
            shot("orientation-$o.webp", r.bytes)
            assertEquals("orientation $o", if (o >= 5) 200 to 400 else 400 to 200, r.width to r.height)
            listOf(0.1 to 0.1, 0.9 to 0.1, 0.1 to 0.9, 0.9 to 0.9).forEachIndexed { i, (x, y) -> near(corners[i], r.at(x, y)) }
        }
        // Reduced-size reading must turn the same way.
        val big = picture(4000, 2000, EncodedImageFormat.JPEG) { it.quarters(4000, 2000) }
        val r = out(memoryPhoto(withExif(big, 6)))
        assertEquals(540 to 1080, r.width to r.height); near(BLUE, r.at(0.1, 0.1)); near(RED, r.at(0.9, 0.1))
    }

    @Test fun squareCropsAboveTheMiddle() {
        // 400 x 1000: the square starts at (1000 - 400) / 3 = 200.
        val tall = picture(400, 1000) { it.box(0, 0, 400, 200, RED); it.box(0, 200, 400, 400, GREEN); it.box(0, 600, 400, 400, BLUE) }
        val r = out(personPhoto(tall))
        assertEquals(192 to 192, r.width to r.height)
        near(GREEN, r.at(0.5, 0.02)); near(GREEN, r.at(0.5, 0.98))
        val wide = picture(1000, 400) { it.box(0, 0, 300, 400, RED); it.box(300, 0, 400, 400, GREEN); it.box(700, 0, 300, 400, BLUE) }
        val w = out(personPhoto(wide, many = true))
        assertEquals(160 to 160, w.width to w.height)
        near(GREEN, w.at(0.02, 0.5)); near(GREEN, w.at(0.98, 0.5))
    }

    @Test fun keepsTheLimits() {
        val noise = java.util.Random(1)
        val bytes = run {
            val px = ByteArray(2000 * 1500 * 4).also { noise.nextBytes(it) }
            for (i in 3 until px.size step 4) px[i] = -1
            Image.makeRaster(ImageInfo.makeN32(2000, 1500, ColorAlphaType.OPAQUE), px, 8000).encodeToData(EncodedImageFormat.PNG, 100)!!.bytes
        }
        assertTrue(out(personPhoto(bytes)).text.length <= 10_000)
        assertTrue(out(personPhoto(bytes, many = true)).text.length <= 7_000)
        val m = out(memoryPhoto(bytes))
        assertTrue(m.text.length <= 90_000); assertTrue(maxOf(m.width, m.height) <= 1080)
    }

    @Test fun sizesAndSmoothDownscaling() {
        val big = picture(3000, 2000, EncodedImageFormat.JPEG) { it.quarters(3000, 2000) }
        val m = out(memoryPhoto(big)); assertEquals(1080 to 720, m.width to m.height)
        // One-pixel stripes must become grey, not one of the two colours.
        val stripes = picture(1536, 1536) { c -> c.clear(WHITE); for (x in 0 until 1536 step 2) c.box(x, 0, 1, 1536, BLACK) }
        val s = out(personPhoto(stripes)); near(0xFF808080.toInt(), s.at(0.3, 0.3)); near(0xFF808080.toInt(), s.at(0.71, 0.5))
        shot("stripes.webp", s.bytes)
    }

    @Test fun tinyAndSeeThrough() {
        val one = out(personPhoto(picture(1, 1) { it.clear(RED) }))
        assertEquals(1 to 1, one.width to one.height); near(RED, one.at(0.0, 0.0))
        val thin = out(memoryPhoto(picture(5000, 1) { it.clear(RED) })); assertEquals(1080 to 1, thin.width to thin.height)
        val clear = picture(300, 300) { it.clear(0); it.box(100, 100, 100, 100, RED) }
        val p = out(personPhoto(clear)); near(WHITE, p.at(0.05, 0.05)); near(RED, p.at(0.5, 0.5))
        near(WHITE, out(memoryPhoto(clear)).at(0.05, 0.05))
        shot("see-through.webp", p.bytes)
    }

    @Test fun otherKinds() {
        near(GREEN, out(personPhoto(picture(100, 100, EncodedImageFormat.WEBP) { it.clear(GREEN) })).at(0.5, 0.5))
        // A 2 x 2 GIF with two frames, red then blue.
        fun frame(data: ByteArray) = byteArrayOf(0x21, 0xF9.toByte(), 4, 0, 10, 0, 0, 0, 0x2C, 0, 0, 0, 0, 2, 0, 2, 0, 0, 2, data.size.toByte()) + data + byteArrayOf(0)
        // LZW codes: clear before each of the four pixels, then the end.
        val red = byteArrayOf(4, 65, 16, 5); val blue = byteArrayOf(12, -61, 48, 5)
        val gif = "GIF89a".toByteArray() + byteArrayOf(2, 0, 2, 0, 0x80.toByte(), 0, 0, -1, 0, 0, 0, 0, -1) + frame(red) + frame(blue) + byteArrayOf(0x3B)
        near(RED, out(personPhoto(gif)).at(0.0, 0.0))
        // A 2 x 2 BMP, all blue.
        val bmp = java.nio.ByteBuffer.allocate(70).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            put("BM".toByteArray()); putInt(70); putInt(0); putInt(54); putInt(40); putInt(2); putInt(2); putShort(1); putShort(24); putInt(0); putInt(16); putInt(0); putInt(0); putInt(0); putInt(0)
            repeat(2) { repeat(2) { put(-1); put(0); put(0) }; putShort(0) }
        }.array()
        near(BLUE, out(personPhoto(bmp)).at(0.0, 0.0))
    }

    @Test fun brokenAndHuge() {
        val heic = byteArrayOf(0, 0, 0, 24) + "ftypheic".toByteArray() + ByteArray(12) + "mif1".toByteArray()
        val png = picture(200, 200) { it.quarters(200, 200) }
        for (bad in listOf(ByteArray(0), "not a picture".toByteArray(), ByteArray(5000) { it.toByte() }, heic, png.copyOf(30), png.copyOf(png.size / 2))) {
            assertNull(personPhoto(bad)); assertNull(memoryPhoto(bad)); assertNull(loadPicture(bad, 100))
        }
        // A small file that says it is 30000 x 30000.
        val huge = png.copyOf()
        java.nio.ByteBuffer.wrap(huge, 16, 8).putInt(30_000).putInt(30_000)
        java.nio.ByteBuffer.wrap(huge, 29, 4).putInt(java.util.zip.CRC32().apply { update(huge, 12, 17) }.value.toInt())
        Data.makeFromBytes(huge).use { d -> Codec.makeFromData(d).use { assertEquals(30_000, it.width) } }
        assertNull(personPhoto(huge)); assertNull(loadPicture(huge, 100))
    }

    @Test fun loads() {
        val jpeg = withExif(picture(1000, 500, EncodedImageFormat.JPEG) { it.quarters(1000, 500) }, 6)
        val p = loadPicture(jpeg, 100)!!
        assertTrue(p.height in 100..199); assertTrue(p.width < p.height)
        assertEquals(1f, p.toPixelMap()[2, 2].blue, 0.2f)
        assertEquals(50, loadPicture(picture(50, 20) { it.clear(RED) }, 100)!!.width)
    }
}
