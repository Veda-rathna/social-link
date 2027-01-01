@file:OptIn(ExperimentalTestApi::class)

package io.github.vedarathna.sociallink.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.Density
import io.github.vedarathna.sociallink.ui.AppRoot
import io.github.vedarathna.sociallink.ui.nav.Route
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO

/** The app with the sample people, started once for all tests in this file. */
private val app: DesktopApp by lazy {
    useComputerWords()
    DesktopApp(Files.createTempDirectory("sociallink").toFile()).also { it.app.start(); runBlocking { it.sample(null) } }
}

/** Shows [start] in a window of [width] x [height] dp, does [then], and saves a picture as [name]. */
@OptIn(ExperimentalTestApi::class)
internal fun shoot(name: String, start: List<Route>, width: Int, height: Int, theme: String = "light", text: Float = 1f, then: ComposeUiTest.() -> Unit = {}) {
    runBlocking { app.app.repo.prefs.update { it.copy(theme = theme) } }
    runDesktopComposeUiTest(width, height) {
        setContent { CompositionLocalProvider(LocalDensity provides Density(1f, text)) { AppRoot(app.app, start = start) } }
        waitForIdle()
        then()
        waitForIdle()
        val dir = File(System.getProperty("pictures")).also { it.mkdirs() }
        ImageIO.write(captureToImage().toAwtImage(), "png", File(dir, "$name.png"))
    }
}

class ScreenTest {
    /**
     * Pictures of any screen while working on it:
     * ./gradlew :desktopApp:test --tests '*ScreenTest.shots' -Pshots="People,Person:arun@1240x820;Calendar@960x700@dark" -Ppictures=/tmp/pics
     * Each part is the open screens from first to last, the size, then "dark" or a text size such as "1.5", and "tap=Some text" or "tag=search" to click on.
     */
    @Test fun shots() {
        val asked = System.getProperty("shots").orEmpty()
        assumeTrue(asked.isNotEmpty())
        val person = app.app.repo.snapshot.value!!.contacts
        asked.split(';').filter { it.isNotBlank() }.forEachIndexed { i, one ->
            val parts = one.trim().split('@')
            val routes = listOf<Route>(Route.Today) + parts[0].split(',').filter { it != "Today" }.map { r ->
                val (kind, arg) = (r.split(':') + "").take(2)
                val id = arg.takeIf { it.isNotEmpty() }?.let { a -> person.firstOrNull { it.name.startsWith(a, true) }?.id ?: a }
                route(kind, id)
            }
            val (w, h) = (parts.getOrNull(1) ?: "1240x820").split('x').map { it.toInt() }
            val more = parts.drop(2)
            shoot("%02d-%s".format(i, one.trim().replace(Regex("[^A-Za-z0-9.]+"), "-")), routes, w, h, if ("dark" in more) "dark" else "light", more.firstNotNullOfOrNull { it.toFloatOrNull() } ?: 1f) {
                more.filter { '=' in it }.forEach { m ->
                    val what = m.substringAfter('=')
                    val node = if (m.startsWith("tag")) onAllNodesWithTag(what) else onAllNodes(hasText(what) or hasContentDescription(what))
                    node.onFirst().performClick(); waitForIdle()
                }
            }
        }
    }

    private fun route(kind: String, id: String?): Route = when (kind) {
        "People" -> Route.People; "Calendar" -> Route.Calendar; "More" -> Route.More; "Due" -> Route.Due(id ?: "all")
        "Person" -> Route.Person(id!!); "EditPerson" -> Route.EditPerson(id); "EditMemory" -> Route.EditMemory(id!!); "LinkPeople" -> Route.LinkPeople(id!!)
        "FamilyTree" -> Route.FamilyTree(id); "EditEvent" -> Route.EditEvent(id); "EditReminder" -> Route.EditReminder()
        "Circles" -> Route.Circles; "CircleDetail" -> Route.CircleDetail(id ?: app.app.repo.snapshot.value!!.circles.first().id); "EditCircle" -> Route.EditCircle(id)
        "History" -> Route.History; "ImportContacts" -> Route.ImportContacts; "ImportFile" -> Route.ImportFile; "Appearance" -> Route.Appearance; "ReminderSettings" -> Route.ReminderSettings
        "CategorySettings" -> Route.CategorySettings; "CalendarSettings" -> Route.CalendarSettings; "ContactSettings" -> Route.ContactSettings
        "Duplicates" -> Route.Duplicates; "YearReview" -> Route.YearReview(io.github.vedarathna.sociallink.time.dateToday().year - 1); "Lock" -> Route.Lock
        "YourData" -> Route.YourData; "Help" -> Route.Help; "About" -> Route.About
        else -> error("No screen called $kind")
    }

    /** Every screen opens in a small, a middle and a large window without a fault. */
    @Test fun everyScreenOpens() {
        val data = app.app.repo.snapshot.value!!
        val p = data.contacts.first().id
        val screens = listOf(Route.Today, Route.People, Route.Calendar, Route.More, Route.Due(), Route.Person(p), Route.EditPerson(p), Route.EditPerson(), Route.EditMemory(p), Route.LinkPeople(p), Route.FamilyTree(p),
            Route.EditEvent(), Route.EditReminder(), Route.Circles, Route.CircleDetail(data.circles.first().id), Route.EditCircle(), Route.History, Route.ImportContacts, Route.ImportFile, Route.Appearance, Route.ReminderSettings,
            Route.CategorySettings, Route.CalendarSettings, Route.ContactSettings, Route.YourData, Route.Duplicates, Route.YearReview(2026), Route.Lock, Route.Help, Route.About)
        for ((w, h) in listOf(420 to 700, 1240 to 820)) for (r in screens) shoot("all-$w-" + r.toString().substringBefore('('), if (r == Route.Today) listOf(r) else listOf(Route.Today, r), w, h)
    }
}
