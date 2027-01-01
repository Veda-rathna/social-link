package io.github.vedarathna.sociallink.platform

import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

actual object Crypto {
    actual fun random(size: Int) = ByteArray(size).also { SecureRandom().nextBytes(it) }
    actual fun hmac(key: ByteArray, data: ByteArray): ByteArray = Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(key, "HmacSHA256")); doFinal(data) }
    actual fun stretch(password: String, salt: ByteArray, rounds: Int): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(password.toCharArray(), salt, rounds, 256)).encoded
    actual fun aes(lock: Boolean, key: ByteArray, iv: ByteArray, data: ByteArray): ByteArray? = try {
        Cipher.getInstance("AES/CBC/PKCS5Padding").run { init(if (lock) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv)); doFinal(data) }
    } catch (_: GeneralSecurityException) { null }
}
