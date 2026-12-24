package io.github.vedarathna.sociallink.device

import android.util.Base64
import io.github.vedarathna.sociallink.data.Vault
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The sign-in key of the old account was encrypted with a key that never leaves the Android Keystore. */
object KeystoreVault : Vault {
    private const val ALIAS = "sociallink-session"
    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    override fun open(s: String): String? = runCatching {
        val (iv, body) = s.split('.').map { Base64.decode(it, Base64.NO_WRAP) }
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, store().getKey(ALIAS, null) as SecretKey, GCMParameterSpec(128, iv)) }
        String(c.doFinal(body))
    }.getOrNull()
    override fun forget() { runCatching { store().deleteEntry(ALIAS) } }
}
