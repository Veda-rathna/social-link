package io.github.vedarathna.sociallink.data

import io.github.vedarathna.sociallink.platform.Crypto
import io.github.vedarathna.sociallink.platform.sameBytes
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString

/*
 * A backup file with a password. The password is stretched into a key, one part of which hides the text (AES-256) and the other notices any change (HMAC-SHA256).
 * Everything that is needed to open it, except for the password, is in the file, so a later version can use more rounds.
 */
private const val ROUNDS = 600_000
/** A file cannot make the app work for minutes. */
private const val MOST_ROUNDS = 5_000_000
const val SHORTEST_PASSWORD = 8

private class Keys(password: String, salt: ByteArray, rounds: Int) {
    private val whole = Crypto.stretch(password, salt, rounds)
    val hide = Crypto.hmac(whole, "hide".encodeToByteArray())
    val seal = Crypto.hmac(whole, "seal".encodeToByteArray())
}
private fun sealed(rounds: Int, salt: String, iv: String, data: String) = "1|$rounds|$salt|$iv|$data".encodeToByteArray()
private fun ByteArray.text() = toByteString().base64()

fun lockBackup(text: String, password: String, rounds: Int = ROUNDS): String {
    val salt = Crypto.random(16); val iv = Crypto.random(16)
    val keys = Keys(password, salt, rounds)
    val data = Crypto.aes(true, keys.hide, iv, text.encodeToByteArray())!!.text()
    return JsonObject(emptyMap()).edit("app" to "social-link", "locked" to 1, "rounds" to rounds, "salt" to salt.text(), "iv" to iv.text(), "data" to data,
        "seal" to Crypto.hmac(keys.seal, sealed(rounds, salt.text(), iv.text(), data)).text()).toString()
}

fun isLocked(file: JsonObject) = file["locked"] != null

/** The text of a locked backup, or null when the password is wrong or the file was changed. */
fun openBackup(file: JsonObject, password: String): String? {
    val rounds = (file["rounds"] as? JsonPrimitive)?.intOrNull?.takeIf { it in 1..MOST_ROUNDS } ?: return null
    fun part(name: String) = file.str(name).decodeBase64()?.toByteArray()?.takeIf { it.isNotEmpty() }
    val salt = part("salt") ?: return null
    val iv = part("iv")?.takeIf { it.size == 16 } ?: return null
    val seal = part("seal") ?: return null
    val data = part("data") ?: return null
    if (password.isEmpty()) return null
    val keys = Keys(password, salt, rounds)
    if (!sameBytes(seal, Crypto.hmac(keys.seal, sealed(rounds, file.str("salt"), file.str("iv"), file.str("data"))))) return null
    return Crypto.aes(false, keys.hide, iv, data)?.decodeToString()
}
