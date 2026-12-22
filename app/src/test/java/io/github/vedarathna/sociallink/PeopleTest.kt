package io.github.vedarathna.sociallink

import androidx.compose.ui.test.*
import io.github.vedarathna.sociallink.data.edit
import io.github.vedarathna.sociallink.ui.nav.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class PeopleTest : ScreenTest() {
    private val data get() = app.repo.snapshot.value!!
    private fun settle() { rule.waitForIdle(); Thread.sleep(200); rule.waitForIdle() }
    /** Actions run on the main looper, so it is drained between checks. */
    private fun until(check: () -> Boolean) {
        repeat(25) { settle(); if (check()) return }
        assertTrue("Still not true", check())
    }
    private fun tap(text: String) { rule.onAllNodesWithText(text).onLast().performClick(); settle() }
    private fun tapIcon(label: String) { rule.onNodeWithContentDescription(label).performClick(); settle() }

    @Test fun list() { open(Route.People); shot("people_list") }

    @Test fun searchAndRecent() {
        open(Route.People)
        tapIcon("Search")
        shot("people_search")
        rule.onNodeWithTag("search").performTextInput("madurai"); settle()
        tap("Meena Lakshmi")
        until { rule.onAllNodesWithText("since you talked", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Back").performClick(); settle()
        rule.onNodeWithTag("search").performTextClearance(); rule.onNodeWithTag("search").performClick(); settle()
        shot("people_search_recent")
    }

    @Test fun readySearch() {
        open(Route.People)
        tapIcon("Search")
        tap("No birthday saved")
        rule.onNodeWithText("Ravi Shankar").assertExists()
        rule.onNodeWithText("Arun Kumar").assertDoesNotExist()
        shot("people_ready")
    }

    @Test fun filter() {
        open(Route.People)
        tapIcon("Filter and sort")
        shot("people_filter")
        tap("College"); tap("Longest since you talked"); rule.onNode(hasText("Show ", substring = true) and hasClickAction()).performClick(); rule.waitForIdle()
        rule.onNodeWithText("Meena Lakshmi").assertDoesNotExist()
        shot("people_filtered")
    }

    /** Everyone is reachable when a group is longer than what it first shows. */
    @Test fun longGroupOpens() {
        val many = LinkedHashMap(Sample.items()); (1..19).forEach { n -> many["x$n"] = kotlinx.serialization.json.JsonObject(emptyMap()).edit("id" to "x$n", "kind" to "contact", "name" to "Friend number $n", "cats" to listOf("friend"), "added" to java.time.Instant.parse("2026-12-20T00:00:00Z").toEpochMilli()) }
        open(Route.People, container = testContainer(FakeApi(many))); shot("people_many")
        rule.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText("more, all fine", substring = true))
        rule.onNodeWithText("16 more, all fine").performClick(); settle()
        rule.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText("Show less"))
        rule.onNodeWithText("Friend number 9").assertExists(); shot("people_many_open")
    }

    @Test fun empty() { open(Route.People, container = testContainer(FakeApi())); shot("people_empty") }

    @Test fun arun() {
        open(Route.People, Route.Person("arun"))
        shot("person_arun")
        rule.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText("Circles"))
        tap("Details")
        rule.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText("Circles"))
        tap("Connections"); tap("Circles")
        rule.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText("Circles"))
        shot("person_arun_lower")
    }

    @Test fun littleData() { open(Route.People, Route.Person("divya")); shot("person_divya") }

    @Test fun giftIdea() {
        open(Route.People, Route.Person("arun"))
        rule.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasSetTextAction())
        rule.onNode(hasSetTextAction()).performTextInput("Tent")
        // Without a real keyboard the + button stays on the screen, so the field is moved up from under it.
        rule.onAllNodes(hasScrollToNodeAction()).onLast().performTouchInput { swipeUp(startY = centerY, endY = centerY - 500f) }; settle()
        tapIcon("Add this gift idea")
        until { data.giftsFor("arun").any { it.text == "Tent" } }
        rule.onNodeWithContentDescription("Given: Kindle").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        settle()
        until { data.giftsFor("arun").first { it.text == "Kindle" }.given == TODAY.toString() }
    }

    @Test fun swipeGiftAway() {
        open(Route.People, Route.Person("arun"))
        rule.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasSetTextAction())
        rule.onNodeWithText("Kindle").performTouchInput { swipeLeft(startX = 700f, endX = -200f, durationMillis = 200) }
        until { data.giftsFor("arun").none { it.text == "Kindle" } }
        tap("Undo")
        until { data.giftsFor("arun").any { it.text == "Kindle" } }
        rule.onNodeWithText("Kindle").assertIsDisplayed()
    }

    @Test fun deletePerson() {
        open(Route.People, Route.Person("arun"))
        tapIcon("More options"); tap("Delete")
        until { data.contact("arun") == null }
        rule.onNodeWithText("Meena Lakshmi").assertExists()
    }

    @Test fun newPerson() {
        open(Route.People, Route.EditPerson())
        shot("person_new")
        tap("Save")
        rule.onAllNodesWithText("Enter a name").onFirst().assertExists()
        rule.onNode(hasSetTextAction() and hasText("Name")).performTextInput("Kavin")
        tap("Save")
        until { data.contacts.any { it.name == "Kavin" } }
        val kavin = data.contacts.first { it.name == "Kavin" }
        assertEquals("friend", kavin.json["cat"].toString().trim('"'))
        assertTrue(kavin.added != null)
        until { rule.onAllNodesWithText("Kavin").fetchSemanticsNodes().isNotEmpty() }
        shot("person_created")
    }

    @Test fun duplicatePhone() {
        open(Route.People, Route.EditPerson())
        rule.onNode(hasSetTextAction() and hasText("Name")).performTextInput("Arun again")
        rule.onNode(hasSetTextAction() and hasText("Phone")).performTextInput("9840022222")
        tap("Save")
        rule.onNodeWithText("Already saved?").assertExists()
        shot("person_duplicate")
    }

    @Test fun editArun() {
        open(Route.People, Route.Person("arun"), Route.EditPerson("arun"))
        shot("person_edit")
        rule.onNode(hasSetTextAction() and hasText("City")).performScrollTo().performTextReplacement("Vellore")
        shot("person_edit_details")
        tapIcon("Close")
        rule.onNodeWithText("Discard changes?").assertExists()
        tap("Cancel")
        tap("Save")
        until { data.contact("arun")!!.city == "Vellore" }
        assertEquals("college", data.contact("arun")!!.cats.first().key)
    }

    @Test fun logOneTap() {
        open(Route.People, Route.Person("arun"))
        tap("Log")
        shot("log_sheet")
        tap("Save")
        until { data.lastTalked("arun") == TODAY }
    }

    @Test fun editEntry() {
        open(Route.People, Route.Person("john"))
        rule.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText("Call · No answer"))
        tap("Call · No answer")
        shot("log_edit")
        rule.onAllNodes(hasText("No answer") and isToggleable()).onLast().performClick(); settle()
        tap("Save")
        until { !data.interaction("i5")!!.missed }
        assertTrue("status" !in data.interaction("i5")!!.json)
    }

    @Test fun didYouTalk() {
        open(Route.People, container = testContainer(FakeApi(Sample.items())) { it.copy(askAbout = "arun", askType = "call", askAt = System.currentTimeMillis() - 10_000) })
        until { rule.onAllNodesWithText("Did you talk to Arun?").fetchSemanticsNodes().isNotEmpty() }
        shot("did_you_talk")
        tap("Yes, log it")
        until { data.lastTalked("arun") == TODAY }
    }

    @Test fun addMenu() {
        open(Route.People, Route.Person("arun"))
        tapIcon("Add")
        rule.onNodeWithText("Log a talk with Arun").assertExists()
        shot("add_menu")
    }

    @Test fun link() {
        open(Route.People, Route.Person("arun"), Route.LinkPeople("arun"))
        shot("link")
        tap("Other person")
        tap("Meena Lakshmi"); tap("Colleague"); tap("Save")
        until { data.relationsOf("arun").any { it.b == "meena" && it.type == "colleague" } }
    }

    @Test fun memory() {
        open(Route.People, Route.Person("arun"), Route.EditMemory("arun"))
        rule.onNode(hasSetTextAction() and hasText("What happened")).performTextInput("Cricket final")
        shot("memory")
        tap("Save")
        until { data.memoriesOf("arun").any { it.text == "Cricket final" } }
    }

    @Test fun largeFont() {
        RuntimeEnvironment.setFontScale(2f)
        open(Route.People, Route.Person("arun"))
        shot("person_large_font")
    }

    @Test @Config(qualifiers = "w1000dp-h700dp-xhdpi") fun tablet() {
        open(Route.People, Route.Person("arun"))
        shot("person_tablet")
        rule.onAllNodes(hasSetTextAction() and isFocused()).assertCountEquals(0)
    }
}
