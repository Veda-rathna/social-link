package io.github.vedarathna.sociallink

import androidx.compose.ui.test.*
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.rules.*
import io.github.vedarathna.sociallink.ui.nav.Route
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.annotation.Config
import java.time.LocalDate

/** The sample people of the app: they show every feature, and leave nothing behind. The pictures of the README come from here. */
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class SampleDataTest : ScreenTest() {
    private val s get() = app.repo.snapshot.value!!
    private fun settle() { rule.waitForIdle(); Thread.sleep(250); rule.waitForIdle() }
    private fun photo(name: String) = "data:image/webp;base64," + java.util.Base64.getEncoder().encodeToString(java.io.File("src/main/assets/sample/$name.webp").readBytes())
    private fun loaded(look: String = "forest", theme: String = "light") = testContainer(FakeApi(sampleItems(TODAY, photo = ::photo).associateByTo(LinkedHashMap()) { it.str("id") }), phone = { it.copy(look = look, theme = theme) })
    private fun show(name: String, vararg r: Route, look: String = "forest", theme: String = "light") { open(*r, container = loaded(look, theme)); settle(); shot(name) }

    @Test fun showsEveryFeature() {
        // Any day of the year, so no yearly date falls on a day that does not exist.
        for (today in listOf(TODAY, LocalDate.of(2028, 2, 29), LocalDate.of(2027, 2, 28), LocalDate.of(2026, 1, 1))) {
            val items = sampleItems(today); val s = Snapshot(items.associateByTo(LinkedHashMap()) { it.str("id") }.values.toList()); val r = Rules(s, today)
            assertTrue(items.all { SAMPLE in it.str("id") }); assertEquals(items.size, items.map { it.str("id") }.toSet().size)
            assertEquals(Cat.entries.toSet(), s.contacts.flatMap { it.cats }.toSet()); assertEquals(Interaction.TYPES.toSet(), s.interactions.map { it.type }.toSet())
            assertEquals((Relation.TYPES + "parent" - "family").toSet(), s.relations.map { it.type }.toSet())
            assertTrue(r.callList().size in 4..9); assertTrue(r.nextInLine().isNotEmpty()); assertTrue(r.missed().size >= 2); assertTrue(r.dueReminders().size >= 2); assertTrue(r.dueDates().size >= 2); assertTrue(r.dueEvents().isNotEmpty())
            val f = Family.of(s); assertTrue(f.members.size >= 16); assertTrue(f.members.all { f.kin(it) != null }); assertFalse(SAMPLE + "ravi" in f.members)
            assertTrue(s.circles.size >= 3 && s.gifts.any { it.given.isNotEmpty() } && s.memories.isNotEmpty())
            assertTrue(s.events.all { e -> e.people.all { s.contact(it) != null } } && s.interactions.all { x -> x.time.isNotEmpty() && x.people.all { s.contact(it) != null } })
        }
    }

    @Test fun addAndRemoveKeepsOwnPeople() {
        open(Route.More, container = testContainer(FakeApi(Sample.items())))
        val before = app.repo.snapshot.value!!.let { it.contacts.map { c -> c.id }.toSet() to it.interactions.size }
        fun press(row: String, button: String) { rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(row)); rule.onNodeWithText(row).performClick(); settle(); shot("sample_dialog"); rule.onNodeWithText(button).performClick(); settle() }
        press("Sample data", "Add sample data")
        assertTrue(s.hasSample); assertTrue(s.contact(SAMPLE + "arun")!!.photo.startsWith("data:image/webp")); assertTrue(s.contacts.size > before.first.size + 25); shot("sample_added"); rule.mainClock.advanceTimeBy(15_000)
        press("Sample data", "Remove sample data")
        assertFalse(s.hasSample); assertEquals(before.first, s.contacts.map { it.id }.toSet()); assertEquals(before.second, s.interactions.size); assertTrue(s.relations.none { SAMPLE in it.id })
    }

    @Test fun anOwnFamilyTreeIsLeftAlone() {
        val mine = Sample.items().apply { put("x", Sample.item("x", "rel", "a" to "ravi", "b" to ME, "type" to "parent")) }
        open(Route.More, container = testContainer(FakeApi(mine)))
        app.run { addSample() }; settle()
        val f = Family.of(s); assertEquals(setOf("ravi"), f.parentsOf(ME)); assertNull(f.kin(SAMPLE + "murugan"))
        assertTrue(s.contact(SAMPLE + "vikram") != null)
    }

    @Test fun emptyAppOffersIt() { open(container = testContainer(FakeApi())); rule.onNodeWithText("Add sample data").performClick(); settle(); rule.onAllNodesWithText("Add sample data").onLast().performClick(); settle(); assertTrue(s.hasSample) }

    @Test fun today() = show("show_today")
    @Test fun people() = show("show_people", Route.People)
    @Test fun person() = show("show_person", Route.Person(SAMPLE + "arun"))
    @Test fun personDark() = show("show_person_dark", Route.Person(SAMPLE + "meena"), theme = "dark")
    @Test fun calendar() = show("show_calendar", Route.Calendar)
    @Test fun history() = show("show_history", Route.History)
    @Test fun circles() = show("show_circles", Route.Circles)
    @Test fun tree() = show("show_tree", Route.FamilyTree())
    @Test fun treeOcean() = show("show_tree_ocean", Route.FamilyTree(), look = "ocean", theme = "dark")
    @Test fun treeViolet() = show("show_tree_violet", Route.FamilyTree(), look = "violet")
    @Test fun treeSheet() { open(Route.FamilyTree(), container = loaded()); settle(); rule.onAllNodesWithText("Anitha Prabhu").onFirst().performClick(); settle(); shot("show_tree_sheet") }
    @Test fun treeWhole() { open(Route.FamilyTree(), container = loaded()); settle(); rule.onNodeWithContentDescription("Show the whole tree").performClick(); settle(); shot("show_tree_whole") }
    @Test fun treeList() { open(Route.FamilyTree(), container = loaded()); settle(); rule.onNodeWithContentDescription("Show as a list").performClick(); settle(); shot("show_tree_list") }
    @Test @Config(qualifiers = "w1000dp-h700dp-xhdpi") fun treeTablet() = show("show_tree_tablet", Route.FamilyTree(), look = "lagoon")
    @Test @Config(qualifiers = "w1000dp-h700dp-xhdpi") fun tablet() = show("show_tablet", Route.People, Route.Person(SAMPLE + "arun"))
}
