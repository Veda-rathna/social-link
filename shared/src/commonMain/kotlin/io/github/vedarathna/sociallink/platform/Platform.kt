package io.github.vedarathna.sociallink.platform

import androidx.compose.runtime.Composable
import io.github.vedarathna.sociallink.data.GoogleAccess
import io.github.vedarathna.sociallink.data.Http
import io.github.vedarathna.sociallink.data.PhoneBook
import io.github.vedarathna.sociallink.data.PhoneCalendar
import io.github.vedarathna.sociallink.data.PhoneContact
import org.jetbrains.compose.resources.StringResource

/**
 * What the shared app needs from the device it runs on. Android, desktop and iPhone each have one, and hand it over in AppContainer.
 * What a device cannot do is switched off in [features], and the screens then leave it out. Nothing here is called for a feature that is off.
 */
interface Platform {
    val features: Features
    /** For example "0.12.0". */
    val version: String
    /** Two letters, "IN", for numbers saved without a country code. May be empty. */
    val country: String
    val http: Http
    val google: GoogleAccess
    val contacts: PhoneBook
    val calendar: PhoneCalendar
    val pickers: Pickers
    val reminders: Reminders
    /** How this version works together with Lifora. Null = it does not, and no screen mentions it. */
    val tie: Tie? get() = null

    /**
     * Opens an address in another app: "tel:...", "mailto:...", or "https://wa.me/...". False when nothing can open it.
     */
    fun open(address: String): Boolean
    /** Opens a page of the system's settings. False when there is no such page. */
    fun openSettings(page: SettingsPage): Boolean
    fun allowed(permission: Permission): Boolean
    /** The fingerprint, face or screen lock of the device. Null when there is none to use. */
    val deviceLock: DeviceLock? get() = null
    /** Where the last crash is written down. */
    val crashes: CrashFile? get() = null
    /** Switches that only this device has, for the reminder settings. */
    val switches: List<DeviceSwitch> get() = emptyList()
    /** The person clears this device: files that the app keeps beside its data go too. */
    suspend fun clear() {}
}

/** The names for working together with Lifora, see docs/together/FORMAT.md. */
class Tie(val folder: String, /** Only with the test version of Lifora. */ val test: Boolean, /** What links to Lifora begin with. */ val lifora: String) {
    companion object {
        val REAL = Tie("Social Link and Lifora", false, "lifora")
        val TEST = Tie("Social Link and Lifora (test)", true, "lifora-test")
    }
}

/** Lets the device check who is holding it. [confirm] is false when it could not, or when the person closed the question. */
fun interface DeviceLock { suspend fun confirm(title: String): Boolean }

/** A setting of the device itself. [set] returns false when it did not work. */
class DeviceSwitch(val title: StringResource, val detail: StringResource, val get: () -> Boolean, val set: (Boolean) -> Boolean)

/** Parts of the app that depend on the device. */
class Features(
    /** Can start a phone call. Without it, screens offer to copy the number. */
    val call: Boolean = true,
    /** Can take a picture. */
    val camera: Boolean = true,
    /** Can read the text of a visiting card in a picture, see [Pickers.cardText]. */
    val cardScan: Boolean = true,
    /** Can read all contacts, for bringing people in and keeping them up to date. */
    val contacts: Boolean = true,
    /** Lets the person pick one contact, see [Pickers.contact]. */
    val contactPicker: Boolean = true,
    /** Lets the person pick several contacts, see [Pickers.contacts]. Access to all contacts is then asked for only by contact sync. */
    val contactsPicker: Boolean = false,
    /** Can read and write the calendars of the device. */
    val calendar: Boolean = true,
    /** Has a page in the settings where calendar accounts are added. */
    val accountSettings: Boolean = true,
    /** Can hide names from a locked screen. */
    val lockScreen: Boolean = true,
    /** May need the person's permission to notify on the minute, see [Permission.EXACT_TIME]. */
    val exactTime: Boolean = true,
    /** The system may stop background work to save battery, and there is a page to change that. */
    val batterySettings: Boolean = true,
    /** Has a Home Screen widget. */
    val widget: Boolean = true,
    /** Other apps can share text, pictures and contacts into this one. */
    val shareInto: Boolean = true,
    /** Contacts come from a file the person exported, see [Permission.CONTACTS]. The screens then offer to choose another one. */
    val contactFile: Boolean = false,
    /** Calendars come from a file or a private address and can only be read, see [Permission.CALENDAR]. [PhoneCalendar.asFile] takes the place of writing. */
    val calendarFile: Boolean = false,
    /** Swiping rows and holding them for a menu are the natural way to use them. */
    val touch: Boolean = true,
)

enum class Permission { NOTIFICATIONS, CONTACTS, CALENDAR, EXACT_TIME }

enum class SettingsPage { APP, NOTIFICATIONS, EXACT_TIME, ACCOUNTS }

/** The answer to a question for permission. [BLOCKED] = the system will not ask again, so only its settings can change it. */
enum class Answer { YES, NO, BLOCKED }

/** A file the person chose, or a picture they took. */
class PickedFile(val name: String, /** The content, or null when it cannot be read. Called in the background. */ val read: suspend () -> ByteArray?) {
    constructor(name: String, bytes: ByteArray) : this(name, { bytes })
}

/** Starts something that another app or a window of the system does. Returns false when nothing on the device can do it. */
fun interface Start { operator fun invoke(): Boolean }
fun interface StartWith<T> { operator fun invoke(value: T): Boolean }

/** A file to save. [bytes] is called in the background, once a place was chosen. */
class NewFile(val name: String, val mime: String, val bytes: suspend () -> ByteArray)

/**
 * Windows of the system in which the person picks something. Each function is called while a screen is drawn, and what it returns opens the window.
 * The answer is null when the person closed it without choosing. It comes on the main thread.
 */
interface Pickers {
    /** A picture from the gallery or a file. */
    @Composable fun photo(onPicked: (PickedFile?) -> Unit): Start
    /** A new picture from the camera. Only with [Features.camera]. */
    @Composable fun camera(onTaken: (PickedFile?) -> Unit): Start
    /** One contact, with a number when the person has one. Needs no permission. Only with [Features.contactPicker]. */
    @Composable fun contact(onPicked: (PhoneContact?) -> Unit): Start
    /** Several contacts, with their numbers and emails but without photos. Needs no permission. Only with [Features.contactsPicker]. */
    @Composable fun contacts(onPicked: (List<PhoneContact>?) -> Unit): Start = Start { false }
    /** A file of one of these types. [extensions] are for systems that go by the name: "json". */
    @Composable fun file(mimes: List<String>, extensions: List<String>, onPicked: (PickedFile?) -> Unit): Start
    /** Asks where to save a file and saves it. The answer is false when it failed, and null when the person closed the window. */
    @Composable fun save(onDone: (Boolean?) -> Unit): StartWith<NewFile>
    /** Asks for a permission, or answers at once when it was given before. */
    @Composable fun permission(permission: Permission, onAnswer: (Answer) -> Unit): Start
    /** The text on a picture, from top to bottom, read on the device itself. Null when it cannot be read. Only with [Features.cardScan]. */
    suspend fun cardText(picture: ByteArray): List<String>?
}

/** Notifications and other work outside the screens. */
interface Reminders {
    /** The app started and its data is ready. */
    fun start()
    /** A record changed here, or came from Google Drive: refresh alarms, notifications and widgets. */
    fun dataChanged()
    fun synced()
    /** A setting about reminders changed. */
    fun settingsChanged()
    /** Shows a test notification now. */
    fun test()
}
