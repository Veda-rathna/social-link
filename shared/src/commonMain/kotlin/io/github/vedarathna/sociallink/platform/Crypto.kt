package io.github.vedarathna.sociallink.platform

/** The few well-known building blocks behind the PIN and locked backup files, done by the system of each device. */
expect object Crypto {
    /** Random bytes nobody can guess. */
    fun random(size: Int): ByteArray
    /** HMAC-SHA256. */
    fun hmac(key: ByteArray, data: ByteArray): ByteArray
    /** PBKDF2 with HMAC-SHA256, 32 bytes. The [rounds] make guessing slow. */
    fun stretch(password: String, salt: ByteArray, rounds: Int): ByteArray
    /** AES-256-CBC. Null when [data] cannot be opened. */
    fun aes(lock: Boolean, key: ByteArray, iv: ByteArray, data: ByteArray): ByteArray?
}

/** Takes the same time wherever the first difference is. */
fun sameBytes(a: ByteArray, b: ByteArray): Boolean = a.size == b.size && a.indices.fold(0) { d, i -> d or (a[i].toInt() xor b[i].toInt()) } == 0
