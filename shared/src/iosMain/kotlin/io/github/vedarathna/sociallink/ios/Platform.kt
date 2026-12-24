@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.vedarathna.sociallink.ios

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSDataWritingAtomic
import platform.Foundation.NSDataWritingFileProtectionCompleteUntilFirstUserAuthentication
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecSuccess
import platform.Security.kSecRandomDefault
import platform.posix.memcpy
import platform.zlib.ZLIB_VERSION
import platform.zlib.Z_BUF_ERROR
import platform.zlib.Z_DEFAULT_COMPRESSION
import platform.zlib.Z_DEFAULT_STRATEGY
import platform.zlib.Z_DEFLATED
import platform.zlib.Z_FINISH
import platform.zlib.Z_NO_FLUSH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.deflate
import platform.zlib.deflateEnd
import platform.zlib.deflateInit2_
import platform.zlib.inflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit2_
import platform.zlib.inflateReset
import platform.zlib.z_stream
import kotlin.io.encoding.Base64

internal fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }

internal fun NSData.toByteArray(): ByteArray {
    val out = ByteArray(length.toInt())
    if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

/** The gzip wrapper (not bare zlib), so Android's GZIPInputStream reads it. */
private const val GZIP = 15 + 16
private const val CHUNK = 64 * 1024

fun gzip(data: ByteArray): ByteArray = memScoped {
    val z = alloc<z_stream>()
    check(deflateInit2_(z.ptr, Z_DEFAULT_COMPRESSION, Z_DEFLATED, GZIP, 8, Z_DEFAULT_STRATEGY, ZLIB_VERSION, sizeOf<z_stream>().toInt()) == Z_OK) { "Could not compress" }
    try {
        pump(z, data, Int.MAX_VALUE) { deflate(z.ptr, Z_FINISH) }
    } finally {
        deflateEnd(z.ptr)
    }
}

/** [limit] stops a damaged or hostile file from filling the phone's memory. Joined gzip parts are all read, as Java does. */
fun gunzip(data: ByteArray, limit: Int = 200 * 1024 * 1024): ByteArray = memScoped {
    val z = alloc<z_stream>()
    check(inflateInit2_(z.ptr, GZIP, ZLIB_VERSION, sizeOf<z_stream>().toInt()) == Z_OK) { "Could not decompress" }
    try {
        pump(z, data, limit) {
            var r = inflate(z.ptr, Z_NO_FLUSH)
            if (r == Z_STREAM_END && z.avail_in > 0u) { inflateReset(z.ptr); r = Z_OK }
            r
        }
    } finally {
        inflateEnd(z.ptr)
    }
}

/** Feeds [data] through [step] until the stream ends, collecting the output in pieces. */
private fun pump(z: z_stream, data: ByteArray, limit: Int, step: () -> Int): ByteArray {
    val parts = ArrayList<ByteArray>()
    var total = 0
    val buffer = ByteArray(CHUNK)
    // An extra byte keeps addressOf(0) valid for empty input.
    val input = data.copyOf(data.size + 1)
    input.usePinned { source ->
        buffer.usePinned { target ->
            z.next_in = source.addressOf(0).reinterpret()
            z.avail_in = data.size.convert()
            do {
                z.next_out = target.addressOf(0).reinterpret()
                z.avail_out = CHUNK.convert()
                val r = step()
                // Z_BUF_ERROR here means the input stopped before the end of the stream.
                require(r == Z_OK || r == Z_STREAM_END) { if (r == Z_BUF_ERROR) "The data is cut off" else "The data is damaged ($r)" }
                val made = CHUNK - z.avail_out.toInt()
                require(made <= limit - total) { "The data is too large" }
                if (made > 0) parts += buffer.copyOf(made)
                total += made
            } while (r != Z_STREAM_END)
        }
    }
    val out = ByteArray(total)
    var at = 0
    for (p in parts) { p.copyInto(out, at); at += p.size }
    return out
}

fun sha256(data: ByteArray): ByteArray {
    val out = UByteArray(CC_SHA256_DIGEST_LENGTH)
    val input = data.copyOf(data.size + 1)
    input.usePinned { i -> out.usePinned { o -> CC_SHA256(i.addressOf(0), data.size.convert(), o.addressOf(0)) } }
    return out.toByteArray()
}

fun randomBytes(count: Int): ByteArray {
    require(count > 0)
    val out = ByteArray(count)
    val status = out.usePinned { SecRandomCopyBytes(kSecRandomDefault, count.convert(), it.addressOf(0)) }
    check(status == errSecSuccess) { "No random numbers ($status)" }
    return out
}

fun base64(data: ByteArray): String = Base64.encode(data)
fun fromBase64(text: String): ByteArray = Base64.decode(text)
/** URL-safe without padding, as OAuth wants it. */
fun base64Url(data: ByteArray): String = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(data)

fun uuid(): String = NSUUID().UUIDString.lowercase()

/** The app's own folder. It stays out of iCloud and computer backups, like Android's allowBackup=false. */
fun appDataDirectory(): String {
    val support = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String
    val path = "$support/SocialLink"
    memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        check(NSFileManager.defaultManager.createDirectoryAtPath(path, true, null, error.ptr)) { "No app folder: ${error.value?.localizedDescription}" }
        check(NSURL.fileURLWithPath(path, isDirectory = true).setResourceValue(true, NSURLIsExcludedFromBackupKey, error.ptr)) {
            "The app folder cannot be kept out of backups: ${error.value?.localizedDescription}"
        }
    }
    return path
}

fun fileExists(path: String): Boolean = NSFileManager.defaultManager.fileExistsAtPath(path)

/** Null when there is no file. A file that is there but cannot be read throws, so it is never mistaken for empty. */
fun readFile(path: String): ByteArray? {
    if (!fileExists(path)) return null
    return memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        val data = NSData.dataWithContentsOfFile(path, 0u, error.ptr)
        checkNotNull(data) { "Could not read a file: ${error.value?.localizedDescription}" }.toByteArray()
    }
}

/** All or nothing, and readable in the background once the phone has been unlocked after a restart. */
fun writeFile(path: String, data: ByteArray) {
    memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        val options = NSDataWritingAtomic or NSDataWritingFileProtectionCompleteUntilFirstUserAuthentication
        check(data.toNSData().writeToFile(path, options, error.ptr)) { "Could not save a file: ${error.value?.localizedDescription}" }
    }
}

/** A random name for this phone, for the copies in Drive. */
fun deviceId(): String {
    val path = "${appDataDirectory()}/device"
    readFile(path)?.decodeToString()?.ifBlank { null }?.let { return it }
    return uuid().also { writeFile(path, it.encodeToByteArray()) }
}
