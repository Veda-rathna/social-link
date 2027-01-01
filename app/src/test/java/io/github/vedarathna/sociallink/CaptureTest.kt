package io.github.vedarathna.sociallink

import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.*
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.platform.*
import io.github.vedarathna.sociallink.rules.ME
import io.github.vedarathna.sociallink.time.*
import io.github.vedarathna.sociallink.ui.nav.Route
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** One sentence, a list of people from a file, and the family tree as a file, on the screen. */
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class CaptureTest : ScreenTest() {
    private val s get() = app.repo.snapshot.value!!
    private fun settle() { rule.waitForIdle(); Thread.sleep(250); rule.waitForIdle() }
    private fun tap(text: String) { rule.onAllNodesWithText(text).onLast().performClick(); settle() }
    private fun waitFor(what: () -> Boolean) { rule.waitUntil(8000) { shadowOf(Looper.getMainLooper()).idle(); what() }; settle() }

    /** The person picks [file], and what they save comes back in [saved]. */
    private class Hands(private val real: Pickers, private val file: String, private val saved: (NewFile) -> Unit) : Pickers {
        @Composable override fun photo(onPicked: (PickedFile?) -> Unit) = real.photo(onPicked)
        @Composable override fun camera(onTaken: (PickedFile?) -> Unit) = real.camera(onTaken)
        @Composable override fun contact(onPicked: (PhoneContact?) -> Unit) = real.contact(onPicked)
        @Composable override fun file(mimes: List<String>, extensions: List<String>, onPicked: (PickedFile?) -> Unit) = Start { onPicked(PickedFile("list.csv", file.toByteArray())); true }
        @Composable override fun save(onDone: (Boolean?) -> Unit) = StartWith<NewFile> { saved(it); onDone(true); true }
        @Composable override fun permission(permission: Permission, onAnswer: (Answer) -> Unit) = real.permission(permission, onAnswer)
        override suspend fun cardText(picture: ByteArray) = real.cardText(picture)
    }
    private fun device(file: String = "", saved: (NewFile) -> Unit = {}): (Platform) -> Platform = { p -> object : Platform by p { override val pickers: Pickers = Hands(p.pickers, file, saved) } }

    @Test fun sentenceBecomesATalk() {
        open(Route.People, Route.Person("arun")); settle()
        val before = s.interactions.size
        rule.onNodeWithContentDescription("Add").performClick(); settle(); tap("Write it in one sentence"); shot("capture_empty")
        rule.onNode(hasSetTextAction() and hasText("What happened?")).performTextInput("Had coffee with him yesterday, call him back on Friday"); settle(); shot("capture_sentence")
        rule.onNodeWithText("Next step: In 3 days", substring = true).assertExists()
        tap("Log a talk"); shot("capture_log"); tap("Save"); waitFor { s.interactions.size == before + 1 }
        val x = s.interactions.single { it.note.startsWith("Had coffee") }
        assertEquals(listOf(listOf("arun"), "meeting", TODAY.minusDays(1)), listOf(x.people, x.type, x.date)); assertEquals("nobody said when", "", x.time)
        assertTrue(s.events.any { it.reminder && it.date == TODAY.plusDays(3) && it.people == listOf("arun") })
    }
    @Test fun sharedNameIsAsked() {
        val items = Sample.items(); for (n in listOf("Zubin Shah", "Zubin Rao")) newItem("contact", "c", "id" to n, "name" to n).let { items[n] = it }
        open(Route.People, container = testContainer(Start(items))); settle()
        rule.onNodeWithContentDescription("Add").performClick(); settle(); tap("Write it in one sentence")
        rule.onNode(hasSetTextAction() and hasText("What happened?")).performTextInput("Zubin is allergic to peanuts"); settle(); tap("Zubin Rao"); shot("capture_which")
        tap("Save as a note"); tap("Save"); waitFor { "peanuts" in s.contact("Zubin Rao")!!.notes }
    }
    @Test fun linkedInList() {
        val csv = "Notes:\n\"Some emails are missing\"\n\nFirst Name,Last Name,URL,Email Address,Company,Position,Connected On\nAsha,Nair,https://www.linkedin.com/in/asha,,Blue Lake,Engineer,05 Mar 2024\nBala,Iyer,https://www.linkedin.com/in/bala,,Hill,Manager,06 Mar 2024\n"
        open(Route.More, Route.ImportFile, container = testContainer(Start(Sample.items()), device = device(csv))); settle(); shot("capture_list_ask")
        tap("Choose a file"); waitFor { rule.onAllNodesWithText("Asha Nair").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Asha Nair").performClick(); settle(); shot("capture_list"); tap("Add 1"); waitFor { s.contacts.any { it.name == "Asha Nair" } }
        val c = s.contacts.single { it.name == "Asha Nair" }
        assertEquals(listOf("Blue Lake", "Engineer", LocalDate(2024, 3, 5), listOf(Labelled("LinkedIn", "https://www.linkedin.com/in/asha"))), listOf(c.company, c.job, c.met, c.links))
        assertTrue(s.contacts.none { it.name == "Bala Iyer" })
        tap("Undo"); waitFor { s.contacts.none { it.name == "Asha Nair" } }
    }
    @Test fun familyTreeAsAFile() {
        val files = ArrayList<NewFile>()
        val items = Sample.items()
        for ((id, n) in listOf("dad" to "Murugan Raman", "mum" to "Kamala Devi", "son" to "Kavin with a very long family name")) items[id] = Sample.item(id, "contact", "name" to n, "cats" to listOf("family"))
        listOf(Triple("dad", ME, "parent"), Triple("mum", ME, "parent"), Triple("dad", "mum", "spouse"), Triple(ME, "son", "parent")).forEachIndexed { i, (a, b, t) -> items["fr$i"] = Sample.item("fr$i", "rel", "a" to a, "b" to b, "type" to t) }
        open(Route.FamilyTree(), container = testContainer(Start(items), device = device { files += it }, phone = { it.copy(theme = "dark") })); settle()
        rule.onNodeWithContentDescription("Save the family tree").performClick(); settle(); shot("capture_tree")
        tap("As a picture"); rule.onNodeWithContentDescription("Save the family tree").performClick(); settle(); tap("As a PDF, for printing")
        assertEquals(listOf("family-tree.png", "family-tree.pdf"), files.map { it.name })
        val (png, pdf) = files.map { runBlocking { it.bytes() } }
        File("build/shots/tree-file.png").writeBytes(png); File("build/shots/tree-file.pdf").writeBytes(pdf)
        assertNotNull(readPicture(png, 4000)); assertTrue(String(pdf, 0, 5) == "%PDF-")
    }
}
