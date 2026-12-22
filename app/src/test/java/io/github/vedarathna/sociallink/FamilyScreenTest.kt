package io.github.vedarathna.sociallink

import androidx.compose.ui.test.*
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.rules.ME
import io.github.vedarathna.sociallink.ui.nav.Route
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.annotation.Config

/** A family of three generations and more, on top of the usual sample. */
private fun familyItems(): LinkedHashMap<String, JsonObject> = Sample.items().apply {
    val names = mapOf("dad" to "Murugan Raman", "mum" to "Kamala Devi", "wife" to "Anitha", "son" to "Kavin", "girl" to "Nila", "grandpa" to "Raman Pillai", "grandma" to "Lakshmi", "uncle" to "Senthil Raman", "aunt" to "Geetha", "cousin" to "Vignesh")
    names.forEach { (id, n) -> put(id,  Sample.item(id, "contact", "name" to n, "cats" to listOf("family"), "keep" to if (id in listOf("dad", "wife", "uncle")) "30" else "0", "added" to java.time.LocalDate.of(2026, 12, 22).minusDays(if (id == "uncle") 60 else 15).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli())) }
    var n = 0
    fun rel(a: String, b: String, t: String) { val id = "fr${n++}"; put(id,  Sample.item(id, "rel", "a" to a, "b" to b, "type" to t)) }
    rel("dad", ME, "parent"); rel("mum", ME, "parent"); rel("dad", "mum", "spouse"); rel(ME, "selvi", "sibling"); rel(ME, "wife", "spouse")
    for (k in listOf("son", "girl")) { rel(ME, k, "parent"); rel("wife", k, "parent") }
    rel("grandpa", "dad", "parent"); rel("grandma", "dad", "parent"); rel("grandpa", "grandma", "spouse"); rel("dad", "uncle", "sibling"); rel("uncle", "aunt", "spouse"); rel("uncle", "cousin", "parent"); rel("aunt", "cousin", "parent")
    remove("r2")
}

@Config(qualifiers = "w411dp-h891dp-xhdpi")
class FamilyScreenTest : ScreenTest() {
    private fun openFamily(look: String = "forest", theme: String = "light", items: LinkedHashMap<String, JsonObject> = familyItems()) = open(Route.FamilyTree(), container = testContainer(FakeApi(items), phone = { it.copy(look = look, theme = theme) }))
    private fun text(t: String) = rule.onNodeWithText(t)

    @Test fun tree() { openFamily(); text("Kamala Devi").assertExists(); rule.onAllNodesWithText("Aunt or uncle").assertCountEquals(2); shot("family-tree") }
    @Test fun treeDark() { openFamily("ocean", "dark"); shot("family-dark") }
    @Test fun treeViolet() { openFamily("violet"); shot("family-violet") }
    @Test fun list() { openFamily(); rule.onNodeWithContentDescription("Show as a list").performClick(); shot("family-list"); text("Your family").assertExists() }

    @Test fun startWithAParent() {
        openFamily(items = Sample.items().apply { remove("r2") })
        shot("family-empty")
        text("Parent").performClick(); rule.onNode(hasSetTextAction()).performTextInput("Kamala"); rule.waitForIdle(); shot("family-choose")
        text("Add “Kamala” as a new person").performClick(); rule.waitForIdle(); Thread.sleep(200); rule.waitForIdle()
        val s = app.repo.snapshot.value!!
        val kamala = s.contacts.single { it.name == "Kamala" }
        assertEquals("0", kamala.keep); assertTrue(s.relations.any { it.a == kamala.id && it.b == ME && it.type == "parent" })
        shot("family-first")
    }

    @Test fun addingAChildToACouple() {
        openFamily()
        rule.onAllNodesWithText("Anitha").onFirst().performClick(); rule.waitForIdle(); shot("family-sheet")
        text("Add").assertExists()
        rule.onAllNodes(hasText("Child") and hasClickAction()).onLast().performClick()
        rule.onNode(hasSetTextAction()).performTextInput("Tara"); text("Add “Tara” as a new person").performClick()
        rule.waitForIdle(); Thread.sleep(200); rule.waitForIdle()
        val s = app.repo.snapshot.value!!; val id = s.contacts.single { it.name == "Tara" }.id
        assertEquals(setOf(ME, "wife"), s.relations.filter { it.b == id }.map { it.a }.toSet())
    }

    @Test fun placeSomeoneFromTheFamilyCategory() {
        openFamily()
        text("Ravi Shankar").performClick(); rule.waitForIdle()
        rule.onAllNodes(hasText("Sibling") and hasClickAction()).onLast().performClick(); shot("family-place")
        text("Put in the tree").performClick(); rule.waitForIdle(); Thread.sleep(200); rule.waitForIdle()
        assertTrue(app.repo.snapshot.value!!.relations.any { it.a == ME && it.b == "ravi" && it.type == "sibling" })
        text("Not in the tree yet").assertDoesNotExist()
    }

    @Test fun removingALink() {
        openFamily()
        text("Vignesh").performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("Remove the link to Geetha").performScrollTo().performClick(); rule.waitForIdle(); Thread.sleep(200)
        assertFalse(app.repo.snapshot.value!!.relations.any { it.a == "aunt" && it.b == "cousin" })
    }

    @Test fun moveAndZoom() {
        openFamily()
        rule.onNodeWithContentDescription("Family tree. Use", substring = true).performTouchInput { swipeLeft() }
        rule.onNodeWithContentDescription("Show the whole tree").assertExists(); shot("family-moved")
        rule.onNodeWithContentDescription("Show the whole tree").performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("Show the whole tree").assertDoesNotExist(); shot("family-whole")
    }

    @Test fun personPageShowsBothSidesOfAParentLink() {
        open(Route.Person("dad"), container = testContainer(FakeApi(familyItems())))
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Connections")); text("Connections").performClick(); rule.waitForIdle()
        text("You").assertExists(); rule.onAllNodesWithText("Child").onFirst().assertExists(); shot("family-connections")
    }

    @Test fun nothingSendsPeopleToTheWebsite() {
        val c = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        R.string::class.java.fields.filter { it.declaringClass == R.string::class.java }.forEach { f ->
            val t = runCatching { c.getString(f.getInt(null)) }.getOrDefault("")
            if (!f.name.contains("_m3") && !f.name.startsWith("common_")) assertFalse(f.name + ": " + t, t.contains("website", true))
        }
    }

    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 2f) fun narrowAndLarge() { openFamily(); shot("family-large"); text("You").performClick(); rule.waitForIdle(); shot("family-large-sheet") }
    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi") fun tablet() { openFamily("lagoon"); shot("family-tablet") }
    @Test @Config(qualifiers = "w891dp-h411dp-xhdpi") fun sideways() { openFamily(); shot("family-sideways") }
}
