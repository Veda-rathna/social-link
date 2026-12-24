package io.github.vedarathna.sociallink.platform

import androidx.compose.ui.graphics.ImageBitmap

/** A picture in memory that can be made smaller and saved again. */
expect class Picture {
    val width: Int
    val height: Int
    fun part(x: Int, y: Int, width: Int, height: Int): Picture
    fun scaled(width: Int, height: Int): Picture
    /** As a WebP file. [quality] goes from 0 to 100. */
    fun webp(quality: Int): ByteArray
    fun image(): ImageBitmap
}

/**
 * Reads an image file and turns it the right way up. To save memory it may be made smaller, but the long side stays at least [size],
 * or the short side with [short]. Null when it is not a picture.
 */
expect fun readPicture(file: ByteArray, size: Int, short: Boolean = false): Picture?
