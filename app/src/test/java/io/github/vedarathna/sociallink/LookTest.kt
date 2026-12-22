package io.github.vedarathna.sociallink

import androidx.compose.ui.test.*
import io.github.vedarathna.sociallink.ui.nav.Route
import org.junit.Test
import org.robolectric.annotation.Config

/** The look: light, dark, and choosing one. */
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class LookTest : ScreenTest() {
    private fun dark(name: String, vararg route: Route) { open(*route, container = testContainer(FakeApi(Sample.items()), phone = { it.copy(theme = "dark") })); shot("dark_$name") }
    private fun light(name: String, vararg route: Route) { open(*route, container = testContainer(FakeApi(Sample.items()), phone = { it.copy(theme = "light") })); shot("light_$name") }

    @Test fun lightToday() = light("today")
    @Test fun lightPeople() = light("people", Route.People)
    @Test fun lightPerson() = light("person", Route.People, Route.Person("arun"))
    @Test fun lightCalendar() = light("calendar", Route.Calendar)

    @Test fun darkToday() = dark("today")
    @Test fun darkPeople() = dark("people", Route.People)
    @Test fun darkPerson() = dark("person", Route.People, Route.Person("arun"))
    @Test fun darkSearch() { open(Route.People, container = testContainer(FakeApi(Sample.items()), phone = { it.copy(theme = "dark") })); rule.onNodeWithContentDescription("Search").performClick(); shot("dark_search") }
    @Test fun darkForm() = dark("form", Route.People, Route.EditPerson("arun"))
    @Test fun darkReminders() = dark("reminders", Route.More, Route.ReminderSettings)
    @Test fun darkDue() = dark("due", Route.Due())
    @Test fun darkCalendar() = dark("calendar", Route.Calendar)
    @Test @Config(qualifiers = "+night") fun followsThePhone() { open(); shot("dark_by_phone") }

    @Test fun choosingDark() {
        open(Route.More); shot("light_more")
        rule.onNodeWithText("Themes").performClick(); repeat(10) { rule.waitForIdle(); Thread.sleep(50) }
        rule.onNodeWithText("Dark").performClick()
        repeat(10) { rule.waitForIdle(); Thread.sleep(50) }
        rule.onNodeWithText("Dark").assertIsSelected(); shot("dark_themes")
    }

    @Test fun finishingACardRemovesIt() {
        open(); rule.onNodeWithContentDescription("More options for Selvi Raman").performClick(); rule.waitForIdle(); rule.onAllNodesWithText("Done").onLast().performClick()
        repeat(10) { rule.waitForIdle(); Thread.sleep(50) }
        shot("today_next_card")
        rule.onNodeWithText("Selvi Raman").assertDoesNotExist()
    }
}
