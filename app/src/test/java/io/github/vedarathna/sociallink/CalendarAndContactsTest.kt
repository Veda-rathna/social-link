package io.github.vedarathna.sociallink

import io.github.vedarathna.sociallink.time.*
import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import androidx.compose.ui.test.*
import androidx.test.core.app.ApplicationProvider
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.device.AndroidCalendar
import io.github.vedarathna.sociallink.rules.*
import io.github.vedarathna.sociallink.ui.nav.Route
import io.github.vedarathna.sociallink.work.CalendarSync
import io.github.vedarathna.sociallink.work.ContactSync
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/** A calendar in memory. */
class FakeCalendar(var list: List<CalendarInfo>, var events: List<PhoneEvent> = emptyList()) : CalendarSource {
    class Row(val calendar: String, var entry: CalendarEntry?)
    val rows = LinkedHashMap<String, Row>()
    var writes = 0
    private var next = 1000
    override suspend fun calendars() = list
    override suspend fun events(from: LocalDate, to: LocalDate, hidden: Set<String>) = events.filter { it.calendar !in hidden && it.start <= to && it.end >= from }
    override suspend fun inside(calendar: String) = rows.filterValues { it.calendar == calendar }.mapValues { entryKey(it.value.entry?.description) }
    override suspend fun write(calendar: String, add: List<CalendarEntry>, change: List<Pair<String, CalendarEntry>>, remove: List<String>): Map<String, String> {
        writes += add.size + change.size + remove.size
        change.forEach { (id, e) -> rows[id]!!.entry = e }; remove.forEach { rows.remove(it) }
        return add.associate { e -> e.key to (next++).toString().also { rows[it] = Row(calendar, e) } }
    }
}

/** Google Calendar through the phone's calendar, and keeping people up to date from the phone's contacts. */
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class CalendarAndContactsTest : ScreenTest() {
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val s get() = app.repo.snapshot.value!!
    private fun settle() { rule.waitForIdle(); Thread.sleep(350); rule.waitForIdle() }
    private fun tap(text: String) { rule.onAllNodesWithText(text).onLast().performClick(); settle() }
    private fun find(text: String) { rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text, substring = true)); settle() }
    private fun phone() = runBlocking { app.repo.phone.first() }

    private val google = CalendarInfo("1", "me@example.com", "me@example.com", 0xFF4285F4.toInt(), google = true, canWrite = true, main = true)
    private val family = CalendarInfo("2", "Family", "me@example.com", 0xFF0B8043.toInt(), google = true, canWrite = true, main = false)
    private val holidays = CalendarInfo("3", "Holidays in India", "me@example.com", 0xFF8E24AA.toInt(), google = true, canWrite = false, main = false, feed = true)
    private lateinit var calendar: FakeCalendar
    private fun event(id: Int, title: String, day: LocalDate, time: String = "", endTime: String = "", place: String = "", emails: List<String> = emptyList(), end: LocalDate = day, calendar: Int = 1, color: Int = 0xFF4285F4.toInt()) =
        PhoneEvent(id.toString(), calendar.toString(), title, day, end, time, endTime, place, color, emails, begin = id * 1000 + day.toEpochDays())

    @Before fun ready() { calendar = FakeCalendar(listOf(google, family, holidays)); TestPhone.calendar = calendar }
    @After fun back() { TestPhone.calendar = null; TestPhone.book = null }
    private fun allow() = shadowOf(context).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR, Manifest.permission.READ_CONTACTS)

    private fun person(id: String, name: String, vararg f: Pair<String, Any?>) = Sample.item(id, "contact", "name" to name, *f)
    private fun snap(vararg items: kotlinx.serialization.json.JsonObject) = Snapshot(items.toList())

    // ---- what goes into the calendar ----

    @Test fun entriesOfTheCalendar() {
        val s = snap(
            person("a", "Arun Kumar", "birthday" to "1990-04-03", "anniv" to "2015-02-29"), person("b", "Old", "birthday" to "1896-02-29"), person("demo_x", "Sample", "birthday" to "1990-01-01"), person("z", "Away", "birthday" to "1990-01-01", "archived" to true),
            Sample.item("e1", "event", "title" to "Dinner", "date" to "2026-12-24", "time" to "19:30", "place" to "Home", "people" to listOf("a")),
            Sample.item("e2", "event", "title" to "No", "date" to "2026-12-25", "status" to "skipped"), Sample.item("demo_e", "event", "title" to "Sample", "date" to "2026-12-25"),
        )
        val all = calendarEntries(s, TODAY, dates = true, events = true).associateBy { it.key }
        assertEquals(setOf("a:bday", "a:anniv", "b:bday", "e1"), all.keys)
        all["a:bday"]!!.run { assertEquals("Arun Kumar's birthday", title); assertEquals(LocalDate(2026, 4, 3), day); assertEquals("FREQ=YEARLY", rule); assertTrue(description.startsWith("Born in 1990")); assertEquals("a:bday", entryKey(description)) }
        all["b:bday"]!!.run { assertEquals(LocalDate(2026, 2, 28), day); assertTrue("BYMONTHDAY=-1" in rule); assertFalse("Born" in description) }
        assertEquals(LocalDate(2028, 2, 29), calendarEntries(s, LocalDate(2028, 5, 1), true, false).first { it.key == "b:bday" }.day)
        all["e1"]!!.run { assertEquals("19:30", time); assertEquals("Home", place); assertTrue("With Arun Kumar" in description) }
        // A new year alone is no reason to write every birthday again.
        assertEquals(all["a:bday"]!!.hash, calendarEntries(s, TODAY.plusYears(1), true, true).first { it.key == "a:bday" }.hash)
        assertTrue(calendarEntries(s, TODAY, dates = false, events = false).isEmpty())
    }

    @Test fun planKeepsWhatOthersMade() {
        val a = CalendarEntry("a", "A", TODAY); val b = CalendarEntry("b", "B", TODAY); val old = CalendarEntry("c", "C", TODAY.minusDays(3))
        planCalendar(listOf(a, b, old), emptyMap(), mapOf("1" to null, "2" to "x"), TODAY).run { assertEquals(listOf("a", "b"), add.map { it.key }); assertTrue(remove.isEmpty() && change.isEmpty()) }
        // Added by an earlier installation: found by its mark, not added twice.
        planCalendar(listOf(a), emptyMap(), mapOf("5" to "a"), TODAY).run { assertTrue(add.isEmpty()); assertEquals("5", known["a"]!!.event) }
        val known = mapOf("a" to Added("5", a.hash), "b" to Added("6", "old"), "gone" to Added("7", "x"))
        planCalendar(listOf(a, b), known, mapOf("5" to "a", "6" to null, "7" to "gone", "8" to "theirs"), TODAY).run { assertEquals(listOf("6"), change.map { it.first }); assertEquals(listOf("7"), remove); assertTrue(add.isEmpty()) }
        // Deleted in the calendar by the user: stays away until it changes here.
        planCalendar(listOf(a, b), known, emptyMap(), TODAY).run { assertEquals(listOf("b"), add.map { it.key }); assertTrue("a" in this.known); assertTrue(remove.isEmpty()) }
    }

    @Test fun writesToTheChosenCalendar() = runBlocking {
        allow(); app = testContainer(Start(Sample.items()), phone = { it.copy(calendarTo = "1") })
        calendar.rows["1"] = FakeCalendar.Row("1", null)
        CalendarSync.run(app)
        val n = calendar.rows.size; val writes = calendar.writes
        assertEquals(n - 1, writes); assertTrue(n > 3); assertEquals(calendarEntries(s, TODAY, true, true).filter { it.rule.isNotEmpty() || it.day >= TODAY }.size, n - 1)
        CalendarSync.run(app); assertEquals(writes, calendar.writes)

        // A new birthday, a new name, and a person who is deleted.
        app.actions.save(newItem("contact", "c", "name" to "New One", "birthday" to "1999-01-05")); CalendarSync.run(app); assertEquals(n + 1, calendar.rows.size)
        assertTrue(calendar.rows.values.any { it.entry?.title == "New One's birthday" })
        app.actions.save(s.contacts.first { it.name == "New One" }.with("name" to "Newer One")); CalendarSync.run(app)
        assertTrue(calendar.rows.values.any { it.entry?.title == "Newer One's birthday" }); assertEquals(n + 1, calendar.rows.size)
        val undo = app.actions.deleteContact(s.contacts.first { it.name == "Newer One" }); CalendarSync.run(app); assertEquals(n, calendar.rows.size)
        undo.undo!!(); CalendarSync.run(app); assertEquals(n + 1, calendar.rows.size)

        // Another calendar: everything moves there. Off: only the user's own event is left.
        app.repo.prefs.update { it.copy(calendarTo = "2") }; CalendarSync.run(app); assertEquals(1, calendar.rows.values.count { it.calendar == "1" }); assertEquals(n, calendar.rows.values.count { it.calendar == "2" })
        app.repo.prefs.update { it.copy(calendarDates = false) }; CalendarSync.run(app); assertTrue(calendar.rows.values.none { it.entry?.rule?.isNotEmpty() == true })
        // The account left the phone for a while: nothing is lost or written.
        calendar.list = emptyList(); val before = calendar.writes; CalendarSync.run(app); assertEquals(before, calendar.writes); calendar.list = listOf(google, family)
        app.repo.prefs.update { it.copy(calendarTo = "") }; CalendarSync.run(app); assertEquals(setOf("1"), calendar.rows.keys)
    }

    /** Up to 0.11.0 the ids of the phone's calendar were kept as numbers. After the update nothing may be written twice. */
    @Test fun remembersWhatAnOlderVersionWrote() = runBlocking {
        allow(); app = testContainer(Start(Sample.items()), phone = { it.copy(calendarTo = "1") })
        CalendarSync.run(app); val writes = calendar.writes; val n = calendar.rows.size
        val note = app.repo.prefs.note("calendar").first()!!
        val old = note.replace(Regex("(:)\"(\\d+)\"")) { it.groupValues[1] + it.groupValues[2] }
        assertTrue(old != note && "\"calendar\":1" in old)
        app.repo.prefs.setNote("calendar", old)
        // Deleted by hand in the calendar: only the remembered state tells that it was there.
        calendar.rows.remove(calendar.rows.keys.first())
        CalendarSync.run(app); assertEquals(writes, calendar.writes); assertEquals(n - 1, calendar.rows.size)
    }

    @Test fun clearingThePhoneTakesTheEntriesAway() = runBlocking {
        allow(); app = testContainer(Start(Sample.items()), phone = { it.copy(calendarTo = "1") }); app.repo.beforeClear = { CalendarSync.leave(app) }
        CalendarSync.run(app); assertTrue(calendar.rows.isNotEmpty())
        app.repo.clearPhone(); assertTrue(calendar.rows.isEmpty())
    }

    // ---- Android's own calendar ----

    class Provider : ContentProvider() {
        val inserted = ArrayList<ContentValues>(); val asked = ArrayList<Uri>(); var changed: ContentValues? = null; var removed: Uri? = null
        override fun onCreate() = true
        override fun getType(uri: Uri) = null
        override fun query(uri: Uri, columns: Array<String>?, where: String?, args: Array<String>?, order: String?): Cursor {
            asked += uri
            val zone = TimeZone.currentSystemDefault()
            fun utc(d: LocalDate) = d.startMillis(TimeZone.UTC)
            fun at(d: LocalDate, h: Int) = d.plusDays(h / 24).millisAt(kotlinx.datetime.LocalTime(h % 24, 0), zone)
            val rows: List<Map<String, Any?>> = when {
                "instances" in uri.path.orEmpty() -> {
                    fun row(id: Int, title: String, a: Long, b: Long, whole: Int = 0, cal: Int = 1, desc: String? = null, mine: Int = 1, status: Int = 1) = mapOf(Instances.EVENT_ID to id, Instances.CALENDAR_ID to cal, Instances.TITLE to title, Instances.BEGIN to a, Instances.END to b, Instances.ALL_DAY to whole,
                        Instances.EVENT_LOCATION to null, Instances.DESCRIPTION to desc, Instances.DISPLAY_COLOR to 255, Instances.SELF_ATTENDEE_STATUS to mine, Instances.STATUS to status)
                    listOf(
                        row(1, "Lunch", at(TODAY, 13), at(TODAY, 14)), row(2, "Trip", utc(TODAY), utc(TODAY.plusDays(3)), 1), row(3, "Late", at(TODAY, 22), at(TODAY, 24)), row(4, "Ours", at(TODAY, 9), at(TODAY, 10), desc = "Added by Social Link\nsociallink:e1"),
                        row(5, "Hidden", at(TODAY, 9), at(TODAY, 10), cal = 9), row(6, "Declined", at(TODAY, 9), at(TODAY, 10), mine = Attendees.ATTENDEE_STATUS_DECLINED), row(7, "Cancelled", at(TODAY, 9), at(TODAY, 10), status = Events.STATUS_CANCELED), row(8, "Far", utc(TODAY.plusDays(9)), utc(TODAY.plusDays(10)), 1),
                    )
                }
                "attendees" in uri.path.orEmpty() -> listOf(mapOf(Attendees.EVENT_ID to 1, Attendees.ATTENDEE_EMAIL to "arun@example.com"))
                "calendars" in uri.path.orEmpty() -> listOf(
                    mapOf(Calendars._ID to 3, Calendars.CALENDAR_DISPLAY_NAME to "Holidays", Calendars.ACCOUNT_NAME to "a@b.c", Calendars.ACCOUNT_TYPE to "com.google", Calendars.CALENDAR_COLOR to 1, Calendars.CALENDAR_ACCESS_LEVEL to 200, Calendars.OWNER_ACCOUNT to "en.indian#holiday@group.v.calendar.google.com", Calendars.IS_PRIMARY to 0, Calendars.VISIBLE to 1),
                    mapOf(Calendars._ID to 1, Calendars.CALENDAR_DISPLAY_NAME to "a@b.c", Calendars.ACCOUNT_NAME to "a@b.c", Calendars.ACCOUNT_TYPE to "com.google", Calendars.CALENDAR_COLOR to 1, Calendars.CALENDAR_ACCESS_LEVEL to 700, Calendars.OWNER_ACCOUNT to "a@b.c", Calendars.IS_PRIMARY to 1, Calendars.VISIBLE to 1),
                )
                else -> listOf(mapOf(Events._ID to 1, Events.DESCRIPTION to null), mapOf(Events._ID to 4, Events.DESCRIPTION to "Added by Social Link\nsociallink:e1"))
            }
            return MatrixCursor(columns!!).apply { rows.forEach { r -> addRow(columns.map { c -> assertTrue(c, c in r); r[c] }.toTypedArray()) } }
        }
        override fun insert(uri: Uri, values: ContentValues?): Uri { inserted += values!!; return ContentUris.withAppendedId(uri, 77) }
        override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?): Int { changed = values; return 1 }
        override fun delete(uri: Uri, where: String?, args: Array<String>?): Int { removed = uri; return 1 }
    }

    @Test fun readsAndWritesAndroidsCalendar() = runBlocking {
        val p = Robolectric.buildContentProvider(Provider::class.java).create(CalendarContract.AUTHORITY).get()
        val real = AndroidCalendar(context)
        real.calendars().run { assertEquals(listOf("1", "3"), map { it.id }); assertTrue(this[0].main && this[0].canWrite && this[0].google && !this[0].feed); assertTrue(this[1].feed && !this[1].canWrite) }
        val list = real.events(TODAY, TODAY, setOf("9"))
        assertEquals(listOf("Lunch", "Trip", "Late"), list.map { it.title })
        list[0].run { assertEquals("13:00", time); assertEquals("14:00", endTime); assertEquals(listOf("arun@example.com"), emails) }
        list[1].run { assertTrue(allDay); assertEquals(TODAY, start); assertEquals(TODAY.plusDays(2), end) }
        assertEquals(TODAY, list[2].end)
        assertEquals(mapOf("1" to null, "4" to "e1"), real.inside("1"))
        assertEquals(mapOf("a:bday" to "77"), real.write("1", add = listOf(CalendarEntry("a:bday", "Arun's birthday", LocalDate(2026, 4, 3), rule = "FREQ=YEARLY"))))
        p.inserted.last().run {
            assertEquals(LocalDate(2026, 4, 3).startMillis(TimeZone.UTC), getAsLong(Events.DTSTART)); assertEquals("P1D", getAsString(Events.DURATION)); assertNull(getAsLong(Events.DTEND)); assertEquals("UTC", getAsString(Events.EVENT_TIMEZONE)); assertEquals(1, getAsInteger(Events.ALL_DAY)); assertEquals(1L, getAsLong(Events.CALENDAR_ID))
        }
        real.write("1", change = listOf("77" to CalendarEntry("e1", "Dinner", TODAY, "19:30")))
        p.changed!!.run { assertEquals(3_600_000L, getAsLong(Events.DTEND) - getAsLong(Events.DTSTART)); assertNull(getAsString(Events.RRULE)); assertFalse(containsKey(Events.CALENDAR_ID)); assertEquals(0, getAsInteger(Events.ALL_DAY)) }
        real.write("1", remove = listOf("77")); assertEquals("77", p.removed!!.lastPathSegment)
    }

    // ---- who an event is with ----

    @Test fun findsThePeopleOfAnEvent() {
        val s = snap(person("a", "Arun Kumar", "email" to "Arun@Example.com"), person("b", "Arun Prasad"), person("c", "Meena Iyer", "nick" to "Meenu"), person("d", "Jo Li"), person("e", "Ann Mary"))
        val who = EventPeople(s)
        fun of(title: String, vararg mails: String) = who.of(event(1, title, TODAY, "10:00", emails = mails.toList())).map { it.id }.toSet()
        assertEquals(setOf("a"), of("Budget", "arun@example.com")); assertEquals(setOf("a"), of("Lunch with arun kumar")); assertEquals(emptySet<String>(), of("Lunch with Arun"))
        assertEquals(setOf("c"), of("Meenu: coffee")); assertEquals(setOf("c"), of("Call Meena")); assertEquals(emptySet<String>(), of("Meenakshi temple")); assertEquals(emptySet<String>(), of("Planning")); assertEquals(emptySet<String>(), of("Jo"))
        assertEquals(setOf("a", "c"), of("Arun Kumar and Meena"))
    }

    @Test fun onlyMeetingsThatAreOverAndNotLogged() {
        val s = snap(person("a", "Arun Kumar"), person("c", "Meena Iyer"), Sample.item("i", "inter", "date" to TODAY.minusDays(1).toString(), "people" to listOf("c")))
        val list = listOf(event(1, "Tea with Arun", TODAY, "10:00"), event(2, "Tea with Arun", TODAY, "19:00"), event(3, "Meena", TODAY.minusDays(1), "10:00"), event(4, "Arun visits", TODAY), event(5, "Arun", TODAY.minusDays(3), "10:00"), event(6, "Arun and Meena", TODAY.minusDays(1), "11:00"), event(7, "Dentist", TODAY, "09:00"))
        val got = meetingsToLog(list, s, TODAY, "18:40", emptySet())
        assertEquals(listOf("1", "6"), got.map { it.event.id }); assertEquals(listOf("a"), got[1].people.map { it.id })
        assertEquals(listOf("6"), meetingsToLog(list, s, TODAY, "18:40", setOf(list[0].key)).map { it.event.id })
    }

    // ---- contacts ----

    private fun match(people: List<kotlinx.serialization.json.JsonObject>, book: List<PhoneContact>, links: Map<String, ContactLink> = emptyMap()) = matchContacts(people.map(::Contact), book, links).mapValues { it.value.id }

    @Test fun findsTheContactOfAPerson() {
        val book = listOf(PhoneContact("1", "Arun K", listOf("+91 98400 12345")), PhoneContact("2", "Meena Iyer", listOf("98400 99999")), PhoneContact("3", "Home", listOf("044 2222 3333")), PhoneContact("4", "Ravi", listOf("98400 55555")), PhoneContact("5", "Twin Name", listOf("1111111")), PhoneContact("6", "Twin Name", listOf("2222222")))
        val got = match(listOf(
            person("a", "Arun Kumar", "phone" to "9840012345"), person("m", "meena iyer"), person("h1", "Dad", "phone" to "04422223333"), person("h2", "Mum", "phone" to "04422223333"), person("r", "Ravi", "phone" to "90000 00000"), person("t", "Twin Name"),
        ), book)
        assertEquals(mapOf("a" to "1", "m" to "2"), got)
        // Two people with one number: the name decides.
        assertEquals(mapOf("h2" to "3"), match(listOf(person("h1", "Dad", "phone" to "04422223333"), person("h2", "home", "phone" to "04422223333")), book))
        assertEquals(emptyMap<String, String>(), match(listOf(person("a", "Arun Kumar", "phone" to "9840012345")), book, mapOf("a" to ContactLink(""))))
        // A chosen contact stays, also when its key changed with its name.
        val a = listOf(person("a", "Arun Kumar", "phone" to "9840012345"))
        assertEquals(mapOf("a" to "2"), match(a, book, mapOf("a" to ContactLink("2", "2"))))
        assertEquals(mapOf("a" to "4"), match(a, book, mapOf("a" to ContactLink("old key", "4", "Ravi S", listOf("9840055555")))))
        // The contact is gone: look again.
        assertEquals(mapOf("a" to "1"), match(a, book, mapOf("a" to ContactLink("gone", "99", "X"))))
    }

    @Test fun followsOnlyWhatThePhoneChanged() {
        fun c(vararg f: Pair<String, Any?>) = Contact(person("a", "Arun Kumar", *f))
        fun p(name: String = "Arun K", vararg phones: String = arrayOf("98400 11111"), email: String = "", birthday: String = "") = PhoneContact("1", name, phones.toList(), email, birthday)
        fun seen(name: String = "Arun K", vararg phones: String = arrayOf("98400 11111"), email: String = "", birthday: String = "") = ContactLink("1", "1", name, phones.toList(), email, birthday)
        // The first time only empty fields are filled.
        assertEquals(mapOf("email" to "x@y.z"), contactChanges(c("phone" to "90000 00000"), p(email = "x@y.z"), null))
        assertEquals(mapOf("phone" to "98400 11111", "birthday" to "1990-01-02"), contactChanges(c(), p(birthday = "1990-01-02"), null))
        // A new number replaces the one that came from the phone, however it was written.
        assertEquals(mapOf("phone" to "98400 22222"), contactChanges(c("phone" to "+919840011111"), p(phones = arrayOf("98400 22222")), seen()))
        assertEquals(mapOf("phone" to "98400 33333"), contactChanges(c("phone" to "9840011111"), p(phones = arrayOf("98400 22222", "98400 33333")), seen(phones = arrayOf("98400 11111", "98400 22222"))))
        // A second number is added: the saved one is still right. A number typed in the app is kept.
        assertTrue(contactChanges(c("phone" to "9840011111"), p(phones = arrayOf("98400 22222", "98400 11111")), seen()).isEmpty())
        assertTrue(contactChanges(c("phone" to "90000 00000"), p(phones = arrayOf("98400 22222")), seen()).isEmpty())
        // Nothing is emptied, and what the user took out does not come back.
        assertTrue(contactChanges(c("phone" to "9840011111", "email" to "x@y.z"), p(phones = emptyArray()), seen(email = "x@y.z")).isEmpty())
        assertTrue(contactChanges(c(), p(email = "x@y.z"), seen(email = "x@y.z")).isEmpty())
        // The name follows only while it is the same as in the contacts.
        assertTrue(contactChanges(c("phone" to "9840011111"), p("Arun Office"), seen()).isEmpty())
        assertEquals(mapOf("name" to "Arun Kumar R"), contactChanges(c("phone" to "9840011111"), p("Arun Kumar R"), seen("Arun Kumar")))
    }

    private fun picture(name: String, tone: Int): String {
        val f = File(context.cacheDir, "$name.png"); f.outputStream().use { Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(tone) }.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return Uri.fromFile(f).toString()
    }

    @Test fun contactSyncEndToEnd() = runBlocking {
        allow()
        val items = LinkedHashMap<String, kotlinx.serialization.json.JsonObject>().apply { listOf(person("a", "Arun Kumar", "phone" to "9840011111", "notes" to "keep"), person("m", "Meena Iyer", "phone" to "9840022222", "photo" to "data:image/webp;base64,AAAA"), person("demo_z", "Zed", "phone" to "9840033333")).forEach { put(it.str("id"), it) } }
        app = testContainer(Start(items), phone = { it.copy(contactSync = true) })
        fun book(vararg p: PhoneContact) { TestPhone.book = { p.toList() } }
        val red = picture("red", 0xFFCC2222.toInt()); val blue = picture("blue", 0xFF2222CC.toInt())
        val meena = PhoneContact("2", "Meena Iyer", listOf("98400 22222"), photo = blue); val zed = PhoneContact("3", "Zed Z", listOf("98400 33333"), "z@z.z"); val new = PhoneContact("4", "Nobody Here", listOf("98400 44444"))
        book(PhoneContact("1", "Arun K", listOf("98400 11111"), "a@b.c", photo = red), meena, zed, new)
        val done = ContactSync.run(app)!!
        assertEquals("1", done.name); s.contact("a")!!.run { assertEquals("a@b.c", email); assertTrue(photo.startsWith("data:image/webp")); assertEquals("Arun Kumar", name); assertEquals("keep", notes) }
        assertEquals("data:image/webp;base64,AAAA", s.contact("m")!!.photo); assertEquals("", s.contact("demo_z")!!.email); assertEquals(3, s.contacts.size)
        assertNull(ContactSync.run(app))

        val first = s.contact("a")!!.photo
        book(PhoneContact("1", "Arun K", listOf("98400 77777"), "a@b.c", photo = blue), meena)
        val second = ContactSync.run(app)!!; assertEquals("98400 77777", s.contact("a")!!.phone); assertNotEquals(first, s.contact("a")!!.photo)
        // Undone stays undone.
        second.undo!!(); assertEquals("9840011111", s.contact("a")!!.phone); assertNull(ContactSync.run(app)); assertEquals(1, phone().contactsChanged)
        book(); assertNull(ContactSync.run(app)); assertEquals(2, ContactSync.links(app).first().size)

        // Left alone, then given another contact.
        ContactSync.choose(app, "a", null); book(PhoneContact("1", "Arun K", listOf("98400 88888"), "new@b.c"), meena); assertNull(ContactSync.run(app))
        ContactSync.choose(app, "m", new); book(PhoneContact("4", "Nobody Here", listOf("98400 44444"), "n@n.n")); assertNotNull(ContactSync.run(app)); assertEquals("n@n.n", s.contact("m")!!.email); assertEquals("9840022222", s.contact("m")!!.phone)
        app.repo.prefs.update { it.copy(contactSync = false) }; assertNull(ContactSync.run(app))
    }

    // ---- screens ----

    private fun busyWeek() = listOf(
        event(1, "Coffee with " + Sample.items()["arun"]!!.str("name"), TODAY.minusDays(1), "16:00", "17:00", "Mylapore"), event(2, "Team meeting", TODAY, "10:00", "11:30"), event(3, "Dentist", TODAY, "19:15", "19:45", "Adyar"),
        event(4, "Trip to Madurai", TODAY.plusDays(3), end = TODAY.plusDays(5), calendar = 2, color = 0xFF0B8043.toInt()), event(5, "Christmas", TODAY.plusDays(3), calendar = 3),
    )

    /** Writing happens in the background and comes back to the main thread several times, which only moves on while the screen is waited for. */
    private fun soon(what: () -> Boolean) { repeat(20) { if (what()) return; settle() }; assertTrue(what()) }
    @Test fun settingsTurnOnAndOff() {
        allow(); calendar.events = busyWeek(); open(Route.More, Route.CalendarSettings); settle(); shot("gcal_off")
        tap("Show my calendar here"); soon { phone().calendarShown }; assertEquals(setOf("3"), phone().calendarHidden)
        tap("Add to my calendar"); soon { phone().calendarTo == "1" }; soon { calendar.rows.isNotEmpty() }; settle(); shot("gcal_on")
        find("Birthdays and yearly days"); shot("gcal_on2"); tap("Birthdays and yearly days"); soon { calendar.rows.values.none { it.entry!!.rule.isNotEmpty() } }
        find("Add to my calendar"); tap("Add to my calendar"); soon { calendar.rows.isEmpty() }
    }
    @Test fun phoneWithoutACalendar() { allow(); calendar.list = emptyList(); open(Route.More, Route.CalendarSettings); settle(); shot("gcal_none"); rule.onNodeWithText("No calendar on this phone").assertIsDisplayed(); tap("Add to my calendar"); assertEquals("", phone().calendarTo) }
    @Test fun withoutAccessNothingIsShown() { calendar.events = busyWeek(); open(Route.Calendar, container = testContainer(Start(Sample.items()), phone = { it.copy(calendarShown = true) })); settle(); rule.onAllNodesWithText("Dentist").assertCountEquals(0) }

    @Test fun calendarShowsPhoneEvents() {
        allow(); calendar.events = busyWeek(); open(Route.Calendar, container = testContainer(Start(Sample.items()), phone = { it.copy(calendarShown = true, calendarHidden = setOf("3")) })); settle()
        shot("gcal_calendar"); rule.onNode(hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange)).performScrollToNode(hasText("Dentist")); settle(); shot("gcal_calendar2"); tap("Dentist"); shot("gcal_sheet"); rule.onNodeWithText("Open in calendar").assertIsDisplayed(); rule.onAllNodesWithText("Log this meeting").assertCountEquals(0)
    }
    @Test fun todayOffersToLog() {
        allow(); calendar.events = busyWeek(); open(container = testContainer(Start(Sample.items()), phone = { it.copy(calendarShown = true) })); settle()
        val before = s.interactions.size; val name = s.contact("arun")!!.name
        find("Did you meet?"); find("Coffee with $name"); shot("gcal_today"); rule.onNodeWithContentDescription("Log this meeting with $name").performClick(); soon { s.interactions.size == before + 1 }; settle(); shot("gcal_logged")
        s.interactions.first { it.note == "Coffee with $name" }.run { assertEquals(TODAY.minusDays(1), date); assertEquals("16:00", time); assertEquals("meeting", type); assertEquals(listOf("arun"), people) }
        rule.onAllNodesWithText("Did you meet?").assertCountEquals(0)
    }
    @Test fun todayMeetingCanBeSkippedOrEdited() {
        allow(); calendar.events = busyWeek(); open(container = testContainer(Start(Sample.items()), phone = { it.copy(calendarShown = true) })); settle()
        val name = s.contact("arun")!!.name
        find("Coffee with $name"); tap("Coffee with $name"); shot("gcal_meeting"); tap("Log this meeting"); shot("gcal_log"); assertTrue(rule.onAllNodesWithText("Coffee with $name").fetchSemanticsNodes().isNotEmpty())
        rule.onAllNodesWithText("Save").onLast().performScrollTo(); tap("Save"); s.interactions.first { it.note == "Coffee with $name" }.let { assertEquals(TODAY.minusDays(1) to "16:00", it.date to it.time); app.run { delete(it) } }; settle()
        find("Coffee with $name"); tap("Coffee with $name"); tap("Don't log it"); soon { phone().calendarSkip.size == 1 }; settle(); rule.onAllNodesWithText("Did you meet?").assertCountEquals(0); tap("Undo"); soon { phone().calendarSkip.isEmpty() }
    }

    private fun link(id: String) = runBlocking { ContactSync.links(app).first()[id] }
    @Test fun contactSyncScreen() {
        allow(); val selvi = Contact(Sample.items()["selvi"]!!)
        TestPhone.book = { listOf(PhoneContact("1", "Selvi Office", listOf(selvi.phone), "selvi@work.example"), PhoneContact("2", "Someone Else", listOf("90000 12345"))) }
        open(Route.More, Route.ContactSettings); settle(); shot("csync_off")
        tap("Keep people up to date"); soon { s.contact("selvi")!!.email == "selvi@work.example" }; settle(); shot("csync_on")
        find("In your contacts as Selvi Office"); shot("csync_list"); tap("In your contacts as Selvi Office"); shot("csync_person"); tap("Choose another contact"); shot("csync_pick"); tap("Someone Else")
        soon { link("selvi")?.run { key == "2" && name.isNotEmpty() } == true }; settle(); assertEquals(selvi.phone, s.contact("selvi")!!.phone)
        find("In your contacts as Someone Else"); tap("In your contacts as Someone Else"); tap("Leave this person alone"); soon { link("selvi")?.off == true }; settle(); shot("csync_left")
    }
    /** For the README. */
    @Test fun pictures() {
        allow(); val people = Sample.items().values.filter { it.str("kind") == "contact" }.map(::Contact).filter { it.phone.length > 5 }
        TestPhone.book = { people.mapIndexed { i, c -> PhoneContact("$i", if (c.id == "karthik") "Karthik Sir" else c.name, listOf(c.phone), if (c.id == "meena") "meena@example.com" else "", if (c.id == "ravi") "1988-03-09" else "") } }
        open(Route.More, Route.ContactSettings); settle(); tap("Keep people up to date"); soon { s.contact("ravi")!!.birthday.toString() == "1988-03-09" }; settle(); shot("show_csync")
    }
    @Test fun moreShowsBoth() { open(Route.More); find("Contact sync"); shot("more_sync"); rule.onNodeWithText("Google Calendar").assertExists() }
    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 2f) fun largeText() {
        allow(); calendar.events = busyWeek(); TestPhone.book = { listOf(PhoneContact("1", "Arun Office", listOf("98400 11111"))) }
        open(Route.More, Route.CalendarSettings, container = testContainer(Start(Sample.items()), phone = { it.copy(calendarShown = true, calendarTo = "1", contactSync = true) })); settle(); shot("gcal_large"); find("Birthdays and yearly days"); shot("gcal_large2")
    }
    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 2f) fun largeTextContacts() {
        allow(); TestPhone.book = { listOf(PhoneContact("1", "Arun Office", listOf("98400 11111"))) }
        open(Route.More, Route.ContactSettings, container = testContainer(Start(Sample.items()), phone = { it.copy(contactSync = true, look = "ocean", theme = "dark") })); settle(); shot("csync_large"); find("1 of 10"); shot("csync_large2")
    }
}
