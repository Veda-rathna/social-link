package io.github.vedarathna.sociallink.platform

import androidx.compose.ui.graphics.ImageBitmap

/** A drawn picture as a PNG file, or as a JPEG file, which has no see-through parts. */
expect fun pictureFile(image: ImageBitmap, jpeg: Boolean): ByteArray

/** A PDF of one page, as large as a sheet of A4 on its long side, with [jpeg] on it. [width] and [height] are those of the picture. */
fun pdfOf(jpeg: ByteArray, width: Int, height: Int): ByteArray {
    val scale = 842f / maxOf(width, height)
    val w = (width * scale).toInt().coerceAtLeast(1); val h = (height * scale).toInt().coerceAtLeast(1)
    val drawing = "q $w 0 0 $h 0 0 cm /Im0 Do Q"
    val parts = ArrayList<ByteArray>(); var size = 0; val starts = ArrayList<Int>()
    fun put(b: ByteArray) { parts += b; size += b.size }
    fun put(s: String) = put(s.encodeToByteArray())
    fun part(s: String) { starts += size; put("${starts.size} 0 obj\n$s") }
    put("%PDF-1.4\n")
    part("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
    part("<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n")
    part("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $w $h] /Resources << /XObject << /Im0 4 0 R >> >> /Contents 5 0 R >>\nendobj\n")
    part("<< /Type /XObject /Subtype /Image /Width $width /Height $height /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${jpeg.size} >>\nstream\n")
    put(jpeg); put("\nendstream\nendobj\n")
    part("<< /Length ${drawing.length} >>\nstream\n$drawing\nendstream\nendobj\n")
    val table = size
    put("xref\n0 ${starts.size + 1}\n0000000000 65535 f \n" + starts.joinToString("") { it.toString().padStart(10, '0') + " 00000 n \n" })
    put("trailer\n<< /Size ${starts.size + 1} /Root 1 0 R >>\nstartxref\n$table\n%%EOF\n")
    return ByteArray(size).also { all -> var at = 0; for (p in parts) { p.copyInto(all, at); at += p.size } }
}
