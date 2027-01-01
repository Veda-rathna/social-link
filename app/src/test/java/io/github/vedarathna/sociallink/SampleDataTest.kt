package io.github.vedarathna.sociallink

import io.github.vedarathna.sociallink.time.*
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.rules.*
import io.github.vedarathna.sociallink.ui.nav.Route
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.annotation.Config
import kotlinx.datetime.LocalDate

/** The sample people of the app: they show every feature, and leave nothing behind. The pictures of the README come from here. */
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class SampleDataTest : ScreenTest() {
    private val s get() = app.repo.snapshot.value!!
    private fun settle() { rule.waitForIdle(); Thread.sleep(250); rule.waitForIdle() }
    private fun photo(name: String) = "data:image/webp;base64," + java.util.Base64.getEncoder().encodeToString(java.io.File("../shared/src/commonMain/composeResources/files/sample/$name.webp").readBytes())
    private fun loaded(look: String = "forest", theme: String = "light") = testContainer(Start(sampleItems(TODAY, photo = ::photo).associateByTo(LinkedHashMap()) { it.str("id") }), phone = { it.copy(look = look, theme = theme) })
    private fun show(name: String, vararg r: Route, look: String = "forest", theme: String = "light") { open(*r, container = loaded(look, theme)); settle(); shot(name) }

    @Test fun showsEveryFeature() {
        // Any day of the year, so no yearly date falls on a day that does not exist.
        for (today in listOf(TODAY, LocalDate(2028, 2, 29), LocalDate(2027, 2, 28), LocalDate(2026, 1, 1))) {
            val items = sampleItems(today); val s = Snapshot(items.associateByTo(LinkedHashMap()) { it.str("id") }.values.toList()); val r = Rules(s, today)
            assertTrue(items.all { SAMPLE in it.str("id") }); assertEquals(items.size, items.map { it.str("id") }.toSet().size)
            assertEquals(Cat.entries.toSet(), s.contacts.flatMap { it.cats }.toSet()); assertEquals(Interaction.TYPES.toSet(), s.interactions.map { it.type }.toSet())
            assertEquals((Relation.TYPES + "parent" - "family").toSet(), s.relations.map { it.type }.toSet())
            assertTrue(r.callList().size in 4..9); assertTrue(r.nextInLine().isNotEmpty()); assertTrue(r.missed().size >= 2); assertTrue(r.dueReminders().size >= 2); assertTrue(r.dueDates().size >= 2); assertTrue(r.dueEvents().isNotEmpty())
            val f = Family.of(s); assertTrue(f.members.size >= 16); assertTrue(f.members.all { f.kin(it) != null }); assertFalse(SAMPLE + "ravi" in f.members)
            assertTrue(s.circles.size >= 3 && s.gifts.any { it.given.isNotEmpty() } && s.memories.isNotEmpty())
            assertTrue(s.events.any { it.promise == "me" } && s.contacts.any { it.morePhones.isNotEmpty() && it.links.isNotEmpty() && it.custom.isNotEmpty() && it.company.isNotEmpty() })
            assertTrue(s.events.all { e -> e.people.all { s.contact(it) != null } } && s.interactions.all { x -> x.time.isNotEmpty() && x.people.all { s.contact(it) != null } })
        }
    }

    /** The example from Lifora is about sample people, adds up, and is what docs/together/SAMPLE.md says. So is our own half. */
    @Test fun theStoryWithLiforaFits() {
        val s = Snapshot(sampleItems(TODAY).associateByTo(LinkedHashMap()) { it.str("id") }.values.toList()); val f = sampleLifora(TODAY)
        val doc = java.io.File("../docs/together/SAMPLE.md").readText()
        fun says(line: String) = assertTrue(line, line in doc)
        fun day(d: LocalDate?) = d?.let { daysBetween(TODAY, it).toString() }
        f.tasks!!.forEach { t -> says("| ${t.title} | ${day(t.date) ?: "none"} | ${s.contact(t.people.single())!!.name.substringBefore(" ")} |") }
        f.owed!!.forEach { o ->
            assertTrue(s.contact(o.person)!!.name.startsWith(o.name))
            assertEquals(o.balance.toInt(), o.last.sumOf { it.amount.toInt() * if (it.kind == "lent" || it.kind == "paid") 1 else -1 })
            says("| ${o.name} | ${o.balance} | ${o.due?.let { "day " + day(it) } ?: "none"} | ${o.last.joinToString { "${it.kind} ${it.amount} on day ${day(it.date)}" }} |")
        }
        val shared = s.contacts.filter { it.id in doc }; assertEquals(6, shared.size)
        shared.forEach { c -> says("| `${c.id}` | ${c.name} | ${c.birthday?.let { "day ${day(it.withYear(TODAY.year).let { d -> if (d < TODAY) it.withYear(TODAY.year + 1) else d })}, ${it.year}" } ?: "none"} |") }
        val events = s.events.filter { "| ${it.title} |" in doc }; assertEquals(3, events.size)
        events.forEach { e -> says("| ${e.title} | ${day(e.date)} | ${e.time} | ${e.place} |".replace("|  |", "| |").replace("|  |", "| |")) }
    }

    @Test fun addAndRemoveKeepsOwnPeople() {
        open(Route.More, container = testContainer(Start(Sample.items())))
        val before = app.repo.snapshot.value!!.let { it.contacts.map { c -> c.id }.toSet() to it.interactions.size }
        fun press(row: String) { rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(row)); rule.onNodeWithText(row).performClick(); settle(); shot("sample_dialog"); rule.onAllNodesWithText(row).onLast().performClick(); settle() }
        press("Add sample data")
        assertTrue(s.hasSample); assertTrue(s.contact(SAMPLE + "arun")!!.photo.startsWith("data:image/webp")); assertTrue(s.contacts.size > before.first.size + 25); shot("sample_added"); rule.mainClock.advanceTimeBy(15_000)
        press("Remove sample data")
        assertFalse(s.hasSample); assertEquals(before.first, s.contacts.map { it.id }.toSet()); assertEquals(before.second, s.interactions.size); assertTrue(s.relations.none { SAMPLE in it.id })
    }

    @Test fun anOwnFamilyTreeIsLeftAlone() {
        val mine = Sample.items().apply { put("x", Sample.item("x", "rel", "a" to "ravi", "b" to ME, "type" to "parent")) }
        open(Route.More, container = testContainer(Start(mine)))
        app.run { addSample() }; settle()
        val f = Family.of(s); assertEquals(setOf("ravi"), f.parentsOf(ME)); assertNull(f.kin(SAMPLE + "murugan"))
        assertTrue(s.contact(SAMPLE + "vikram") != null)
    }

    @Test fun emptyAppOffersIt() { open(container = testContainer()); rule.onNodeWithText("Add sample data").performClick(); settle(); rule.onAllNodesWithText("Add sample data").onLast().performClick(); settle(); assertTrue(s.hasSample) }

    @Test fun today() = show("show_today")
    @Test fun people() = show("show_people", Route.People)
    @Test fun person() = show("show_person", Route.Person(SAMPLE + "arun"))
    @Test fun personDark() = show("show_person_dark", Route.Person(SAMPLE + "meena"), theme = "dark")
    @Test fun calendar() = show("show_calendar", Route.Calendar)
    private fun withCalendar(name: String, r: Route) {
        val before = TestPhone.calendar
        val me = CalendarInfo("1", "me@example.com", "me@example.com", 0xFF4285F4.toInt(), true, true, true)
        fun e(id: Long, title: String, n: Int, time: String, end: String, place: String = "") = PhoneEvent("$id", "1", title, TODAY.plusDays(n), time = time, endTime = end, place = place, color = me.color, begin = id)
        TestPhone.calendar = FakeCalendar(listOf(me), listOf(e(1, "Lunch with Priya", -1, "13:00", "14:00", "Nungambakkam"), e(2, "Site visit", 0, "10:00", "11:30", "Velachery"), e(3, "Dentist", 0, "17:15", "17:45"), e(4, "Trip to Madurai", 4, "", ""), e(5, "Budget review", 8, "15:00", "16:00")))
        org.robolectric.Shadows.shadowOf(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()).grantPermissions(android.Manifest.permission.READ_CALENDAR, android.Manifest.permission.WRITE_CALENDAR)
        try { open(r, container = testContainer(Start(sampleItems(TODAY, photo = ::photo).associateByTo(LinkedHashMap()) { it.str("id") }), phone = { it.copy(theme = "light", calendarShown = true) })); settle(); shot(name)
            if (r == Route.Today) { rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Lunch with Priya")); rule.onNode(hasScrollToNodeAction()).performTouchInput { swipeUp(centerY, centerY - 300f) }; settle(); shot(name + "2") } }
        finally { TestPhone.calendar = before }
    }
    @Test fun phoneCalendar() = withCalendar("show_gcal", Route.Calendar)
    @Test fun phoneMeeting() = withCalendar("show_met", Route.Today)
    @Test fun history() = show("show_history", Route.History)
    @Test fun circles() = show("show_circles", Route.Circles)
    @Test fun badge() { open(Route.Circles, Route.EditCircle(SAMPLE + "college"), container = loaded()); settle(); rule.onNodeWithText("Badge").performClick(); settle(); shot("show_badge") }
    @Test fun circlesDark() = show("show_circles_dark", Route.Circles, look = "ocean", theme = "dark")
    @Test fun circlePage() = show("show_circle", Route.Circles, Route.CircleDetail(SAMPLE + "trek"))
    @Test fun tree() = show("show_tree", Route.FamilyTree())
    @Test fun treeOcean() = show("show_tree_ocean", Route.FamilyTree(), look = "ocean", theme = "dark")
    @Test fun treeViolet() = show("show_tree_violet", Route.FamilyTree(), look = "violet")
    @Test fun treeSheet() { open(Route.FamilyTree(), container = loaded()); settle(); rule.onAllNodesWithText("Anitha Prabhu").onFirst().performClick(); settle(); shot("show_tree_sheet") }
    @Test fun treeWhole() { open(Route.FamilyTree(), container = loaded()); settle(); rule.onNodeWithContentDescription("Show the whole tree").performClick(); settle(); shot("show_tree_whole") }
    @Test fun treeList() { open(Route.FamilyTree(), container = loaded()); settle(); rule.onNodeWithContentDescription("Show as a list").performClick(); settle(); shot("show_tree_list") }
    @Test @Config(qualifiers = "w1000dp-h700dp-xhdpi") fun treeTablet() = show("show_tree_tablet", Route.FamilyTree(), look = "lagoon")
    @Test @Config(qualifiers = "w1000dp-h700dp-xhdpi") fun tablet() = show("show_tablet", Route.People, Route.Person(SAMPLE + "arun"))

    /** Everything drawn in the colour of a branch. */
    private fun wood(): Int { val p = rule.onRoot().captureToImage().toPixelMap(); val leaf = 0.68f; val c = androidx.compose.ui.graphics.lerp(back, ink, leaf); var n = 0
        for (y in 0 until p.height step 3) for (x in 0 until p.width step 3) { val q = p[x, y]; if (kotlin.math.abs(q.red - c.red) + kotlin.math.abs(q.green - c.green) + kotlin.math.abs(q.blue - c.blue) < 0.03f) n++ }
        return n }
    private val scheme by lazy { io.github.vedarathna.sociallink.ui.theme.Look.of("forest").colors(false) }
    private val back get() = scheme.background
    private val ink get() = scheme.primary

    @Test fun branchesStayWhenOtherDataChanges() {
        open(Route.FamilyTree(), container = loaded()); settle(); val full = wood(); assertTrue(full > 20)
        rule.mainClock.autoAdvance = false
        repeat(3) { app.run { log(listOf(SAMPLE + "arun")) }; repeat(4) { Thread.sleep(60); rule.mainClock.advanceTimeByFrame(); assertTrue("branches went away", wood() > full * 0.9) } }
        rule.mainClock.autoAdvance = true
    }
    @Test fun branchesStayWhenTheTreeIsMoved() {
        open(Route.FamilyTree(), container = loaded()); settle()
        rule.onRoot().performTouchInput { swipe(center, center + androidx.compose.ui.geometry.Offset(-300f, -150f), 300) }; settle(); shot("tree_moved"); assertTrue(wood() > 20)
    }
    @Test fun branchesStayWhenAChildIsAdded() {
        open(Route.FamilyTree(), container = loaded()); settle(); app.run { addRelative(SAMPLE + "selvi", "child", null, "Baby") }; settle(); shot("tree_added"); assertTrue(wood() > 20)
    }
}
