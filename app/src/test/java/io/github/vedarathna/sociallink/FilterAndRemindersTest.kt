package io.github.vedarathna.sociallink

import kotlinx.datetime.TimeZone
import io.github.vedarathna.sociallink.time.*
import androidx.compose.ui.test.*
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.data.edit
import io.github.vedarathna.sociallink.rules.Rules
import io.github.vedarathna.sociallink.rules.TodayFilter
import io.github.vedarathna.sociallink.rules.TodayItem
import io.github.vedarathna.sociallink.ui.nav.Route
import io.github.vedarathna.sociallink.work.reminderPlan
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlinx.datetime.LocalDate

/** The filter and "clear all" on Today, reminders, notes, and the + menu. */
class FilterAndRemindersTest : ScreenTest() {
    private fun reminder(id: String, title: String, date: LocalDate, time: String = "", vararg people: String) =
        JsonObject(emptyMap()).edit("id" to id, "kind" to "event", "reminder" to true, "title" to title, "date" to date, "time" to time, "people" to people.toList(), "remind" to "0")
    private fun withReminders() = Sample.items().also {
        it["n1"] = reminder("n1", "Send Arun the flat papers", TODAY, "16:00", "arun")
        it["n2"] = reminder("n2", "Return Priya's book", TODAY.minusDays(2), "", "priya")
        it["n3"] = reminder("n3", "Order the cake for Meena", TODAY.plusDays(3), "10:00", "meena")
    }
    private fun data() = app.repo.snapshot.value!!
    private fun settle() { rule.waitForIdle(); Thread.sleep(250); rule.waitForIdle() }
    private fun choose(name: String) { rule.onNodeWithContentDescription("Choose what to show").performClick(); settle(); rule.onNode(hasText(name) and hasClickAction() and hasAnyAncestor(isPopup())).performClick(); settle() }

    @Test fun menuAndEachFilter() {
        open(container = testContainer(Start(withReminders()))); shot("today_reminder")
        rule.onNodeWithContentDescription("Choose what to show").performClick(); settle(); shot("filter_menu")
        rule.onNode(hasText("Birthdays and dates") and hasAnyAncestor(isPopup())).performClick(); settle(); shot("filter_birthdays")
        rule.onNodeWithText("Selvi Raman turns", substring = true).assertExists(); rule.onNodeWithText("Dinner with friends").assertDoesNotExist()
        choose("Events"); shot("filter_events"); rule.onNodeWithText("Tea with John").assertExists()
        choose("Reminders"); shot("filter_reminders")
        rule.onNodeWithText("Return Priya's book").assertExists(); rule.onNodeWithText("Order the cake for Meena").assertExists()
        choose("Reconnect"); shot("filter_reconnect")
        rule.onNodeWithContentDescription("Show everything", useUnmergedTree = true).performClick(); settle()
        rule.onNodeWithText("Selvi Raman turns", substring = true).assertExists()
    }

    @Test fun clearAllAndUndo() {
        open(container = testContainer(Start(withReminders())))
        choose("Clear all"); shot("clear_all")
        rule.onNode(hasText("Clear all") and hasClickAction()).performClick(); settle()
        rule.onNodeWithText("Nothing to do today").assertExists(); shot("cleared")
        assertTrue("A later day stays", Rules(data(), TODAY).comingUp().any { it.key == "re|n3" })
        rule.onNodeWithText("Undo").performClick(); settle()
        assertEquals("One undo brings everything back", "", data().event("n1")!!.status)
        assertNull(data().catchUpState("priya"))
    }

    @Test fun clearOnlyTouchesTheChosenKind() {
        open(container = testContainer(Start(withReminders())))
        choose("Reminders"); choose("Clear all"); rule.onNode(hasText("Clear all") and hasClickAction()).performClick(); settle()
        assertEquals("met", data().event("n2")!!.status)
        assertEquals("", data().event("n3")!!.status)
        assertTrue(Rules(data(), TODAY).dueNow(TodayFilter.EVENTS).isNotEmpty())
    }

    @Test fun addMenu() {
        open(); rule.onNodeWithContentDescription("Add").performClick(); settle(); shot("add_menu_all")
        rule.onNodeWithText("Scan a visiting card").performClick(); settle(); shot("scan_sheet")
    }

    @Test fun addMenuOnAPerson() { open(Route.Person("arun")); rule.onNodeWithContentDescription("Add").performClick(); settle(); shot("add_menu_person") }

    @Test fun noteWithReminder() {
        open(Route.Person("arun")); rule.onNodeWithContentDescription("Add").performClick(); settle()
        rule.onNodeWithText("Add a note about Arun").performClick(); settle()
        rule.onNode(hasText("Note") and hasSetTextAction()).performTextInput("Wants a contact for a good electrician")
        rule.onNodeWithText("Remind me about this").performClick(); settle(); shot("note_sheet")
        rule.onNode(hasText("Save")).performScrollTo().performClick(); settle(); shot("person_notes")
        assertEquals("Moving to a new flat in March.\n22 Dec 2026: Wants a contact for a good electrician", data().contact("arun")!!.notes)
        val r = data().events.single { it.reminder }
        assertEquals(TODAY.plusDays(1), r.date); assertEquals(listOf("arun"), r.people)
    }

    @Test fun newReminder() {
        open(Route.EditReminder(listOf("meena")))
        rule.onNode(hasText("Remind me to") and hasSetTextAction()).performTextInput("Book the hall"); rule.onNodeWithText("Next week").performClick(); settle(); shot("reminder_new")
        rule.onNodeWithText("Save").performClick(); settle()
        val r = data().events.single { it.reminder }
        assertEquals("Book the hall", r.title); assertEquals(LocalDate(2026, 12, 28), r.date)
    }

    @Test fun editReminder() { open(Route.EditEvent("n1"), container = testContainer(Start(withReminders()))); shot("reminder_edit"); rule.onNodeWithText("Mark as done").performClick(); settle(); assertEquals("met", data().event("n1")!!.status) }

    @Test fun newPersonHasScan() { open(Route.EditPerson()); shot("person_new_scan") }
    @Test fun largeFont() { RuntimeEnvironment.setFontScale(2f); open(container = testContainer(Start(withReminders()))); shot("reminder_large"); rule.onNodeWithContentDescription("Add").performClick(); settle(); shot("add_menu_large") }
    @Config(qualifiers = "w1000dp-h700dp") @Test fun tablet() { open(container = testContainer(Start(withReminders()))); rule.onNodeWithContentDescription("Choose what to show").performClick(); settle(); shot("filter_tablet") }

    @Test fun remindersAreNotEvents() {
        val r = Rules(Snapshot(withReminders().values), TODAY)
        assertEquals(listOf("re|n2", "re|n1"), r.dueReminders().map { it.key })
        assertTrue(r.missed().none { it is TodayItem.MissedEvent && it.event.reminder })
        assertTrue(r.dueEvents().none { it.event.reminder })
        assertTrue("Reminder: Send Arun the flat papers at 16:00" in r.morningLines())
        assertTrue(r.morningLines().none { it.startsWith("Did \"Return") })
        assertEquals(listOf("re|n3"), r.ahead(TodayFilter.REMINDERS).map { it.key })
    }

    @Test fun alarmPlan() {
        val zone = TimeZone.of("Asia/Kolkata"); val s = Snapshot(withReminders().values)
        fun at(day: Int, h: Int, m: Int = 0) = LocalDate(2026, 12, day).millisAt(kotlinx.datetime.LocalTime(h, m), zone)
        reminderPlan(s, zone, at(22, 9), at(22, 9)).let { assertTrue(it.now.isEmpty()); assertEquals(at(22, 16), it.next) }
        reminderPlan(s, zone, at(22, 9), at(22, 16)).let { assertEquals(listOf("n1"), it.now.map { e -> e.id }); assertEquals(at(25, 10), it.next) }
        assertTrue("Not twice", reminderPlan(s, zone, at(22, 16), at(22, 16, 5)).now.isEmpty())
        assertTrue("Too old after a long time off", reminderPlan(s, zone, at(22, 9), at(23, 9)).now.isEmpty())
    }
}
