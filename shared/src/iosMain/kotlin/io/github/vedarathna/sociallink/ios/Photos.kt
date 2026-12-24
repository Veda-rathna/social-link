@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.vedarathna.sociallink.ios

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlin.coroutines.resume
import kotlin.io.encoding.Base64
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.requestAccessForMediaType
import platform.CoreFoundation.*
import platform.CoreGraphics.*
import platform.Foundation.CFBridgingRetain
import platform.ImageIO.*
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.*
import platform.darwin.NSObject

/** What came of asking for a photo from the camera. */
sealed interface CameraShot {
    /** [bytes] is empty when the photo could not be read. */
    class Taken(val bytes: ByteArray) : CameraShot
    data object Cancelled : CameraShot
    data object NoCamera : CameraShot
    /** Only Settings can change this. */
    data object Refused : CameraShot
}

/** Picking, taking and shrinking pictures. */
object DevicePhotos {
    /** One picture from the library, without any permission. Null when the user closes the picker, empty when it cannot be read. */
    suspend fun pick(): ByteArray? {
        val chosen = present<PHPickerResult?>(null) { finish ->
            val config = PHPickerConfiguration()
            config.filter = PHPickerFilter.imagesFilter
            config.selectionLimit = 1
            val picker = PHPickerViewController(configuration = config)
            val delegate = LibraryDelegate(finish)
            picker.delegate = delegate
            Shown(picker, delegate)
        } ?: return null
        // May have to come from iCloud first, so this is waited for after the picker has closed.
        return suspendCancellableCoroutine { c ->
            val progress = chosen.itemProvider.loadDataRepresentationForTypeIdentifier("public.image") { data, _ ->
                if (c.isActive) c.resume(data?.toByteArray() ?: ByteArray(0))
            }
            c.invokeOnCancellation { progress.cancel() }
        }
    }

    private class LibraryDelegate(val finish: (PHPickerResult?) -> Unit) : NSObject(), PHPickerViewControllerDelegateProtocol {
        override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) = finish(didFinishPicking.firstOrNull() as? PHPickerResult)
    }

    /** Needs NSCameraUsageDescription. */
    suspend fun take(): CameraShot {
        val camera = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
        if (!UIImagePickerController.isSourceTypeAvailable(camera)) return CameraShot.NoCamera
        val allowed = when (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)) {
            AVAuthorizationStatusAuthorized -> true
            AVAuthorizationStatusNotDetermined -> suspendCancellableCoroutine { c ->
                AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { ok -> if (c.isActive) c.resume(ok) }
            }
            else -> false
        }
        if (!allowed) return CameraShot.Refused
        return present<CameraShot>(CameraShot.Cancelled) { finish ->
            val picker = UIImagePickerController()
            picker.sourceType = camera
            val delegate = CameraDelegate(finish)
            picker.delegate = delegate
            Shown(picker, delegate)
        }
    }

    private class CameraDelegate(val finish: (CameraShot) -> Unit) : NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {
        override fun imagePickerController(picker: UIImagePickerController, didFinishPickingMediaWithInfo: Map<Any?, *>) {
            val image = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage
            // JPEG keeps which way up the photo is.
            finish(CameraShot.Taken(image?.let { UIImageJPEGRepresentation(it, 0.9)?.toByteArray() } ?: ByteArray(0)))
        }

        override fun imagePickerControllerDidCancel(picker: UIImagePickerController) = finish(CameraShot.Cancelled)
    }

    /** A square of 192 px. [many] makes it a little smaller, for bringing in a whole phone book. */
    suspend fun personPhoto(bytes: ByteArray, many: Boolean = false): String? =
        shrink(bytes, if (many) 160 else 192, square = true, maxChars = if (many) 7_000 else 10_000)

    /** At most 1080 px on the long side for a memory. */
    suspend fun memoryPhoto(bytes: ByteArray): String? = shrink(bytes, 1080, square = false, maxChars = 90_000)

    /** The picture as a "data:image/webp;base64," text of at most [maxChars], or null when it cannot be read. */
    suspend fun shrink(bytes: ByteArray, size: Int, square: Boolean, maxChars: Int): String? = withContext(Dispatchers.IO) {
        runCatching { webp(bytes, size, square, maxChars) }.getOrNull()
    }

    private fun webp(bytes: ByteArray, size: Int, square: Boolean, maxChars: Int): String? {
        var picture = skiaImage(upright(bytes, size, square) ?: return null)
        if (square) {
            // In a tall photo the face is above the middle.
            val s = minOf(picture.width, picture.height)
            picture = picture.draw((picture.width - s) / 2, (picture.height - s) / 3, s, s, s, s)
        }
        val k = size.toFloat() / maxOf(picture.width, picture.height)
        if (k < 1) picture = picture.scaled((picture.width * k).toInt().coerceAtLeast(1), (picture.height * k).toInt().coerceAtLeast(1))
        var quality = 85
        while (true) {
            val data = picture.encodeToData(EncodedImageFormat.WEBP, quality) ?: return null
            val text = "data:image/webp;base64," + Base64.Default.encode(data.bytes)
            if (text.length <= maxChars) return text
            if (quality > 45) quality -= 15
            else if (minOf(picture.width, picture.height) < 2) return null
            else picture = picture.scaled(picture.width * 3 / 4, picture.height * 3 / 4)
        }
    }

    private fun Image.scaled(w: Int, h: Int) = draw(0, 0, width, height, w, h)

    private fun Image.draw(x: Int, y: Int, w: Int, h: Int, toW: Int, toH: Int): Image {
        val surface = Surface.makeRasterN32Premul(toW, toH)
        surface.canvas.drawImageRect(
            this, Rect.makeXYWH(x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat()), Rect.makeWH(toW.toFloat(), toH.toFloat()), SamplingMode.LINEAR, null, true,
        )
        return surface.makeImageSnapshot()
    }

    private fun skiaImage(source: CGImageRef): Image {
        try {
            val w = CGImageGetWidth(source).toInt()
            val h = CGImageGetHeight(source).toInt()
            val pixels = ByteArray(w * h * 4)
            val space = CGColorSpaceCreateWithName(kCGColorSpaceSRGB)
            try {
                pixels.usePinned { pinned ->
                    val context = CGBitmapContextCreate(
                        pinned.addressOf(0), w.toULong(), h.toULong(), 8u, (w * 4).toULong(), space,
                        CGImageAlphaInfo.kCGImageAlphaPremultipliedLast.value or kCGBitmapByteOrder32Big,
                    ) ?: error("No bitmap")
                    CGContextDrawImage(context, CGRectMake(0.0, 0.0, w.toDouble(), h.toDouble()), source)
                    CGContextRelease(context)
                }
            } finally {
                CGColorSpaceRelease(space)
            }
            return Image.makeRaster(ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.PREMUL, ColorSpace.sRGB), pixels, w * 4)
        } finally {
            CGImageRelease(source)
        }
    }

    /** Turns a saved "data:image/..." text into a picture, or null. */
    suspend fun decode(data: String): ImageBitmap? = if (!data.startsWith("data:image/")) null else withContext(Dispatchers.Default) {
        runCatching { Image.makeFromEncoded(Base64.Mime.decode(data.substringAfter("base64,"))).toComposeImageBitmap() }.getOrNull()
    }
}

/**
 * The picture turned the right way up and read at reduced size to save memory, less than twice [size] px on the long side,
 * or with [square] on the short side. Reads HEIC too. The caller releases the image.
 */
internal fun upright(bytes: ByteArray, size: Int, square: Boolean): CGImageRef? = autoreleasepool {
    if (bytes.isEmpty()) return@autoreleasepool null
    @Suppress("UNCHECKED_CAST")
    val data = CFBridgingRetain(bytes.toNSData()) as CFDataRef?
    val source = CGImageSourceCreateWithData(data, null)
    CFRelease(data)
    if (source == null) return@autoreleasepool null
    try {
        val properties = CGImageSourceCopyPropertiesAtIndex(source, 0u, null) ?: return@autoreleasepool null
        val w = number(properties, kCGImagePropertyPixelWidth)
        val h = number(properties, kCGImagePropertyPixelHeight)
        CFRelease(properties)
        if (w <= 0 || h <= 0) return@autoreleasepool null
        // The same whole power of two as on Android.
        val step = maxOf(1, (if (square) minOf(w, h) else maxOf(w, h)) / size).takeHighestOneBit()
        val options = CFDictionaryCreateMutable(null, 3, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        CFDictionarySetValue(options, kCGImageSourceCreateThumbnailFromImageAlways, kCFBooleanTrue)
        CFDictionarySetValue(options, kCGImageSourceCreateThumbnailWithTransform, kCFBooleanTrue)
        memScoped {
            val max = alloc<IntVar>()
            max.value = maxOf(w, h) / step
            val n = CFNumberCreate(null, kCFNumberIntType, max.ptr)
            CFDictionarySetValue(options, kCGImageSourceThumbnailMaxPixelSize, n)
            CFRelease(n)
        }
        val image = CGImageSourceCreateThumbnailAtIndex(source, 0u, options)
        CFRelease(options)
        image
    } finally {
        CFRelease(source)
    }
}

private fun number(dictionary: CFDictionaryRef, key: CFStringRef?): Int = memScoped {
    val value = CFDictionaryGetValue(dictionary, key) ?: return@memScoped 0
    val out = alloc<IntVar>()
    @Suppress("UNCHECKED_CAST")
    if (CFNumberGetValue(value as CFNumberRef, kCFNumberIntType, out.ptr)) out.value else 0
}
