package io.github.vedarathna.sociallink

import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollToNode
import io.github.vedarathna.sociallink.data.edit
import io.github.vedarathna.sociallink.ui.nav.Route
import kotlinx.serialization.json.JsonObject
import io.github.vedarathna.sociallink.ui.kit.initials
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Long, short, missing and unusual details that real people have, on a narrow phone and with large text. */
class WorstCaseTest : ScreenTest() {
    private fun item(id: String, kind: String, vararg f: Pair<String, Any?>) = JsonObject(emptyMap()).edit("id" to id, "kind" to kind, *f)
    private fun api() = FakeApi(listOf(
        item("p1", "contact", "name" to "Venkatanarasimharajuvaripeta Balasubramaniam Iyer", "cats" to listOf("mentor", "family", "close", "office"), "birthday" to "1940-12-22", "phone" to "+91 98400 11111", "nick" to "Periyappa from the old house in Kumbakonam",
            "email" to "venkatanarasimharaju.balasubramaniam@northern-railway-holdings.example.com", "work" to "Retired deputy chief engineer, bridges and structures", "city" to "Thiruvananthapuram", "tags" to "temple trips, carnatic music, bridges, morning walks", "keep" to "1"),
        item("p2", "contact", "name" to "J", "cats" to listOf("friend"), "phone" to "98400 22222"),
        item("p3", "contact", "name" to "😀 Ravi", "cats" to listOf("close"), "birthday" to "1900-12-24"),
        item("p4", "contact", "name" to "செல்வி இராமன்", "cats" to listOf("family"), "phone" to "98400 33333"),
        item("p5", "contact", "name" to "Dr. Nguyễn Thị Minh Khai", "cats" to listOf("office"), "phone" to "98400 44444"),
        item("i1", "inter", "type" to "call", "date" to TODAY.minusDays(1284), "people" to listOf("p1"), "note" to "A long talk about the wedding, the land papers, the hospital visit and who will bring the vessels"),
        item("e1", "event", "title" to "Housewarming and Sathyanarayana pooja at the new house near the lake", "date" to TODAY, "time" to "05:30", "place" to "Plot 14, Third Cross Street, Lake View Extension, Thiruvananthapuram", "people" to listOf("p1", "p2", "p3", "p4", "p5")),
        item("g1", "group", "name" to "Railway quarters neighbours 1984 to 1997", "color" to "#8C5CFF", "members" to listOf("p1", "p2", "p3", "p4", "p5")),
        item("gi1", "gift", "contact" to "p1", "text" to "A framed photograph of the old railway bridge at Pamban with everyone's names", "given" to "", "created" to 1),
    ).associateByTo(LinkedHashMap()) { it["id"].toString().trim('"') })

    private fun look(name: String, vararg route: Route, large: Boolean = false, scrollTo: String? = null) {
        if (large) RuntimeEnvironment.setFontScale(2f)
        open(*route, container = testContainer(api()))
        if (scrollTo != null) rule.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText(scrollTo))
        shot("worst_$name")
    }

    @Test fun initialsOfUnusualNames() {
        assertEquals(listOf("VB", "J", "R", "NT", "செ", "D", "?"), listOf("Venkata Balasubramaniam Iyer", "J", "😀 Ravi", "Dr. Nguyễn Thị Minh Khai", "செல்வி இராமன்", "Dr", "😀").map(::initials))
    }

    @Test @Config(qualifiers = NARROW) fun today() = look("today")
    @Test @Config(qualifiers = NARROW) fun todayEnd() = look("today_end", scrollTo = "Coming up")
    @Test @Config(qualifiers = NARROW) fun people() = look("people", Route.People)
    @Test @Config(qualifiers = NARROW) fun person() = look("person", Route.People, Route.Person("p1"))
    @Test @Config(qualifiers = NARROW) fun gifts() = look("person_2", Route.People, Route.Person("p1"), scrollTo = "Details")
    @Test @Config(qualifiers = NARROW) fun circle() = look("circle", Route.More, Route.CircleDetail("g1"))
    @Test @Config(qualifiers = NARROW) fun calendar() = look("calendar", Route.Calendar)
    @Test fun todayLarge() = look("today_large", large = true)
    @Test fun peopleLarge() = look("people_large", Route.People, large = true)
    @Test fun personLarge() = look("person_large", Route.People, Route.Person("p1"), large = true)
    @Test fun moreLarge() = look("more_large", Route.More, large = true)
    @Test fun calendarLarge() = look("calendar_large", Route.Calendar, large = true)

    private companion object { const val NARROW = "w320dp-h640dp-xhdpi" }
}
