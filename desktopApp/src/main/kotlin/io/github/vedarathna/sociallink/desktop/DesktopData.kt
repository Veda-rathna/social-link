package io.github.vedarathna.sociallink.desktop

import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.desktop.files.CalendarItem
import io.github.vedarathna.sociallink.desktop.files.FileContact
import io.github.vedarathna.sociallink.desktop.files.readCalendar
import io.github.vedarathna.sociallink.desktop.files.readContacts
import io.github.vedarathna.sociallink.desktop.files.writeCalendar
import io.github.vedarathna.sociallink.desktop.google.DesktopGoogle
import io.github.vedarathna.sociallink.desktop.google.GoogleError
import io.github.vedarathna.sociallink.desktop.system.writePrivate
import io.github.vedarathna.sociallink.rules.CalendarEntry
import io.github.vedarathna.sociallink.rules.entryKey
import io.github.vedarathna.sociallink.time.nowMillis
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate
import kotlinx.serialization.Serializable
import java.io.File
import java.time.Instant
import java.time.ZoneId

/** Google sign-in in the browser, with the errors that the shared app knows. */
class BrowserGoogle(private val google: DesktopGoogle, private val http: Http, private val files: DesktopGoogle? = null) : GoogleAccess {
    private suspend fun <T> work(block: suspend () -> T): T = try { block() } catch (e: GoogleError) {
        throw when (e.kind) {
            GoogleError.Kind.OFFLINE -> NetError.offline()
            GoogleError.Kind.SIGN_IN -> NetError.signIn()
            GoogleError.Kind.CANCELLED -> NetError(NetError.CANCELLED, e.message.orEmpty())
            GoogleError.Kind.NOT_SET_UP -> NetError(NetError.NOT_SET_UP, e.message.orEmpty())
            GoogleError.Kind.SERVER -> NetError(500, e.message.orEmpty())
        }
    }

    override suspend fun connect(email: String?): String = work {
        val token = google.connect(email)
        val account = Drive(http) { token }.about().second
        // Another account must not take the place of the one that is connected. Repo says so to the person.
        if (email == null || email.equals(account, ignoreCase = true)) google.remember(account)
        token
    }
    override suspend fun token(email: String): String = work { google.token(email) }
    override suspend fun forget(token: String) { google.forget(token); files?.forget(token) }
    /** The person's phones stay connected. */
    override suspend fun disconnected() = work { try { google.signOut(revoke = false) } finally { files?.signOut(revoke = false) } }

    override suspend fun fileToken(email: String): String = files?.let { work { it.token(email) } } ?: super.fileToken(email)
    override suspend fun allowFiles(email: String, files: List<String>): List<String> {
        val google = this.files ?: return super.allowFiles(email, files)
        return work {
            val (token, picked) = google.pick(email, files)
            // The browser lets the person change the account there. The shared files belong to the one that has the copy.
            if (!Drive(http) { token }.about().second.equals(email, ignoreCase = true)) throw NetError(403, "That was another Google account. Please choose $email.")
            google.remember(email)
            picked
        }
    }
}

/** People from a file that the person exported from Google Contacts, a phone or Outlook. The app keeps its own copy of the last one. */
class ContactFile(private val dir: File) : PhoneBook {
    private var known: Pair<Long, List<FileContact>>? = null
    private val file get() = dir.listFiles()?.firstOrNull { it.name.startsWith("contacts.") }

    override fun allowed() = file != null

    /** Takes a new file. Returns how many people are in it; with none, the file before it stays. */
    @Synchronized fun take(name: String, bytes: ByteArray): Int {
        val people = runCatching { readContacts(name, bytes) }.getOrDefault(emptyList())
        if (people.isEmpty()) return 0
        clear(); dir.mkdirs()
        val to = File(dir, "contacts." + if (name.endsWith(".csv", ignoreCase = true)) "csv" else "vcf")
        to.writeBytes(bytes)
        known = to.lastModified() to people
        return people.size
    }

    @Synchronized private fun people(): List<FileContact> {
        val f = file ?: return emptyList()
        known?.let { (time, list) -> if (time == f.lastModified()) return list }
        return runCatching { readContacts(f.name, f.readBytes()) }.getOrDefault(emptyList()).also { known = f.lastModified() to it }
    }

    override suspend fun read(): List<PhoneContact> = people().map { PhoneContact(it.id, it.name, it.phones, it.email, it.birthday, it.photo?.let { p -> it.key + "#" + p.contentHashCode() }, it.key) }
        .distinctBy { it.id }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    override suspend fun photo(address: String): ByteArray? = people().firstOrNull { it.key == address.substringBeforeLast('#') }?.photo

    @Synchronized fun clear() { known = null; dir.listFiles()?.filter { it.name.startsWith("contacts.") }?.forEach { it.delete() } }
}

/** One calendar the person added. [address] empty = it came from a file and never changes. */
@Serializable data class CalendarPlace(val id: String, val name: String, val address: String = "", val readAt: Long = 0)

/** Calendars from .ics files and private addresses. They are only read. */
class FileCalendars(private val dir: File, private val http: Http) : PhoneCalendar {
    private val list = File(dir, "calendars.json")
    private val lock = Mutex()
    private val changed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val texts = HashMap<String, String>()
    @Volatile private var places: List<CalendarPlace> = runCatching { AppJson.decodeFromString<List<CalendarPlace>>(list.readText()) }.getOrDefault(emptyList())

    val all get() = places
    override fun allowed() = places.isNotEmpty()
    override fun changes(): Flow<Unit> = changed
    override fun show(e: PhoneEvent) = false

    private fun save(next: List<CalendarPlace>) { writePrivate(list, AppJson.encodeToString(next)); places = next; changed.tryEmit(Unit) }
    private fun textFile(id: String) = File(dir, "calendar-$id.ics")
    private fun isCalendar(text: String) = text.trimStart('\uFEFF', ' ', '\r', '\n').startsWith("BEGIN:VCALENDAR", ignoreCase = true)
    private fun nameOf(text: String) = Regex("(?im)^X-WR-CALNAME(?:;[^:\\r\\n]*)?:(.{1,200})$").find(text)?.groupValues?.get(1)?.trim()?.replace("\\,", ",").orEmpty()

    /** Adds a file. False when there is no calendar in it. */
    suspend fun addFile(name: String, bytes: ByteArray): Boolean = lock.withLock {
        val text = bytes.decodeToString()
        if (!isCalendar(text)) return@withLock false
        keep(CalendarPlace(newId("cal"), nameOf(text).ifEmpty { name.substringBeforeLast('.') }), text)
        true
    }

    /** Adds an address. False when there is no calendar there. Throws [NetError] without a connection. */
    suspend fun addAddress(typed: String): Boolean = lock.withLock {
        val address = asHttps(typed) ?: return@withLock false
        val text = fetch(address) ?: return@withLock false
        val old = places.find { it.address == address }
        keep(CalendarPlace(old?.id ?: newId("cal"), nameOf(text).ifEmpty { address.substringAfter("://").substringBefore('/') }, address, nowMillis()), text)
        true
    }

    private fun keep(p: CalendarPlace, text: String) {
        writePrivate(textFile(p.id), text); texts[p.id] = text
        save(places.filter { it.id != p.id } + p)
    }

    suspend fun remove(id: String) = lock.withLock { textFile(id).delete(); texts.remove(id); save(places.filter { it.id != id }) }
    suspend fun clear() = lock.withLock { places.forEach { textFile(it.id).delete() }; texts.clear(); list.delete(); places = emptyList(); changed.tryEmit(Unit) }

    private suspend fun fetch(address: String): String? {
        val r = http.send("GET", address, mapOf("Accept" to "text/calendar"))
        return if (r.code == 200 && r.body.size <= MAX) r.body.decodeToString().takeIf(::isCalendar) else null
    }

    /** Fetches calendars that were last read a while ago. Without a connection, what was read last stays. */
    suspend fun refresh(after: Long = 15 * 60_000L) = lock.withLock {
        var next = places
        for (p in places) if (p.address.isNotEmpty() && nowMillis() - p.readAt > after) {
            val text = try { fetch(p.address) } catch (_: NetError) { null } ?: continue
            writePrivate(textFile(p.id), text); texts[p.id] = text
            next = next.map { if (it.id == p.id) it.copy(readAt = nowMillis()) else it }
        }
        if (next != places) save(next)
    }

    override suspend fun calendars(): List<CalendarInfo> = places.map { CalendarInfo(it.id, it.name, "", 0, google = "google.com" in it.address, canWrite = false, main = false) }

    override suspend fun events(from: LocalDate, to: LocalDate, hidden: Set<String>): List<PhoneEvent> {
        val zone = ZoneId.systemDefault()
        return places.filter { it.id !in hidden }.flatMap { p ->
            val text = lock.withLock { texts.getOrPut(p.id) { runCatching { textFile(p.id).readText() }.getOrDefault("") } }
            runCatching { readCalendar(text, from.toJavaLocalDate(), to.toJavaLocalDate(), zone) }.getOrDefault(emptyList()).filter { entryKey(it.description) == null }
                .map { PhoneEvent(p.id + ":" + it.uid, p.id, it.title, it.start.toKotlinLocalDate(), it.end.toKotlinLocalDate(), it.time, it.endTime, it.place, 0, it.emails, it.begin, it.finish) }
        }.sortedBy { it.begin }
    }

    override suspend fun inside(calendar: String): Map<String, String?> = emptyMap()
    override suspend fun write(calendar: String, add: List<CalendarEntry>, change: List<Pair<String, CalendarEntry>>, remove: List<String>): Map<String, String> = emptyMap()
    override fun asFile(entries: List<CalendarEntry>): String =
        writeCalendar(entries.map { CalendarItem(it.key, it.title, it.day.toJavaLocalDate(), it.time, it.place, it.description, it.rule) }, ZoneId.systemDefault(), Instant.now())

    companion object {
        private const val MAX = 30_000_000
        /** "webcal://..." is the same as "https://...". Null for anything else, because a private address must not travel in the open. */
        fun asHttps(typed: String): String? = typed.trim().let { if (it.startsWith("webcal://", true)) "https://" + it.substring(9) else it }
            .takeIf { it.startsWith("https://", true) && it.length > 12 && it.none(Char::isWhitespace) && runCatching { java.net.URI(it).host }.getOrNull() != null }
    }
}
