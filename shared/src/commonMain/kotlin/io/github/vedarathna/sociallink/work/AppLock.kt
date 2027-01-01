package io.github.vedarathna.sociallink.work

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.vedarathna.sociallink.data.PhoneSettings
import io.github.vedarathna.sociallink.data.Prefs
import io.github.vedarathna.sociallink.platform.Crypto
import io.github.vedarathna.sociallink.platform.sameBytes
import io.github.vedarathna.sociallink.time.nowMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString

/** Coming back within this time needs no PIN, so a look at another app or taking a picture does not lock. */
private const val GRACE = 60_000L
private const val ROUNDS = 200_000
/** After this many wrong PINs there is a wait, which doubles each time. */
private const val FREE_TRIES = 5
val PIN_LENGTH = 4..12

/** What is kept of a PIN: enough to check it, not to read it. */
internal fun pinRecord(pin: String, salt: ByteArray = Crypto.random(16)) = salt.toByteString().base64() + ":" + Crypto.stretch(pin, salt, ROUNDS).toByteString().base64()
internal fun pinFits(record: String, pin: String): Boolean {
    val (salt, key) = record.split(':').map { it.decodeBase64()?.toByteArray() ?: return false }.takeIf { it.size == 2 } ?: return false
    return pin.isNotEmpty() && sameBytes(key, Crypto.stretch(pin, salt, ROUNDS))
}

/** Keeps the app closed until the PIN is typed. The PIN belongs to this device and is not copied anywhere. It hides the app; it does not encrypt the data. */
class AppLock(private val prefs: Prefs, private val now: () -> Long = { nowMillis() }) {
    private var open by mutableStateOf(false)
    private var left: Long? = null

    /** The app went out of sight. */
    fun leave() { left = now() }
    /** It is back. A clock that was turned back locks too. */
    fun back() { left?.let { if (now() - it !in 0..GRACE) open = false }; left = null }
    fun isShut(phone: PhoneSettings) = phone.lock.isNotEmpty() && !open

    /** Whether to show the PIN screen now. */
    @Composable
    fun watch(phone: PhoneSettings): Boolean {
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) { leave() }
        LifecycleEventEffect(Lifecycle.Event.ON_START) { back() }
        return isShut(phone)
    }

    /** The device itself knew the person. */
    suspend fun opened() { open = true; prefs.update { it.copy(lockFails = 0, lockUntil = 0) } }

    suspend fun tryPin(pin: String): Boolean {
        val phone = prefs.flow.first()
        if (phone.lockUntil > now()) return false
        if (withContext(Dispatchers.Default) { pinFits(phone.lock, pin) }) { opened(); return true }
        prefs.update { val fails = it.lockFails + 1
            it.copy(lockFails = fails, lockUntil = if (fails < FREE_TRIES) 0 else now() + (30_000L shl (fails - FREE_TRIES).coerceAtMost(7))) }
        return false
    }

    suspend fun setPin(pin: String) {
        val record = withContext(Dispatchers.Default) { pinRecord(pin) }
        open = true
        prefs.update { it.copy(lock = record, lockFails = 0, lockUntil = 0) }
    }
    suspend fun remove() = prefs.update { it.copy(lock = "", lockDevice = false, lockFails = 0, lockUntil = 0) }
}
