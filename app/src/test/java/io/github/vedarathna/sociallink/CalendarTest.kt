package io.github.vedarathna.sociallink

import android.os.Looper
import androidx.compose.ui.test.*
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.ui.nav.Route
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private val SHARES = """{"out":[{"groupId":"g1","userId":"u3","name":"Priya Dharshini","email":"priya@example.com"}],
"in":[{"ownerId":"u2","ownerName":"Kavya Iyer","group":{"id":"s1","kind":"group","name":"Badminton","color":"#33D69F","members":["k1","k2"]},
"contacts":[{"id":"k1","kind":"contact","name":"Nisha Menon","birthday":"1997-01-04","cats":["friend"]},{"id":"k2","kind":"contact","name":"Sanjay","cats":["friend"]}],
"events":[{"id":"se1","kind":"event","title":"Sunday doubles","date":"2026-12-27","time":"07:00","place":"Club court","group":"s1"}]}]}"""

class CalendarTest : ScreenTest() {
    private fun show(vararg r: Route) = open(*r, container = testContainer(FakeApi(Sample.items()).apply { sharesJson = AppJson.parseToJsonElement(SHARES).jsonObject }))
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
    @Test fun weeklyRepeatSaves12() {
        show(Route.Calendar, Route.EditEvent())
        type("Title", "Walk")
        rule.onNodeWithText("More details").performScrollTo().performClick()
        rule.onNodeWithText("Weekly").performScrollTo().performClick()
        shot("event_new_more")
        rule.onNodeWithText("Save").performClick()
        waitData { data.events.count { it.title == "Walk" } == 12 }
    }
    @Test fun editEvent() {
        show(Route.Calendar, Route.EditEvent("e3")); shot("event_edit")
        rule.onNodeWithText("It happened").performClick()
        waitData { data.event("e3")?.status == "met" }
        assert(data.interactions.any { it.type == "meeting" && it.people == listOf("john") && it.date == TODAY.minusDays(2) })
    }
    @Test fun editDetails() { show(Route.Calendar, Route.EditEvent("e2")); shot("event_edit_details") }
    @Test fun sharedEvent() { show(Route.EditEvent("se1", ownerId = "u2", circleId = "s1")); shot("event_shared") }

    @Test fun circles() { show(Route.Circles); shot("circles") }
    @Test fun circle() {
        show(Route.CircleDetail("g1")); shot("circle")
        rule.onNodeWithContentDescription("More options").performClick(); rule.onNodeWithText("Sharing").performClick(); shot("circle_sharing")
    }
    @Test fun sharedCircle() { show(Route.SharedCircleDetail("u2", "s1")); shot("circle_shared") }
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
