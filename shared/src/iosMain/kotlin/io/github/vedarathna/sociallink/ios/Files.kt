@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.vedarathna.sociallink.ios

import io.github.vedarathna.sociallink.platform.PickedFile
import kotlin.coroutines.resume
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGRectMake
import platform.Foundation.*
import platform.UIKit.*
import platform.UniformTypeIdentifiers.UTType
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.NSObject
import platform.darwin.dispatch_after
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time

/** Sharing, saving and opening files through the system's own screens. One at a time. */
object Files {
    const val MAX_BYTES = 60_000_000L
    private val lock = Mutex()
    // UIKit holds delegates weakly.
    private var held: NSObject? = null

    /** True when the text was passed on, false when the sheet was closed or could not be shown. */
    suspend fun shareText(text: String): Boolean = lock.withLock { withContext(Dispatchers.Main) { share(text) } }

    suspend fun shareFile(name: String, bytes: ByteArray): Boolean = lock.withLock {
        val file = temporary(name, bytes) ?: return@withLock false
        try { withContext(Dispatchers.Main) { share(file) } } finally { delete(file.URLByDeletingLastPathComponent) }
    }

    /** Lets the user choose where to keep a copy. True = saved, false = failed, null = cancelled. */
    suspend fun save(name: String, bytes: ByteArray): Boolean? = lock.withLock {
        val file = temporary(name, bytes) ?: return@withLock false
        try {
            withContext(Dispatchers.Main) {
                val top = topController() ?: return@withContext false
                pick(top, UIDocumentPickerViewController(forExportingURLs = listOf(file), asCopy = true))?.let { true }
            }
        } finally { delete(file.URLByDeletingLastPathComponent) }
    }

    /**
     * Lets the user choose a file of one of [types] (uniform type identifiers, for example "public.json" or
     * "public.vcard"). Null when nothing was chosen. It has no content when it is too large or cannot be read.
     */
    suspend fun open(types: List<String>, maxBytes: Long = MAX_BYTES): PickedFile? = lock.withLock {
        val url = withContext(Dispatchers.Main) {
            val top = topController() ?: return@withContext null
            val kinds = types.mapNotNull { UTType.typeWithIdentifier(it) }.ifEmpty { return@withContext null }
            pick(top, UIDocumentPickerViewController(forOpeningContentTypes = kinds, asCopy = true))
        } ?: return@withLock null
        withContext(Dispatchers.IO) {
            val scoped = url.startAccessingSecurityScopedResource()
            try {
                val bytes = url.path?.let { readFile(it, maxBytes) }
                PickedFile(url.lastPathComponent.orEmpty()) { bytes }
            } finally {
                if (scoped) url.stopAccessingSecurityScopedResource()
                // Our own copy of the file, not the user's.
                delete(url)
            }
        }
    }

    private suspend fun share(item: Any): Boolean {
        val top = topController() ?: return false
        val sheet = UIActivityViewController(activityItems = listOf(item), applicationActivities = null)
        // An iPad shows it as a bubble and needs a place to point at.
        sheet.popoverPresentationController?.let { p ->
            p.sourceView = top.view
            p.sourceRect = top.view.bounds.useContents { CGRectMake(size.width / 2, size.height / 2, 0.0, 0.0) }
            p.permittedArrowDirections = 0uL
        }
        return suspendCancellableCoroutine { c ->
            fun finish(ok: Boolean) { if (c.isActive) c.resume(ok) }
            sheet.completionWithItemsHandler = { type, completed, _, _ ->
                if (completed || type == null) finish(completed)
                // One way of sharing was given up. The sheet may stay open for another.
                else dispatch_after(dispatch_time(DISPATCH_TIME_NOW, 1_000_000_000), dispatch_get_main_queue()) {
                    if (sheet.presentingViewController == null) finish(false)
                }
            }
            c.invokeOnCancellation { onMain { sheet.dismissViewControllerAnimated(true, null) } }
            top.presentViewController(sheet, true, null)
        }
    }

    private suspend fun pick(top: UIViewController, picker: UIDocumentPickerViewController): NSURL? = try {
        suspendCancellableCoroutine { c ->
            val delegate = PickerDelegate { if (c.isActive) c.resume(it) }
            held = delegate
            picker.delegate = delegate
            c.invokeOnCancellation { onMain { picker.dismissViewControllerAnimated(true, null) } }
            top.presentViewController(picker, true, null)
        }
    } finally { held = null }

    private suspend fun temporary(name: String, bytes: ByteArray): NSURL? = withContext(Dispatchers.IO) {
        val folder = NSURL.fileURLWithPath(NSTemporaryDirectory()).URLByAppendingPathComponent("out-" + NSUUID().UUIDString) ?: return@withContext null
        NSFileManager.defaultManager.createDirectoryAtURL(folder, true, null, null)
        val safe = name.replace('/', '-').trimStart('.').ifEmpty { "file" }
        folder.URLByAppendingPathComponent(safe)?.takeIf { bytes.toNSData().writeToURL(it, true) }.also { if (it == null) delete(folder) }
    }

    private fun delete(url: NSURL?) {
        if (url != null) NSFileManager.defaultManager.removeItemAtURL(url, null)
    }
}

private class PickerDelegate(private val done: (NSURL?) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) = done(didPickDocumentsAtURLs.firstOrNull() as? NSURL)
    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) = done(null)
}

/** The file's content, or null when it is not an ordinary file, is larger than [maxBytes], or cannot be read. */
internal fun readFile(path: String, maxBytes: Long): ByteArray? {
    val attributes = NSFileManager.defaultManager.attributesOfItemAtPath(path, null) ?: return null
    if (attributes[NSFileType] != NSFileTypeRegular) return null
    val size = (attributes[NSFileSize] as? Number)?.toLong() ?: return null
    if (size > maxBytes) return null
    return NSData.dataWithContentsOfFile(path)?.takeIf { it.length.toLong() <= maxBytes }?.toByteArray()
}
