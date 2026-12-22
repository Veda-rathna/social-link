package io.github.vedarathna.sociallink.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.telephony.TelephonyManager
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts the sign-in key with a key that never leaves the Android Keystore. */
interface Vault { fun lock(s: String): String; fun open(s: String): String? }

object KeystoreVault : Vault {
    private const val ALIAS = "sociallink-session"
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    override fun lock(s: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(c.iv, Base64.NO_WRAP) + "." + Base64.encodeToString(c.doFinal(s.toByteArray()), Base64.NO_WRAP)
    }
    override fun open(s: String): String? = runCatching {
        val (iv, body) = s.split('.').map { Base64.decode(it, Base64.NO_WRAP) }
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv)) }
        String(c.doFinal(body))
    }.getOrNull()
}

/** Settings that belong to this phone only. Settings shared with the website are in [Settings]. */
data class PhoneSettings(
    val userId: String = "",
    val userName: String = "",
    val email: String = "",
    /** False after the session ended. The data stays until the same person signs in or signs out. */
    val hasSession: Boolean = false,
    val welcomeDone: Boolean = false,
    /** Morning summary time in minutes after midnight. */
    val summaryMinute: Int = 8 * 60,
    val remindersOn: Boolean = true,
    /** Show names on the lock screen. */
    val namesOnLockScreen: Boolean = false,
    /** Digits only, for WhatsApp numbers saved without a country code. */
    val countryCode: String = "91",
    val lastSync: Long = 0,
    /** Person the user just called or messaged from the app, until "Did you talk?" is answered. */
    val askAbout: String = "",
    val askType: String = "call",
    val askAt: Long = 0,
    val recentSearches: List<String> = emptyList(),
    /** "system", "light" or "dark". */
    val theme: String = "system",
    /** Key of the colours, see Look in the theme. */
    val look: String = "forest",
    /** Show the phone's calendar in the app, except the calendars in [calendarHidden]. */
    val calendarShown: Boolean = false,
    val calendarHidden: Set<String> = emptySet(),
    /** The calendar of the phone that birthdays and events are added to, or empty. */
    val calendarTo: String = "",
    val calendarDates: Boolean = true,
    val calendarEvents: Boolean = true,
    /** Meetings of the phone's calendar the user does not want to log. */
    val calendarSkip: Set<String> = emptySet(),
    /** Keep people up to date from the phone's contacts. */
    val contactSync: Boolean = false,
    /** When the contacts were last compared, and how many people changed the last time something did. */
    val contactsAt: Long = 0,
    val contactsChanged: Int = 0,
    val contactsChangedAt: Long = 0,
) { val signedIn get() = userId.isNotEmpty() }

private val Context.store by preferencesDataStore("phone")

class Prefs(private val ds: DataStore<Preferences>, private val vault: Vault, private val defaultCountry: String) {
    constructor(context: Context, vault: Vault = KeystoreVault) : this(context.applicationContext.store, vault, guessCountryCode(context))

    private object K {
        val user = stringPreferencesKey("user"); val name = stringPreferencesKey("name"); val email = stringPreferencesKey("email")
        val token = stringPreferencesKey("token"); val welcome = booleanPreferencesKey("welcome"); val minute = intPreferencesKey("minute")
        val on = booleanPreferencesKey("on"); val names = booleanPreferencesKey("names"); val cc = stringPreferencesKey("cc")
        val sync = longPreferencesKey("sync"); val ask = stringPreferencesKey("ask"); val askType = stringPreferencesKey("askType"); val askAt = longPreferencesKey("askAt")
        val recent = stringPreferencesKey("recent"); val shares = stringPreferencesKey("shares"); val theme = stringPreferencesKey("theme"); val look = stringPreferencesKey("look")
        val calShown = booleanPreferencesKey("calShown"); val calHidden = stringSetPreferencesKey("calHidden"); val calTo = stringPreferencesKey("calTo")
        val calDates = booleanPreferencesKey("calDates"); val calEvents = booleanPreferencesKey("calEvents"); val calSkip = stringSetPreferencesKey("calSkip")
        val conSync = booleanPreferencesKey("conSync"); val conAt = longPreferencesKey("conAt"); val conChanged = intPreferencesKey("conChanged"); val conChangedAt = longPreferencesKey("conChangedAt")
    }

    val flow: Flow<PhoneSettings> = ds.data.map(::read)

    private fun read(p: Preferences) = PhoneSettings(
        userId = p[K.user] ?: "", userName = p[K.name] ?: "", email = p[K.email] ?: "", hasSession = p[K.token] != null,
        welcomeDone = p[K.welcome] ?: false, summaryMinute = p[K.minute] ?: 480, remindersOn = p[K.on] ?: true,
        namesOnLockScreen = p[K.names] ?: false, countryCode = p[K.cc] ?: defaultCountry, lastSync = p[K.sync] ?: 0,
        askAbout = p[K.ask] ?: "", askType = p[K.askType] ?: "call", askAt = p[K.askAt] ?: 0,
        recentSearches = p[K.recent]?.split('\n')?.filter { it.isNotBlank() } ?: emptyList(),
        theme = p[K.theme] ?: "system", look = p[K.look] ?: "forest",
        calendarShown = p[K.calShown] ?: false, calendarHidden = p[K.calHidden].orEmpty(), calendarTo = p[K.calTo] ?: "", calendarDates = p[K.calDates] ?: true, calendarEvents = p[K.calEvents] ?: true, calendarSkip = p[K.calSkip].orEmpty(),
        contactSync = p[K.conSync] ?: false, contactsAt = p[K.conAt] ?: 0, contactsChanged = p[K.conChanged] ?: 0, contactsChangedAt = p[K.conChangedAt] ?: 0,
    )

    /** Changes the user-facing settings. Account fields are set by [signIn] and [clear] only. */
    suspend fun update(change: (PhoneSettings) -> PhoneSettings) {
        ds.edit { p ->
            val n = change(read(p))
            p[K.welcome] = n.welcomeDone; p[K.minute] = n.summaryMinute; p[K.on] = n.remindersOn; p[K.names] = n.namesOnLockScreen
            p[K.cc] = n.countryCode; p[K.sync] = n.lastSync; p[K.ask] = n.askAbout; p[K.askType] = n.askType; p[K.askAt] = n.askAt; p[K.theme] = n.theme; p[K.look] = n.look
            p[K.calShown] = n.calendarShown; p[K.calHidden] = n.calendarHidden; p[K.calTo] = n.calendarTo; p[K.calDates] = n.calendarDates; p[K.calEvents] = n.calendarEvents; p[K.calSkip] = n.calendarSkip
            p[K.conSync] = n.contactSync; p[K.conAt] = n.contactsAt; p[K.conChanged] = n.contactsChanged; p[K.conChangedAt] = n.contactsChangedAt
            p[K.recent] = n.recentSearches.joinToString("\n") { it.replace('\n', ' ') }
        }
    }

    suspend fun signIn(s: SignIn) { ds.edit { p -> p[K.user] = s.user.id; p[K.name] = s.user.name; p[K.email] = s.user.email; p[K.token] = vault.lock(s.token) } }
    suspend fun setToken(token: String) { ds.edit { it[K.token] = vault.lock(token) } }
    suspend fun endSession() { ds.edit { it.remove(K.token) } }
    suspend fun token(): String? { var t: String? = null; ds.edit { t = it[K.token] }; return t?.let(vault::open) }
    suspend fun shares(): String? { var t: String? = null; ds.edit { t = it[K.shares] }; return t }
    suspend fun setShares(json: String) { ds.edit { it[K.shares] = json } }
    /** Text one part of the app keeps for itself on this phone. */
    fun note(name: String): Flow<String?> = ds.data.map { it[stringPreferencesKey("note_$name")] }
    suspend fun setNote(name: String, value: String?) { ds.edit { val k = stringPreferencesKey("note_$name"); if (value == null) it.remove(k) else it[k] = value } }
    suspend fun clear() { ds.edit { it.clear() } }
}

private fun guessCountryCode(context: Context): String {
    val iso = (context.getSystemService(TelephonyManager::class.java)?.simCountryIso?.ifEmpty { null } ?: java.util.Locale.getDefault().country).uppercase()
    return mapOf("IN" to "91", "US" to "1", "CA" to "1", "GB" to "44", "AE" to "971", "SG" to "65", "MY" to "60", "LK" to "94", "AU" to "61", "SA" to "966", "QA" to "974", "OM" to "968", "KW" to "965", "BH" to "973", "DE" to "49", "FR" to "33", "NZ" to "64", "BD" to "880", "NP" to "977", "PK" to "92", "ZA" to "27", "KE" to "254", "NG" to "234", "ID" to "62", "PH" to "63")[iso] ?: ""
}
