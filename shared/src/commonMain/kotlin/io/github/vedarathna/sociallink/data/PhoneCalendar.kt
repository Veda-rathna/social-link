package io.github.vedarathna.sociallink.data

import io.github.vedarathna.sociallink.rules.CalendarEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.datetime.LocalDate

/** A calendar on the device, for example the user's Google calendar. [account] is the account it belongs to. [color] is 0xRRGGBB, 0 = none. */
class CalendarInfo(val id: String, val name: String, val account: String, val color: Int, val google: Boolean, val canWrite: Boolean, val main: Boolean, val visible: Boolean = true, val feed: Boolean = false)

/** One event of the device's calendar on one day or over several. [end] is the last day it touches. [time] is "18:30", or empty for a whole day. */
class PhoneEvent(
    val id: String, val calendar: String, val title: String, val start: LocalDate, val end: LocalDate = start, val time: String = "", val endTime: String = "",
    val place: String = "", val color: Int = 0, val emails: List<String> = emptyList(), /** First and last moment, in milliseconds. */ val begin: Long = 0, val finish: Long = 0,
) {
    /** Each time of a repeating event has its own. */
    val key get() = "$id@$begin"
    val allDay get() = time.isEmpty()
    fun on(day: LocalDate) = day in start..end
}

/** Reads and writes the calendars of the device. Called in the background. */
interface CalendarSource {
    suspend fun calendars(): List<CalendarInfo>
    /** Events that touch these days, without the calendars in [hidden], without declined ones and without what this app added. */
    suspend fun events(from: LocalDate, to: LocalDate, hidden: Set<String>): List<PhoneEvent>
    /** Every event that [calendar] still has, with the key of the ones this app added (entryKey of its notes). */
    suspend fun inside(calendar: String): Map<String, String?>
    /** Makes all these changes in [calendar]. [change] goes by the id of the event. Returns the ids of the new events by their entry key. */
    suspend fun write(calendar: String, add: List<CalendarEntry> = emptyList(), change: List<Pair<String, CalendarEntry>> = emptyList(), remove: List<String> = emptyList()): Map<String, String>
}

interface PhoneCalendar : CalendarSource {
    /** The app may read and write the calendars now, without asking. */
    fun allowed(): Boolean
    /** Opens one event in the calendar app. False when there is none. */
    fun show(e: PhoneEvent): Boolean
    /** Says when something in the calendars changed. */
    fun changes(): Flow<Unit> = emptyFlow()
    /** [entries] as a calendar file that other programs can read. Only with Features.calendarFile. */
    fun asFile(entries: List<CalendarEntry>): String = ""
}
