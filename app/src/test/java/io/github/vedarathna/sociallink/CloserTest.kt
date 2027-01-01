package io.github.vedarathna.sociallink

import android.os.Looper
import androidx.compose.ui.test.*
import org.robolectric.Shadows.shadowOf
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.time.*
import io.github.vedarathna.sociallink.ui.AppRoot
import io.github.vedarathna.sociallink.ui.nav.Route
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.annotation.Config

/** The next step after a talk, what to know before one, messages, details, own categories, breaks, duplicates, the year and the PIN, on the screen. */
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class CloserTest : ScreenTest() {
    private val s get() = app.repo.snapshot.value!!
    private fun settle() { rule.waitForIdle(); Thread.sleep(250); rule.waitForIdle() }
    private fun tap(text: String, scroll: Boolean = false) { rule.onAllNodesWithText(text).onLast().also { if (scroll) it.performScrollTo() }.performClick(); settle() }
    private fun box(label: String) = rule.onNode(hasSetTextAction() and hasText(label))
    private fun type(label: String, value: String) { box(label).performScrollTo(); box(label).performTextInput(value); settle() }
    private fun find(text: String) { rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text)); settle() }
    private fun rec(id: String, kind: String, vararg f: Pair<String, Any?>) = id to JsonObject(emptyMap()).edit("id" to id, "kind" to kind, *f)
    private fun waitFor(what: () -> Boolean) { rule.waitUntil(5000) { shadowOf(Looper.getMainLooper()).idle(); what() }; settle() }

    @Test fun promiseWhileLogging() {
        open(Route.People, Route.Person("arun")); settle()
        val before = s.interactions.size
        tap("Log")
        tap("Plan the next step", scroll = true); tap("I promised", scroll = true); type("What to do", "Send the photos"); shot("closer_log")
        tap("Save")
        waitFor { s.interactions.size == before + 1 }
        val e = s.events.single { it.title == "Send the photos" }
        assertEquals(Triple("me", TODAY.plusDays(1), listOf("arun")), Triple(e.promise, e.date, e.people)); assertTrue(e.reminder)
        tap("Undo"); waitFor { s.interactions.size == before }; assertTrue(s.events.none { it.title == "Send the photos" })
    }
    @Test fun briefAndMessage() {
        open(Route.People, Route.Person("arun")); settle()
        tap("Before you talk"); rule.onNodeWithText("Last talks").assertIsDisplayed(); shot("closer_brief")
        rule.onNodeWithText("Open profile").performClick(); settle()
        tap("Write a message"); tap("Playful"); shot("closer_message")
        rule.onNode(hasSetTextAction() and hasText("Hey Arun!", substring = true)).assertExists()
        // The other languages are not offered yet.
        rule.onNodeWithText("தமிழ்").assertDoesNotExist()
        waitFor { runBlocking { app.repo.phone.first().tone } == "playful" }
    }
    @Test fun moreDetails() {
        open(Route.People, Route.EditPerson("arun")); settle()
        if (rule.onAllNodesWithText("Add another number").fetchSemanticsNodes().isEmpty()) tap("More details", scroll = true)
        tap("Add another number", scroll = true); type("Label", "Office"); type("Company", "Acme")
        rule.onAllNodes(hasSetTextAction() and hasText("Phone")).onLast().performTextInput("044 2345 6789"); settle(); shot("closer_edit")
        tap("Save"); waitFor { s.contact("arun")!!.company == "Acme" }
        assertEquals(listOf(Labelled("Office", "044 2345 6789")), s.contact("arun")!!.morePhones)
    }
    @Test fun ownCategory() {
        open(Route.More, Route.CategorySettings); settle(); shot("closer_categories")
        find("Add a category"); tap("Add a category"); type("Name", "Chess club"); shot("closer_category"); tap("Save")
        waitFor { s.settings.ownCats.singleOrNull()?.label == "Chess club" }
        assertEquals(30, s.settings.keepDays(s.settings.ownCats[0]))
        find("Reset to default"); rule.onAllNodesWithText("Chess club").onFirst().performClick(); settle(); shot("closer_category_edit"); tap("Delete", scroll = true); waitFor { s.settings.ownCats.isEmpty() }
    }
    @Test fun breakOnToday() {
        open(container = testContainer(Start(Sample.items()))); settle()
        runBlocking { app.actions.pause(TODAY, TODAY.plusDays(5)) }; settle()
        find("End the break"); shot("closer_break"); tap("End the break"); waitFor { s.settings.pauseTo == null }
    }
    @Test fun duplicatesMergeAndUndo() {
        val items = Sample.items(); val phone = Snapshot(items.values.toList()).contact("arun")!!.phone
        items += rec("twin", "contact", "name" to "Arun (office)", "phone" to phone, "city" to "Salem")
        open(Route.More, Route.Duplicates, container = testContainer(Start(items))); settle(); shot("closer_twins")
        tap("Merge"); waitFor { s.contact("twin") == null }; rule.onNodeWithText("No duplicates").assertIsDisplayed()
        tap("Undo"); waitFor { s.contact("twin") != null }
        tap("Not the same"); waitFor { s.settings.notSame.isNotEmpty() }; assertNotNull(s.contact("twin"))
    }
    @Test fun year() { open(Route.More, Route.YearReview(2026)); settle(); rule.onNodeWithText("You talked to most").assertExists(); shot("closer_year") }
    @Test fun goalIsOfferedAndChanged() {
        val items = Sample.items()
        items += rec("slow", "contact", "name" to "Slow Sam", "keep" to "5", "phone" to "98400 55555")
        for (i in 0..6) items += rec("slow$i", "inter", "type" to "call", "date" to TODAY.minusDays(3 + i * 20), "people" to listOf("slow"))
        open(Route.People, Route.Person("slow"), container = testContainer(Start(items))); settle(); shot("closer_goal")
        tap("Aim for every 20 days"); waitFor { s.contact("slow")!!.json["keep"].toString() == "\"20\"" }
    }
    @Test fun repeatingAsksWhichOnes() {
        val items = Sample.items()
        open(Route.Calendar, container = testContainer(Start(items)))
        runBlocking { app.actions.saveEvent(newItem("event", "e", "id" to "walk", "title" to "Walk", "date" to TODAY, "repeat" to "weekly"), true) }
        assertEquals(13, s.events.count { it.series == "walk" })
        val third = s.events.filter { it.series == "walk" }.sortedBy { it.date }[2]
        runBlocking { app.actions.saveEventAndLater(third, third.with("title" to "Run")) }
        val now = s.events.filter { it.title == "Run" || it.title == "Walk" }.sortedBy { it.date }
        assertEquals(listOf("Walk", "Walk", "Run", "Run"), now.take(4).map { it.title }); assertEquals("one a week", now.size, now.map { it.date }.distinct().size)
        runBlocking { app.actions.topUp() }; assertEquals(now.size, s.events.count { it.title == "Run" || it.title == "Walk" })
    }
    @Test fun repeatingDeleteAllLater() {
        val walk = JsonObject(emptyMap()).edit("id" to "walk", "kind" to "event", "title" to "Walk", "date" to TODAY, "repeat" to "weekly", "series" to "walk")
        val items = Sample.items(); items["walk"] = walk; io.github.vedarathna.sociallink.rules.newSeries(walk, "weekly", TODAY, TODAY).forEach { items[it.str("id")] = it }
        open(Route.Calendar, Route.EditEvent("walk_" + TODAY.plusDays(7)), container = testContainer(Start(items))); settle()
        tap("Delete event", scroll = true); shot("closer_which"); tap("This and all later")
        waitFor { s.events.count { it.title == "Walk" } == 1 }; assertTrue(s.series.single().ended)
    }
    @Test fun lockOnAndOpen() {
        open(Route.More, Route.Lock); settle()
        type("New PIN", "2580"); type("The same PIN again", "2580"); shot("closer_lock_settings"); tap("Turn on")
        waitFor { runBlocking { app.repo.phone.first().lock.isNotEmpty() } }; rule.onNodeWithText("Turn off").assertExists()
    }
    @Test fun lockedAtTheStart() {
        val record = runBlocking { testContainer().let { it.lock.setPin("2580"); it.repo.phone.first().lock } }
        app = testContainer(Start(Sample.items())) { it.copy(lock = record) }
        rule.setContent { AppRoot(app) }; settle(); shot("closer_locked")
        rule.onNodeWithText("Today").assertDoesNotExist()
        type("PIN", "1111"); tap("Open"); waitFor { rule.onAllNodesWithText("That PIN is not right.").fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(hasSetTextAction()).performTextInput("2580"); settle(); tap("Open")
        waitFor { rule.onAllNodesWithText("Today").fetchSemanticsNodes().isNotEmpty() }
    }
    @Test fun backupAsksForAPassword() { open(Route.More, Route.YourData); settle(); find("Save backup file"); tap("Save backup file"); shot("closer_password"); rule.onNodeWithText("Save without a password").assertExists() }
    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 2f) fun smallAndLarge() { open(Route.More, Route.Lock); settle(); shot("closer_lock_small") }
    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 2f) fun briefSmall() { open(Route.People, Route.Person("arun")); settle(); shot("closer_person_small") }
    @Test fun crashIsAskedAboutOnce() {
        app = testContainer(Start(Sample.items())); app.platform.crashes!!.write("Social Link 1, Android 16\nIllegalStateException")
        rule.setContent { AppRoot(app) }; waitFor { rule.onAllNodesWithText("Send report").fetchSemanticsNodes().isNotEmpty() }; shot("closer_crash")
        tap("Not now"); assertNull(app.platform.crashes!!.read())
    }
}
