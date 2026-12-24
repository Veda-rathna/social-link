@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package io.github.vedarathna.sociallink.desktop.platform

import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.awtTransferable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Toolkit
import java.awt.datatransfer.Clipboard
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO

/** Takes files, and pictures dragged from a browser. [onOver] says when to highlight. Nothing is downloaded. */
fun Modifier.dropFiles(onOver: (Boolean) -> Unit, onFiles: (List<PickedFile>) -> Unit): Modifier = composed {
    val over by rememberUpdatedState(onOver)
    val got by rememberUpdatedState(onFiles)
    val scope = rememberCoroutineScope()
    val target = remember {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) = over(true)
            override fun onExited(event: DragAndDropEvent) = over(false)
            override fun onEnded(event: DragAndDropEvent) = over(false)
            override fun onDrop(event: DragAndDropEvent): Boolean {
                over(false)
                // The data must be taken now; the files are read afterwards.
                val drop = runCatching { dropped(event.awtTransferable) }.getOrNull() ?: return false
                scope.launch {
                    val files = withContext(Dispatchers.IO) { drop() }
                    if (files.isNotEmpty()) got(files)
                }
                return true
            }
        }
    }
    dragAndDropTarget(shouldStartDragAndDrop = { e -> runCatching { mayDrop(e.awtTransferable) }.getOrDefault(false) }, target = target)
}

internal fun mayDrop(t: Transferable): Boolean = t.transferDataFlavors.any {
    it.isFlavorJavaFileListType || it == DataFlavor.imageFlavor || it.primaryType == "image" || it.isMimeTypeEqual("text/uri-list") || it.isMimeTypeEqual("text/html")
}

/** What a drop holds, as a function that reads it; null when it is nothing this app takes. */
internal fun dropped(t: Transferable): (() -> List<PickedFile>)? {
    val files = fileList(t)
    if (files.isNotEmpty()) return { readAll(files) }
    imageStream(t)?.let { (kind, bytes) -> return { listOf(PickedFile("picture.$kind", bytes)) } }
    awtImage(t)?.let { img -> return { listOfNotNull(png(img)?.let { PickedFile("picture.png", it) }) } }
    dataPicture(t)?.let { p -> return { listOf(p) } }
    return null
}

private fun fileList(t: Transferable): List<File> {
    if (t.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
        val l = runCatching { (t.getTransferData(DataFlavor.javaFileListFlavor) as List<*>).filterIsInstance<File>() }.getOrDefault(emptyList())
        if (l.isNotEmpty()) return l
    }
    // Some Linux file managers give only addresses.
    return text(t, "text/uri-list").lines().filter { it.startsWith("file:") }.mapNotNull { runCatching { File(java.net.URI(it.trim())) }.getOrNull() }.filter { it.isFile }
}

private fun imageStream(t: Transferable): Pair<String, ByteArray>? {
    for (kind in listOf("png", "jpeg", "webp", "gif", "bmp")) {
        val f = t.transferDataFlavors.firstOrNull { it.isMimeTypeEqual("image/$kind") && java.io.InputStream::class.java.isAssignableFrom(it.representationClass) } ?: continue
        val b = runCatching { (t.getTransferData(f) as java.io.InputStream).use { it.readUpTo(MAX_FILE) } }.getOrNull()
        if (b != null && b.isNotEmpty()) return (if (kind == "jpeg") "jpg" else kind) to b
    }
    return null
}

private fun awtImage(t: Transferable): java.awt.Image? =
    if (!t.isDataFlavorSupported(DataFlavor.imageFlavor)) null else runCatching { t.getTransferData(DataFlavor.imageFlavor) as? java.awt.Image }.getOrNull()

private fun text(t: Transferable, mime: String): String {
    val f = t.transferDataFlavors.firstOrNull { it.isMimeTypeEqual(mime) && it.representationClass == String::class.java } ?: return ""
    return runCatching { t.getTransferData(f) as String }.getOrDefault("")
}

/** A browser may hand over a picture inside its address: "data:image/png;base64,...". */
private fun dataPicture(t: Transferable): PickedFile? {
    val all = text(t, "text/uri-list") + "\n" + text(t, "text/html")
    val at = all.indexOf("data:image/")
    if (at < 0 || all.length - at > MAX_FILE / 3 * 4) return null
    val m = Regex("data:image/(png|jpeg|webp|gif|bmp);base64,([A-Za-z0-9+/=]+)").matchAt(all, at) ?: return null
    val b = runCatching { java.util.Base64.getDecoder().decode(m.groupValues[2]) }.getOrNull() ?: return null
    return PickedFile("picture." + m.groupValues[1].replace("jpeg", "jpg"), b)
}

private fun png(img: java.awt.Image): ByteArray? = runCatching {
    javax.swing.ImageIcon(img) // Waits until the whole picture is there.
    val w = img.getWidth(null); val h = img.getHeight(null)
    if (w <= 0 || h <= 0 || w.toLong() * h > MAX_PIXELS / 2) return null
    val out = img as? BufferedImage ?: BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB).also { b -> b.createGraphics().run { drawImage(img, 0, 0, null); dispose() } }
    ByteArrayOutputStream().also { check(ImageIO.write(out, "png", it)) }.toByteArray()
}.getOrNull()

private fun systemClipboard(): Clipboard? = runCatching { Toolkit.getDefaultToolkit().systemClipboard }.getOrNull()

/** The copied picture or picture file as PNG bytes, or null when there is none. */
fun clipboardPicture(): ByteArray? = clipboardPicture(systemClipboard())

internal fun clipboardPicture(clipboard: Clipboard?): ByteArray? = runCatching {
    val t = clipboard!!.getContents(null)
    // A copied file first: a Mac also offers its icon as a picture.
    val files = fileList(t)
    if (files.isNotEmpty()) return files.firstNotNullOfOrNull { f -> readUpTo(f, MAX_FILE)?.let(::asPng) }
    imageStream(t)?.let { asPng(it.second) } ?: awtImage(t)?.let(::png) ?: dataPicture(t)?.let { asPng(it.bytes) }
}.getOrNull()

private fun asPng(bytes: ByteArray): ByteArray? = runCatching {
    org.jetbrains.skia.Data.makeFromBytes(bytes).use { d ->
        org.jetbrains.skia.Codec.makeFromData(d).use { c ->
            if (c.encodedImageFormat == org.jetbrains.skia.EncodedImageFormat.PNG && c.width.toLong() * c.height <= MAX_PIXELS) return bytes
        }
    }
    // Anything else is turned upright and written anew.
    pngOf(bytes)
}.getOrNull()

fun clipboardText(): String? = clipboardText(systemClipboard())
internal fun clipboardText(clipboard: Clipboard?): String? = runCatching { clipboard!!.getData(DataFlavor.stringFlavor) as String }.getOrNull()

/** False when the clipboard is in use by another program. */
fun copyText(text: String): Boolean = copyText(text, systemClipboard())
internal fun copyText(text: String, clipboard: Clipboard?): Boolean = runCatching { clipboard!!.setContents(StringSelection(text), null) }.isSuccess
