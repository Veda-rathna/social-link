package io.github.vedarathna.sociallink

import io.github.vedarathna.sociallink.data.PhoneSettings
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.data.edit
import io.github.vedarathna.sociallink.time.plusDays
import io.github.vedarathna.sociallink.time.withYear
import io.github.vedarathna.sociallink.work.NotificationCategory
import io.github.vedarathna.sociallink.work.notificationsAhead
import io.github.vedarathna.sociallink.work.widgetAhead
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AheadTest {
    private val today = LocalDate(2026, 12, 24)
    private val now = LocalDateTime(2026, 12, 24, 9, 0)
    private val on = PhoneSettings(welcomeDone = true)
    private fun item(id: String, kind: String, vararg f: Pair<String, Any?>) = JsonObject(emptyMap()).edit("id" to id, "kind" to kind, *f)
    private fun person(id: String, name: String, birthday: LocalDate? = null, phone: String = "98400 11111") =
        item(id, "contact", "name" to name, "cats" to listOf("friend"), "cat" to "friend", "phone" to phone, "keep" to "0", "birthday" to birthday?.toString().orEmpty())
    private fun reminder(id: String, day: LocalDate, time: String) = item(id, "event", "title" to "Pay $id", "date" to day.toString(), "time" to time, "reminder" to true)

    @Test fun birthdayComesOnItsMorning() {
        val s = Snapshot(listOf(person("a", "Arun Kumar", today.plusDays(3).withYear(1996))))
        val b = notificationsAhead(s, on, now).single { it.category == NotificationCategory.BIRTHDAY }
        assertEquals(LocalDateTime(2026, 12, 27, 8, 0), b.at)
        assertEquals("person/a", b.target); assertEquals("bday", b.dateKey); assertEquals("a|bday|2026", b.doneKey); assertTrue(b.canContact)
        assertTrue("Arun Kumar" in b.title)
    }

    @Test fun namesStayHiddenUnlessAllowed() {
        val s = Snapshot(listOf(person("a", "Arun Kumar", today.plusDays(3).withYear(1996))))
        assertTrue(notificationsAhead(s, on, now).all { it.hidden != null && "Arun" !in it.hidden!! })
        assertNull(notificationsAhead(s, on.copy(namesOnLockScreen = true), now).first().hidden)
    }

    @Test fun timedReminderComesOnTimeAndPastOnesDoNot() {
        val s = Snapshot(listOf(reminder("early", today, "08:30"), reminder("later", today, "18:30")))
        val timed = notificationsAhead(s, on, now).filter { it.category == NotificationCategory.REMINDER }
        assertEquals(listOf("event:later"), timed.map { it.id })
        assertEquals(LocalDateTime(2026, 12, 24, 18, 30), timed[0].at)
    }

    @Test fun farReminderIsNotPushedOut() {
        val people = (0 until 200).map { person("p$it", "Person $it", today.plusDays(it % 28).withYear(1990)) }
        val list = notificationsAhead(Snapshot(people + reminder("far", today.plusDays(300), "10:00")), on, now)
        assertEquals(64, list.size)
        assertEquals("event:far", list.last().id)
        assertEquals(list.size, list.map { it.id }.distinct().size)
        assertEquals(list.sortedBy { it.at }, list)
    }

    @Test fun nothingWhenOffOrNotStarted() {
        val s = Snapshot(listOf(reminder("later", today, "18:30")))
        assertTrue(notificationsAhead(s, on.copy(remindersOn = false), now).isEmpty())
        assertTrue(notificationsAhead(s, PhoneSettings(), now).isEmpty())
    }

    @Test fun widgetHasTheComingDays() {
        val s = Snapshot(listOf(person("a", "Arun Kumar", today.withYear(1996))))
        val file = Json.parseToJsonElement(widgetAhead(s, on, today)).jsonObject
        val days = file["days"]!!.jsonArray.map { it.jsonObject }
        assertEquals(14, days.size)
        assertEquals("2026-12-24", days[0]["date"]!!.jsonPrimitive.content)
        val line = days[0]["lines"]!!.jsonArray.single().jsonObject
        assertEquals("Arun Kumar", line["text"]!!.jsonPrimitive.content); assertEquals("person/a", line["target"]!!.jsonPrimitive.content)
    }

    @Test fun widgetShowsNoNamesBeforeTheStart() {
        val s = Snapshot(listOf(person("a", "Arun Kumar", today.withYear(1996))))
        val text = widgetAhead(s, PhoneSettings(), today)
        assertTrue("Arun" !in text); assertTrue("\"days\":[]" in text)
    }
}
