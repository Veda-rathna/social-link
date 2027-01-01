package io.github.vedarathna.sociallink

import io.github.vedarathna.sociallink.time.*
import android.os.Looper
import androidx.compose.ui.test.*
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.ui.nav.Route
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

class CalendarTest : ScreenTest() {
    private fun show(vararg r: Route) = open(*r, container = testContainer(Start(Sample.items())))
    private val data get() = app.repo.snapshot.value!!
    private fun waitData(ok: () -> Boolean) = rule.waitUntil(5000) { shadowOf(Looper.getMainLooper()).idle(); ok() }
    private fun type(label: String, text: String) = rule.onNode(hasText(label) and hasSetTextAction()).performTextInput(text)

    @Test fun calendar() {
        show(Route.Calendar); shot("cal_today")
        rule.onNodeWithContentDescription("20 December", substring = true).performClick(); shot("cal_other_day")
        rule.onNodeWithContentDescription("Next month").performClick(); rule.waitForIdle(); shot("cal_next_month")
    }
    @Test fun calendarLargeFont() { RuntimeEnvironment.setFontScale(2f); show(Route.Calendar); shot("cal_200") }
    @Config(qualifiers = "w1000dp-h700dp") @Test fun calendarTablet() { show(Route.Calendar); shot("cal_tablet") }

    @Test fun addEvent() {
        show(Route.Calendar, Route.EditEvent()); shot("event_new")
        type("Title", "Movie night")
        rule.onNodeWithText("Save").performClick()
        waitData { data.events.any { it.title == "Movie night" } }
        assertEquals(TODAY, data.events.single { it.title == "Movie night" }.date)
    }
    @Test fun weeklyRepeatGoesOn() {
        show(Route.Calendar, Route.EditEvent())
        type("Title", "Walk")
        rule.onNodeWithText("More details").performScrollTo().performClick()
        rule.onNodeWithText("Weekly").performScrollTo().performClick()
        shot("event_new_more")
        rule.onNodeWithText("Save").performClick()
        waitData { data.events.count { it.title == "Walk" } == 13 && data.series.single().every == "weekly" }
    }
    @Test fun editEvent() {
        show(Route.Calendar, Route.EditEvent("e3")); shot("event_edit")
        rule.onNodeWithText("It happened").performClick()
        waitData { data.event("e3")?.status == "met" }
        assert(data.interactions.any { it.type == "meeting" && it.people == listOf("john") && it.date == TODAY.minusDays(2) })
    }
    @Test fun editDetails() { show(Route.Calendar, Route.EditEvent("e2")); shot("event_edit_details") }

    @Test fun circles() { show(Route.Circles); shot("circles") }
    @Test fun circle() {
        show(Route.CircleDetail("g1")); shot("circle")
        rule.onNodeWithContentDescription("More options").performClick(); rule.onNodeWithText("Edit").assertExists(); rule.onNodeWithText("Sharing").assertDoesNotExist()
    }
    @Test fun addCircle() {
        show(Route.Circles, Route.EditCircle()); shot("circle_new")
        type("Name", "Neighbours")
        rule.onNodeWithText("Badge").performClick(); rule.onNodeWithContentDescription("Green").performClick(); rule.onNodeWithText("Done").performScrollTo().performClick()
        rule.onNodeWithText("Save").performClick()
        waitData { data.circles.any { it.name == "Neighbours" && it.color == "#33D69F" } }
    }
    @Test fun editCircle() { show(Route.EditCircle("g1")); shot("circle_edit") }
    @Test fun history() { show(Route.History); shot("history") }
}
