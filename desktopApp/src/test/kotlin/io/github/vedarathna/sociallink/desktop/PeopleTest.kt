@file:OptIn(ExperimentalTestApi::class)

package io.github.vedarathna.sociallink.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.ui.AppRoot
import io.github.vedarathna.sociallink.ui.kit.TitleBar
import io.github.vedarathna.sociallink.ui.nav.Route
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/**
 * The people screens in a large window, used with a mouse and a keyboard.
 * Escape closing a window over the page is not here: only a real window turns that key into "back".
 */
class PeopleTest {
    private val desktop = run {
        useComputerWords()
        DesktopApp(Files.createTempDirectory("sociallink").toFile()).also { it.app.start(); runBlocking { it.sample(null) } }
    }
    private var target by mutableStateOf<String?>(null)

    private val data get() = desktop.app.repo.snapshot.value!!

    private fun window(width: Int = 1240, height: Int = 820, start: List<Route> = listOf(Route.Today, Route.People), bar: TitleBar? = null, test: DesktopComposeUiTest.() -> Unit) =
        runDesktopComposeUiTest(width, height) {
            setContent { CompositionLocalProvider(LocalDensity provides Density(1f)) { AppRoot(desktop.app, target, { target = null }, start = start, bar = bar) } }
            waitForIdle()
            test()
        }

    /** A picture for looking at, only when -Ppictures is given. */
    private fun DesktopComposeUiTest.picture(name: String) {
        val dir = System.getProperty("pictures")?.takeIf { it.isNotEmpty() } ?: return
        waitForIdle()
        File(dir).mkdirs()
        ImageIO.write(captureToImage().toAwtImage(), "png", File(dir, "$name.png"))
    }

    private fun DesktopComposeUiTest.count(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().size
    private fun DesktopComposeUiTest.click(text: String) { onAllNodesWithText(text).onFirst().performClick(); waitForIdle() }
    private fun DesktopComposeUiTest.arrows() = onAllNodesWithContentDescription("Back").fetchSemanticsNodes().size

    @Test fun searchIsThereAndTakesTheKeyboardOnlyWhenAsked() = window {
        onNodeWithTag("search").assertIsNotFocused()
        assertEquals(1, count("Starred"))
        target = "search"
        waitForIdle()
        onNodeWithTag("search").assertIsFocused()
        picture("search-suggestions")
        onNodeWithTag("search").performTextInput("Murugan")
        waitForIdle()
        assertEquals(0, count("Starred"))
        picture("search-typed")
        onNodeWithTag("search").performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertEquals(1, count("Starred"))
        onNodeWithTag("search").assertIsNotFocused()
    }

    @Test fun theTitleBarOnlyTakesTheTopOfTheWindow() = window(bar = TitleBar(40.dp) { Box(Modifier.fillMaxSize().background(Color.Red).testTag("bar")) }) {
        picture("title-bar")
        assertEquals(40f, onNodeWithTag("bar").fetchSemanticsNode().boundsInRoot.height)
        assertTrue(onNodeWithTag("search").fetchSemanticsNode().boundsInRoot.top > 40f)
        click("Arun Kumar")
        assertEquals(1, count("19 days since you talked"))
    }

    @Test fun aPersonOpensBesideTheListAndClosesAgain() = window(1915, 1000) {
        // With nobody open the groups are next to each other.
        fun card(name: String) = onAllNodesWithText(name, substring = true).onFirst().fetchSemanticsNode().boundsInRoot
        assertTrue(card("Harini Suresh").left > card("Geetha Senthil").right)
        click("Divya Krishnan")
        assertEquals(1, onAllNodes(isSelected() and hasText("Divya Krishnan")).fetchSemanticsNodes().size)
        // Now they are one list, scrolled to the open person.
        assertTrue(onNode(isSelected() and hasText("Divya Krishnan")).fetchSemanticsNode().boundsInRoot.right < 232 + 416)
        onNodeWithContentDescription("Close").performClick()
        waitForIdle()
        assertEquals(0, onAllNodes(isSelected() and hasText("Divya Krishnan")).fetchSemanticsNodes().size)
        assertTrue(card("Harini Suresh").left > card("Geetha Senthil").right)
    }

    @Test fun theNextSettingTakesThePlaceOfTheOpenOne() = window(1240, 1000, start = listOf(Route.Today, Route.More)) {
        click("Themes")
        assertEquals(1, count("Colours"))
        click("App lock")
        assertEquals(0, count("Colours")); assertEquals(1, count("New PIN"))
        onNodeWithContentDescription("Close").performClick()
        waitForIdle()
        assertEquals(0, count("New PIN")); assertEquals(1, count("Themes"))
    }

    @Test fun escapeClosesAFormButAsksFirstWhenSomethingWasTyped() = window(start = listOf(Route.Today, Route.Calendar, Route.EditEvent())) {
        // The page stays in sight behind the form.
        assertEquals(1, count("Add an event"))
        onNodeWithText("Title").performClick()
        onNode(isFocused() and hasSetTextAction()).performTextInput("Tea")
        onNode(isFocused() and hasSetTextAction()).performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        picture("form-escape")
        click("Discard")
        assertEquals(0, count("New event")); assertEquals(1, count("Add an event"))
    }

    @Test fun aPhoneWidthKeepsSearchBehindItsButton() = window(420, 800) {
        onNodeWithTag("search").assertDoesNotExist()
        onNodeWithContentDescription("Search").performClick()
        waitForIdle()
        onNodeWithTag("search").assertIsFocused()
    }

    @Test fun theNextPersonTakesThePlaceOfTheOpenOne() = window {
        click("Arun Kumar")
        click("Murugan Raman")
        click("Geetha Senthil")
        // An arrow would mean that the earlier people are still underneath.
        assertEquals(0, arrows())
        assertEquals(1, count("48 days since you talked"))
        onAllNodes(isSelected() and hasText("Geetha Senthil")).assertCountEquals(1)
    }

    @Test fun theRightButtonOpensTheQuickMenuAndNothingElse() = window {
        onAllNodesWithText("Geetha Senthil").onFirst().performMouseInput { rightClick() }
        waitForIdle()
        assertEquals(1, count("Log a talk"))
        assertEquals(0, count("48 days since you talked"))
        picture("quick")
    }

    @Test fun controlEnterSavesATalk() = window {
        click("Arun Kumar")
        val before = data.interactionsWith(data.contacts.first { it.name == "Arun Kumar" }.id).size
        click("Log")
        picture("log")
        onAllNodes(isFocused()).onLast().performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.Enter) } }
        waitUntil(timeoutMillis = 5000) { data.interactionsWith(data.contacts.first { it.name == "Arun Kumar" }.id).size == before + 1 }
        assertEquals(0, count("No answer"))
    }

    @Test fun controlEnterSavesANote() = window {
        click("Arun Kumar")
        onNodeWithContentDescription("More options").performClick()
        waitForIdle()
        click("Add a note")
        onNode(isFocused() and hasSetTextAction()).performTextInput("Likes filter coffee")
        picture("note")
        onNode(isFocused() and hasSetTextAction()).performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.Enter) } }
        waitUntil(timeoutMillis = 5000) { data.contacts.first { it.name == "Arun Kumar" }.notes.contains("filter coffee") }
    }

    @Test fun theWheelZoomsTheTreeAndTheMouseDragsIt() = window(1920, 1080, listOf(Route.Today, Route.People, Route.FamilyTree())) {
        fun you() = onAllNodesWithText("You").onFirst().fetchSemanticsNode().boundsInRoot
        picture("tree-1920")
        val tree = onNodeWithContentDescription("Family tree. Use", substring = true, ignoreCase = true)
        val first = you()
        tree.performMouseInput { moveTo(center); scroll(-2f) }
        waitForIdle()
        val zoomed = you()
        assertTrue("$first $zoomed", zoomed.width > first.width)
        tree.performMouseInput { moveTo(center); press(); moveBy(androidx.compose.ui.geometry.Offset(-200f, 0f)); release() }
        waitForIdle()
        assertTrue("$zoomed ${you()}", you().left < zoomed.left)
    }

    @Test fun picturesOfTheOtherSheets() {
        if (System.getProperty("pictures").isNullOrEmpty()) return
        window {
            click("Arun Kumar")
            onNodeWithContentDescription("More options").performClick(); waitForIdle()
            picture("menu")
            click("Change photo")
            picture("photo")
        }
        desktop.app.platform.contacts.let { (it as ContactFile).take("people.vcf", (1..8).joinToString("") { i -> "BEGIN:VCARD\nVERSION:3.0\nFN:Somebody With A Rather Long Name Number $i\nTEL:+44 7700 9001$i$i\nEND:VCARD\n" }.encodeToByteArray()) }
        window(start = listOf(Route.Today, Route.People, Route.ImportContacts)) {
            waitUntil(timeoutMillis = 5000) { count("Select all") + count("Choose all") > 0 || onAllNodes(hasText("Number 1", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            picture("import")
        }
        window(start = listOf(Route.Today, Route.People, Route.FamilyTree())) {
            onNodeWithContentDescription("Show as a list").performClick(); waitForIdle()
            picture("family-list")
        }
        window(start = listOf(Route.Today, Route.People, Route.FamilyTree())) {
            click("Murugan Raman")
            picture("member")
        }
    }
}
