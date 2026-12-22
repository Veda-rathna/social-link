package io.github.vedarathna.sociallink

import androidx.compose.ui.test.*
import com.github.takahirom.roborazzi.captureScreenRoboImage
import io.github.vedarathna.sociallink.ui.nav.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Stops the clock in the middle of the animations to look at them. */
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class MotionTest : ScreenTest() {
    private fun frame(name: String, after: Long) { rule.mainClock.advanceTimeBy(after); captureScreenRoboImage("build/shots/$name.png") }

    @Test fun changingTabs() {
        open(); rule.mainClock.autoAdvance = false
        rule.onNode(hasText("People") and hasClickAction()).performClick()
        frame("motion_tab_1", 160); frame("motion_tab_2", 120); frame("motion_tab_3", 200)
        rule.mainClock.autoAdvance = true; rule.waitForIdle()
        rule.onNode(hasText("People") and hasClickAction()).assertIsSelected()
    }

    @Test fun pictureFliesIntoTheProfile() {
        open(Route.People); rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Fathima Begum").performClick()
        frame("motion_fly_1", 90); frame("motion_fly_2", 90); frame("motion_fly_3", 120)
        rule.mainClock.autoAdvance = true; rule.waitForIdle(); captureScreenRoboImage("build/shots/motion_fly_4.png")
        rule.onNodeWithContentDescription("Back").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Fathima Begum").assertIsDisplayed()
    }

    @Test fun finishingTheFirstCardBringsTheNextForward() {
        open(); rule.onAllNodesWithText("Done")[0].performClick()
        repeat(10) { rule.waitForIdle(); Thread.sleep(50) }
        shot("today_next_card")
        rule.onNodeWithText("Selvi Raman").assertDoesNotExist()
    }

    @Test fun finishingSomething() {
        open(); rule.mainClock.autoAdvance = false
        rule.onAllNodesWithText("Done")[0].performClick()
        for (i in 0 until 100) { Thread.sleep(20); rule.mainClock.advanceTimeByFrame(); if (rule.onAllNodesWithText("Undo").fetchSemanticsNodes().isNotEmpty()) break }
        frame("motion_burst", 160)
        rule.mainClock.autoAdvance = true; rule.waitForIdle()
    }

    @Test fun backgroundCanBeStilled() {
        open(Route.More)
        rule.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText("Moving background"))
        rule.onNodeWithText("Moving background").performClick()
        repeat(10) { rule.waitForIdle(); Thread.sleep(50) }
        rule.onNodeWithText("Moving background").assertIsOff()
    }
}
