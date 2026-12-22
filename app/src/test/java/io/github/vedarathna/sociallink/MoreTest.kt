package io.github.vedarathna.sociallink

import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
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
    private fun signedOut() = testContainer(FakeApi(Sample.items()), signedIn = false, welcomeDone = false)

    private fun openSignIn() {
        open(container = signedOut())
        rule.onNodeWithText("Sign in").performClick(); settle()
    }

    @Test fun welcome() { open(container = signedOut()); shot("welcome") }

    @Test fun createForm() {
        open(container = signedOut())
        rule.onNodeWithText("Create account").performClick(); settle()
        shot("create")
    }

    @Test fun wrongPasswordShowsError() {
        openSignIn()
        type("Email", "a@example.com"); type("Password", "wrongpassword")
        rule.onNode(hasText("Sign in") and androidx.compose.ui.test.hasClickAction()).performScrollTo().performClick(); settle()
        rule.onNodeWithText("Wrong email or password").assertExists()
        shot("signin_error")
    }

    @Test fun signInReachesToday() {
        openSignIn()
        type("Email", "a@example.com"); type("Password", "password123")
        rule.onNode(hasText("Sign in") and androidx.compose.ui.test.hasClickAction()).performScrollTo().performClick()
        // The account already has people, so only the reminder step is left.
        waitFor { rule.onAllNodes(hasText("Not now")).fetchSemanticsNodes().isNotEmpty() }
        click("Not now")
        waitFor { phone().welcomeDone }
        rule.onNodeWithText("Calendar").assertExists()
        assertEquals(false, phone().remindersOn)
    }

    @Test fun largeFont() {
        RuntimeEnvironment.setFontScale(2f)
        openSignIn()
        shot("signin_large")
    }

    @Test fun sessionEnded() {
        val api = FakeApi(Sample.items())
        val c = testContainer(api)
        runBlocking { c.repo.prefs.endSession() }
        open(container = c)
        shot("session_ended")
        rule.onNodeWithText("Use another account").performScrollTo().performClick(); settle()
        shot("session_leave")
    }

    @Test fun firstSteps() {
        open(container = testContainer(FakeApi(), welcomeDone = false))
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

    @Test fun account() { open(Route.Account); shot("account") }

    @Test fun signOutReturnsToWelcome() {
        open(Route.Account)
        rule.onNode(hasScrollAction()).performScrollToNode(hasText("Sign out")); settle()
        rule.onNodeWithText("Sign out").performClick(); settle()
        shot("signout_dialog")
        rule.onAllNodes(hasText("Sign out") and androidx.compose.ui.test.hasClickAction())[1].performClick()
        waitFor { !phone().signedIn }
        rule.onNodeWithText("Create account").assertExists()
    }

    @Test fun backup() { open(Route.Backup); shot("backup") }

    @Test fun help() {
        open(Route.Help)
        rule.onNodeWithText("Does it work without internet?").performClick(); settle()
        shot("help")
    }

    @Test fun about() { open(Route.About); shot("about") }
}
