package io.github.vedarathna.sociallink.ui.people

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import io.github.vedarathna.sociallink.platform.NewFile
import io.github.vedarathna.sociallink.platform.pdfOf
import io.github.vedarathna.sociallink.platform.pictureFile
import io.github.vedarathna.sociallink.platform.readPicture
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.rules.*
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import io.github.vedarathna.sociallink.ui.theme.Look
import kotlin.io.encoding.Base64
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Where the picture of a large family stops growing. More would not fit in the memory of a small phone. */
private const val MOST_PIXELS = 12_000_000f
private const val PLATE = 104f
private const val FACE = 64f

/** Everything that [drawFamily] needs, read while a screen is drawn. */
private class FamilyLook(val colors: ColorScheme, val name: TextStyle, val kin: TextStyle, val names: Map<String, String>, val words: Map<String, String>, val photos: Map<String, String>, val measurer: TextMeasurer)

/** Lets the person keep the whole tree as a picture or a PDF. It is always drawn in the light colours, so it prints well. */
@Composable
internal fun SaveFamilySheet(family: Family, kin: Map<String, Kin?>, onClose: () -> Unit) {
    val data = LocalData.current
    val nav = LocalNav.current
    val look = FamilyLook(
        Look.of(LocalPhone.current.look).colors(false), MaterialTheme.typography.titleSmall, MaterialTheme.typography.labelMedium,
        family.members.associateWith { nameOf(it) }, family.members.filter { it != ME && kin[it] != null }.associateWith { kinName(kin[it]) },
        family.members.mapNotNull { id -> data.contact(id)?.photo?.takeIf { it.startsWith("data:image/") }?.let { id to it } }.toMap(), rememberTextMeasurer(),
    )
    val ages = remember(data, family) { ageOrder(data).let { age -> family.members.associateWith(age) } }
    val save = LocalApp.current.platform.pickers.save { ok -> if (ok != null) { nav.say(text(if (ok) Res.string.tree_saved else Res.string.tree_failed)); onClose() } }
    fun start(pdf: Boolean) {
        val file = NewFile(if (pdf) "family-tree.pdf" else "family-tree.png", if (pdf) "application/pdf" else "image/png") {
            val image = drawFamily(family, look) { ages[it] ?: Long.MAX_VALUE }
            if (pdf) pdfOf(pictureFile(image, jpeg = true), image.width, image.height) else pictureFile(image, jpeg = false)
        }
        if (!save(file)) nav.say(text(Res.string.no_app))
    }
    Sheet(onClose, width = 440.dp) {
        SheetTitle(stringResource(Res.string.tree_save))
        Text(stringResource(Res.string.tree_save_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SheetRow(Icons.Rounded.Image, stringResource(Res.string.tree_picture)) { start(false) }
        SheetRow(Icons.Rounded.PictureAsPdf, stringResource(Res.string.tree_pdf)) { start(true) }
    }
}

/** Draws the whole family, whatever part of it the screen shows. */
private fun drawFamily(family: Family, look: FamilyLook, age: (String) -> Long): ImageBitmap {
    val tree = layoutFamily(family, TreeSizes(PLATE, FACE - 4 + 66, 12f, 8f, 56f, 12f, FACE / 2), age)
    val pad = 32f
    val wide = tree.width + pad * 2; val high = tree.height + pad * 2
    val scale = minOf(2.5f, sqrt(MOST_PIXELS / (wide * high)), 12_000f / maxOf(wide, high))
    val width = (wide * scale).roundToInt().coerceAtLeast(1); val height = (high * scale).roundToInt().coerceAtLeast(1)
    val image = ImageBitmap(width, height)
    // One unit of the tree is one pixel here. The text is measured the same way, and all of it is made larger together.
    val one = Density(1f)
    val c = look.colors
    fun words(text: String, style: TextStyle, color: Color, lines: Int) =
        look.measurer.measure(text, style.copy(color = color, textAlign = TextAlign.Center), TextOverflow.Ellipsis, maxLines = lines, constraints = Constraints(maxWidth = (PLATE - 16).toInt()), density = one)
    CanvasDrawScope().draw(one, LayoutDirection.Ltr, Canvas(image), Size(width.toFloat(), height.toFloat())) {
        drawRect(c.background)
        scale(scale, Offset.Zero) { translate(pad, pad) {
            tree.lines.forEachIndexed { i, l -> Branch(l, i, 1f).let { drawPath(it.wood, lerp(c.background, c.primary, 0.42f)); drawPath(it.leaves, lerp(c.background, c.primary, 0.68f)) } }
            for (s in tree.spots) {
                val me = s.id == ME
                val middle = Offset(s.x, s.y + FACE / 2)
                drawCircle(if (me) c.primary else c.surfaceContainerLow, FACE / 2, middle)
                drawCircle(if (me) c.primary else c.surfaceVariant, FACE / 2 - 2, middle, style = Stroke(4f))
                val photo = look.photos[s.id]?.let { runCatching { readPicture(Base64.Mime.decode(it.substringAfter("base64,")), 200)?.image() }.getOrNull() }
                if (photo != null) {
                    val r = FACE / 2 - 6; val side = minOf(photo.width, photo.height)
                    clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(middle, r)) }) {
                        drawImage(photo, IntOffset((photo.width - side) / 2, (photo.height - side) / 2), IntSize(side, side), IntOffset((middle.x - r).roundToInt(), (middle.y - r).roundToInt()), IntSize((r * 2).roundToInt(), (r * 2).roundToInt()), filterQuality = FilterQuality.High)
                    }
                } else words(initials(look.names.getValue(s.id)), look.name.copy(fontSize = 20.sp), if (me) c.onPrimary else c.primary, 1).let { drawText(it, topLeft = middle - Offset(it.size.width / 2f, it.size.height / 2f)) }
                val name = words(look.names.getValue(s.id), look.name, if (me) c.onPrimary else c.onSurface, 2)
                val kin = look.words[s.id]?.let { word ->
                    // A long word such as "great-grandparent" gets smaller instead of being cut off.
                    listOf(1f, 0.85f, 0.7f).map { words(word, look.kin.copy(fontSize = look.kin.fontSize * it), c.onSurfaceVariant, 1) }.let { all -> all.firstOrNull { !it.hasVisualOverflow } ?: all.last() }
                }
                val plateWidth = maxOf(name.size.width, kin?.size?.width ?: 0) + 16f; val top = s.y + FACE - 4
                drawRoundRect(if (me) c.primary else c.surfaceContainerLow, Offset(s.x - plateWidth / 2, top), Size(plateWidth, name.size.height + (kin?.size?.height ?: 0) + 8f), CornerRadius(8f))
                drawText(name, topLeft = Offset(s.x - name.size.width / 2f, top + 4))
                if (kin != null) drawText(kin, topLeft = Offset(s.x - kin.size.width / 2f, top + 4 + name.size.height))
            }
        } }
    }
    return image
}
