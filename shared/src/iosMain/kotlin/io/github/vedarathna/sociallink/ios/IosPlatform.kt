@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package io.github.vedarathna.sociallink.ios

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.platform.*
import io.github.vedarathna.sociallink.platform.Platform
import io.github.vedarathna.sociallink.rules.CalendarEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import platform.Foundation.NSBundle
import platform.Foundation.NSLocale
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.countryCode
import platform.Foundation.create
import platform.Foundation.currentLocale
import platform.Foundation.stringByRemovingPercentEncoding
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenNotificationSettingsURLString
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIDevice
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UniformTypeIdentifiers.UTType

/** What the shared app needs, done the iPhone's way. Make it on the main thread. */
class IosPlatform(private val scope: CoroutineScope, override val reminders: Reminders) : Platform {
    override val features = Features(
        // An iPad has no phone app to dial with.
        call = UIDevice.currentDevice.model == "iPhone",
        camera = UIImagePickerController.isSourceTypeAvailable(UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera),
        accountSettings = false, exactTime = false, batterySettings = false,
    )
    override val version = NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String ?: ""
    override val tie: Tie? get() = Edition.tie
    override val country get() = NSLocale.currentLocale.countryCode.orEmpty()
    override val http = object : Http {
        override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?, once: Boolean): HttpAnswer =
            try { UrlSession.request(method, url, headers, body, retry = !once) } catch (_: NoConnection) { throw NetError.offline() }
    }
    override val google: GoogleAccess = IosGoogle(http)
    override val contacts: IosPhoneBook = IosPhoneBook()
    override val calendar: PhoneCalendar = IosCalendar(scope)
    override val pickers: Pickers = IosPickers(contacts, ::learnNotifications)

    override val crashes = CrashFile(appDataDirectory() + "/crash.txt")
    override val deviceLock: DeviceLock? get() = screenLock()

    /** iOS answers this question late, so the last answer is kept. */
    private var notifications = false
    suspend fun learnNotifications() { notifications = Notifications.status() == NotificationStatus.ALLOWED }

    override fun open(address: String): Boolean {
        // Only digits and a leading +: other signs could make the phone do more than call. The number comes percent-encoded.
        val number = if (address.startsWith("tel:")) address.removePrefix("tel:").decodeURLPart() else null
        val url = NSURL.URLWithString(if (number == null) address else "tel:" + dialable(number)) ?: return false
        return openAddress(url)
    }

    override fun openSettings(page: SettingsPage): Boolean = when (page) {
        SettingsPage.APP -> open(UIApplicationOpenSettingsURLString)
        SettingsPage.NOTIFICATIONS -> open(UIApplicationOpenNotificationSettingsURLString)
        SettingsPage.EXACT_TIME, SettingsPage.ACCOUNTS -> false
    }

    override fun allowed(permission: Permission): Boolean = when (permission) {
        Permission.NOTIFICATIONS -> notifications
        Permission.CONTACTS -> contacts.allowed()
        Permission.CALENDAR -> calendar.allowed()
        Permission.EXACT_TIME -> true
    }
}

private fun openAddress(url: NSURL): Boolean {
    val app = UIApplication.sharedApplication
    return app.canOpenURL(url).also { if (it) app.openURL(url, emptyMap<Any?, Any>(), null) }
}
private fun openAddress(address: String): Boolean = NSURL.URLWithString(address)?.let(::openAddress) ?: false

/** The digits, in any script, and a leading +. */
private fun dialable(number: String): String {
    val digits = number.mapNotNull { if (it.isDigit()) it.digitToInt() else null }.joinToString("")
    return if (number.trim().startsWith("+")) "+$digits" else digits
}

/** "%2B91" is "+91". */
private fun String.decodeURLPart(): String = (NSString.create(string = this)).stringByRemovingPercentEncoding ?: this

private class IosGoogle(private val http: Http) : GoogleAccess {
    private suspend fun <T> plain(block: suspend () -> T): T = try { block() } catch (e: GoogleError) { throw NetError(e.status, e.message!!) }

    /** The key is kept under the address of the account, which only Drive knows. */
    override suspend fun connect(email: String?): String = plain {
        val token = GoogleSignIn.Copy.begin(email)
        GoogleSignIn.Copy.keep(Drive(http) { token }.about().second, token)
        token
    }
    override suspend fun token(email: String): String = plain { GoogleSignIn.Copy.token(email) }
    override suspend fun forget(token: String) = plain { GoogleSignIn.Copy.forget(token); GoogleSignIn.Files.forget(token) }
    override suspend fun disconnected() = plain { try { GoogleSignIn.Copy.signOut() } finally { GoogleSignIn.Files.signOut() } }

    override suspend fun fileToken(email: String): String = plain { GoogleSignIn.Files.token(email) }
    override suspend fun allowFiles(email: String, files: List<String>): List<String> = plain {
        val token = GoogleSignIn.Files.begin(email, files)
        // The person can change the account on Google's page. The shared files belong to the one that has the copy.
        if (!Drive(http) { token }.about().second.equals(email, ignoreCase = true)) throw NetError(403, "That was another Google account. Please choose $email.")
        GoogleSignIn.Files.keep(email, token)
        GoogleSignIn.Files.picked
    }
}

class IosPhoneBook : PhoneBook {
    /** The picture of the contact picked last, which may be shown without the permission to read contacts. */
    private var picked: Pair<String, ByteArray>? = null

    override fun allowed() = DeviceContacts.status() == Access.Allowed
    override suspend fun read(): List<PhoneContact> = DeviceContacts.read().map(::contact)
    override suspend fun photo(address: String): ByteArray? =
        (picked?.takeIf { it.first == address }?.second ?: DeviceContacts.thumbnail(address.substringBefore('#')))?.let { withContext(Dispatchers.IO) { readable(it) } }

    fun picked(p: PickedContact): PhoneContact = contact(p.person).let { c ->
        val address = p.photo?.let { c.photo ?: "${c.id}#picked" }
        picked = p.photo?.let { address!! to it }
        PhoneContact(c.id, c.name, c.phones, c.email, c.birthday, address)
    }

    /** The address changes with the picture, which is how contact sync notices a new one. */
    private fun contact(c: DeviceContact) = PhoneContact(c.id, c.name, c.phones, c.email, c.birthday, if (c.photo.isEmpty()) null else c.id + "#" + c.photo)
}

private class IosCalendar(private val scope: CoroutineScope) : PhoneCalendar {
    override fun allowed() = DeviceCalendars.status() == Access.Allowed
    override suspend fun calendars() = DeviceCalendars.calendars().map { CalendarInfo(it.id, it.name, it.account, it.color and 0xFFFFFF, it.google, it.canWrite, it.main, feed = it.feed) }
    override suspend fun events(from: LocalDate, to: LocalDate, hidden: Set<String>) = DeviceCalendars.events(from.toString(), to.toString(), hidden).map {
        PhoneEvent(it.id, it.calendar, it.title, LocalDate.parse(it.start), LocalDate.parse(it.end), it.time, it.endTime, it.place, it.color and 0xFFFFFF, it.emails, it.begin, it.finish)
    }
    override suspend fun inside(calendar: String) = DeviceCalendars.inside(calendar)
    override suspend fun write(calendar: String, add: List<CalendarEntry>, change: List<Pair<String, CalendarEntry>>, remove: List<String>) =
        DeviceCalendars.write(calendar, add.map(::entry), change.map { (id, e) -> id to entry(e) }, remove)
    private fun entry(e: CalendarEntry) = DeviceEntry(e.key, e.title, e.place, e.description, e.day.toString(), e.time, e.rule)
    override fun show(e: PhoneEvent): Boolean { scope.launch { DeviceCalendars.open(e.begin) }; return true }
    override fun changes() = DeviceCalendars.changes
}

private class IosPickers(private val book: IosPhoneBook, private val learnNotifications: suspend () -> Unit) : Pickers {
    /** Runs [ask] on a tap and hands its answer to the screen as it is by then. */
    @Composable
    private fun <T> asking(onAnswer: (T) -> Unit, ask: suspend () -> T): Start {
        val scope = rememberCoroutineScope()
        val answer by rememberUpdatedState(onAnswer)
        val question by rememberUpdatedState(ask)
        return remember { Start { scope.launch { answer(question()) }; true } }
    }

    private fun picture(bytes: ByteArray) = PickedFile("photo.jpg") { withContext(Dispatchers.IO) { readable(bytes) } }

    @Composable override fun photo(onPicked: (PickedFile?) -> Unit) = asking(onPicked) { DevicePhotos.pick()?.let(::picture) }

    @Composable override fun camera(onTaken: (PickedFile?) -> Unit) = asking(onTaken) {
        when (val shot = DevicePhotos.take()) {
            is CameraShot.Taken -> picture(shot.bytes)
            // iOS asks for the camera only once, so the way to change that is shown.
            CameraShot.Refused -> { openAddress(UIApplicationOpenSettingsURLString); null }
            CameraShot.Cancelled, CameraShot.NoCamera -> null
        }
    }

    @Composable override fun contact(onPicked: (PhoneContact?) -> Unit) = asking(onPicked) { DeviceContacts.pick()?.let(book::picked) }

    @Composable override fun file(mimes: List<String>, extensions: List<String>, onPicked: (PickedFile?) -> Unit) = asking(onPicked) {
        Files.open((mimes.mapNotNull { UTType.typeWithMIMEType(it) } + extensions.mapNotNull { UTType.typeWithFilenameExtension(it) }).map { it.identifier }.distinct())
    }

    @Composable override fun save(onDone: (Boolean?) -> Unit): StartWith<NewFile> {
        val scope = rememberCoroutineScope()
        val done by rememberUpdatedState(onDone)
        // iOS wants the finished file before it asks for a place.
        return remember { StartWith { f -> scope.launch { done(Files.save(f.name, withContext(Dispatchers.Default) { f.bytes() })) }; true } }
    }

    /** iOS asks once for each permission. After a refusal only its settings can change it. */
    @Composable override fun permission(permission: Permission, onAnswer: (Answer) -> Unit) = asking(onAnswer) {
        val yes = when (permission) {
            Permission.NOTIFICATIONS -> Notifications.ask().also { learnNotifications() }
            Permission.CONTACTS -> DeviceContacts.ask()
            Permission.CALENDAR -> DeviceCalendars.ask()
            Permission.EXACT_TIME -> true
        }
        if (yes) Answer.YES else Answer.BLOCKED
    }

    override suspend fun cardText(picture: ByteArray): List<String>? = cardLines(picture)
}
