package io.github.vedarathna.sociallink

import androidx.compose.ui.test.*
import io.github.vedarathna.sociallink.ui.nav.Route
import org.junit.Test
import org.robolectric.annotation.Config

/** The look: light, dark, and choosing one. */
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class LookTest : ScreenTest() {
    private fun dark(name: String, vararg route: Route) { open(*route, container = testContainer(FakeApi(Sample.items()), phone = { it.copy(theme = "dark") })); shot("dark_$name") }

    @Test fun darkToday() = dark("today")
    @Test fun darkPeople() = dark("people", Route.People)
    @Test fun darkPerson() = dark("person", Route.People, Route.Person("arun"))
    @Test fun darkCalendar() = dark("calendar", Route.Calendar)
    @Test @Config(qualifiers = "+night") fun followsThePhone() { open(); shot("dark_by_phone") }

    @Test fun choosingDark() {
        open(Route.More); rule.onNodeWithText("Appearance").performClick(); shot("appearance")
        rule.onNodeWithText("Dark").performClick()
        repeat(10) { rule.waitForIdle(); Thread.sleep(50) }
        rule.onNodeWithText("Dark").assertIsDisplayed(); shot("dark_more")
    }

    @Test fun finishingACardRemovesIt() {
        open(); rule.onAllNodesWithText("Done")[0].performClick()
        repeat(10) { rule.waitForIdle(); Thread.sleep(50) }
        shot("today_next_card")
        rule.onNodeWithText("Selvi Raman").assertDoesNotExist()
    }
}
