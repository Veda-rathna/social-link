@file:OptIn(ExperimentalTestApi::class)

package io.github.vedarathna.sociallink.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.Density
import io.github.vedarathna.sociallink.ui.AppRoot
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO

/**
 * The first use, from the welcome to the first page of the app, in a large and a small window.
 * A picture of each step is saved with the others, see -Ppictures in ScreenTest.
 */
class WelcomeTest {
    @Test fun largeWindow() = walk("large", 1240, 820)
    @Test fun hugeDarkWindow() = walk("huge-dark", 1920, 1080, theme = "dark")
    @Test fun lowWindowLargeText() = walk("middle-large-text", 960, 560, text = 1.3f)
    @Test fun smallWindow() = walk("small", 420, 700)

    private fun walk(name: String, width: Int, height: Int, theme: String = "light", text: Float = 1f) {
        useComputerWords()
        val app = DesktopApp(Files.createTempDirectory("sociallink-new").toFile())
        app.app.start()
        runBlocking { app.app.repo.prefs.update { it.copy(theme = theme) } }
        runDesktopComposeUiTest(width, height) {
            setContent { CompositionLocalProvider(LocalDensity provides Density(1f, text)) { AppRoot(app.app) } }
            fun see(what: String) = waitUntil(timeoutMillis = 10_000) { onAllNodesWithText(what).fetchSemanticsNodes().isNotEmpty() }
            fun click(what: String) { see(what); onNodeWithText(what).performScrollTo().performClick(); waitForIdle() }
            fun picture(step: String) {
                waitForIdle()
                val dir = File(System.getProperty("pictures")).also { it.mkdirs() }
                ImageIO.write(captureToImage().toAwtImage(), "png", File(dir, "$name-$step.png"))
            }
            see("Use without Google"); picture("1-welcome")
            click("Use without Google")
            see("Who matters most?"); picture("2-who")
            onNode(hasSetTextAction()).performTextInput("Meena")
            onNodeWithContentDescription("Add this name").performClick()
            picture("3-who-added")
            click("Continue")
            see("Every two weeks"); picture("4-often")
            click("Continue")
            see("Turn on reminders"); picture("5-reminder")
            click("Not now")
            waitUntil(timeoutMillis = 10_000) { runBlocking { app.app.repo.snapshot.value?.contacts?.size == 1 } }
        }
    }
}
