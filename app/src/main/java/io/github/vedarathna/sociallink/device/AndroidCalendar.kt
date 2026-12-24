package io.github.vedarathna.sociallink.device

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import io.github.vedarathna.sociallink.data.CalendarInfo
import io.github.vedarathna.sociallink.data.PhoneCalendar
import io.github.vedarathna.sociallink.data.PhoneEvent
import io.github.vedarathna.sociallink.platform.Permission
import io.github.vedarathna.sociallink.rules.CalendarEntry
import io.github.vedarathna.sociallink.rules.entryKey
import io.github.vedarathna.sociallink.time.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone

/** The calendars of the phone. Android keeps them the same as Google Calendar. */
class AndroidCalendar(private val context: Context, private val zone: TimeZone = TimeZone.currentSystemDefault()) : PhoneCalendar {
    private val resolver = context.contentResolver

    override fun allowed() = context.has(Permission.CALENDAR)

    override fun show(e: PhoneEvent) = context.show(
        Intent(Intent.ACTION_VIEW, Uri.withAppendedPath(Events.CONTENT_URI, e.id)).putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.begin).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.finish),
    )

    override fun changes(): Flow<Unit> = callbackFlow {
        val watch = object : ContentObserver(Handler(Looper.getMainLooper())) { override fun onChange(self: Boolean) { trySend(Unit) } }
        val on = runCatching { resolver.registerContentObserver(CalendarContract.CONTENT_URI, true, watch) }.isSuccess
        awaitClose { if (on) resolver.unregisterContentObserver(watch) }
    }

    private fun <T> read(uri: Uri, columns: Array<String>, where: String? = null, args: Array<String>? = null, order: String? = null, row: (Cursor) -> T): List<T> =
        resolver.query(uri, columns, where, args, order)?.use { q -> buildList { while (q.moveToNext()) add(row(q)) } }.orEmpty()

    override suspend fun calendars(): List<CalendarInfo> = read(
        Calendars.CONTENT_URI, arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME, Calendars.ACCOUNT_TYPE, Calendars.CALENDAR_COLOR, Calendars.CALENDAR_ACCESS_LEVEL, Calendars.OWNER_ACCOUNT, Calendars.IS_PRIMARY, Calendars.VISIBLE),
    ) { q ->
        val account = q.getString(2).orEmpty(); val owner = q.getString(6).orEmpty()
        CalendarInfo(
            q.getString(0), q.getString(1).orEmpty().ifEmpty { account }, account, q.getInt(4), google = q.getString(3) == "com.google", canWrite = q.getInt(5) >= Calendars.CAL_ACCESS_CONTRIBUTOR,
            main = q.getInt(7) == 1 || (owner.isNotEmpty() && owner == account), visible = q.isNull(8) || q.getInt(8) == 1, feed = "#holiday@" in owner || "#contacts@" in owner || owner.startsWith("addressbook#"),
        )
    }.sortedWith(compareByDescending<CalendarInfo> { it.google }.thenBy { it.account }.thenByDescending { it.main }.thenBy { it.name.lowercase() })

    override suspend fun events(from: LocalDate, to: LocalDate, hidden: Set<String>): List<PhoneEvent> {
        // A day more on both sides, because whole days are kept in another time zone.
        val uri = Instances.CONTENT_URI.buildUpon().also { ContentUris.appendId(it, from.minusDays(1).startMillis(zone)); ContentUris.appendId(it, to.plusDays(2).startMillis(zone)) }.build()
        val columns = arrayOf(Instances.EVENT_ID, Instances.CALENDAR_ID, Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY, Instances.EVENT_LOCATION, Instances.DESCRIPTION, Instances.DISPLAY_COLOR, Instances.SELF_ATTENDEE_STATUS, Instances.STATUS)
        val list = read(uri, columns, order = Instances.BEGIN + " ASC") { q ->
            val gone = (!q.isNull(9) && q.getInt(9) == Attendees.ATTENDEE_STATUS_DECLINED) || (!q.isNull(10) && q.getInt(10) == Events.STATUS_CANCELED)
            if (gone || q.getString(1) in hidden || entryKey(q.getString(7)) != null) return@read null
            val whole = q.getInt(5) == 1
            val z = if (whole) TimeZone.UTC else zone
            val a = localTimeOf(q.getLong(3), z); val b = localTimeOf(maxOf(q.getLong(4), q.getLong(3)), z)
            // An event that ends at midnight does not touch the next day.
            val last = maxOf(a.date, if (b.time.toSecondOfDay() == 0) b.date.minusDays(1) else b.date)
            PhoneEvent(q.getString(0), q.getString(1), q.getString(2).orEmpty().trim(), a.date, last, if (whole) "" else a.time.clock(), if (whole) "" else b.time.clock(),
                q.getString(6).orEmpty().trim(), q.getInt(8), begin = q.getLong(3), finish = q.getLong(4))
        }.filterNotNull().filter { it.start <= to && it.end >= from }
        val emails = HashMap<String, MutableList<String>>()
        for (ids in list.map { it.id }.distinct().chunked(200))
            read(Attendees.CONTENT_URI, arrayOf(Attendees.EVENT_ID, Attendees.ATTENDEE_EMAIL), Attendees.EVENT_ID + " IN (" + ids.joinToString(",") + ")") { emails.getOrPut(it.getString(0)) { mutableListOf() } += it.getString(1).orEmpty() }
        return list.map { e -> emails[e.id]?.let { PhoneEvent(e.id, e.calendar, e.title, e.start, e.end, e.time, e.endTime, e.place, e.color, it, e.begin, e.finish) } ?: e }
    }

    override suspend fun inside(calendar: String): Map<String, String?> =
        read(Events.CONTENT_URI, arrayOf(Events._ID, Events.DESCRIPTION), Events.CALENDAR_ID + "=? AND " + Events.DELETED + "=0", arrayOf(calendar)) { it.getString(0) to entryKey(it.getString(1)) }.toMap()

    private fun values(e: CalendarEntry) = ContentValues().apply {
        put(Events.TITLE, e.title); put(Events.EVENT_LOCATION, e.place); put(Events.DESCRIPTION, e.description)
        val whole = e.time.isEmpty()
        val start = if (whole) e.day.startMillis(TimeZone.UTC) else e.day.millisAt(LocalTime.parse(e.time), zone)
        put(Events.DTSTART, start); put(Events.ALL_DAY, if (whole) 1 else 0)
        put(Events.EVENT_TIMEZONE, if (whole) "UTC" else zone.id)
        // Android wants a length for a repeating event and an end for any other.
        if (e.rule.isNotEmpty()) { put(Events.RRULE, e.rule); put(Events.DURATION, "P1D"); putNull(Events.DTEND) }
        else { putNull(Events.RRULE); putNull(Events.DURATION); put(Events.DTEND, start + if (whole) 86_400_000 else 3_600_000) }
        put(Events.AVAILABILITY, if (whole) Events.AVAILABILITY_FREE else Events.AVAILABILITY_BUSY)
        put(Events.CUSTOM_APP_PACKAGE, context.packageName)
    }

    private fun event(id: String) = Uri.withAppendedPath(Events.CONTENT_URI, id)
    override suspend fun write(calendar: String, add: List<CalendarEntry>, change: List<Pair<String, CalendarEntry>>, remove: List<String>): Map<String, String> {
        change.forEach { (id, e) -> resolver.update(event(id), values(e), null, null) }
        remove.forEach { resolver.delete(event(it), null, null) }
        return add.mapNotNull { e -> resolver.insert(Events.CONTENT_URI, values(e).apply { put(Events.CALENDAR_ID, calendar.toLong()) })?.lastPathSegment?.let { e.key to it } }.toMap()
    }
}
