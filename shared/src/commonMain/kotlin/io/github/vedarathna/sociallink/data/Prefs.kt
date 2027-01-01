package io.github.vedarathna.sociallink.data

import io.github.vedarathna.sociallink.time.*
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Opens the sign-in key of the old account, which only Android phones can have from version 0.10. */
interface Vault { fun open(s: String): String?; fun forget() {} }
object NoVault : Vault { override fun open(s: String): String? = null }

/** What the phone knows about the copy in Google Drive. [account] = whose Drive the records were last compared with, [mark] = the copy they match. */
class DriveState(val account: String, val mark: String, val purge: Boolean)

/** Settings that belong to this phone only. Settings that go along to another phone are in [Settings]. */
data class PhoneSettings(
    /** The Google account whose Drive keeps a copy, or empty. */
    val google: String = "",
    val googleName: String = "",
    /** Google wants the person to agree again. Nothing goes to Drive until then. */
    val signInAgain: Boolean = false,
    /** The data came from the old account, and the person has not been told yet where it is now. */
    val justMoved: Boolean = false,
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
    /** How the last written message sounded, and its language, see Tone and Tongue. */
    val tone: String = "warm",
    val tongue: String = "en",
    /** The last year whose look back was opened or put away on Today. */
    val reviewSeen: Int = 0,
    /** What the PIN is checked against, see AppLock. Empty = no lock. */
    val lock: String = "",
    /** The fingerprint, face or screen lock of the device opens the app too. */
    val lockDevice: Boolean = false,
    /** Wrong PINs in a row, and until when no other is taken. */
    val lockFails: Int = 0,
    val lockUntil: Long = 0,
)

class Prefs(private val ds: DataStore<Preferences>, private val vault: Vault, private val defaultCountry: String) {

    private object K {
        val google = stringPreferencesKey("google"); val googleName = stringPreferencesKey("googleName"); val again = booleanPreferencesKey("again")
        val drive = stringPreferencesKey("drive"); val mark = stringPreferencesKey("driveMark"); val purge = booleanPreferencesKey("drivePurge"); val moved = booleanPreferencesKey("moved")
        /** Only in data from 0.10 and earlier. */
        val oldUser = stringPreferencesKey("user"); val oldName = stringPreferencesKey("name"); val oldEmail = stringPreferencesKey("email"); val oldKey = stringPreferencesKey("token"); val oldShares = stringPreferencesKey("shares")
        val oldSince = longPreferencesKey("oldSince")
        val welcome = booleanPreferencesKey("welcome"); val minute = intPreferencesKey("minute")
        val on = booleanPreferencesKey("on"); val names = booleanPreferencesKey("names"); val cc = stringPreferencesKey("cc")
        val sync = longPreferencesKey("sync"); val ask = stringPreferencesKey("ask"); val askType = stringPreferencesKey("askType"); val askAt = longPreferencesKey("askAt")
        val recent = stringPreferencesKey("recent"); val theme = stringPreferencesKey("theme"); val look = stringPreferencesKey("look")
        val calShown = booleanPreferencesKey("calShown"); val calHidden = stringSetPreferencesKey("calHidden"); val calTo = stringPreferencesKey("calTo")
        val calDates = booleanPreferencesKey("calDates"); val calEvents = booleanPreferencesKey("calEvents"); val calSkip = stringSetPreferencesKey("calSkip")
        val conSync = booleanPreferencesKey("conSync"); val conAt = longPreferencesKey("conAt"); val conChanged = intPreferencesKey("conChanged"); val conChangedAt = longPreferencesKey("conChangedAt")
        val tone = stringPreferencesKey("tone"); val tongue = stringPreferencesKey("tongue"); val review = intPreferencesKey("review")
        val lock = stringPreferencesKey("lock"); val lockDevice = booleanPreferencesKey("lockDevice"); val lockFails = intPreferencesKey("lockFails"); val lockUntil = longPreferencesKey("lockUntil")
    }

    val flow: Flow<PhoneSettings> = ds.data.map(::read)

    private fun read(p: Preferences) = PhoneSettings(
        google = p[K.google] ?: "", googleName = p[K.googleName] ?: "", signInAgain = p[K.again] ?: false, justMoved = p[K.moved] ?: false,
        welcomeDone = p[K.welcome] ?: false, summaryMinute = p[K.minute] ?: 480, remindersOn = p[K.on] ?: true,
        namesOnLockScreen = p[K.names] ?: false, countryCode = p[K.cc] ?: defaultCountry, lastSync = p[K.sync] ?: 0,
        askAbout = p[K.ask] ?: "", askType = p[K.askType] ?: "call", askAt = p[K.askAt] ?: 0,
        recentSearches = p[K.recent]?.split('\n')?.filter { it.isNotBlank() } ?: emptyList(),
        theme = p[K.theme] ?: "system", look = p[K.look] ?: "forest",
        calendarShown = p[K.calShown] ?: false, calendarHidden = p[K.calHidden].orEmpty(), calendarTo = p[K.calTo] ?: "", calendarDates = p[K.calDates] ?: true, calendarEvents = p[K.calEvents] ?: true, calendarSkip = p[K.calSkip].orEmpty(),
        contactSync = p[K.conSync] ?: false, contactsAt = p[K.conAt] ?: 0, contactsChanged = p[K.conChanged] ?: 0, contactsChangedAt = p[K.conChangedAt] ?: 0,
        tone = p[K.tone] ?: "warm", tongue = p[K.tongue] ?: "en", reviewSeen = p[K.review] ?: 0,
        lock = p[K.lock] ?: "", lockDevice = p[K.lockDevice] ?: false, lockFails = p[K.lockFails] ?: 0, lockUntil = p[K.lockUntil] ?: 0,
    )

    /** Changes the user-facing settings. What belongs to Google is set by [connect], [disconnect] and [askAgain] only. */
    suspend fun update(change: (PhoneSettings) -> PhoneSettings) {
        ds.edit { p ->
            val n = change(read(p))
            p[K.welcome] = n.welcomeDone; p[K.moved] = n.justMoved; p[K.minute] = n.summaryMinute; p[K.on] = n.remindersOn; p[K.names] = n.namesOnLockScreen
            p[K.cc] = n.countryCode; p[K.sync] = n.lastSync; p[K.ask] = n.askAbout; p[K.askType] = n.askType; p[K.askAt] = n.askAt; p[K.theme] = n.theme; p[K.look] = n.look
            p[K.calShown] = n.calendarShown; p[K.calHidden] = n.calendarHidden; p[K.calTo] = n.calendarTo; p[K.calDates] = n.calendarDates; p[K.calEvents] = n.calendarEvents; p[K.calSkip] = n.calendarSkip
            p[K.conSync] = n.contactSync; p[K.conAt] = n.contactsAt; p[K.conChanged] = n.contactsChanged; p[K.conChangedAt] = n.contactsChangedAt
            p[K.tone] = n.tone; p[K.tongue] = n.tongue; p[K.review] = n.reviewSeen
            p[K.lock] = n.lock; p[K.lockDevice] = n.lockDevice; p[K.lockFails] = n.lockFails; p[K.lockUntil] = n.lockUntil
            p[K.recent] = n.recentSearches.joinToString("\n") { it.replace('\n', ' ') }
        }
    }

    suspend fun drive(): DriveState = ds.data.first().let { DriveState(it[K.drive] ?: "", it[K.mark] ?: "", it[K.purge] ?: false) }
    suspend fun attach(account: String) { ds.edit { it[K.drive] = account; it.remove(K.mark); it.remove(K.purge) } }
    suspend fun setMark(mark: String) { ds.edit { it[K.mark] = mark } }
    suspend fun setPurge(on: Boolean) { ds.edit { it[K.purge] = on } }
    suspend fun connect(email: String, name: String) { ds.edit { it[K.google] = email; it[K.googleName] = name; it.remove(K.again) } }
    suspend fun askAgain(on: Boolean) { ds.edit { it[K.again] = on } }
    suspend fun disconnect() { ds.edit { it.remove(K.google); it.remove(K.googleName); it.remove(K.again) } }

    /** When the update from the old account began, or null when there is none. */
    suspend fun oldAccountSince(): Long? {
        var since: Long? = null
        ds.edit { p -> if (p[K.oldUser] != null) since = p[K.oldSince] ?: nowMillis().also { p[K.oldSince] = it } }
        return since
    }
    suspend fun oldKey(): String? = ds.data.first()[K.oldKey]?.let(vault::open)
    suspend fun forgetOldAccount() {
        ds.edit { p -> for (k in listOf(K.oldUser, K.oldName, K.oldEmail, K.oldKey, K.oldShares)) p.remove(k); p.remove(K.oldSince); p.remove(K.sync); p[K.moved] = true }
        vault.forget()
    }

    /** Text one part of the app keeps for itself on this phone. */
    fun note(name: String): Flow<String?> = ds.data.map { it[stringPreferencesKey("note_$name")] }
    suspend fun setNote(name: String, value: String?) { ds.edit { val k = stringPreferencesKey("note_$name"); if (value == null) it.remove(k) else it[k] = value } }
    suspend fun clear() { ds.edit { it.clear() } }
}

/** The number that phone numbers of a country begin with. [country] is two letters, "IN". Empty when it is not in the list. */
fun countryCode(country: String): String =
    mapOf("IN" to "91", "US" to "1", "CA" to "1", "GB" to "44", "AE" to "971", "SG" to "65", "MY" to "60", "LK" to "94", "AU" to "61", "SA" to "966", "QA" to "974", "OM" to "968", "KW" to "965", "BH" to "973", "DE" to "49", "FR" to "33", "NZ" to "64", "BD" to "880", "NP" to "977", "PK" to "92", "ZA" to "27", "KE" to "254", "NG" to "234", "ID" to "62", "PH" to "63")[country.uppercase()] ?: ""
