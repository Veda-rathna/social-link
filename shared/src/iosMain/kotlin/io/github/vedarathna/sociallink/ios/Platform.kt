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
import kotlin.io.encoding.Base64

internal fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }

internal fun NSData.toByteArray(): ByteArray {
    val out = ByteArray(length.toInt())
    if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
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

/** URL-safe without padding, as OAuth wants it. */
fun base64Url(data: ByteArray): String = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(data)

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
    return NSUUID().UUIDString.lowercase().also { writeFile(path, it.encodeToByteArray()) }
}
