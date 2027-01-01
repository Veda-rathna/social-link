package io.github.vedarathna.sociallink

import io.github.vedarathna.sociallink.time.*
import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.provider.ContactsContract
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.test.core.app.ApplicationProvider
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.platform.Features
import io.github.vedarathna.sociallink.ui.kit.PHOTO_ROOM
import io.github.vedarathna.sociallink.ui.kit.personPhoto
import io.github.vedarathna.sociallink.ui.nav.Route
import io.github.vedarathna.sociallink.ui.theme.Look
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.fakes.RoboCursor
import java.io.File
import kotlinx.datetime.LocalDate

@Config(qualifiers = "w411dp-h891dp-xhdpi")
class PhotosDatesLooksTest : ScreenTest() {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private fun settle() = repeat(10) { rule.waitForIdle(); Thread.sleep(40) }
    private fun rec(id: String, kind: String, vararg f: Pair<String, Any?>) = kotlinx.serialization.json.JsonObject(emptyMap()).edit("id" to id, "kind" to kind, *f)
    private fun tap(text: String) { rule.onAllNodesWithText(text).onLast().performClick(); settle() }
    private fun turn(wheel: String, to: Int) { rule.onNodeWithContentDescription(wheel).performSemanticsAction(SemanticsActions.SetProgress) { it(to.toFloat()) }; settle() }
    private fun saved(id: String) = app.repo.snapshot.value!!.contact(id)!!

    /** A made-up portrait: plain shapes with a little noise, like a photo. */
    private fun picture(name: String, w: Int = 900, h: Int = 1200, tone: Int = 0xFF7A9E8C.toInt()): String {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG); val r = java.util.Random(4)
        c.drawColor(tone); repeat(4000) { p.color = Color.argb(60, r.nextInt(255), r.nextInt(255), r.nextInt(255)); c.drawCircle(r.nextFloat() * w, r.nextFloat() * h, 14f, p) }
        p.color = 0xFF3B4A57.toInt(); c.drawOval(w * .1f, h * .62f, w * .9f, h * 1.2f, p); p.color = 0xFFC98F6B.toInt(); c.drawOval(w * .3f, h * .22f, w * .7f, h * .66f, p); p.color = 0xFF2B2320.toInt(); c.drawArc(w * .28f, h * .17f, w * .72f, h * .55f, 180f, 180f, true, p)
        val f = File(context.cacheDir, "$name.png"); f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) }
        return Uri.fromFile(f).toString()
    }

    private fun file(name: String, tone: Int = 0xFF7A9E8C.toInt()) = File(Uri.parse(picture(name, tone = tone)).path!!).readBytes()

    // ---- the birthday box ----

    @Test fun birthdayOpensWithoutTheKeyboard() {
        open(Route.People, Route.EditPerson("arun"))
        rule.onNodeWithText("Name").performClick()
        rule.onNodeWithText("Birthday").performScrollTo().performClick(); settle()
        // Nothing in the window takes text, and no box behind it keeps the keyboard.
        rule.onAllNodes(hasSetTextAction() and hasAnyAncestor(isDialog())).assertCountEquals(0)
        rule.onAllNodes(isFocused() and hasSetTextAction()).assertCountEquals(0)
        shot("birthday")
        turn("Day", 1); turn("Month", 11); turn("Year", 1990 - 1901)
        shot("birthday_turned")
        tap("OK"); rule.onNodeWithText("2 December 1990").assertExists()
        tap("Save"); assertEquals(LocalDate(1990, 12, 2), saved("arun").birthday)
    }

    @Test fun birthdayWithoutAYear() {
        open(Route.People, Route.EditPerson("arun"))
        rule.onNodeWithText("Birthday").performScrollTo().performClick(); settle()
        rule.onNodeWithText("I don't know the year").performClick(); settle()
        turn("Month", 1); turn("Day", 28); shot("birthday_no_year")
        tap("OK"); rule.onNodeWithText("29 February").assertExists()
        tap("Save"); assertEquals("1896-02-29", saved("arun").json.str("birthday"))
        assertNull(io.github.vedarathna.sociallink.rules.Rules(app.repo.snapshot.value!!, TODAY).nextDate(saved("arun"))!!.years)
    }

    @Test fun shorterMonthsMoveTheDay() {
        open(Route.People, Route.EditPerson("arun"))
        rule.onNodeWithText("Birthday").performScrollTo().performClick(); settle()
        turn("Day", 30); turn("Month", 3); tap("OK"); rule.onNodeWithText("30 April 1996").assertExists()
    }

    @Test @Config(qualifiers = "w320dp-h560dp-xhdpi", fontScale = 2f) fun birthdayFitsASmallPhoneWithLargeText() {
        open(Route.People, Route.EditPerson("arun")); rule.onNodeWithText("Birthday").performScrollTo().performClick(); settle(); shot("birthday_large")
        tap("OK"); rule.onNodeWithText("31 January 1996").assertExists()
    }

    @Test @Config(qualifiers = "w891dp-h411dp-land-xhdpi") fun calendarFitsASidewaysPhone() {
        open(Route.Today, Route.EditEvent()); rule.onNodeWithText("Date").performClick(); settle(); shot("date_land"); tap("OK"); rule.onNodeWithText("22 December 2026").assertExists()
    }

    @Test fun calendarHasNoTypingMode() {
        open(Route.Today, Route.EditEvent()); rule.onNodeWithText("Date").performClick(); settle(); shot("date")
        rule.onAllNodesWithContentDescription("Switch to text input mode").assertCountEquals(0)
        tap("OK"); rule.onNodeWithText("22 December 2026").assertExists()
    }

    // ---- the time of a talk ----

    @Test fun aNewTalkKeepsItsTime() {
        open(Route.People, Route.Person("divya"))
        rule.onNodeWithText("Log").performClick(); settle(); shot("log_time")
        rule.onNodeWithText("Save").performClick(); settle()
        assertEquals("18:40", app.repo.snapshot.value!!.lastTalk("divya")!!.time)
        rule.onNodeWithText("You talked today at 6:40 PM").assertExists(); shot("person_talked")
    }

    @Test fun olderEntriesUseTheMomentTheyWereLogged() {
        val at = LocalDate(2026, 12, 20).millisAt(kotlinx.datetime.LocalTime(9, 5))
        fun talk(date: String, vararg more: Pair<String, Any?>) = Interaction(rec("i_" + at.toString(36) + "abcde", "inter", "date" to date, *more))
        assertEquals("09:05", talk("2026-12-20").time)
        assertEquals("", talk("2026-12-19").time)
        assertEquals("21:15", talk("2026-12-19", "time" to "21:15").time)
        assertEquals("", talk("2026-12-20", "time" to "").time)
        assertEquals("", Interaction(rec("i1", "inter", "date" to "2026-12-20")).time)
    }

    @Test fun latestTimeOfADayComesFirst() {
        fun t(id: String, time: String) = rec(id, "inter", "date" to "2026-12-20", "time" to time, "people" to listOf("a"))
        assertEquals(listOf("c", "a", "b"), Snapshot(listOf(t("a", "10:00"), t("b", ""), t("c", "18:30"))).interactions.map { it.id })
    }

    // ---- photos ----

    @Test fun aPhotoIsSmall() = runBlocking {
        val one = personPhoto(file("one"))!!; val many = personPhoto(file("one"), many = true)!!
        println("PHOTO ${one.length} $many".take(40) + " many=" + many.length)
        assertTrue(one.startsWith("data:image/webp;base64,")); assertTrue(one.length <= 10_000); assertTrue(many.length <= 7_000)
        assertTrue("room for 400 people", 400 * 7_000 < PHOTO_ROOM && PHOTO_ROOM < 4_500_000)
    }

    private fun withPhotos(vararg who: String): Start {
        val api = Start(Sample.items())
        val tones = listOf(0xFF7A9E8C, 0xFFB08D6A, 0xFF7C8FB5, 0xFFA97F9A)
        runBlocking { who.forEachIndexed { i, id -> api.items[id] = api.items[id]!!.edit("photo" to personPhoto(file(id, tone = tones[i % 4].toInt()))) } }
        return api
    }

    @Test fun namesStayInLineWithAndWithoutPhotos() {
        open(container = testContainer(withPhotos("arun", "selvi", "priya"))); settle(); shot("photo_today")
        rule.onNodeWithText("People").performClick(); settle(); shot("photo_people")
        rule.onAllNodesWithText("Arun Kumar").onFirst().performClick(); settle(); shot("photo_person")
        rule.onNodeWithContentDescription("More options").performClick(); settle(); tap("Change photo"); shot("photo_sheet")
        tap("Remove photo"); assertEquals("", saved("arun").photo); rule.onNodeWithText("Photo removed").assertExists()
        tap("Undo"); assertNotEquals("", saved("arun").photo); shot("undone")
    }

    @Test fun photoShowsInTheForm() { open(Route.People, Route.EditPerson("arun"), container = testContainer(withPhotos("arun"))); settle(); shot("photo_form") }

    // ---- contacts ----

    private fun contacts(vararg list: PhoneContact) { TestPhone.book = { list.toList() }; shadowOf(ApplicationProvider.getApplicationContext<Application>()).grantPermissions(Manifest.permission.READ_CONTACTS) }

    @Test fun asksBeforeReadingContacts() { open(Route.More, Route.ImportContacts); shot("import_ask"); rule.onNodeWithText("Allow contacts").assertExists() }

    @Test fun bringsInPeopleAndPhotos() {
        contacts(
            PhoneContact("1", "Anand Raj", listOf("98411 00001"), "anand@example.com", "1991-05-03", picture("anand")),
            PhoneContact("2", "Arun K", listOf("+919840022222"), photo = picture("arun2")),
            PhoneContact("3", "Bhavani S", listOf("98411 00003")), PhoneContact("4", "Gokul", listOf("98411 00004"), photo = picture("gokul", tone = 0xFFB08D6A.toInt())),
        )
        open(Route.More, Route.ImportContacts); settle()
        rule.onNodeWithText("1 person here has a photo in your contacts.").assertExists()
        rule.onNodeWithText("Arun K").assertDoesNotExist()
        rule.onNodeWithText("Anand Raj").performScrollTo().performClick(); rule.onNodeWithText("Bhavani S").performClick(); settle(); shot("import_list")
        rule.onNodeWithText("Add their photos").performScrollTo().performClick(); settle(); settle()
        assertTrue(saved("arun").photo.isNotEmpty())
        rule.onNodeWithText("Add 2").performClick(); settle(); settle(); shot("import_done")
        val s = app.repo.snapshot.value!!
        val a = s.contacts.single { it.name == "Anand Raj" }
        assertEquals("98411 00001", a.phone); assertEquals(LocalDate(1991, 5, 3), a.birthday); assertTrue(a.photo.isNotEmpty()); assertEquals(listOf(Cat.KNOWN), a.cats)
        assertTrue(s.contacts.any { it.name == "Bhavani S" }); assertFalse(s.contacts.any { it.name == "Gokul" })
        rule.onNodeWithText("2 people added").assertExists()
        tap("Undo"); assertFalse(app.repo.snapshot.value!!.contacts.any { it.name == "Anand Raj" })
    }

    /** Android 17's own picker: no permission, and only who was picked comes in. */
    @Test fun picksContactsWithoutPermission() {
        open(Route.More, Route.ImportContacts, container = testContainer(Start(Sample.items()), features = Features(contactsPicker = true))); settle(); shot("import_pick")
        rule.onNodeWithText("Allow contacts").assertDoesNotExist()
        val session = Uri.parse("content://com.android.contacts.picker.sessions/1")
        val phone = ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE; val email = ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE
        shadowOf(context.contentResolver).setCursor(session, RoboCursor().apply {
            setColumnNames(listOf(ContactsContract.Data.LOOKUP_KEY, ContactsContract.Data.DISPLAY_NAME_PRIMARY, ContactsContract.Data.MIMETYPE, ContactsContract.Data.DATA1))
            setResults(arrayOf(arrayOf("b", "Bhavani S", phone, "98411 00003"), arrayOf("a", "Anand Raj", email, "anand@example.com"), arrayOf("a", "Anand Raj", phone, "98411 00001"), arrayOf("k", "Arun K", phone, "+919840022222")))
        })
        tap("Choose contacts")
        val activity = (rule as AndroidComposeTestRule<*, *>).activity
        val asked = shadowOf(activity).nextStartedActivityForResult.intent
        assertEquals("android.provider.action.PICK_CONTACTS", asked.action); assertTrue(asked.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false))
        rule.runOnUiThread { shadowOf(activity).receiveResult(asked, Activity.RESULT_OK, Intent().setData(session)) }; settle(); shot("import_picked")
        rule.onNodeWithText("Arun K").assertDoesNotExist()
        rule.onNodeWithText("Add 2").performClick(); settle(); settle()
        val a = app.repo.snapshot.value!!.contacts.single { it.name == "Anand Raj" }
        assertEquals("98411 00001", a.phone); assertEquals("anand@example.com", a.email)
        rule.onNodeWithText("2 people added").assertExists()
    }

    @Test fun contactBirthdays() {
        assertEquals("1996-01-31", contactDate("1996-01-31")); assertEquals("1900-01-31", contactDate("--01-31")); assertEquals("1996-01-31", contactDate("19960131"))
        assertEquals("1896-02-29", contactDate("--02-29")); assertEquals("", contactDate("soon")); assertEquals("", contactDate("1996-13-40"))
    }

    // ---- looks ----

    @Test @Config(sdk = [36]) fun everyLookIsReadable() {
        fun ratio(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Float { val x = a.luminance() + .05f; val y = b.luminance() + .05f; return maxOf(x, y) / minOf(x, y) }
        for (l in Look.entries) for (dark in listOf(false, true)) {
            val c: ColorScheme = l.colors(dark)
            val pairs = listOf("text" to (c.onSurface to c.background), "text on card" to (c.onSurface to c.surfaceContainerLow), "soft" to (c.onSurfaceVariant to c.background), "soft on card" to (c.onSurfaceVariant to c.surfaceContainerLow), "soft on track" to (c.onSurfaceVariant to c.surfaceVariant),
                "button" to (c.onPrimary to c.primary), "link" to (c.primary to c.surfaceContainerLow), "link on page" to (c.primary to c.background), "bar" to (c.onSurface to c.primaryContainer), "soft on bar" to (c.onSurfaceVariant to c.primaryContainer), "chip" to (c.onSecondaryContainer to c.secondaryContainer), "late" to (c.onTertiaryContainer to c.tertiaryContainer), "name on late" to (c.onSurface to c.tertiaryContainer), "to call" to (c.tertiary to c.surfaceContainerLow), "soft button" to (c.onSurface to c.surfaceContainerHighest))
            for ((n, p) in pairs) { val r = ratio(p.first, p.second); assertTrue("$l dark=$dark $n $r", r >= 4.5f) }
            assertTrue("$l dark=$dark box", ratio(c.outline, c.background) >= 3f)
        }
    }

    /** A full bar must not be mistaken for one that still has time, and it changes with the look. */
    @Test @Config(sdk = [36]) fun everyLookHasItsOwnTimeToCall() {
        fun apart(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Float { val s = androidx.compose.ui.graphics.colorspace.ColorSpaces.Oklab; val x = a.convert(s); val y = b.convert(s); return kotlin.math.sqrt((x.red - y.red).let { it * it } + (x.green - y.green).let { it * it } + (x.blue - y.blue).let { it * it }) }
        for (dark in listOf(false, true)) {
            for (l in Look.entries) { val c = l.colors(dark); val d = apart(c.tertiaryContainer, c.primaryContainer); println("LATE $l $dark $d"); assertTrue("$l dark=$dark $d", d >= 0.055f) }
            val own = Look.entries.filter { it != Look.PHONE }.map { it.colors(dark).tertiaryContainer }
            assertEquals(own.size, own.toSet().size)
        }
    }
    @Test fun lagoonToday() { open(container = testContainer(Start(Sample.items()), phone = { it.copy(look = "lagoon") })); shot("lagoon_today") }
    @Test fun violetToday() { open(container = testContainer(Start(Sample.items()), phone = { it.copy(look = "violet") })); shot("violet_today") }
    @Test fun graphiteToday() { open(container = testContainer(Start(Sample.items()), phone = { it.copy(look = "graphite") })); shot("graphite_today") }

    @Test fun choosingALook() {
        open(Route.More, Route.Appearance); shot("looks")
        rule.onNodeWithText("Ocean").performClick(); settle(); shot("looks_ocean")
        assertEquals("ocean", runBlocking { app.repo.phone.first().look })
        rule.onNodeWithText("Ocean").assertIsSelected()
        rule.onNodeWithText("Dark").performClick(); settle(); shot("looks_ocean_dark")
    }

    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 2f) fun looksWithLargeText() { open(Route.More, Route.Appearance); shot("looks_large") }

    @Test fun looksOnScreens() {
        open(Route.People, container = testContainer(withPhotos("arun", "divya"), phone = { it.copy(look = "violet") })); settle(); shot("violet_people")
    }
    @Test fun oceanToday() { open(container = testContainer(Start(Sample.items()), phone = { it.copy(look = "ocean") })); shot("ocean_today") }
    @Test fun lagoonDark() { open(Route.People, Route.Person("arun"), container = testContainer(Start(Sample.items()), phone = { it.copy(look = "lagoon", theme = "dark") })); shot("lagoon_person") }
    @Test fun graphiteCalendar() { open(Route.Calendar, container = testContainer(Start(Sample.items()), phone = { it.copy(look = "graphite") })); shot("graphite_calendar") }
}
