package io.github.vedarathna.sociallink.desktop.files

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class CalendarFilesTest {
    private val india = ZoneId.of("Asia/Kolkata")
    private fun day(s: String) = LocalDate.parse(s)
    private fun ics(body: String) = "BEGIN:VCALENDAR\r\nVERSION:2.0\r\n" + body.trimIndent().replace("\n", "\r\n") + "\r\nEND:VCALENDAR\r\n"
    private fun event(lines: String) = "BEGIN:VEVENT\nUID:u1\n" + lines.trimIndent() + "\nEND:VEVENT"
    private fun read(body: String, from: String = "2026-01-01", to: String = "2026-12-31", zone: ZoneId = india) = readCalendar(ics(body), day(from), day(to), zone)
    private fun days(rule: String, start: String = "20260105", from: String = "2026-01-01", to: String = "2026-12-31") =
        read(event("DTSTART;VALUE=DATE:$start\nRRULE:$rule"), from, to).map { it.start.toString() }

    @Test fun timedEventWithGuestsAndFolding() {
        val e = read("""
            BEGIN:VEVENT
            UID:abc@google.com
            DTSTART:20260310T130000Z
            DTEND:20260310T140000Z
            SUMMARY:Lunch with Meera\, at the
              usual place
            LOCATION:MG Road\; Bengaluru
            DESCRIPTION:One\nTwo
            ORGANIZER;CN=Me:mailto:me@example.com
            ATTENDEE;CN="Nair: Meera";PARTSTAT=ACCEPTED:mailto:meera@example.com
            BEGIN:VALARM
            DESCRIPTION:not this
            END:VALARM
            END:VEVENT
        """).single()
        assertEquals("Lunch with Meera, at the usual place", e.title)
        assertEquals("MG Road; Bengaluru", e.place)
        assertEquals("One\nTwo", e.description)
        assertEquals("18:30", e.time); assertEquals("19:30", e.endTime)
        assertEquals(day("2026-03-10"), e.start); assertEquals(e.start, e.end)
        assertEquals(listOf("me@example.com", "meera@example.com"), e.emails)
        assertEquals(Instant.parse("2026-03-10T13:00:00Z").toEpochMilli(), e.begin)
    }

    @Test fun wholeDaysAndMidnight() {
        val e = read(event("DTSTART;VALUE=DATE:20260501\nDTEND;VALUE=DATE:20260504")).single()
        assertEquals("", e.time); assertEquals(day("2026-05-03"), e.end)
        assertEquals(Instant.parse("2026-05-01T00:00:00Z").toEpochMilli(), e.begin)
        val night = read(event("DTSTART:20260501T220000\nDURATION:PT2H")).single()
        assertEquals(night.start, night.end); assertEquals("00:00", night.endTime)
        // The last day still counts when only it is in the range.
        assertEquals(1, read(event("DTSTART;VALUE=DATE:20251230\nDURATION:P1W")).size)
    }

    @Test fun cancelledAndDeclined() {
        assertTrue(read(event("DTSTART:20260501T100000Z\nSTATUS:CANCELLED")).isEmpty())
        val body = event("DTSTART:20260501T100000Z\nATTENDEE;PARTSTAT=DECLINED:mailto:Me@Example.com")
        assertEquals(1, read(body).size)
        assertTrue(read("X-WR-CALNAME:me@example.com\n$body").isEmpty())
        assertTrue(readCalendar(ics(body), day("2026-01-01"), day("2026-12-31"), india, setOf("me@example.com")).isEmpty())
    }

    @Test fun daylightSavingKeepsTheClockTime() {
        val berlin = event("DTSTART;TZID=Europe/Berlin:20260327T090000\nRRULE:FREQ=DAILY;COUNT=4")
        assertEquals(listOf("09:00", "09:00", "09:00", "09:00"), read(berlin, zone = ZoneId.of("Europe/Berlin")).map { it.time })
        // Seen from India the time moves when Europe changes its clocks.
        assertEquals(listOf("13:30", "13:30", "12:30", "12:30"), read(berlin).map { it.time })
        val windows = event("DTSTART;TZID=\"W. Europe Standard Time\":20260327T090000")
        assertEquals("13:30", read(windows).single().time)
        // 02:30 does not exist on that night, so it moves forward.
        assertEquals("03:30", read(event("DTSTART;TZID=America/New_York:20260308T023000"), zone = ZoneId.of("America/New_York")).single().time)
    }

    @Test fun ownTimeZoneFromTheFile() {
        val zone = """
            BEGIN:VTIMEZONE
            TZID:Custom Zone
            BEGIN:STANDARD
            DTSTART:19701025T030000
            TZOFFSETFROM:+0200
            TZOFFSETTO:+0100
            RRULE:FREQ=YEARLY;BYMONTH=10;BYDAY=-1SU
            END:STANDARD
            BEGIN:DAYLIGHT
            DTSTART:19700329T020000
            TZOFFSETFROM:+0100
            TZOFFSETTO:+0200
            RRULE:FREQ=YEARLY;BYMONTH=3;BYDAY=-1SU
            END:DAYLIGHT
            END:VTIMEZONE
        """.trimIndent()
        fun at(date: String) = read("$zone\n" + event("DTSTART;TZID=Custom Zone:${date}T090000"), zone = ZoneId.of("UTC")).single().time
        assertEquals("08:00", at("20260115"))
        assertEquals("07:00", at("20260715"))
        assertEquals("08:00", at("20261115"))
    }

    @Test fun rules() {
        assertEquals(listOf("2026-01-05", "2026-01-07", "2026-01-09"), days("FREQ=DAILY;INTERVAL=2;COUNT=3"))
        assertEquals(listOf("2026-01-05", "2026-01-08", "2026-01-19", "2026-01-22"), days("FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,TH;COUNT=4"))
        assertEquals(listOf("2026-01-12", "2026-02-09", "2026-03-09"), days("FREQ=MONTHLY;BYDAY=2MO;COUNT=3", "20260112"))
        // The start counts even when the rule would not give it.
        assertEquals(listOf("2026-01-05", "2026-01-12", "2026-02-09"), days("FREQ=MONTHLY;BYDAY=2MO;COUNT=3"))
        assertEquals(listOf("2026-01-31", "2026-02-28", "2026-03-31"), days("FREQ=MONTHLY;BYMONTHDAY=-1;COUNT=3", "20260131"))
        assertEquals(listOf("2026-01-31", "2026-03-31", "2026-05-31"), days("FREQ=MONTHLY;COUNT=3", "20260131"))
        assertEquals(listOf("2026-01-30", "2026-02-27", "2026-03-31"), days("FREQ=MONTHLY;BYDAY=MO,TU,WE,TH,FR;BYSETPOS=-1;COUNT=3", "20260130"))
        assertEquals(listOf("2026-11-26"), days("FREQ=YEARLY;BYMONTH=11;BYDAY=4TH", "20251127"))
        assertEquals(listOf("2026-12-28"), days("FREQ=YEARLY;BYDAY=-1MO", "20251229"))
        assertEquals(listOf("2026-01-05", "2026-01-06", "2026-01-07"), days("FREQ=DAILY;UNTIL=20260107"))
        assertEquals(listOf("2026-02-13", "2026-03-13", "2026-11-13"), days("FREQ=MONTHLY;BYMONTHDAY=13;BYDAY=FR", "20260213"))
        // RFC 5545's example of what the week's first day changes.
        val monday = days("FREQ=WEEKLY;INTERVAL=2;COUNT=4;BYDAY=TU,SU;WKST=MO", "19970805", "1997-01-01", "1997-12-31")
        val sunday = days("FREQ=WEEKLY;INTERVAL=2;COUNT=4;BYDAY=TU,SU;WKST=SU", "19970805", "1997-01-01", "1997-12-31")
        assertEquals(listOf("1997-08-05", "1997-08-10", "1997-08-19", "1997-08-24"), monday)
        assertEquals(listOf("1997-08-05", "1997-08-17", "1997-08-19", "1997-08-31"), sunday)
    }

    @Test fun leapDaysAndOldSeries() {
        assertEquals(listOf("2024-02-29", "2028-02-29"), days("FREQ=YEARLY", "20240229", "2024-01-01", "2028-12-31"))
        assertEquals(listOf("2025-02-28", "2026-02-28", "2027-02-28", "2028-02-29"), days("FREQ=YEARLY;BYMONTH=2;BYMONTHDAY=-1", "20240229", "2025-01-01", "2028-12-31"))
        assertEquals(listOf("2026-06-01"), days("FREQ=DAILY", "19000101", "2026-06-01", "2026-06-01"))
    }

    @Test fun exceptionsExtraDaysAndChangedTimes() {
        val body = """
            BEGIN:VEVENT
            UID:s
            DTSTART;TZID=Asia/Kolkata:20260105T100000
            DTEND;TZID=Asia/Kolkata:20260105T110000
            RRULE:FREQ=WEEKLY;COUNT=5
            EXDATE;TZID=Asia/Kolkata:20260112T100000
            RDATE;TZID=Asia/Kolkata:20260304T100000
            SUMMARY:Class
            END:VEVENT
            BEGIN:VEVENT
            UID:s
            RECURRENCE-ID:20260119T043000Z
            DTSTART;TZID=Asia/Kolkata:20260121T120000
            SUMMARY:Class moved
            END:VEVENT
            BEGIN:VEVENT
            UID:s
            RECURRENCE-ID;TZID=Asia/Kolkata:20260126T100000
            DTSTART;TZID=Asia/Kolkata:20260126T100000
            STATUS:CANCELLED
            END:VEVENT
        """
        assertEquals(listOf("2026-01-05 Class", "2026-01-21 Class moved", "2026-02-02 Class", "2026-03-04 Class"), read(body).map { "${it.start} ${it.title}" })
        // A time moved into the range from outside it is found.
        assertEquals("Class moved", read(body, "2026-01-21", "2026-01-21").single().title)
    }

    @Test(timeout = 20_000) fun hostileInput() {
        assertTrue(readCalendar("nonsense\u0000:::\nBEGIN:VEVENT\n", day("2026-01-01"), day("2026-12-31"), india).isEmpty())
        assertEquals(1, read(event("DTSTART:99999999T999999\nSUMMARY:bad") + "\n" + event("DTSTART;VALUE=DATE:20260101")).size)
        assertEquals(1, days("FREQ=SECONDLY").size)
        assertEquals(1, days("FREQ=MONTHLY;BYMONTHDAY=99").size)
        assertEquals(1, days("FREQ=YEARLY;BYMONTH=2;BYMONTHDAY=30", "20260105").size)
        assertEquals(1, days("FREQ=DAILY;INTERVAL=999999999;COUNT=999999999").size)
        val many = (1..3000).joinToString("\n") { "BEGIN:VEVENT\nUID:$it\nDTSTART;VALUE=DATE:19000101\nRRULE:FREQ=DAILY;COUNT=2000000000\nEND:VEVENT" }
        assertTrue(read(many).size <= 20_000)
        assertTrue(readCalendar(ics(event("DTSTART;VALUE=DATE:20260101\nRRULE:FREQ=DAILY")), LocalDate.MIN, LocalDate.MAX, india).size <= 20_000)
        read("BEGIN:X\n".repeat(100_000))
        read(event("DTSTART:20260101T000000Z\nSUMMARY:a" + "\n b".repeat(300_000)))
    }

    @Test fun writerIsFoldedEscapedAndReadsBack() {
        val title = "Meera's birthday; cake, \\ candles " + "नमस्ते 🎂 ".repeat(12)
        val text = writeCalendar(
            listOf(
                CalendarItem("c1:bday", title, day("2026-02-28"), "", "Home, Pune", "Born in 1992\nAdded by Social Link\nsociallink:c1:bday", "FREQ=YEARLY;BYMONTH=2;BYMONTHDAY=-1"),
                CalendarItem("e2", "Coffee", day("2026-03-29"), "18:30", "", "", ""),
            ),
            india, Instant.parse("2026-01-02T03:04:05Z"),
        )
        assertTrue(text.startsWith("BEGIN:VCALENDAR\r\nVERSION:2.0\r\n"))
        assertTrue(text.endsWith("END:VCALENDAR\r\n"))
        assertFalse(text.replace("\r\n", "").contains('\n'))
        for (line in text.split("\r\n")) assertTrue(line, line.toByteArray().size <= 75)
        assertTrue("DTSTART;VALUE=DATE:20260228\r\nDTEND;VALUE=DATE:20260301" in text)
        assertTrue("DTSTART:20260329T130000Z\r\nDTEND:20260329T140000Z" in text)
        assertTrue("DTSTAMP:20260102T030405Z" in text)
        val back = readCalendar(text, day("2026-01-01"), day("2027-12-31"), india)
        assertEquals(listOf("c1:bday@sociallink", "e2@sociallink", "c1:bday@sociallink"), back.map { it.uid })
        assertEquals(title.trim(), back[0].title)
        assertEquals("Home, Pune", back[0].place)
        assertTrue(back[0].description.endsWith("sociallink:c1:bday"))
        assertEquals("18:30", back[1].time)
        assertEquals(day("2027-02-28"), back[2].start)
    }
}
