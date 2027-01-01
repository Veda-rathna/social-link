package io.github.vedarathna.sociallink.platform

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import java.io.ByteArrayOutputStream

actual fun pictureFile(image: ImageBitmap, jpeg: Boolean): ByteArray = ByteArrayOutputStream().also {
    check(image.asAndroidBitmap().compress(if (jpeg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG, 92, it)) { "Could not make the picture" }
}.toByteArray()
