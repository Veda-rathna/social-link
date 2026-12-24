@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.vedarathna.sociallink.ios

import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.DoubleVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.EventKit.*
import platform.Foundation.*
import platform.UIKit.UIApplication
import platform.UIKit.UIColor

/** A calendar on the phone. [account] is the account it belongs to, [color] is ARGB, [feed] is a subscribed or birthday calendar. */
class DeviceCalendar(val id: String, val name: String, val account: String, val color: Int, val google: Boolean, val canWrite: Boolean, val main: Boolean, val feed: Boolean)

/** One event, or one time of a repeating one. [end] is the last day it touches. [time] is empty for a whole day. */
class DeviceEvent(
    val id: String, val calendar: String, val title: String, val start: String, val end: String, val time: String, val endTime: String,
    val place: String, val color: Int, val emails: List<String>, val begin: Long, val finish: Long,
) {
    /** Each time of a repeating event has its own, although they share [id]. */
    val key get() = "$id@$begin"
}

/** One thing the app writes. [rule] is empty, "FREQ=YEARLY" or "FREQ=YEARLY;BYMONTH=2;BYMONTHDAY=-1". [description] holds the app's mark. */
class DeviceEntry(val key: String, val title: String, val place: String, val description: String, val day: String, val time: String, val rule: String)

/** What a write did: entry key to event id, for what was added and what was changed. */
class CalendarWritten(val added: Map<String, String>, val changed: Map<String, String>)

private const val YEARLY = "FREQ=YEARLY"
private const val LEAP = "FREQ=YEARLY;BYMONTH=2;BYMONTHDAY=-1"
private const val MARK = "sociallink:"
private fun markOf(notes: String?): String? = notes?.substringAfterLast(MARK, "")?.takeWhile { !it.isWhitespace() }?.ifEmpty { null }

private fun two(n: Int) = n.toString().padStart(2, '0')
internal fun date(year: Int, month: Int, day: Int) = year.toString().padStart(4, '0') + "-" + two(month) + "-" + two(day)

/** The app's dates are Gregorian, whatever calendar the phone is set to. Made anew so that a change of time zone counts. */
private fun gregorian() = NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian).apply { timeZone = NSTimeZone.localTimeZone }

private fun NSCalendar.moment(day: String, time: String = "", plusDays: Int = 0): NSDate {
    val d = day.split('-').map { it.toInt() }
    val c = NSDateComponents()
    c.year = d[0].toLong(); c.month = d[1].toLong(); c.day = (d[2] + plusDays).toLong()
    if (time.isNotEmpty()) { c.hour = time.substringBefore(':').toLong(); c.minute = time.substringAfter(':').take(2).toLong() }
    return dateFromComponents(c)!!
}

private fun NSCalendar.day(at: NSDate): String = components(NSCalendarUnitYear or NSCalendarUnitMonth or NSCalendarUnitDay, fromDate = at)
    .let { date(it.year.toInt(), it.month.toInt(), it.day.toInt()) }

private fun NSCalendar.clock(at: NSDate): String = components(NSCalendarUnitHour or NSCalendarUnitMinute, fromDate = at)
    .let { two(it.hour.toInt()) + ":" + two(it.minute.toInt()) }

private fun NSDate.millis() = (timeIntervalSince1970 * 1000).toLong()

/**
 * The phone's calendars through EventKit, which also covers Google calendars added in Settings.
 *
 * Event ids are EKEvent.eventIdentifier: it is local to this phone and finds the event directly. A server sync or a move to
 * another calendar can change it, and the app's mark in the notes then finds the entry again.
 * calendarItemExternalIdentifier is the server's id, but it is shared by all times of a repeating event and by copies of one
 * invitation in several calendars, and can be missing before the first sync, so it is not used.
 */
object DeviceCalendars {
    private val store = EKEventStore()

    /** Write-only access is not enough, because the app has to find its own entries again. */
    fun status(): Access = when (EKEventStore.authorizationStatusForEntityType(EKEntityType.EKEntityTypeEvent)) {
        EKAuthorizationStatusNotDetermined, EKAuthorizationStatusWriteOnly -> Access.NotAsked
        EKAuthorizationStatusFullAccess -> Access.Allowed
        else -> Access.Denied
    }

    /** Needs NSCalendarsFullAccessUsageDescription. */
    suspend fun ask(): Boolean = suspendCancellableCoroutine { c ->
        store.requestFullAccessToEventsWithCompletion { granted, _ ->
            // A store made before the answer still shows nothing.
            if (granted) store.reset()
            if (c.isActive) c.resume(granted)
        }
    }

    private fun all(): List<EKCalendar> = store.calendarsForEntityType(EKEntityType.EKEntityTypeEvent).filterIsInstance<EKCalendar>()

    suspend fun calendars(): List<DeviceCalendar> = withContext(Dispatchers.IO) {
        if (status() != Access.Allowed) return@withContext emptyList()
        val main = store.defaultCalendarForNewEvents?.calendarIdentifier
        all().map { c ->
            val account = c.source?.title.orEmpty()
            DeviceCalendar(
                c.calendarIdentifier, c.title.ifEmpty { account }, account, argb(c), google(c), c.allowsContentModifications, c.calendarIdentifier == main,
                feed = c.type == EKCalendarType.EKCalendarTypeSubscription || c.type == EKCalendarType.EKCalendarTypeBirthday,
            )
        }.sortedWith(compareByDescending<DeviceCalendar> { it.google }.thenBy { it.account }.thenByDescending { it.main }.thenBy { it.name.lowercase() })
    }

    /** iOS does not say which service an account is, so this goes by the names Google accounts usually have. */
    private fun google(c: EKCalendar): Boolean {
        val names = listOf(c.source?.title.orEmpty(), c.title).map { it.lowercase() }
        return names.any { n -> listOf("google", "gmail", "googlemail").any { it in n } }
    }

    private fun argb(c: EKCalendar): Int {
        val color = UIColor.colorWithCGColor(c.CGColor ?: return 0)
        return memScoped {
            val r = alloc<DoubleVar>(); val g = alloc<DoubleVar>(); val b = alloc<DoubleVar>(); val a = alloc<DoubleVar>()
            if (!color.getRed(r.ptr, g.ptr, b.ptr, a.ptr)) return@memScoped 0
            fun part(v: Double) = (v.coerceIn(0.0, 1.0) * 255).roundToInt()
            (0xFF shl 24) or (part(r.value) shl 16) or (part(g.value) shl 8) or part(b.value)
        }
    }

    /** EventKit looks at no more than four years at once and silently drops the rest, so a long span is asked for in parts. */
    private fun fetch(from: NSDate, to: NSDate, calendars: List<EKCalendar>?, each: (EKEvent) -> Unit) {
        val cal = gregorian()
        var a = from
        while (a.compare(to) == NSOrderedAscending) {
            val next = cal.dateByAddingUnit(NSCalendarUnitYear, value = 3, toDate = a, options = 0u)!!
            val b = if (next.compare(to) == NSOrderedAscending) next else to
            autoreleasepool {
                store.eventsMatchingPredicate(store.predicateForEventsWithStartDate(a, endDate = b, calendars = calendars)).forEach { each(it as EKEvent) }
            }
            a = b
        }
    }

    /** Events touching the days [from] to [to], without the [hidden] calendars, declined and cancelled ones, and this app's own. */
    suspend fun events(from: String, to: String, hidden: Set<String>): List<DeviceEvent> = withContext(Dispatchers.IO) {
        if (status() != Access.Allowed) return@withContext emptyList()
        val cal = gregorian()
        val list = LinkedHashMap<String, DeviceEvent>()
        val shown = all().filter { it.calendarIdentifier !in hidden }
        // An empty list would mean every calendar.
        if (shown.isNotEmpty()) fetch(cal.moment(from), cal.moment(to, plusDays = 1), shown) { e ->
            read(cal, e)?.takeIf { it.start <= to && it.end >= from }?.let { list[it.key] = it }
        }
        list.values.sortedBy { it.begin }
    }

    private fun read(cal: NSCalendar, e: EKEvent): DeviceEvent? {
        val attendees = e.attendees?.filterIsInstance<EKParticipant>().orEmpty()
        val declined = attendees.any { it.currentUser && it.participantStatus == EKParticipantStatus.EKParticipantStatusDeclined }
        if (declined || e.status == EKEventStatusCanceled || markOf(e.notes) != null) return null
        val id = e.eventIdentifier ?: return null
        val calendar = e.calendar ?: return null
        val a = e.startDate ?: return null
        val b = e.endDate?.takeIf { it.compare(a) == NSOrderedDescending } ?: a
        val whole = e.allDay
        val first = cal.day(a)
        var last = cal.day(b)
        // An event that ends at midnight does not touch the next day.
        if (last > first && cal.startOfDayForDate(b).compare(b) == NSOrderedSame) last = cal.day(cal.dateByAddingUnit(NSCalendarUnitDay, value = -1, toDate = b, options = 0u)!!)
        val emails = attendees.mapNotNull { p ->
            val url = p.URL.absoluteString ?: return@mapNotNull null
            if (!url.startsWith("mailto:", ignoreCase = true)) null else url.substring(7).substringBefore('?').replace("%40", "@").ifEmpty { null }
        }
        return DeviceEvent(
            id, calendar.calendarIdentifier, e.title.orEmpty().trim(), first, maxOf(first, last), if (whole) "" else cal.clock(a), if (whole) "" else cal.clock(b),
            e.location.orEmpty().trim(), argb(calendar), emails, a.millis(), b.millis(),
        )
    }

    /**
     * The events [calendar] has, with the app's key for the ones it added. Unlike Android this cannot list every event: it
     * covers ten years either side of today, which includes a time of every yearly entry, and also looks up each id in
     * [known] directly, so that an entry of any date that the app remembers is not taken for deleted.
     */
    suspend fun inside(calendar: String, known: Collection<String>): Map<String, String?> = withContext(Dispatchers.IO) {
        val out = HashMap<String, String?>()
        val target = if (status() == Access.Allowed) store.calendarWithIdentifier(calendar) else null
        if (target == null) return@withContext out
        val cal = gregorian()
        fun years(n: Long) = cal.dateByAddingUnit(NSCalendarUnitYear, value = n, toDate = NSDate(), options = 0u)!!
        // A time that was edited on its own is left out: writing to it would not reach the series.
        fetch(years(-10), years(10), listOf(target)) { e -> if (!e.isDetached) e.eventIdentifier?.let { out[it] = markOf(e.notes) } }
        for (id in known) if (id !in out) {
            val e = store.eventWithIdentifier(id) ?: continue
            if (e.refresh() && e.calendar?.calendarIdentifier == calendar) out[id] = markOf(e.notes)
        }
        out
    }

    private fun fill(cal: NSCalendar, event: EKEvent, e: DeviceEntry) {
        event.title = e.title
        event.location = e.place.ifEmpty { null }
        event.notes = e.description
        val whole = e.time.isEmpty()
        event.allDay = whole
        event.timeZone = if (whole) null else NSTimeZone.localTimeZone
        val start = cal.moment(e.day, e.time)
        event.startDate = start
        event.endDate = if (whole) start else start.dateByAddingTimeInterval(3600.0)
        event.availability = if (whole) EKEventAvailabilityFree else EKEventAvailabilityBusy
        event.recurrenceRules?.filterIsInstance<EKRecurrenceRule>()?.forEach { event.removeRecurrenceRule(it) }
        when (e.rule) {
            "" -> {}
            YEARLY -> event.addRecurrenceRule(EKRecurrenceRule(recurrenceWithFrequency = EKRecurrenceFrequency.EKRecurrenceFrequencyYearly, interval = 1, end = null))
            // EventKit takes days of the month only in a monthly rule: every twelfth month from a February is the same.
            LEAP -> event.addRecurrenceRule(
                EKRecurrenceRule(
                    recurrenceWithFrequency = EKRecurrenceFrequency.EKRecurrenceFrequencyMonthly, interval = 12, daysOfTheWeek = null,
                    daysOfTheMonth = listOf(NSNumber(int = -1)), monthsOfTheYear = null, weeksOfTheYear = null, daysOfTheYear = null, setPositions = null, end = null,
                ),
            )
            else -> error("Unknown rule " + e.rule)
        }
    }

    /**
     * Removes, changes and adds in one commit, so that the calendar syncs and reports once. A repeating event is changed or
     * removed as a whole. An entry that cannot be saved is left out of the answer, and a failed commit gives an empty one.
     * [change] is pairs of event id and entry.
     */
    suspend fun write(calendar: String, add: List<DeviceEntry>, change: List<Pair<String, DeviceEntry>>, remove: List<String>): CalendarWritten = withContext(Dispatchers.IO) {
        val nothing = CalendarWritten(emptyMap(), emptyMap())
        if (status() != Access.Allowed) return@withContext nothing
        val cal = gregorian()
        for (id in remove) store.eventWithIdentifier(id)?.let { store.removeEvent(it, span = EKSpan.EKSpanFutureEvents, commit = false, error = null) }
        fun save(event: EKEvent, e: DeviceEntry): Pair<String, EKEvent>? {
            fill(cal, event, e)
            return if (store.saveEvent(event, span = EKSpan.EKSpanFutureEvents, commit = false, error = null)) e.key to event else null
        }
        val changed = change.mapNotNull { (id, e) -> store.eventWithIdentifier(id)?.let { save(it, e) } }
        val target = store.calendarWithIdentifier(calendar)?.takeIf { it.allowsContentModifications }
        val added = if (target == null) emptyList() else add.mapNotNull { e -> save(EKEvent.eventWithEventStore(store).also { it.calendar = target }, e) }
        if (!store.commit(null)) { store.reset(); return@withContext nothing }
        // New events surely have their id only now.
        fun ids(saved: List<Pair<String, EKEvent>>) = saved.mapNotNull { (key, event) -> event.eventIdentifier?.let { key to it } }.toMap()
        CalendarWritten(ids(added), ids(changed))
    }

    suspend fun add(calendar: String, e: DeviceEntry): String? = write(calendar, listOf(e), emptyList(), emptyList()).added[e.key]
    /** Returns the id the event has now, or null when it could not be changed. */
    suspend fun change(calendar: String, id: String, e: DeviceEntry): String? = write(calendar, emptyList(), listOf(id to e), emptyList()).changed[e.key]
    suspend fun remove(calendar: String, id: String) { write(calendar, emptyList(), emptyList(), listOf(id)) }

    /** Emits after any change of the calendars. A sync causes several in a row, so wait a moment before reading again. */
    val changes: Flow<Unit> = callbackFlow {
        val watch = NSNotificationCenter.defaultCenter.addObserverForName(EKEventStoreChangedNotification, `object` = store, queue = NSOperationQueue.mainQueue) { _ -> trySend(Unit) }
        awaitClose { NSNotificationCenter.defaultCenter.removeObserver(watch) }
    }

    /** Opens the Calendar app on the day and time of an event starting at [begin] (epoch millis). iOS cannot be asked for the event itself. */
    suspend fun open(begin: Long): Boolean = withContext(Dispatchers.Main) {
        val url = NSURL.URLWithString("calshow:" + (begin / 1000 - NSTimeIntervalSince1970.toLong())) ?: return@withContext false
        suspendCancellableCoroutine { c ->
            UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any>()) { ok -> if (c.isActive) c.resume(ok) }
        }
    }
}
