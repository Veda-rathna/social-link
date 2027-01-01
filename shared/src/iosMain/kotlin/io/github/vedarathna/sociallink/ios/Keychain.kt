@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.vedarathna.sociallink.ios

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFDictionarySetValue
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanFalse
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecItemUpdate
import platform.Security.errSecDuplicateItem
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecAttrSynchronizable
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

/** [status] is the OSStatus of the Keychain call. */
class KeychainError(val status: Int) : Exception("The phone's Keychain did not work ($status).")

/** Small secrets that stay on this phone: not in iCloud Keychain and not moved to another phone. */
object Keychain {
    private val SERVICE by lazy { if (Edition.tie == null) "io.github.vedarathna.sociallink" else "io.github.vedarathna.sociallink.test" }

    fun get(key: String): String? = query(key) { q ->
        CFDictionarySetValue(q, kSecReturnData, kCFBooleanTrue)
        CFDictionarySetValue(q, kSecMatchLimit, kSecMatchLimitOne)
        memScoped {
            val found = alloc<CFTypeRefVar>()
            when (val status = SecItemCopyMatching(q, found.ptr)) {
                errSecSuccess -> (CFBridgingRelease(found.value) as NSData).toByteArray().decodeToString()
                errSecItemNotFound -> null
                else -> throw KeychainError(status)
            }
        }
    }

    fun set(key: String, value: String) {
        val data = value.encodeToByteArray().toNSData()
        query(key) { q ->
            q.put(kSecValueData, data)
            CFDictionarySetValue(q, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
            var status = SecItemAdd(q, null)
            if (status == errSecDuplicateItem) status = query(key) { match ->
                dictionary { change -> change.put(kSecValueData, data); SecItemUpdate(match, change) }
            }
            if (status != errSecSuccess) throw KeychainError(status)
        }
    }

    fun delete(key: String) = query(key) { remove(it) }
    /** Removes all of them. */
    fun clear() = query(null) { remove(it) }

    /**
     * The Keychain outlives an uninstall. Call once at every start, before any sign-in: on the first start of a new
     * installation it removes the keys an earlier one left. A file marks the installation, because whether it exists
     * can be seen even while the phone is still locked.
     */
    fun clearAfterReinstall() {
        val marker = "${appDataDirectory()}/installed"
        if (fileExists(marker)) return
        clear()
        writeFile(marker, ByteArray(0))
    }

    private fun remove(q: CFDictionaryRef) {
        val status = SecItemDelete(q)
        if (status != errSecSuccess && status != errSecItemNotFound) throw KeychainError(status)
    }

    private fun <T> dictionary(use: (CFMutableDictionaryRef) -> T): T {
        val d = CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)!!
        return try { use(d) } finally { CFRelease(d) }
    }

    /** The dictionary keeps its own reference, so ours is released at once. */
    private fun CFMutableDictionaryRef.put(key: CFStringRef?, value: Any) {
        val ref = CFBridgingRetain(value)
        CFDictionarySetValue(this, key, ref)
        CFRelease(ref)
    }

    /** Names our items; a null [key] means all of them. */
    private fun <T> query(key: String?, use: (CFMutableDictionaryRef) -> T): T = dictionary { q ->
        CFDictionarySetValue(q, kSecClass, kSecClassGenericPassword)
        CFDictionarySetValue(q, kSecAttrSynchronizable, kCFBooleanFalse)
        q.put(kSecAttrService, SERVICE)
        if (key != null) q.put(kSecAttrAccount, key)
        use(q)
    }
}
