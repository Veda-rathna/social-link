package io.github.vedarathna.sociallink.desktop.system

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalCoroutinesApi::class)
class ClockTest {
    @get:Rule val folder = TemporaryFolder()
    private val berlin = ZoneId.of("Europe/Berlin")
    private fun at(text: String, zone: ZoneId = berlin): ZonedDateTime = java.time.LocalDateTime.parse(text).atZone(zone)
    private fun ZonedDateTime.ms() = toInstant().toEpochMilli()

    private class Memory(override var lastDay: LocalDate? = null, override var shownUntil: Long? = null) : ClockMemory

    /** A computer whose clock runs with the test, and can sleep, be changed or travel. */
    private inner class World(val scope: TestScope, var start: ZonedDateTime, val memory: Memory = Memory(), var minute: Int? = 480) : ClockJobs {
        val log = ArrayList<String>()
        /** Local times of reminders. */
        val times = ArrayList<String>()
        private val made = scope.testScheduler.currentTime
        fun now(): ZonedDateTime = start.plus(scope.testScheduler.currentTime - made, ChronoUnit.MILLIS)
        val job = Clock(scope.backgroundScope, ::now).start(memory, this)
        fun pass(time: Duration) = scope.advanceTimeBy(time.toMillis() + 1)
        fun sleep(time: Duration) { start = start.plus(time) }
        fun travel(zone: ZoneId) { start = start.withZoneSameInstant(zone) }
        override suspend fun summaryMinute() = minute
        override suspend fun summary(day: LocalDate) { log += "summary $day" }
        override suspend fun reminders(span: Span): Boolean { val due = times.filter { at(it, now().zone).ms() in span }; due.forEach { log += "remind $it" }; return due.isNotEmpty() }
        override suspend fun newDay(day: LocalDate) { log += "day $day" }
    }

    @Test fun summaryRules() {
        val day = LocalDate.of(2026, 5, 4)
        assertFalse(summaryDue(at("2026-05-04T07:59:59"), 480, null))
        assertTrue(summaryDue(at("2026-05-04T08:00"), 480, null))
        assertTrue(summaryDue(at("2026-05-04T23:59"), 480, day.minusDays(1)))
        assertFalse(summaryDue(at("2026-05-04T08:00"), 480, day))
        assertFalse(summaryDue(at("2026-05-04T08:00"), 480, day.plusDays(1)))
        assertTrue("the clock was wrong once", summaryDue(at("2026-05-04T08:00"), 480, day.plusYears(4)))
        assertTrue(summaryDue(at("2026-05-04T00:00"), 0, null))
        // 02:30 does not exist on this day.
        assertTrue(summaryDue(at("2026-03-29T03:00"), 150, null))
    }

    @Test fun spanRules() {
        val now = at("2026-05-04T20:00"); val t = now.ms(); val hour = 3600_000L
        assertEquals(Span(t, t), reminderSpan(now, null))
        assertEquals(Span(t - hour, t), reminderSpan(now, t - hour))
        assertEquals(Span(t - 12 * hour, t), reminderSpan(now, t - 40 * hour))
        assertEquals(Span(t, t), reminderSpan(now, t + hour))
        assertEquals(Span(t + 2000, t), reminderSpan(now, t + 2000))
        assertTrue(t in Span(t - 1, t)); assertFalse(t in Span(t, t + 1))
    }

    @Test fun oneSummaryADay() = runTest {
        val w = World(this, at("2026-05-04T07:00"))
        w.pass(Duration.ofMinutes(59)); assertEquals(emptyList<String>(), w.log)
        w.pass(Duration.ofMinutes(1)); assertEquals(listOf("summary 2026-05-04"), w.log)
        w.pass(Duration.ofHours(48))
        assertEquals(listOf("summary 2026-05-04", "day 2026-05-05", "summary 2026-05-05", "day 2026-05-06", "summary 2026-05-06"), w.log)
    }

    @Test fun aMissedSummaryComesAfterSleepAndAtTheStart() = runTest {
        val w = World(this, at("2026-05-04T22:00"), Memory(LocalDate.of(2026, 5, 4)))
        w.pass(Duration.ofMinutes(1)); w.sleep(Duration.ofHours(16)); w.pass(Duration.ofSeconds(20))
        assertEquals(listOf("day 2026-05-05", "summary 2026-05-05"), w.log)
        val late = World(this, at("2026-05-04T15:00"), Memory(LocalDate.of(2026, 5, 3)))
        late.pass(Duration.ofSeconds(1)); assertEquals(listOf("summary 2026-05-04"), late.log)
        val again = World(this, at("2026-05-04T16:00"), late.memory)
        again.pass(Duration.ofHours(1)); assertEquals(emptyList<String>(), again.log)
    }

    @Test fun aNewTimeThatHasPassedMeansTomorrow() = runTest {
        val w = World(this, at("2026-05-04T15:00"), minute = null)
        w.pass(Duration.ofMinutes(5)); w.minute = 480; w.pass(Duration.ofMinutes(5))
        assertEquals(emptyList<String>(), w.log)
        w.pass(Duration.ofHours(17)); assertEquals(listOf("day 2026-05-05", "summary 2026-05-05"), w.log)
        val later = World(this, at("2026-05-04T15:00"), minute = null)
        later.pass(Duration.ofMinutes(5)); later.minute = 16 * 60; later.pass(Duration.ofHours(1))
        assertEquals(listOf("summary 2026-05-04"), later.log)
    }

    @Test fun remindersComeOnTimeAndOnce() = runTest {
        val w = World(this, at("2026-05-04T09:00:07"), minute = null)
        w.times += listOf("2026-05-04T08:00", "2026-05-04T09:30", "2026-05-04T21:00", "2026-05-05T03:00", "2026-05-05T10:00")
        w.pass(Duration.ofSeconds(29 * 60 + 52)); assertEquals(emptyList<String>(), w.log)
        w.pass(Duration.ofSeconds(1)); assertEquals(listOf("remind 2026-05-04T09:30"), w.log)
        // Saved, so a restart does not repeat it.
        assertTrue(w.memory.shownUntil!! >= at("2026-05-04T09:30").ms())
        w.log.clear(); w.sleep(Duration.ofHours(26)); w.pass(Duration.ofMinutes(1))
        assertEquals(listOf("day 2026-05-05", "remind 2026-05-05T03:00", "remind 2026-05-05T10:00"), w.log)
    }

    @Test fun changesOfTheClock() = runTest {
        val w = World(this, at("2026-05-04T09:29:30"), minute = null)
        w.times += "2026-05-04T09:30"
        w.pass(Duration.ofMinutes(1)); w.sleep(Duration.ofSeconds(-45)); w.pass(Duration.ofMinutes(2))
        assertEquals("a small correction repeats nothing", listOf("remind 2026-05-04T09:30"), w.log)
        w.sleep(Duration.ofHours(-3)); w.pass(Duration.ofMinutes(1))
        w.times += "2026-05-04T07:00"; w.pass(Duration.ofHours(1))
        assertEquals("remind 2026-05-04T07:00", w.log.last())
    }

    @Test fun flights() = runTest {
        val w = World(this, at("2026-05-04T13:00"), Memory(LocalDate.of(2026, 5, 4)))
        w.times += "2026-05-04T14:00"
        w.pass(Duration.ofMinutes(1)); w.travel(ZoneId.of("Asia/Kolkata")); w.pass(Duration.ofMinutes(1))
        assertEquals("14:00 was jumped over", listOf("remind 2026-05-04T14:00"), w.log)
        w.pass(Duration.ofMinutes(5)); assertEquals(1, w.log.size)
        // Early on the next day in India, a flight back to the day before brings no second summary.
        val back = World(this, at("2026-05-05T08:00", ZoneId.of("Asia/Kolkata")), Memory(LocalDate.of(2026, 5, 4)))
        back.pass(Duration.ofMinutes(1)); back.travel(ZoneId.of("America/Los_Angeles")); back.pass(Duration.ofMinutes(1))
        assertEquals(listOf("summary 2026-05-05", "day 2026-05-04"), back.log)
    }

    @Test fun aFailingJobDoesNotStopTheClock() = runTest {
        var looks = 0
        val jobs = object : ClockJobs {
            override suspend fun summaryMinute(): Int? = error("test")
            override suspend fun summary(day: LocalDate) {}
            override suspend fun reminders(span: Span): Boolean { looks++; error("test") }
        }
        val start = at("2026-05-04T13:00")
        Clock(backgroundScope) { start.plus(testScheduler.currentTime, ChronoUnit.MILLIS) }.start(Memory(), jobs)
        advanceTimeBy(60_001); assertEquals(4, looks)
    }

    @Test fun pausesAreShort() {
        assertEquals(20_000, Clock.pause(at("2026-05-04T13:00")))
        assertEquals(500, Clock.pause(at("2026-05-04T13:00:59.500")))
        assertEquals(1, Clock.pause(at("2026-05-04T13:00:59.999999999")))
    }

    @Test fun memoryIsKept() {
        val file = folder.root.resolve("clock")
        FileClockMemory(file).apply { assertNull(lastDay); assertNull(shownUntil); lastDay = LocalDate.of(2026, 5, 4); shownUntil = 5 }
        FileClockMemory(file).apply { assertEquals(LocalDate.of(2026, 5, 4), lastDay); assertEquals(5L, shownUntil); lastDay = null }
        assertNull(FileClockMemory(file).lastDay)
    }

    @Test fun systemTime() {
        val zone = ZoneId.systemDefault()
        assertEquals(zone, systemNow().zone); assertEquals(zone, ZoneId.systemDefault())
        assertTrue(Duration.between(systemNow(), ZonedDateTime.now()).abs() < Duration.ofSeconds(5))
    }
}
