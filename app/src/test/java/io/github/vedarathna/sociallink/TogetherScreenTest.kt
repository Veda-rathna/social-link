package io.github.vedarathna.sociallink

import androidx.compose.ui.test.*
import io.github.vedarathna.sociallink.ui.nav.Route
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** The pages for working together with Lifora, with a pretend Lifora. */
@org.robolectric.annotation.Config(qualifiers = "w411dp-h891dp-xhdpi")
class TogetherScreenTest : ScreenTest() {
    private val drive = FakeDrive()
    private val google = FakeGoogle().also { it.drive = drive }
    private val lifora = FakeLifora(drive)
    private fun container(sample: Boolean = true) = testContainer(Start(if (sample) Sample.items() else LinkedHashMap()), drive = drive, connected = true, google = google, device = ::withLifora)
    private fun settle() { val end = System.currentTimeMillis() + 10_000; do { org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(10) } while (app.together!!.state.value.busy && System.currentTimeMillis() < end); rule.waitForIdle() }
    /** Saving happens in the background, so a test waits until [done], at most ten seconds. */
    private fun until(done: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!done() && System.currentTimeMillis() < end) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(10) }
        rule.waitForIdle(); assertTrue(done())
    }
    private fun sync() { runBlocking { repeat(2) { app.repo.syncNow() } }; rule.waitForIdle(); Thread.sleep(100); rule.waitForIdle() }

    @Test fun fromConnectingToAPerson() {
        open(Route.Together(), container = container())
        shot("lifora-1-off")
        rule.onNodeWithText("Connect").performClick(); settle()
        rule.onNodeWithText("One more step in Lifora").assertExists(); shot("lifora-2-wait")
        lifora.names = listOf(obj("key" to "m2", "name" to "Ravi", "from" to "owed"), obj("key" to "m3", "name" to "meena  lakshmi", "from" to "owed"), obj("key" to "m4", "name" to "Sundar from the cricket club", "from" to "trip"))
        lifora.write(); sync()
        rule.onNodeWithText("Connected with Lifora").assertExists(); shot("lifora-3-on")
        rule.onNodeWithText("3 people are not linked yet").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Is Meena Lakshmi").assertExists()
        rule.onNodeWithText("Add the rest").performClick(); shot("lifora-4-match")
        rule.onNodeWithText("Ravi").performClick(); rule.waitForIdle(); shot("lifora-5-choose")
        rule.onNodeWithText("Not now").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Save").performClick(); until { app.repo.snapshot.value!!.requests.size == 2 }
        assertTrue(app.repo.snapshot.value!!.contacts.any { it.name == "Sundar from the cricket club" })
    }

    @Test fun aPersonShowsMoneyAndTasks() {
        val c = container(); runBlocking { c.together!!.connect(); while (c.together!!.state.value.busy) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); kotlinx.coroutines.delay(5) }; lifora.write(); repeat(2) { c.repo.syncNow() } }
        open(Route.People, Route.Person("arun"), container = c)
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Add a task in Lifora"))
        rule.onNodeWithText("Owes you ₹500").assertExists(); shot("lifora-6-person")
        rule.onNodeWithContentDescription("Tick Return the drill").performClick(); until { app.repo.snapshot.value!!.requests.size == 1 }
        rule.onNodeWithText("Lifora will be updated soon").assertExists(); shot("lifora-7-ticked")
        rule.onNodeWithText("Update in Lifora").performClick(); assertEquals("lifora-test://open?tab=money&focus=m1", opened.last())
        rule.onNodeWithText("Add a task in Lifora").performClick(); assertEquals("lifora-test://open?action=task&person=arun", opened.last())
    }

    @Test fun anEmptyAppOffersIt() {
        open(Route.People, container = container(false)); shot("lifora-8-empty")
        rule.onNodeWithText("Use my people from Lifora").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Use with Lifora").assertExists()
    }

    /** Before the two apps are connected, only More offers it. */
    private fun mentions(n: Int, vararg route: Route) { open(*route, container = container()); rule.onAllNodes(hasText("Lifora", substring = true)).assertCountEquals(n) }
    @Test fun todayDoesNotMentionIt() = mentions(0)
    @Test fun peopleDoNotMentionIt() = mentions(0, Route.People)
    @Test fun aPersonDoesNotMentionIt() = mentions(0, Route.People, Route.Person("arun"))
    @Test fun moreOffersIt() = mentions(1, Route.More)

    @Test fun theNormalAppNeverOpensTheTestFolder() {
        open(Route.Today); val normal = app.platform.tie!!
        assertEquals(listOf("Social Link and Lifora", "lifora", false), listOf(normal.folder, normal.lifora, normal.test))
    }

    @Test fun sampleBeforeConnecting() {
        val c = container(false); runBlocking { c.actions.addSample() }
        open(Route.People, Route.Person("demo_ravi"), container = c)
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Lifora, an example")); rule.onNodeWithText("You owe ₹2,000").assertExists(); shot("lifora-9-example")
    }

    private fun example(vararg text: String) { rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Lifora, an example")); text.forEach { rule.onNodeWithText(it).assertExists() } }

    @Test fun theNormalAppShowsTheExampleToo() {
        val c = testContainer(); runBlocking { c.actions.addSample() }; assertFalse(c.platform.tie!!.test)
        open(Route.People, Route.Person("demo_kumar"), container = c)
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Add a task in Lifora")); example("Owes you ₹6,000", "Ask Kumar about the scaffolding rental"); shot("lifora-10-example-normal")
        rule.onNodeWithContentDescription("Tick Ask Kumar about the scaffolding rental").performClick(); rule.waitForIdle()
        rule.onNodeWithText("This is an example. Connect Lifora under More to see your own.").assertExists()
        assertTrue(app.repo.snapshot.value!!.requests.isEmpty())
    }

    /** In the normal app, somebody in Lifora with the same name as a sample person is never taken for them, and the sample person keeps the example. */
    @Test fun sampleAndRealStayApart() {
        val c = testContainer(drive = drive, connected = true, google = google)
        runBlocking { c.actions.addSample(); c.together!!.connect(); while (c.together!!.state.value.busy) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); kotlinx.coroutines.delay(5) } }
        lifora.names = listOf(obj("key" to "k1", "name" to "Kumar", "from" to "owed")); lifora.write(test = false); runBlocking { repeat(2) { c.repo.syncNow() } }
        open(Route.TogetherPeople, container = c)
        rule.onNodeWithText("Kumar").assertExists(); rule.onNodeWithText("Is Kumar").assertDoesNotExist()
        rule.onNodeWithText("Kumar").performClick(); rule.waitForIdle(); rule.onNodeWithText("Choose a person").assertDoesNotExist()
        assertFalse("demo_" in lifora.read.toString())
    }
}
