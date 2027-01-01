package io.github.vedarathna.sociallink.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

actual fun pictureFile(image: ImageBitmap, jpeg: Boolean): ByteArray =
    checkNotNull(Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(if (jpeg) EncodedImageFormat.JPEG else EncodedImageFormat.PNG, 92)) { "Could not make the picture" }.bytes
