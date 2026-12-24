@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.vedarathna.sociallink.ios

import kotlin.coroutines.resume
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.suspendCancellableCoroutine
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

/** Picking and taking pictures. */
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
}

/** Longer side of what is handed on, more than enough for a photo or a visiting card. */
private const val SIDE = 2000

/**
 * A picture of any kind the phone knows, HEIC too, as an upright JPEG of a size that is safe to open: the shared code cannot read HEIC,
 * and a photo of 48 megapixels would take 200 MB. Null when it is not a picture.
 */
fun readable(file: ByteArray): ByteArray? {
    val image = upright(file, SIDE, square = false) ?: return null
    return try { autoreleasepool { UIImageJPEGRepresentation(UIImage(cGImage = image), 0.92)?.toByteArray() } } finally { CGImageRelease(image) }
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
