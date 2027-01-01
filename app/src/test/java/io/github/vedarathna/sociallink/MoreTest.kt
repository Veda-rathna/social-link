package io.github.vedarathna.sociallink

import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import io.github.vedarathna.sociallink.data.str
import io.github.vedarathna.sociallink.data.Cat
import io.github.vedarathna.sociallink.ui.nav.Route
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.RuntimeEnvironment

class MoreTest : ScreenTest() {
    private fun settle() { rule.waitForIdle(); Thread.sleep(300); rule.waitForIdle() }
    private fun phone() = runBlocking { app.repo.phone.first() }
    private fun waitFor(what: () -> Boolean) {
        repeat(100) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); if (what()) return settle(); Thread.sleep(50) }
        org.junit.Assert.fail("Condition not met")
    }
    private fun click(text: String) { rule.onNodeWithText(text).performScrollTo().performClick(); settle() }
    private fun type(label: String, text: String) { rule.onNode(hasSetTextAction() and hasText(label)).performTextInput(text); settle() }
    private val drive = FakeDrive()
    private fun people() = app.repo.snapshot.value!!.contacts
    private fun fresh(google: FakeGoogle = FakeGoogle()) = testContainer(welcomeDone = false, drive = drive, google = google)

    @Test fun welcome() { open(container = fresh()); shot("welcome") }
    @Test fun welcomeLargeFont() { RuntimeEnvironment.setFontScale(2f); open(container = fresh()); shot("welcome_large") }

    @Test fun withoutGoogleNothingIsSentAnywhere() {
        open(container = fresh()); click("Use without Google")
        rule.onNodeWithText("Who matters most?").assertExists()
        rule.onNodeWithText("Skip for now").performScrollTo().performClick(); settle(); click("Not now")
        waitFor { phone().welcomeDone }
        runBlocking { app.actions.saveAll(io.github.vedarathna.sociallink.data.Message.SAVED, listOf(io.github.vedarathna.sociallink.data.newItem("contact", "c", "name" to "Meena"))); app.repo.syncNow() }
        assertEquals(0, drive.uploads); assertEquals("", phone().google)
    }

    @Test fun googleOnASecondPhoneBringsThePeople() {
        testContainer(Start(Sample.items()), drive = drive, connected = true)
        open(container = fresh()); click("Continue with Google")
        // Their people are already there, so only the reminder step is left.
        waitFor { rule.onAllNodes(hasText("Not now")).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(10, people().size)
        click("Not now"); waitFor { phone().welcomeDone }
        rule.onNodeWithText("Calendar").assertExists(); assertEquals("asha@example.com", phone().google); assertEquals(false, phone().remindersOn)
    }

    @Test fun googleNotSetUpSaysSo() {
        open(container = fresh(FakeGoogle().apply { problem = io.github.vedarathna.sociallink.device.PlayGoogleAccess.explain(10, null) })); click("Continue with Google")
        rule.onNodeWithText("Google sign-in is not set up", substring = true).assertExists(); shot("welcome_not_set_up")
        click("Use without Google"); rule.onNodeWithText("Who matters most?").assertExists()
    }

    @Test fun firstSteps() {
        open(container = fresh()); click("Use without Google")
        shot("step1_empty")
        type("Or type a name", "Selvi Raman")
        rule.onNodeWithContentDescription("Add this name").performClick(); settle()
        type("Or type a name", "Karthik Subramanian Venkataraman")
        rule.onNodeWithContentDescription("Add this name").performClick(); settle()
        shot("step1")
        click("Continue")
        shot("step2")
        click("Weekly"); click("Continue")
        shot("step3")
        click("Not now")
        waitFor { phone().welcomeDone }
        val people = app.repo.snapshot.value!!.contacts
        assertEquals(2, people.size)
        assertEquals(listOf("7", "7"), people.map { it.keep })
        assertEquals(listOf(Cat.CLOSE), people[0].cats)
    }

    @Test fun more() { open(Route.More); shot("more") }

    @Test fun reminders() {
        open(Route.ReminderSettings); shot("reminders")
        click("Suggest people to call")
        waitFor { !app.repo.snapshot.value!!.settings.digest }
        rule.onNode(hasScrollAction()).performScrollToNode(hasText("Open app settings")); settle()
        shot("reminders_end")
    }

    @Test fun changingCategoryOrderSaves() {
        open(Route.CategorySettings); shot("categories")
        rule.onNodeWithContentDescription("Move Close up").performClick()
        waitFor { app.repo.snapshot.value!!.settings.catOrder.first() == Cat.CLOSE }
        rule.onNodeWithText("Family").performClick(); settle()
        shot("category_days")
        rule.onNode(hasText("Every 30 days") and androidx.compose.ui.test.isSelectable()).performClick()
        waitFor { app.repo.snapshot.value!!.settings.keepDays(Cat.FAMILY) == 30 }
        assertEquals(10, app.repo.snapshot.value!!.settings.keepDays(Cat.CLOSE))
    }

    @Test fun moreConnected() { open(Route.More, container = testContainer(Start(Sample.items()), connected = true)); shot("more_connected"); rule.onNode(hasScrollAction()).performScrollToNode(hasText("asha@example.com")); shot("more_connected2") }

    @Test fun countryCode() {
        open(Route.More); click("Country code for WhatsApp"); shot("country_code")
        rule.onNode(hasSetTextAction()).performTextReplacement("+44"); settle(); rule.onNodeWithText("Save").performClick()
        waitFor { phone().countryCode == "44" }; rule.onNodeWithText("+44").assertExists()
    }

    @Test fun yourData() {
        open(Route.YourData, container = testContainer(Start(Sample.items()), drive = drive)); shot("data_off")
        click("Continue with Google"); waitFor { phone().google.isNotEmpty() }; shot("data_on")
        assertEquals(10, drive.newest.values.count { it.str("kind") == "contact" })
        click("Disconnect"); shot("data_disconnect"); rule.onAllNodesWithText("Disconnect").onLast().performClick()
        waitFor { phone().google.isEmpty() }; assertEquals(10, people().size); assertEquals(1, drive.files.size)
    }

    @Test fun yourDataPictures() { open(Route.YourData, container = testContainer(Start(Sample.items()), connected = true)); shot("data_on_clean") }
    @Test fun yourDataDark() { open(Route.YourData, container = testContainer(Start(Sample.items()), connected = true, phone = { it.copy(theme = "dark") })); shot("data_dark") }
    @Test fun yourDataLargeFont() { RuntimeEnvironment.setFontScale(2f); open(Route.YourData, container = testContainer(Start(Sample.items()), connected = true)); shot("data_large") }

    @Test fun signInAgain() {
        val google = FakeGoogle(); val c = testContainer(Start(Sample.items()), drive = drive, google = google, connected = true, phone = { it.copy(theme = "dark") })
        google.problem = io.github.vedarathna.sociallink.data.NetError.signIn(); runBlocking { c.repo.syncNow() }
        open(Route.YourData, container = c); shot("data_again"); google.problem = null
        click("Sign in to Google again"); waitFor { !phone().signInAgain }; assertEquals("asha@example.com", google.askedFor)
    }

    @Test fun clearingThePhoneReturnsToWelcome() {
        open(Route.YourData, container = testContainer(Start(Sample.items()), drive = drive, connected = true))
        click("Clear this phone"); shot("data_clear"); rule.onNodeWithText("Remove from phone").performClick(); settle()
        waitFor { !phone().welcomeDone }
        rule.onNodeWithText("Continue with Google").assertExists(); assertEquals(0, people().size); assertEquals(10, drive.newest.values.count { it.str("kind") == "contact" })
    }

    @Test fun movedFromTheOldAccount() {
        open(container = testContainer(Start(Sample.items()), phone = { it.copy(justMoved = true) })); shot("moved")
        rule.onNodeWithText("Not now").performClick(); waitFor { !phone().justMoved }
        rule.onNodeWithText("Your data lives on this phone now").assertDoesNotExist()
    }

    @Test fun backupComesBack() {
        val saved = io.github.vedarathna.sociallink.data.recordsOf(io.github.vedarathna.sociallink.data.AppJson.parseToJsonElement(io.github.vedarathna.sociallink.ui.more.backupText(testContainer(Start(Sample.items())).repo.snapshot.value!!)).let { it as kotlinx.serialization.json.JsonObject })
        val c = testContainer(); val done = runBlocking { c.actions.restore(saved) }
        assertEquals("10", done.name); assertEquals(10, c.repo.snapshot.value!!.contacts.size); assertEquals(Sample.items().values.count { it.str("kind") == "inter" }, c.repo.snapshot.value!!.interactions.size)
        runBlocking { done.undo!!() }; assertEquals(0, c.repo.snapshot.value!!.contacts.size)
    }

    @Test fun help() {
        open(Route.Help)
        rule.onNodeWithText("Does it work without internet?").performClick(); settle()
        shot("help")
    }

    @Test fun about() {
        open(Route.About); shot("about")
        rule.onNodeWithText("Privacy policy").performClick(); rule.waitForIdle()
        val opened = org.robolectric.Shadows.shadowOf(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()).nextStartedActivity
        assertEquals("https://github.com/Veda-rathna/social-link/blob/main/PRIVACY.md", opened.dataString)
    }
}
