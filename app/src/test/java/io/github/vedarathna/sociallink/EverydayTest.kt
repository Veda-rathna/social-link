package io.github.vedarathna.sociallink

import io.github.vedarathna.sociallink.ui.Shared
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.test.core.app.ApplicationProvider
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.rules.readContactCards
import io.github.vedarathna.sociallink.ui.AppRoot
import io.github.vedarathna.sociallink.device.sharedFrom
import io.github.vedarathna.sociallink.ui.calendar.firstSign
import io.github.vedarathna.sociallink.ui.nav.Route
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Messages that get out of the way, circle badges, removing data, stars, swipes, shortcuts and things shared from other apps. */
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class EverydayTest : ScreenTest() {
    private val s get() = app.repo.snapshot.value!!
    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private fun settle() { rule.waitForIdle(); Thread.sleep(250); rule.waitForIdle() }
    private fun tap(text: String) { rule.onAllNodesWithText(text).onLast().performClick(); settle() }
    private fun find(text: String) { rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text)); settle() }
    private fun start(target: String? = null, shared: Shared? = null) {
        app = testContainer(Start(Sample.items()))
        rule.setContent { AppRoot(app, target, shared = shared) }
        settle()
    }

    // ---- messages ----

    @Test fun messageGoesWhenSomethingElseIsTouched() {
        open(Route.People, Route.Person("arun")); settle()
        rule.onNodeWithContentDescription("Star").performClick(); settle()
        rule.onNodeWithText("Undo").assertIsDisplayed(); shot("message_star")
        rule.onRoot().performTouchInput { click(Offset(width * 0.5f, height * 0.3f)) }; settle()
        rule.onNodeWithText("Undo").assertDoesNotExist(); assertTrue(s.contact("arun")!!.star)
    }

    @Test fun messageStaysForItsOwnButton() {
        open(Route.People, Route.Person("arun")); settle()
        rule.onNodeWithContentDescription("Star").performClick(); settle(); tap("Undo")
        assertFalse(s.contact("arun")!!.star)
    }

    @Test fun messageIsAboveTheSaveButton() {
        open(Route.Circles, Route.EditCircle()); settle(); tap("Save"); shot("message_above_save")
        val save = rule.onNodeWithText("Save").getBoundsInRoot()
        val message = rule.onAllNodesWithText("Give the circle a name.").fetchSemanticsNodes().maxOf { it.boundsInRoot.bottom }
        assertTrue(message < with(rule.density) { save.top.toPx() })
        rule.onNodeWithText("Save").assertIsDisplayed()
    }

    // ---- circles ----

    @Test fun badgeWithEmojiIconAndShape() {
        open(Route.Circles, Route.EditCircle("g1")); settle(); tap("Badge"); shot("badge_sheet")
        rule.onNodeWithContentDescription("Heart").performClick(); tap("Emoji"); shot("badge_emoji")
        rule.onNodeWithContentDescription("🏏").performScrollTo().performClick(); settle()
        rule.onNodeWithText("Done").performScrollTo(); tap("Done"); tap("Save")
        assertEquals("heart" to "emoji:🏏", s.circle("g1")!!.run { shape to mark })
    }
    @Test fun badgeWithIcon() {
        open(Route.Circles, Route.EditCircle("g1")); settle(); tap("Badge"); tap("Icon"); rule.onNodeWithContentDescription("Hiking").performScrollTo().performClick(); settle(); shot("badge_icon")
        rule.onNodeWithText("Done").performScrollTo(); tap("Done"); shot("badge_form"); tap("Save"); assertEquals("icon:hiking", s.circle("g1")!!.mark)
    }
    @Test fun badgeWithTypedEmoji() {
        open(Route.Circles, Route.EditCircle("g1")); settle(); tap("Badge"); tap("Emoji")
        val box = rule.onNode(hasSetTextAction() and hasText("Any other emoji from your keyboard", substring = true)); box.performScrollTo(); box.performTextInput("🦚"); settle(); box.performTextInput("🐘"); settle()
        rule.onNodeWithText("Done").performScrollTo(); tap("Done"); tap("Save"); assertEquals("emoji:🐘", s.circle("g1")!!.mark)
    }
    @Test fun oneSign() { assertEquals("A", firstSign("Arun")); assertEquals("", firstSign("  ")); assertEquals("🏏", firstSign("🏏⚽")); assertEquals("❤️", firstSign("❤️ yes")) }
    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi") fun badgeSmallPhone() { open(Route.Circles, Route.EditCircle("g1")); settle(); tap("Badge"); tap("Icon"); shot("badge_small") }

    // ---- removing data ----

    @Test fun removesOnlySampleData() {
        open(Route.More); val own = s.contacts.map { it.id }.toSet()
        app.run { addSample() }; settle(); find("Remove sample data"); shot("more_data"); tap("Remove sample data"); tap("Remove sample data")
        assertEquals(own, s.contacts.map { it.id }.toSet())
    }
    @Test fun removesEverythingAfterTheWordIsTyped() {
        open(Route.More); val people = s.contacts.size; assertTrue(people > 0)
        app.run { addSample() }; settle(); find("Remove everything"); tap("Remove everything")
        rule.onAllNodesWithText("Remove everything").onLast().assertIsNotEnabled(); shot("wipe_dialog")
        rule.onNode(hasSetTextAction()).performTextInput("Delete"); settle(); tap("Remove everything"); shot("wiped")
        assertTrue(s.contacts.isEmpty() && s.interactions.isEmpty() && s.events.isEmpty() && s.circles.isEmpty() && s.relations.isEmpty() && s.gifts.isEmpty() && s.memories.isEmpty() && s.states.isEmpty())
        tap("Undo"); assertTrue(s.contacts.size > people)
    }

    // ---- faster ways ----

    @Test fun starredComeFirst() {
        open(Route.People, Route.Person("arun")); settle(); rule.onNodeWithContentDescription("Star").performClick(); settle()
        rule.onNodeWithContentDescription("Back").performClick(); settle(); shot("people_starred")
        rule.onAllNodesWithText("Starred").onFirst().assertIsDisplayed()
    }
    private fun bar() = rule.onAllNodesWithText(s.contact("arun")!!.name).onFirst()
    private fun openArun() { open(Route.People); app.run { star(s.contact("arun")!!) }; settle() }
    @Test fun swipeLeftLogs() { openArun(); bar().performTouchInput { swipe(center, center - Offset(400f, 0f), 300) }; settle(); shot("swipe_log"); assertTrue(rule.onAllNodesWithText("Log a talk").fetchSemanticsNodes().isNotEmpty()) }
    @Test fun swipeRightCalls() { openArun(); bar().performTouchInput { swipe(center, center + Offset(400f, 0f), 300) }; settle(); assertEquals(Intent.ACTION_DIAL, shadowOf(context).nextStartedActivity?.action) }
    @Test fun halfASwipeDoesNothing() {
        openArun(); bar().performTouchInput { down(center); moveBy(Offset(60f, 0f)); moveBy(Offset(60f, 0f)) }; settle(); shot("swipe_half"); bar().performTouchInput { up() }; settle()
        assertNull(shadowOf(context).nextStartedActivity)
    }
    @Test fun swipeShown() { openArun(); bar().performTouchInput { down(center); moveBy(Offset(120f, 0f)); moveBy(Offset(120f, 0f)) }; settle(); shot("swipe_full"); bar().performTouchInput { cancel() } }
    @Test fun holdOpensTheQuickMenu() { openArun(); bar().performTouchInput { longClick() }; settle(); shot("quick_menu"); tap("Remove star"); assertFalse(s.contact("arun")!!.star) }
    @Test fun tabAgainGoesToTheTop() {
        open(Route.People); app.run { addSample() }; settle()
        rule.onNode(hasScrollToNodeAction()).performTouchInput { swipeUp() }; settle(); rule.onNode(hasScrollToNodeAction()).performTouchInput { swipeUp() }; settle()
        fun offset() = rule.onNode(hasScrollToNodeAction()).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange].value()
        assertTrue(offset() > 0f); rule.onNode(hasText("People") and hasClickAction()).performClick(); settle(); assertEquals(0f, offset())
    }
    @Test fun shortcutTalk() { start("add/talk"); shot("shortcut_talk"); rule.onAllNodesWithText("Save").onFirst().assertExists() }
    @Test fun shortcutReminder() { start("add/reminder"); rule.onNodeWithText("New reminder").assertIsDisplayed() }

    // ---- shared from other apps ----

    private fun file(type: String, bytes: ByteArray): Shared? {
        val uri = Uri.parse("content://other.app/thing"); shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { bytes.inputStream() }
        return sharedFrom(context, Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri))
    }
    @Test fun sharedText() { start(shared = sharedFrom(context, Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Likes filter coffee"))); shot("shared_text"); rule.onNodeWithText("Likes filter coffee").assertIsDisplayed() }
    @Test fun sharedContact() {
        start(shared = file("text/x-vcard", "BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Leela Menon\r\nTEL;TYPE=CELL:+44 7700 900999\r\nBDAY:1990-04-02\r\nEND:VCARD\r\n".toByteArray())); shot("shared_contact")
        tap("Save"); assertEquals("1990-04-02", s.contacts.single { it.name == "Leela Menon" }.birthday.toString())
    }
    @Test fun sharedPicture() {
        start(shared = file("image/webp", java.io.File("../shared/src/commonMain/composeResources/files/sample/hills.webp").readBytes())); shot("shared_picture"); tap("A memory with someone"); tap(s.contact("arun")!!.name); Thread.sleep(500); settle(); shot("shared_memory"); tap("Save")
        assertTrue(s.memoriesOf("arun").any { it.photo.startsWith("data:image") })
    }
    @Test fun onlyFilesOfOtherAppsAreOpened() {
        fun from(uri: String) = sharedFrom(context, Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, Uri.parse(uri)))
        assertNull(from("file:///data/data/${context.packageName}/databases/sociallink.db")); assertNull(from("content://${context.packageName}.files/cards/card.jpg")); assertNotNull(from("content://media/1"))
    }
    @Test fun oldAndNewContactCards() {
        val old = readContactCards("BEGIN:VCARD\r\nVERSION:2.1\r\nN;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:;=E0=AE=85=E0=AE=B0=E0=\r\n=AF=81=E0=AE=A3=E0=AF=8D;;;\r\nTEL;HOME:044 1\r\nTEL;CELL:98400 1\r\nEND:VCARD").single()
        assertEquals("அருண்", old.name); assertEquals("98400 1", old.phone)
        val new = readContactCards("BEGIN:VCARD\nN:Nair;Asha;;Dr.;\nitem1.EMAIL;TYPE=INTERNET:asha@exam\n ple.com\nORG:Lake\\, Hill;Eyes\nTITLE:Doctor\nBDAY:--0229\nEND:VCARD\nBEGIN:VCARD\nFN:B\nEND:VCARD")
        assertEquals(2, new.size); assertEquals(listOf("Dr. Asha Nair", "asha@example.com", "Doctor, Lake, Hill, Eyes", "1896-02-29"), new[0].run { listOf(name, email, work, birthday) })
        assertTrue(readContactCards("nothing here").isEmpty())
    }
}
