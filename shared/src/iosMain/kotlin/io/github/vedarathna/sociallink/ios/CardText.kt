@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.vedarathna.sociallink.ios

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGImageRef
import platform.CoreGraphics.CGImageRelease
import platform.Vision.VNImageRequestHandler
import platform.Vision.VNRecognizeTextRequest
import platform.Vision.VNRecognizedText
import platform.Vision.VNRecognizedTextObservation
import platform.Vision.VNRequestTextRecognitionLevel
import platform.Vision.VNRequestTextRecognitionLevelAccurate
import platform.Vision.VNRequestTextRecognitionLevelFast

/** Reads the text of a picture on the phone itself. Lines come from top to bottom. Null when the picture cannot be read. */
suspend fun cardLines(picture: ByteArray): List<String>? = withContext(Dispatchers.IO) {
    val image = upright(picture, 2000, square = false) ?: return@withContext null
    try {
        // The accurate way can find nothing on a machine that cannot run its model, so the simpler way gets a try too.
        val accurate = textLines(image, VNRequestTextRecognitionLevelAccurate)
        if (accurate.isNullOrEmpty()) textLines(image, VNRequestTextRecognitionLevelFast) ?: accurate else accurate
    } finally {
        CGImageRelease(image)
    }
}

/** Null when Vision itself fails, empty when it finds no text. */
internal fun textLines(image: CGImageRef, level: VNRequestTextRecognitionLevel): List<String>? = autoreleasepool {
    val request = VNRecognizeTextRequest()
    request.recognitionLevel = level
    // Correction towards dictionary words spoils names and addresses.
    request.usesLanguageCorrection = false
    val handler = VNImageRequestHandler(cGImage = image, options = emptyMap<Any?, Any>())
    if (!handler.performRequests(listOf(request), error = null)) null
    else request.results?.filterIsInstance<VNRecognizedTextObservation>()
        // Vision counts from the bottom left, so the top line has the largest y.
        ?.sortedByDescending { it.boundingBox.useContents { origin.y + size.height } }
        ?.mapNotNull { (it.topCandidates(1u).firstOrNull() as? VNRecognizedText)?.string }
}
