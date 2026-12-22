package io.github.vedarathna.sociallink.data

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import io.github.vedarathna.sociallink.rules.CalendarEntry
import io.github.vedarathna.sociallink.rules.entryKey
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** A calendar on the phone, for example the user's Google calendar. [account] is the account it belongs to. */
class CalendarInfo(val id: Long, val name: String, val account: String, val color: Int, val google: Boolean, val canWrite: Boolean, val main: Boolean, val visible: Boolean = true, val feed: Boolean = false)

/** One event of the phone's calendar on one day or over several. [end] is the last day it touches. [time] is "18:30", or empty for a whole day. */
class PhoneEvent(
    val id: Long, val calendar: Long, val title: String, val start: LocalDate, val end: LocalDate = start, val time: String = "", val endTime: String = "",
    val place: String = "", val color: Int = 0, val emails: List<String> = emptyList(), val begin: Long = 0, val finish: Long = 0,
) {
    /** Each time of a repeating event has its own. */
    val key get() = "$id@$begin"
    val allDay get() = time.isEmpty()
    fun on(day: LocalDate) = day in start..end
}

/** Reads and writes the calendars of the phone. Android keeps them the same as Google Calendar. */
interface CalendarSource {
    fun calendars(): List<CalendarInfo>
    fun events(from: LocalDate, to: LocalDate, hidden: Set<String>): List<PhoneEvent>
    /** Every event that [calendar] still has, with the key of the ones this app added. */
    fun inside(calendar: Long): Map<Long, String?>
    fun add(calendar: Long, e: CalendarEntry): Long?
    fun change(event: Long, e: CalendarEntry)
    fun remove(event: Long)
}

object PhoneCalendar {
    val PERMISSIONS = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
    fun allowed(context: Context) = PERMISSIONS.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    /** Tests put their own calendar here. */
    var source: (Context) -> CalendarSource = { AndroidCalendar(it.contentResolver, it.packageName) }
}

class AndroidCalendar(private val resolver: ContentResolver, private val app: String, private val zone: ZoneId = ZoneId.systemDefault()) : CalendarSource {
    private fun <T> read(uri: Uri, columns: Array<String>, where: String? = null, args: Array<String>? = null, order: String? = null, row: (android.database.Cursor) -> T): List<T> =
        resolver.query(uri, columns, where, args, order)?.use { q -> buildList { while (q.moveToNext()) add(row(q)) } }.orEmpty()

    override fun calendars(): List<CalendarInfo> = read(
        Calendars.CONTENT_URI, arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME, Calendars.ACCOUNT_TYPE, Calendars.CALENDAR_COLOR, Calendars.CALENDAR_ACCESS_LEVEL, Calendars.OWNER_ACCOUNT, Calendars.IS_PRIMARY, Calendars.VISIBLE),
    ) { q ->
        val account = q.getString(2).orEmpty(); val owner = q.getString(6).orEmpty()
        CalendarInfo(
            q.getLong(0), q.getString(1).orEmpty().ifEmpty { account }, account, q.getInt(4), google = q.getString(3) == "com.google", canWrite = q.getInt(5) >= Calendars.CAL_ACCESS_CONTRIBUTOR,
            main = q.getInt(7) == 1 || (owner.isNotEmpty() && owner == account), visible = q.isNull(8) || q.getInt(8) == 1, feed = "#holiday@" in owner || "#contacts@" in owner || owner.startsWith("addressbook#"),
        )
    }.sortedWith(compareByDescending<CalendarInfo> { it.google }.thenBy { it.account }.thenByDescending { it.main }.thenBy { it.name.lowercase() })

    override fun events(from: LocalDate, to: LocalDate, hidden: Set<String>): List<PhoneEvent> {
        // A day more on both sides, because whole days are kept in another time zone.
        val uri = Instances.CONTENT_URI.buildUpon().also { ContentUris.appendId(it, from.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()); ContentUris.appendId(it, to.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()) }.build()
        val columns = arrayOf(Instances.EVENT_ID, Instances.CALENDAR_ID, Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY, Instances.EVENT_LOCATION, Instances.DESCRIPTION, Instances.DISPLAY_COLOR, Instances.SELF_ATTENDEE_STATUS, Instances.STATUS)
        val list = read(uri, columns, order = Instances.BEGIN + " ASC") { q ->
            val gone = (!q.isNull(9) && q.getInt(9) == Attendees.ATTENDEE_STATUS_DECLINED) || (!q.isNull(10) && q.getInt(10) == Events.STATUS_CANCELED)
            if (gone || q.getString(1) in hidden || entryKey(q.getString(7)) != null) return@read null
            val whole = q.getInt(5) == 1
            val z = if (whole) ZoneOffset.UTC else zone
            val a = Instant.ofEpochMilli(q.getLong(3)).atZone(z); val b = Instant.ofEpochMilli(maxOf(q.getLong(4), q.getLong(3))).atZone(z)
            // An event that ends at midnight does not touch the next day.
            val last = maxOf(a.toLocalDate(), if (b.toLocalTime() == LocalTime.MIDNIGHT) b.toLocalDate().minusDays(1) else b.toLocalDate())
            PhoneEvent(q.getLong(0), q.getLong(1), q.getString(2).orEmpty().trim(), a.toLocalDate(), last, if (whole) "" else clock(a.toLocalTime()), if (whole) "" else clock(b.toLocalTime()),
                q.getString(6).orEmpty().trim(), q.getInt(8), begin = q.getLong(3), finish = q.getLong(4))
        }.filterNotNull().filter { it.start <= to && it.end >= from }
        val emails = HashMap<Long, MutableList<String>>()
        for (ids in list.map { it.id }.distinct().chunked(200))
            read(Attendees.CONTENT_URI, arrayOf(Attendees.EVENT_ID, Attendees.ATTENDEE_EMAIL), Attendees.EVENT_ID + " IN (" + ids.joinToString(",") + ")") { emails.getOrPut(it.getLong(0)) { mutableListOf() } += it.getString(1).orEmpty() }
        return list.map { e -> emails[e.id]?.let { PhoneEvent(e.id, e.calendar, e.title, e.start, e.end, e.time, e.endTime, e.place, e.color, it, e.begin, e.finish) } ?: e }
    }

    override fun inside(calendar: Long): Map<Long, String?> =
        read(Events.CONTENT_URI, arrayOf(Events._ID, Events.DESCRIPTION), Events.CALENDAR_ID + "=? AND " + Events.DELETED + "=0", arrayOf(calendar.toString())) { it.getLong(0) to entryKey(it.getString(1)) }.toMap()

    private fun values(e: CalendarEntry) = ContentValues().apply {
        put(Events.TITLE, e.title); put(Events.EVENT_LOCATION, e.place); put(Events.DESCRIPTION, e.description)
        val whole = e.time.isEmpty()
        val start = if (whole) e.day.atStartOfDay(ZoneOffset.UTC) else e.day.atTime(LocalTime.parse(e.time)).atZone(zone)
        put(Events.DTSTART, start.toInstant().toEpochMilli()); put(Events.ALL_DAY, if (whole) 1 else 0)
        put(Events.EVENT_TIMEZONE, if (whole) "UTC" else zone.id)
        // Android wants a length for a repeating event and an end for any other.
        if (e.rule.isNotEmpty()) { put(Events.RRULE, e.rule); put(Events.DURATION, "P1D"); putNull(Events.DTEND) }
        else { putNull(Events.RRULE); putNull(Events.DURATION); put(Events.DTEND, (if (whole) start.plusDays(1) else start.plusHours(1)).toInstant().toEpochMilli()) }
        put(Events.AVAILABILITY, if (whole) Events.AVAILABILITY_FREE else Events.AVAILABILITY_BUSY)
        put(Events.CUSTOM_APP_PACKAGE, app)
    }
    override fun add(calendar: Long, e: CalendarEntry): Long? = resolver.insert(Events.CONTENT_URI, values(e).apply { put(Events.CALENDAR_ID, calendar) })?.lastPathSegment?.toLongOrNull()
    override fun change(event: Long, e: CalendarEntry) { resolver.update(ContentUris.withAppendedId(Events.CONTENT_URI, event), values(e), null, null) }
    override fun remove(event: Long) { resolver.delete(ContentUris.withAppendedId(Events.CONTENT_URI, event), null, null) }

    private fun clock(t: LocalTime) = "%02d:%02d".format(java.util.Locale.ROOT, t.hour, t.minute)
}

/** Opens one event in the calendar app. */
fun viewEvent(e: PhoneEvent) = android.content.Intent(android.content.Intent.ACTION_VIEW, ContentUris.withAppendedId(Events.CONTENT_URI, e.id))
    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.begin).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.finish)
