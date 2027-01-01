package io.github.vedarathna.sociallink

import io.github.vedarathna.sociallink.time.*
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.platform.Platform
import io.github.vedarathna.sociallink.platform.Tie
import io.github.vedarathna.sociallink.rules.*
import io.github.vedarathna.sociallink.work.TieNews
import io.github.vedarathna.sociallink.work.TieProblem
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

fun withLifora(p: Platform): Platform = object : Platform by p { override val tie = Tie.TEST; override fun open(address: String): Boolean { opened += address; return true } }
val opened = ArrayList<String>()

fun obj(vararg f: Pair<String, Any?>) = JsonObject(emptyMap()).edit(*f)

/** Lifora, as far as the shared folder can tell. */
class FakeLifora(private val drive: FakeDrive) {
    val ours get() = drive.visible.values.last { it.name == "from-lifora.json" }
    val theirs get() = drive.visible.values.last { it.name == "from-social-link.json" }
    val read get() = AppJson.parseToJsonElement(theirs.text).jsonObject
    fun list(k: String) = (read[k] as? JsonArray)?.map { it.jsonObject }
    var tasks = listOf(obj("id" to "t1", "title" to "Return the drill", "people" to listOf("arun"), "date" to "2026-12-24", "done" to false, "tick" to true))
    var owed = listOf(obj("id" to "m1", "name" to "Arun K", "person" to "arun", "balance" to "500", "currency" to "INR", "due" to "2026-12-30", "last" to listOf(obj("date" to "2026-12-18", "kind" to "lent", "amount" to "500", "note" to "Cab"))))
    var names = listOf(obj("key" to "m2", "name" to "Ravi", "from" to "owed"))
    var requests = emptyList<JsonObject>(); var answers = emptyList<JsonObject>()
    fun write(state: String = "on", pair: String = read.str("pair"), test: Boolean = true, version: Int = 1) {
        ours.text = obj("format" to "social-link-lifora", "version" to version, "app" to "lifora", "pair" to pair, "state" to state, "basis" to 1, "written" to "2026-12-22T09:00:00Z", "test" to test, "tasks" to tasks, "owed" to owed, "names" to names, "requests" to requests, "answers" to answers).toString()
    }
}

/** Working together with Lifora, against a Google Drive in memory. */
@RunWith(RobolectricTestRunner::class)
class TogetherTest {
    private val drive = FakeDrive()
    private val google = FakeGoogle().also { it.drive = drive }
    private val app by lazy { phone(Sample.items()) }
    private val lifora = FakeLifora(drive)
    private val t get() = app.together!!
    private val now get() = app.repo.snapshot.value!!
    private fun phone(items: LinkedHashMap<String, JsonObject> = LinkedHashMap()) = testContainer(Start(items), drive = drive, connected = true, google = google, device = ::withLifora)
    private suspend fun idle(a: AppContainer = app) = withTimeout(10_000) { do { org.robolectric.shadows.ShadowLooper.idleMainLooper(); delay(5) } while (a.together!!.state.value.busy) }
    private suspend fun sync(a: AppContainer = app) { repeat(2) { assertTrue(a.repo.syncNow()); assertNull(a.repo.sync.value.error) } }
    private suspend fun connected() { t.connect(); idle(); assertNull(t.state.value.error); lifora.write(); sync(); assertEquals(TieNews.CONNECTED, t.news.value); t.news.value = null }
    private fun view() = LiforaView(t.file.value!!, now)

    @Test fun startingMakesTheFolderAndBothFiles() = runBlocking<Unit> {
        t.connect(); idle()
        assertNull(t.state.value.error)
        assertEquals(listOf("Social Link and Lifora (test)", "from-social-link.json", "from-lifora.json"), drive.visible.values.map { it.name })
        assertEquals("on", lifora.read.str("state")); assertEquals("true", lifora.read.str("test"))
        assertEquals("new", AppJson.parseToJsonElement(lifora.ours.text).jsonObject.str("state"))
        assertEquals(TieState.NEW, t.file.value!!.state); assertNull(t.state.value.problem)
        t.openConnect(); assertEquals("lifora-test://open?action=connect&files=visible2,visible3", opened.last())
    }

    @Test fun theFileHoldsOnlyWhatMayBeShared() = runBlocking<Unit> {
        app.actions.remind("Ask about lunch", TODAY, "18:30", listOf("arun")); connected()
        java.io.File("build/from-social-link.json").writeText(lifora.theirs.text)
        val allowed = mapOf("people" to setOf("id", "name", "nick", "birthday"), "reminders" to setOf("id", "title", "people", "date", "time", "done"), "events" to setOf("id", "title", "people", "date", "time", "place"))
        for ((list, fields) in allowed) { assertTrue(list, lifora.list(list)!!.isNotEmpty()); for (o in lifora.list(list)!!) assertTrue("$list $o", fields.containsAll(o.keys)) }
        for (c in now.contacts) { if (c.phone.length > 4) assertFalse(c.phone in lifora.theirs.text); if (c.notes.length > 4) assertFalse(c.notes in lifora.theirs.text) }
        assertEquals(now.contacts.map { it.id }.sorted(), lifora.list("people")!!.map { it.str("id") })
    }

    /** Also when the person tied sample people to their own events and people. */
    @Test fun noSamplePersonReachesTheRealFile() {
        val own = Sample.items()
        own["mix"] = Sample.item("mix", "event", "title" to "Lunch", "date" to TODAY.plusDays(1).toString(), "people" to listOf("arun", "demo_kumar"))
        own["only"] = Sample.item("only", "event", "title" to "Repairs", "date" to TODAY.plusDays(2).toString(), "people" to listOf("demo_kumar"), "reminder" to true)
        own["tie"] = Sample.item("tie", "rel", "a" to "arun", "b" to "demo_arun", "type" to "friend")
        own["j1"] = Sample.item("j1", "tjoin", "from" to "demo_arun", "to" to "arun", "at" to 1_000L)
        own["j2"] = Sample.item("j2", "tjoin", "from" to "old", "to" to "demo_arun", "at" to 1_000L) // a real person, then the sample person, then a real one
        own["j3"] = Sample.item("j3", "tjoin", "from" to "lost", "to" to "demo_kumar", "at" to 1_000L)
        sampleItems(TODAY).forEach { own[it.str("id")] = it }
        val c = Connection(obj("id" to Connection.ID, "pair" to "p", "state" to "on"))
        fun file(test: Boolean) = socialLinkFile(Snapshot(own.values.toList()), c, test, 1, "2026-12-22T09:00:00Z", TODAY, 2_000L, null).toString()
        val real = file(false)
        assertFalse("demo_" in real); assertFalse("Kumar\"" in real.replace("Arun Kumar", "")); assertFalse("Repairs" in real); assertTrue("Lunch" in real)
        assertTrue("\"joined\":[{\"from\":\"old\",\"to\":\"arun\"}]" in real)
        assertTrue("demo_arun" in file(true))
    }

    @Test fun nothingIsWrittenWhenNothingChanged() = runBlocking<Unit> {
        connected(); sync(); val n = lifora.theirs.writes
        sync(); val two = phone(); sync(two); sync()
        assertEquals(n, lifora.theirs.writes)
        // Something the file does not hold changes only the running number.
        app.repo.change(listOf(now.contact("arun")!!.with("notes" to "New"))); sync()
        assertEquals(n, lifora.theirs.writes)
        app.repo.change(listOf(now.contact("arun")!!.with("name" to "Arun Kumaran"))); sync()
        assertEquals(n + 1, lifora.theirs.writes)
    }

    @Test fun aSecondPhoneKnowsTheConnection() = runBlocking<Unit> {
        connected(); val two = phone(); sync(two)
        assertEquals("500", LiforaView(two.together!!.file.value!!, two.repo.snapshot.value!!).owed("arun").single().balance)
    }

    @Test fun aSwitchTakesTheListAway() = runBlocking<Unit> {
        connected(); t.share("reminders", false); t.share("birthdays", false)
        withTimeout(5000) { while (now.together!!.run { reminders || birthdays }) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); delay(5) } }
        sync()
        assertNull(lifora.list("reminders")); assertNotNull(lifora.list("events")); assertTrue(lifora.list("people")!!.none { "birthday" in it })
    }

    @Test fun aTickGoesToLiforaAndEndsWithItsAnswer() = runBlocking<Unit> {
        connected(); val task = view().tasks("arun").single()
        t.tick(task, true)
        assertTrue(view().ticked(task)); sync()
        val r = lifora.list("requests")!!.single()
        assertEquals(listOf("tick", "t1", "2026-12-24"), listOf(r.str("do"), r.str("of"), r.str("date")))
        lifora.tasks = listOf(lifora.tasks[0].edit("done" to true)); lifora.answers = listOf(obj("id" to r.str("id"), "ok" to true)); lifora.write(); sync()
        assertTrue(now.requests.isEmpty()); assertTrue(view().tasks("arun").isEmpty()); assertTrue(lifora.list("requests")!!.isEmpty()); assertNull(t.news.value)
    }

    @Test fun undoBeforeLiforaCouldReadItTakesTheTickAway() = runBlocking<Unit> {
        connected(); val task = view().tasks("arun").single()
        t.tick(task, true).undo!!()
        assertTrue(now.requests.isEmpty()); assertFalse(view().ticked(task))
    }

    @Test fun undoLaterAsksLiforaToTakeItBack() = runBlocking<Unit> {
        connected(); val done = t.tick(view().tasks("arun").single(), true); sync()
        delay(3); done.undo!!(); sync()
        assertEquals(listOf("tick", "untick"), lifora.list("requests")!!.map { it.str("do") }); assertFalse(view().ticked(view().tasks("arun").single()))
    }

    @Test fun aRefusedTickIsSaid() = runBlocking<Unit> {
        connected(); t.tick(view().tasks("arun").single(), true); sync()
        lifora.answers = listOf(obj("id" to now.requests.single().str("id"), "ok" to false, "why" to "moved")); lifora.write(); sync()
        assertEquals(TieNews.MOVED, t.news.value); assertFalse(view().ticked(view().tasks("arun").single()))
    }

    @Test fun liforaTicksAReminderOnlyOnce() = runBlocking<Unit> {
        app.repo.change(listOf(newItem("event", "e", "title" to "Ask about lunch", "people" to listOf("arun"), "date" to "2026-12-23", "reminder" to true).edit("id" to "rem")))
        connected()
        fun ask(id: String, verb: String, date: String = "2026-12-23", of: String = "rem") = obj("id" to id, "at" to "2026-12-22T10:00:0$id", "do" to verb, "of" to of, "date" to date)
        lifora.requests = listOf(ask("1Z", "tick"), ask("2Z", "tick", "2026-12-22"), ask("3Z", "tick", of = "nobody"), ask("4Z", "dance")); lifora.write(); sync()
        assertEquals("met", now.event("rem")!!.status)
        assertEquals(mapOf("1Z" to "", "2Z" to "moved", "3Z" to "gone", "4Z" to "unknown"), lifora.list("answers")!!.associate { it.str("id") to it.str("why") })
        // Opened again here: the old request must not tick it once more.
        app.repo.change(listOf(now.event("rem")!!.with("status" to ""))); lifora.names = emptyList(); lifora.write(); sync()
        assertEquals("", now.event("rem")!!.status)
        lifora.requests = emptyList(); lifora.write(); sync()
        assertTrue(lifora.list("answers")!!.isEmpty())
    }

    @Test fun matchingLinksAndAddsPeople() = runBlocking<Unit> {
        lifora.owed += obj("id" to "m2", "name" to "Ravi", "balance" to "-20.5", "currency" to "INR", "last" to emptyList<Any>())
        connected(); assertEquals(listOf("Ravi"), view().open.map { it.name })
        val done = t.match(emptyMap(), view().open)
        val ravi = now.contacts.single { it.name == "Ravi" }
        assertTrue(view().open.isEmpty()); assertEquals("-20.5", view().owed(ravi.id).single().balance); sync()
        assertEquals(listOf("match", "m2", ravi.id), lifora.list("requests")!!.single().let { listOf(it.str("do"), it.str("of"), it.str("person")) })
        done.undo!!(); assertTrue(now.contacts.none { it.name == "Ravi" }); assertEquals(1, view().open.size)
    }

    @Test fun whatCannotBeReadKeepsWhatWasThere() = runBlocking<Unit> {
        connected(); val good = lifora.ours.text
        for ((bad, problem) in listOf("{" to TieProblem.BAD, "[]" to TieProblem.BAD, good.replace("\"lifora\"", "\"other\"") to TieProblem.BAD, good.replace("\"test\":true", "\"test\":false") to TieProblem.BAD, good.replace("\"version\":1", "\"version\":2") to TieProblem.UPDATE, good.replace("\"pair\":\"p-", "\"pair\":\"x-") to TieProblem.BAD, "x".repeat(2_000_001) to TieProblem.BAD)) {
            lifora.ours.text = bad; sync()
            assertEquals(bad.take(40), problem, t.state.value.problem); assertEquals(1, view().owed("arun").size)
        }
        lifora.ours.text = good; sync(); assertNull(t.state.value.problem)
        lifora.ours.trashed = true; sync(); assertEquals(TieProblem.GONE, t.state.value.problem); assertEquals(1, view().owed("arun").size)
    }

    @Test fun losingThePermissionDoesNotStopTheOwnCopy() = runBlocking<Unit> {
        connected(); google.filesAllowed = false
        app.repo.change(listOf(now.contact("arun")!!.with("city" to "Salem"))); sync()
        assertEquals(TieProblem.SIGN_IN, t.state.value.problem); assertFalse(app.repo.phone.first().signInAgain); assertEquals("Salem", drive.newest["arun"]!!.str("city"))
        t.allowAgain(); idle(); assertNull(t.state.value.problem)
    }

    @Test fun startingInLiforaNeedsBothFiles() = runBlocking<Unit> {
        fun made(app: String) = obj("format" to "social-link-lifora", "version" to 1, "app" to app, "pair" to "p-1", "state" to if (app == "lifora") "on" else "new", "basis" to 0, "written" to "", "test" to true).toString()
        drive.visible["folder"] = FakeDrive.Visible("Social Link and Lifora (test)", hashSetOf("lifora"))
        drive.visible["fileA1"] = FakeDrive.Visible("from-lifora.json", hashSetOf("lifora"), made("lifora")); drive.visible["fileB2"] = FakeDrive.Visible("from-social-link.json", hashSetOf("lifora"), made("social-link"))
        val target = linkTarget("sociallink-test://open/connect?files=fileA1,fileB2")
        assertEquals("connect?files=fileA1,fileB2", target)
        google.picks = { it.take(1) }; t.connect(listOf("fileA1", "fileB2")); idle()
        assertTrue(t.state.value.error!!.startsWith("Only one file")); assertNull(now.together)
        google.picks = { it }; t.connect(listOf("fileA1", "fileB2")); idle()
        assertNull(t.state.value.error); assertEquals("fileB2", now.together!!.mine); assertEquals("on", lifora.read.str("state")); assertEquals("p-1", lifora.read.str("pair"))
    }

    @Test fun disconnectingTellsLiforaAndKeepsThePeople() = runBlocking<Unit> {
        connected(); val people = now.contacts.size
        t.tick(view().tasks("arun").single(), true); t.disconnect(); idle(); sync()
        assertEquals("off", lifora.read.str("state")); assertNull(lifora.list("people")); assertNull(t.file.value); assertNull(app.repo.prefs.note("together").first())
        assertEquals(people, now.contacts.size); assertTrue(now.requests.isEmpty()); val n = lifora.theirs.writes; sync(); assertEquals(n, lifora.theirs.writes)
        t.connect(); idle(); assertEquals("on", lifora.read.str("state"))
    }

    @Test fun whenLiforaLeavesThisAppStopsToo() = runBlocking<Unit> {
        connected(); lifora.write("off"); sync()
        assertFalse(now.together!!.on); assertEquals(TieNews.LEFT, t.news.value); assertNull(t.file.value); assertEquals("off", lifora.read.str("state"))
    }

    @Test fun anOldPhoneDoesNotPutOldDataThere() = runBlocking<Unit> {
        connected()
        val file = lifora.theirs; file.text = AppJson.parseToJsonElement(file.text).jsonObject.edit("basis" to 999, "people" to emptyList<Any>()).toString(); val text = file.text
        app.repo.syncNow(); assertEquals(text, file.text)
        // Still so the next time: the own copy was really put back to an older one.
        app.repo.syncNow(); assertNotEquals(text, file.text)
    }

    @Test fun mergedPeopleMoveAlong() = runBlocking<Unit> {
        connected(); val (a, b) = now.contacts.filter { it.id != "arun" }.first() to now.contact("arun")!!
        app.actions.merge(a, b); sync()
        assertEquals(a.id, lifora.list("joined")!!.single().str("to")); assertEquals("500", view().owed(a.id).single().balance)
    }

    @Test fun deletingEverythingEndsTheConnection() = runBlocking<Unit> {
        connected(); app.actions.removeEverything(); sync()
        assertEquals("off", lifora.read.str("state")); assertFalse("Arun" in lifora.theirs.text)
    }

    @Test fun strangeValuesAreLeftOut() {
        val ok = obj("id" to "t", "title" to "Fine", "people" to listOf("a"), "done" to false, "tick" to true)
        val long = "x".repeat(500)
        val text = obj("format" to "social-link-lifora", "version" to 1, "app" to "lifora", "pair" to "p", "state" to "on", "later" to 5,
            "tasks" to listOf(ok, ok.edit("id" to ""), ok.edit("people" to emptyList<Any>()), ok.edit("title" to 5), "text", ok.edit("id" to "u", "title" to "A\u202Eb\n" + long, "date" to "2026-13-40", "time" to "25:00")),
            "owed" to listOf(obj("id" to "m", "name" to "A", "balance" to "1e9", "currency" to "INR"), obj("id" to "m", "name" to "A", "balance" to 5, "currency" to "INR"), obj("id" to "n", "name" to "B", "balance" to "-0.00", "currency" to "INR"))).toString()
        val f = (readLifora(text, "p", false) as LiforaRead.Good).file
        assertEquals(listOf("t", "u"), f.tasks!!.map { it.id }); assertEquals(200, f.tasks!![1].title.length); assertTrue(f.tasks!![1].title.startsWith("A b x")); assertNull(f.tasks!![1].date); assertEquals("", f.tasks!![1].time)
        assertEquals(listOf("n"), f.owed!!.map { it.id }); assertNull(f.names)
        val many = obj("format" to "social-link-lifora", "version" to 1, "app" to "lifora", "pair" to "p", "state" to "on", "names" to List(2001) { obj("key" to "k$it", "name" to "N") }).toString()
        assertSame(LiforaRead.Bad, readLifora(many, "p", false))
        assertSame(LiforaRead.Bad, readLifora(text, "p", true)); assertSame(LiforaRead.Bad, readLifora(text, "", false))
    }

    @Test fun smallRules() {
        assertEquals(listOf("₹500", "₹1,50,000", "₹12.50", "$1,234,567", "AED 20", "₹0"), listOf(money("500", "INR"), money("-150000", "INR"), money("12.5", "INR"), money("1234567", "USD"), money("20", "AED"), money("-0.00", "INR")))
        assertEquals(listOf("--02-29", "--05-01", "1991-02-10"), listOf("1896-02-29", "1900-05-01", "1991-02-10").map { birthdayText(kotlinx.datetime.LocalDate.parse(it)) })
        fun p(id: String, name: String) = Contact(newItem("contact", "c", "name" to name).edit("id" to id))
        assertEquals(mapOf("1" to "a"), sameNames(listOf(LiforaName("1", "jose  KUMAR"), LiforaName("2", "Ravi"), LiforaName("3", "Meena"), LiforaName("4", "meena")), listOf(p("a", "José Kumar"), p("b", "Ravi"), p("c", "ravi"), p("d", "Meena"))).mapValues { it.value.id })
        assertEquals("person/c_1", linkTarget("sociallink-test://open/person/c_1"))
        for (bad in listOf("sociallink-test://open/add/person", "sociallink-test://open/connect?files=abcde", "sociallink-test://open/person/a/b", "https://open/person/a", "sociallink-test://open/person/a%0Ab")) assertNull(bad, linkTarget(bad))
    }
}
