package io.github.vedarathna.sociallink

import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import io.github.vedarathna.sociallink.data.edit
import io.github.vedarathna.sociallink.ui.nav.Route
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

class TodayTest : ScreenTest() {
    private fun data() = app.repo.snapshot.value!!
    private fun scrollTo(text: String) = rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text, substring = true))
    private fun settle() { rule.waitForIdle(); Thread.sleep(200); rule.waitForIdle() }

    @Test fun today() {
        open(); shot("today")
        scrollTo("See all"); shot("today_end")
    }

    @Test fun comingUp() {
        open(); scrollTo("Coming up"); rule.onNodeWithContentDescription("Show what is coming up").performClick()
        scrollTo("Anniversary"); settle(); shot("today_coming_up")
    }

    @Test fun noPeople() { open(container = testContainer(FakeApi())); shot("today_empty") }

    @Test fun nothingDue() {
        val all = Sample.items()
        val api = FakeApi(LinkedHashMap(all.filter { it.key == "karthik" || it.key == "i8" }))
        api.items["i8"] = api.items["i8"]!!.edit("date" to TODAY)
        api.items["karthik"] = api.items["karthik"]!!.edit("birthday" to TODAY.plusDays(30).withYear(1980))
        open(container = testContainer(api)); shot("today_nothing_due")
        rule.onNodeWithText("Nothing to do today").assertExists()
    }

    @Test fun due() {
        open(Route.Due()); shot("due")
        rule.onNodeWithText("Coming up").performClick(); settle(); shot("due_coming_up")
    }

    @Test fun largeFont() { RuntimeEnvironment.setFontScale(2f); open(); shot("today_large_font"); scrollTo("It happened"); shot("today_large_font_2") }

    @Config(qualifiers = "w1000dp-h700dp") @Test fun tablet() { open(); shot("today_tablet") }

    @Test fun laterHidesAPerson() {
        open(Route.Due("call"))
        rule.onAllNodesWithText("Later").onFirst().performClick()
        settle()
        assertTrue(data().contacts.any { data().catchUpState(it.id)?.snooze != null })
    }

    @Test fun itHappenedLogsAMeeting() {
        open(); scrollTo("It happened")
        rule.onNodeWithText("It happened").performClick()
        settle()
        assertEquals("met", data().event("e3")!!.status)
        assertTrue(data().interactionsWith("john").any { it.type == "meeting" && it.note == "Tea with John" })
    }

    @Test fun doneHidesABirthday() {
        open()
        rule.onAllNodesWithText("Done").onFirst().performClick()
        settle()
        assertTrue(data().reminderState("selvi|bday|2026")!!.done)
        rule.onNodeWithText("Birthday today", substring = true).assertDoesNotExist()
    }
}
