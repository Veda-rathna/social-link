@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.vedarathna.sociallink.platform

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.refTo
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.CoreCrypto.CCCrypt
import platform.CoreCrypto.CCHmac
import platform.CoreCrypto.CCKeyDerivationPBKDF
import platform.CoreCrypto.kCCAlgorithmAES
import platform.CoreCrypto.kCCBlockSizeAES128
import platform.CoreCrypto.kCCDecrypt
import platform.CoreCrypto.kCCEncrypt
import platform.CoreCrypto.kCCHmacAlgSHA256
import platform.CoreCrypto.kCCOptionPKCS7Padding
import platform.CoreCrypto.kCCPBKDF2
import platform.CoreCrypto.kCCPRFHmacAlgSHA256
import platform.CoreCrypto.kCCSuccess
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecSuccess
import platform.Security.kSecRandomDefault
import platform.posix.size_tVar

actual object Crypto {
    actual fun random(size: Int): ByteArray = ByteArray(size).also { check(SecRandomCopyBytes(kSecRandomDefault, size.convert(), it.refTo(0)) == errSecSuccess) { "No random bytes" } }

    actual fun hmac(key: ByteArray, data: ByteArray): ByteArray = ByteArray(32).also { out ->
        // An empty array has no first byte to point at.
        val from = if (data.isEmpty()) ByteArray(1) else data
        CCHmac(kCCHmacAlgSHA256, key.refTo(0), key.size.convert(), from.refTo(0), data.size.convert(), out.refTo(0))
    }

    actual fun stretch(password: String, salt: ByteArray, rounds: Int): ByteArray = ByteArray(32).also { out ->
        out.usePinned { o -> salt.usePinned { s ->
            check(CCKeyDerivationPBKDF(kCCPBKDF2, password, password.encodeToByteArray().size.convert(), s.addressOf(0).reinterpret(), salt.size.convert(),
                kCCPRFHmacAlgSHA256, rounds.convert(), o.addressOf(0).reinterpret(), 32.convert()) == kCCSuccess) { "No key" }
        } }
    }

    actual fun aes(lock: Boolean, key: ByteArray, iv: ByteArray, data: ByteArray): ByteArray? = memScoped {
        if (data.isEmpty() && !lock) return null
        val out = ByteArray(data.size + kCCBlockSizeAES128.toInt())
        val size = alloc<size_tVar>()
        val from = if (data.isEmpty()) ByteArray(1) else data
        val done = CCCrypt(if (lock) kCCEncrypt else kCCDecrypt, kCCAlgorithmAES, kCCOptionPKCS7Padding, key.refTo(0), key.size.convert(), iv.refTo(0), from.refTo(0), data.size.convert(), out.refTo(0), out.size.convert(), size.ptr)
        if (done == kCCSuccess) out.copyOf(size.value.toInt()) else null
    }
}
