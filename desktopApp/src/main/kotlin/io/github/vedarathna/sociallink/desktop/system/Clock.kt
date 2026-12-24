package io.github.vedarathna.sociallink.desktop.system

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Properties
import java.util.TimeZone
import kotlin.math.abs

/** True when today's summary should come now. [minute] is minutes after midnight, [lastDay] the day of the last one. */
fun summaryDue(now: ZonedDateTime, minute: Int, lastDay: LocalDate?): Boolean {
    val today = now.toLocalDate()
    // After a flight to the west, the last one can be from tomorrow. A day further off comes from a clock that was wrong.
    if (lastDay == today || lastDay == today.plusDays(1)) return false
    return now.hour * 60 + now.minute >= Math.floorMod(minute, 1440)
}

/** The times to handle now: after [from], up to and with [until], in milliseconds since 1970. */
data class Span(val from: Long, val until: Long) { operator fun contains(time: Long) = time > from && time <= until }

/** [shownUntil] is the last moment that was handled, [before] the time and zone of the last look. */
fun reminderSpan(now: ZonedDateTime, shownUntil: Long?, before: ZonedDateTime? = null): Span {
    val time = now.toInstant().toEpochMilli()
    // A clock that was set back: a few seconds must not repeat a reminder, but more must not hide new ones.
    var from = if (shownUntil == null || shownUntil > time + 5 * 60_000L) time else shownUntil
    // Reminders have a local time. After a flight to the east, some hours of the day were jumped over.
    if (before != null && before.zone != now.zone) from = minOf(from, before.toLocalDateTime().atZone(now.zone).toInstant().toEpochMilli())
    return Span(maxOf(from, time - 12 * 3600_000L), time)
}

/** What the clock remembers when the program is closed. */
interface ClockMemory { var lastDay: LocalDate?; var shownUntil: Long? }

class FileClockMemory(private val file: File) : ClockMemory {
    private val all = Properties().apply { runCatching { file.reader().use(::load) } }
    override var lastDay: LocalDate?
        get() = runCatching { LocalDate.parse(all.getProperty("lastDay")) }.getOrNull()
        set(v) = put("lastDay", v?.toString())
    override var shownUntil: Long?
        get() = all.getProperty("shownUntil")?.toLongOrNull()
        set(v) = put("shownUntil", v?.toString())

    private fun put(name: String, value: String?) {
        if (value == null) all.remove(name) else all.setProperty(name, value)
        runCatching { writePrivate(file, all.entries.joinToString("\n") { "${it.key}=${it.value}" }) }.onFailure { System.err.println("Clock not saved: $it") }
    }
}

interface ClockJobs {
    /** Minutes after midnight for the morning summary, or null when there should be none. */
    suspend fun summaryMinute(): Int?
    /** Once a day, also when there turns out to be nothing to say. */
    suspend fun summary(day: LocalDate)
    /** Every look, at least twice a minute: show the reminders whose time is in [span]. Returns true when there were any. */
    suspend fun reminders(span: Span): Boolean
    /** The date changed. */
    suspend fun newDay(day: LocalDate) {}
}

/** Runs [ClockJobs] at their times while the program runs. It looks at the wall clock often, so sleep and changes of clock or zone do no harm. */
class Clock(private val scope: CoroutineScope, private val now: () -> ZonedDateTime = ::systemNow) {
    private val lock = Mutex()
    private var before: ZonedDateTime? = null
    private var minuteBefore: Int? = null
    private var shownUntil: Long? = null

    /** Looks at once, so a summary that was missed today comes now. */
    fun start(memory: ClockMemory, jobs: ClockJobs): Job = scope.launch {
        while (isActive) { look(memory, jobs); delay(pause(now())) }
    }

    /** Looks now. The clock itself does this at least every 20 seconds. */
    suspend fun look(memory: ClockMemory, jobs: ClockJobs) = lock.withLock {
        val now = now()
        val today = now.toLocalDate()
        val last = before
        before = now
        if (last != null && last.toLocalDate() != today) safely { jobs.newDay(today) }

        val span = reminderSpan(now, shownUntil ?: memory.shownUntil, last)
        val until = maxOf(span.from, span.until)
        shownUntil = until
        var shown = true
        safely { shown = jobs.reminders(span) }
        // Not a file every 20 seconds. After a restart only the reminders that were shown must not come again.
        if (shown || abs(until - (memory.shownUntil ?: 0)) >= 10 * 60_000L) memory.shownUntil = until

        safely {
            val minute = jobs.summaryMinute()
            val changed = last != null && minute != minuteBefore
            minuteBefore = minute
            if (minute != null && summaryDue(now, minute, memory.lastDay)) {
                memory.lastDay = today
                // Someone who sets the time to one that has passed today means tomorrow.
                if (!changed) jobs.summary(today)
            }
        }
    }

    private suspend fun safely(block: suspend () -> Unit) {
        try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { System.err.println("Clock job failed"); e.printStackTrace() }
    }

    internal companion object {
        /** Until the next whole minute, but never long: a delay stands still while the computer sleeps. */
        fun pause(now: ZonedDateTime): Long = (60_000L - now.second * 1000L - now.nano / 1_000_000).coerceIn(1, 20_000)
    }
}

/** The time in the zone that the computer has now. Java itself keeps the zone from when the program started. */
fun systemNow(): ZonedDateTime {
    System.clearProperty("user.timezone")
    TimeZone.setDefault(null)
    return ZonedDateTime.now()
}
