package io.github.vedarathna.sociallink

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import io.github.vedarathna.sociallink.data.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random

/** Saving to the person's Google Drive from one, two and three phones. */
@RunWith(RobolectricTestRunner::class)
class SyncTest {
    private val drive = FakeDrive()
    private val google = FakeGoogle()
    private fun phone(items: LinkedHashMap<String, JsonObject> = LinkedHashMap()) = testContainer(Start(items), drive = drive, google = google, connected = true)
    private val one by lazy { phone(Sample.items()) }
    private val repo get() = one.repo
    private fun arun(r: Repo = repo) = r.snapshot.value!!.contact("arun")!!
    private fun person(id: String, name: String) = newItem("contact", "c", "name" to name).edit("id" to id)
    private fun data(r: Repo) = r.snapshot.value!!.let { s -> listOf(s.contacts, s.interactions, s.events, s.circles, s.relations, s.gifts, s.memories).flatten().associate { it.id to it.json } + (s.settings.json.str("id") to s.settings.json) }

    @Test fun offlineChangeIsKeptAndSentLater() = runBlocking<Unit> {
        repo.syncNow(); drive.offline = true
        repo.change(listOf(arun().with("city" to "Salem")))
        assertFalse(repo.syncNow()); assertEquals("Salem", arun().city); assertEquals(1, repo.sync.value.waiting)
        drive.offline = false
        assertTrue(repo.syncNow()); assertEquals("Salem", drive.newest["arun"]!!.str("city")); assertEquals(0, repo.sync.value.waiting); assertNull(repo.sync.value.error)
    }

    @Test fun nothingNewSendsNothing() = runBlocking<Unit> { repo.syncNow(); val n = drive.uploads; repeat(3) { repo.syncNow() }; assertEquals(n, drive.uploads) }

    @Test fun twoPhonesKeepBothEdits() = runBlocking<Unit> {
        val two = repo.let { phone() }.repo
        repo.change(listOf(arun().with("city" to "Salem"))); two.change(listOf(arun(two).with("work" to "Manager", "newField" to "keep me")))
        repo.syncNow(); two.syncNow(); repo.syncNow()
        for (r in listOf(repo, two)) { assertEquals("Salem", arun(r).city); assertEquals("Manager", arun(r).json.str("work")); assertEquals("keep me", arun(r).json.str("newField")) }
        assertEquals(data(repo), data(two))
    }

    /** Every kind of record the app can make, the newest features too, is the same on a second phone. Only settings of the phone itself stay behind. */
    @Test fun everythingTheAppKeepsReachesTheOtherPhone() = runBlocking<Unit> {
        fun all(r: Repo) = r.snapshot.value!!.let { s -> data(r) + (s.states.values + s.series).associate { it.id to it.json } }
        val first = phone(); first.actions.addSample { "data:image/webp;base64,AAAA" }
        val a = first.repo; val s = a.snapshot.value!!; val someone = s.contacts.first()
        a.change(listOf(
            s.settings.json.edit("ownCats" to listOf(JsonObject(emptyMap()).edit("key" to "own_chess", "label" to "Chess club", "days" to 30)), "pauseFrom" to TODAY, "pauseTo" to TODAY),
            someone.with("company" to "Blue Lake", "job" to "Engineer", "met" to TODAY, "links" to labelledJson(listOf(Labelled("LinkedIn", "https://www.linkedin.com/in/asha"))), "custom" to labelledJson(listOf(Labelled("Shirt size", "L")))),
        ))
        first.actions.log(listOf(someone.id), note = "Had coffee", next = FollowUp("Send the photos", TODAY, "me"))
        first.actions.saveEvent(newItem("event", "e", "id" to "walk", "title" to "Walk", "date" to TODAY, "repeat" to "weekly"), true)
        first.actions.reminderDone("some-key"); first.actions.catchUpLater(someone.id)
        assertTrue(a.syncNow())
        val b = phone().repo; assertTrue(b.syncNow())
        val sent = all(a)
        assertEquals(setOf("contact", "inter", "event", "group", "rel", "gift", "memory", "settings", "series", "rstate", "kt"), sent.values.map { it.str("kind") }.toSet())
        assertEquals(sent, all(b)); assertEquals(sent.keys, drive.newest.keys); assertEquals(0, a.sync.value.waiting)
        assertEquals(s.photoSize, b.snapshot.value!!.photoSize); assertEquals("Chess club", b.snapshot.value!!.settings.ownCats.single().label)
    }

    @Test fun deletionStandsOnBothSides() = runBlocking<Unit> {
        val two = repo.let { phone() }.repo
        two.change(delete = listOf("arun")); two.syncNow(); repo.change(listOf(arun().with("city" to "Salem"))); repo.syncNow()
        assertNull(repo.snapshot.value!!.contact("arun")); assertNull(drive.newest["arun"])
        repo.change(delete = listOf("meena")); two.change(listOf(two.snapshot.value!!.contact("meena")!!.with("city" to "Ooty"))); two.syncNow(); repo.syncNow(); two.syncNow()
        assertNull(two.snapshot.value!!.contact("meena")); assertNull(drive.newest["meena"])
    }

    @Test fun undoAfterTheDeletionWasSentBringsItBack() = runBlocking<Unit> {
        val undo = repo.change(delete = listOf("arun")); repo.syncNow(); assertNull(drive.newest["arun"])
        undo(); repo.syncNow(); assertEquals("Arun Kumar", drive.newest["arun"]!!.str("name"))
    }

    @Test fun undoOfANewRecordThatWasNeverSent() = runBlocking<Unit> {
        repo.syncNow(); drive.offline = true; repo.change(listOf(person("n1", "Nisha")))
        val undo = repo.change(delete = listOf("n1")); drive.offline = false; undo(); repo.syncNow()
        assertEquals("Nisha", repo.snapshot.value!!.contact("n1")!!.name); assertEquals("Nisha", drive.newest["n1"]!!.str("name"))
    }

    @Test fun editDuringTheSyncIsNotLost() = runBlocking<Unit> {
        repo.change(listOf(arun().with("work" to "Manager")))
        drive.before = { runBlocking { repo.change(listOf(arun().with("city" to "Salem"))) } }
        repo.syncNow(); assertEquals("Salem", arun().city); assertEquals(1, repo.sync.value.waiting)
        repo.syncNow(); assertEquals("Salem", drive.newest["arun"]!!.str("city")); assertEquals("Manager", drive.newest["arun"]!!.str("work"))
    }

    @Test fun twoPhonesSavingAtTheSameMoment() = runBlocking<Unit> {
        val two = repo.let { phone() }.repo; repo.syncNow()
        repo.change(listOf(arun().with("city" to "Salem"), person("n1", "Nisha"))); two.change(listOf(arun(two).with("work" to "Manager"), person("n2", "Nithya")))
        // The second phone saves after the first has looked, and before it saves.
        drive.before = { runBlocking { two.syncNow() } }
        repo.syncNow(); two.syncNow(); repo.syncNow()
        for (r in listOf(repo, two)) { assertEquals("Salem", arun(r).city); assertEquals("Manager", arun(r).json.str("work")); assertNotNull(r.snapshot.value!!.contact("n1")); assertNotNull(r.snapshot.value!!.contact("n2")) }
        assertEquals(data(repo), data(two)); assertEquals(0, repo.sync.value.waiting + two.sync.value.waiting)
    }

    @Test fun lostAnswerMakesNoDuplicateAndRevivesNothing() = runBlocking<Unit> {
        repo.change(listOf(person("n1", "Nisha"))); drive.loseAnswer = true; assertFalse(repo.syncNow()); assertNotNull(drive.newest["n1"])
        repo.change(delete = listOf("n1")); repo.syncNow(); repo.syncNow()
        assertNull(repo.snapshot.value!!.contact("n1")); assertNull(drive.newest["n1"])
    }

    @Test fun aListThatLagsIsIgnored() = runBlocking<Unit> {
        repo.change(listOf(arun().with("city" to "Salem"))); repo.syncNow(); drive.hidden = drive.files.keys.last()
        repo.syncNow(); assertEquals("Salem", arun().city)
        repo.change(listOf(arun().with("work" to "Manager"))); repo.syncNow(); drive.hidden = null; repo.syncNow()
        assertEquals("Salem", arun().city); assertEquals("Manager", arun().json.str("work")); assertEquals(data(repo).keys, drive.newest.keys)
    }

    @Test fun dataDeletedInDriveIsPutBack() = runBlocking<Unit> { repo.syncNow(); val n = data(repo).size; drive.files.clear(); repo.syncNow(); assertEquals(n, data(repo).size); assertEquals(data(repo).keys, drive.newest.keys) }

    @Test fun oldCopiesGoAndNothingComesBack() = runBlocking<Unit> {
        val two = repo.let { phone() }.repo
        repeat(60) { i -> drive.later(200); repo.change(listOf(arun().with("city" to "City $i"))); repo.syncNow() }
        assertTrue("${drive.files.size}", drive.files.size in DriveCopy.KEEP..DriveCopy.KEEP + 3)
        two.change(listOf(arun(two).with("work" to "Manager"))); two.syncNow(); assertEquals("City 59", arun(two).city); assertEquals("Manager", drive.newest["arun"]!!.str("work"))
    }

    @Test fun removeEverythingLeavesNothingInDrive() = runBlocking<Unit> {
        repo.change(listOf(arun().with("city" to "Salem"))); repo.syncNow()
        one.actions.removeEverything(); repo.syncNow()
        assertEquals(1, drive.files.size); assertTrue(drive.newest.values.none { it.str("kind") == "contact" })
    }

    @Test fun connectingPutsBothSidesTogether() = runBlocking<Unit> {
        repo.syncNow()
        val other = testContainer(Start(linkedMapOf("n1" to person("n1", "Nisha"))), drive = drive, google = google).repo
        assertEquals(0, other.sync.value.waiting); other.connect("t")
        assertEquals("Nisha", drive.newest["n1"]!!.str("name")); assertNotNull(other.snapshot.value!!.contact("arun")); assertEquals("Asha Menon", other.phone.first().googleName)
    }

    @Test fun theLaterEditWinsWhenPhonesShareNoHistory() {
        val a = person("x", "Old").edit("updated" to 1L, "city" to "Salem"); val b = person("x", "New").edit("updated" to 2L)
        for (r in listOf(newest(a, b), newest(b, a))) { assertEquals("New", r.str("name")); assertEquals("Salem", r.str("city")) }
        val mine = JsonObject(emptyMap()).edit("id" to "settings", "kind" to "settings", "updated" to 9L, "digest" to true); val theirs = mine.edit("updated" to 1L, "digest" to false)
        assertEquals("false", newest(mine, theirs).str("digest"))
    }

    @Test fun disconnectAndConnectAgain() = runBlocking<Unit> {
        repo.syncNow(); repo.disconnect(); val n = drive.uploads
        repo.change(listOf(arun().with("city" to "Salem")), listOf("meena")); assertTrue(repo.syncNow()); assertEquals(n, drive.uploads); assertEquals(0, repo.sync.value.waiting)
        repo.connect("t"); assertNull(repo.snapshot.value!!.contact("meena")); assertNull(drive.newest["meena"]); assertEquals("Salem", drive.newest["arun"]!!.str("city"))
    }

    @Test fun anotherAccountNeedsADisconnectAndGetsEverything() = runBlocking<Unit> {
        repo.syncNow(); drive.email = "work@example.com"
        assertTrue(runCatching { repo.connect("t") }.exceptionOrNull()!!.message!!.contains("asha@example.com"))
        repo.disconnect(); drive.files.clear(); repo.connect("t"); assertEquals(data(repo).keys, drive.newest.keys); assertEquals("work@example.com", repo.phone.first().google)
    }

    @Test fun refusedTokenIsRenewedOnce() = runBlocking<Unit> {
        repo.syncNow(); drive.badTokens += "t"; repo.change(listOf(arun().with("city" to "Salem"))); assertTrue(repo.syncNow())
        assertEquals(listOf("t"), google.forgotten); assertEquals("Salem", drive.newest["arun"]!!.str("city"))
        google.problem = NetError.signIn(); repo.change(listOf(arun().with("city" to "Ooty"))); assertTrue(repo.syncNow()); assertTrue(repo.phone.first().signInAgain); assertEquals("Ooty", arun().city)
        google.problem = null; repo.connect("t+"); assertFalse(repo.phone.first().signInAgain); assertEquals("Ooty", drive.newest["arun"]!!.str("city"))
    }

    @Test fun fullDriveKeepsTheChange() = runBlocking<Unit> {
        repo.syncNow(); repo.change(listOf(arun().with("city" to "Salem"))); drive.refuse = 403 to """{"error":{"errors":[{"reason":"storageQuotaExceeded"}]}}"""
        assertFalse(repo.syncNow()); assertTrue(repo.sync.value.error!!.contains("full")); assertEquals("Salem", arun().city); assertEquals(1, repo.sync.value.waiting)
    }

    @Test fun failedConnectLeavesThePhoneAsItWas() = runBlocking<Unit> {
        val r = testContainer(Start(Sample.items()), drive = drive).repo; val before = data(r); drive.offline = true
        assertTrue(runCatching { r.connect("t") }.exceptionOrNull() is NetError); assertEquals(before, data(r)); assertEquals("", r.phone.first().google)
    }

    @Test fun aNewerAppIsNotOverwritten() = runBlocking<Unit> {
        repo.syncNow(); val f = drive.files.values.last()
        drive.files["next"] = FakeDrive.Stored("next", f.created.plusSeconds(5), mapOf("k" to "next", "n" to "99", "p" to f.labels["k"]!!, "d" to "z"), DriveCopy.pack(JsonObject(emptyMap()).edit("version" to 2)))
        repo.change(listOf(arun().with("city" to "Salem"))); val n = drive.uploads; repo.syncNow(); assertEquals(n, drive.uploads); assertTrue(repo.sync.value.error!!.contains("newer")); assertEquals("Salem", arun().city)
    }

    @Test fun threePhonesEndUpTheSame() = runBlocking<Unit> {
        for (seed in 1..6) {
            val drive = FakeDrive(); val r = Random(seed)
            val phones = List(3) { testContainer(Start(if (it == 0) LinkedHashMap((1..5).associate { i -> "p$i" to person("p$i", "P$i") }) else LinkedHashMap()), drive = drive, connected = true).repo }
            val deleted = HashSet<String>(); var made = 0
            repeat(60) {
                val p = phones.random(r); val people = p.snapshot.value!!.contacts
                when (r.nextInt(8)) {
                    0 -> p.change(listOf(person("n${++made}", "N$made")))
                    1 -> people.randomOrNull(r)?.let { p.change(delete = listOf(it.id)); deleted += it.id }
                    in 2..4 -> people.randomOrNull(r)?.let { p.change(listOf(it.with(listOf("city", "work", "nick").random(r) to "v${r.nextInt(99)}"))) }
                    5 -> { drive.loseAnswer = r.nextInt(3) == 0; p.syncNow(); drive.loseAnswer = false }
                    6 -> { val q = phones.random(r); if (q !== p) drive.before = { runBlocking { q.syncNow() } }; p.syncNow(); drive.before = null }
                    else -> p.syncNow()
                }
            }
            repeat(3) { phones.forEach { assertTrue(it.syncNow()) } }
            val all = phones.map { data(it).filterKeys { id -> id != "settings" } }
            assertEquals("seed $seed", all[0], all[1]); assertEquals("seed $seed", all[1], all[2])
            assertTrue("seed $seed: something deleted came back", all[0].keys.none { it in deleted })
            assertEquals("seed $seed: something got lost", ((1..5).map { "p$it" } + (1..made).map { "n$it" }).toSet() - deleted, all[0].keys)
        }
    }

    // ---- on this phone ----

    private class Kept(val dao: RecordDao, val store: DataStore<Preferences>, val old: FakeOld)
    private fun open(k: Kept) = Repo(k.dao, Prefs(k.store, PlainVault, "91"), Cloud(google, { "phone" }, OkHttp(drive.http)), k.old, CoroutineScope(Dispatchers.Default))
    private fun kept(name: String) = Kept(openDb(ApplicationProvider.getApplicationContext<Context>(), name).records(), newPrefs(), FakeOld())

    @Test fun changesSurviveARestart() = runBlocking<Unit> {
        val k = kept("restart.db"); open(k).apply { load(); change(Sample.items().values.toList()); connect("t"); drive.offline = true; change(listOf(arun(this).with("city" to "Salem"))) }
        val again = open(k); again.load(); assertEquals("Salem", arun(again).city); assertEquals(1, again.sync.value.waiting)
        drive.offline = false; again.syncNow(); assertEquals("Salem", drive.newest["arun"]!!.str("city"))
    }

    /** A phone as 0.10 left it: signed in to the old account, with one change and one deletion that were never sent. */
    private fun from010(name: String) = kept(name).also { k -> runBlocking {
        val items = Sample.items(); k.old.records = LinkedHashMap(items)
        k.dao.upsert(items.map { (id, j) -> RecordRow(id, if (id == "arun") j.edit("city" to "Salem", "updated" to 5L).toString() else j.toString(), j.toString(), dirty = id in listOf("arun", "john"), deleted = id == "john") })
        k.store.edit { p -> for ((n, v) in listOf("user" to "u1", "name" to "Asha", "email" to "a@example.com", "token" to "old-key", "shares" to "{}")) p[stringPreferencesKey(n)] = v }
    } }

    @Test fun updateFromTheOldAccountKeepsEverything() = runBlocking<Unit> {
        val k = from010("old1.db"); k.old.records = k.old.records + ("late" to person("late", "Added elsewhere")) - "meena"
        val r = open(k); r.load(); assertEquals("Salem", arun(r).city)
        assertTrue(r.syncNow()); val s = r.snapshot.value!!
        assertEquals("Added elsewhere", s.contact("late")!!.name); assertEquals("Salem", arun(r).city); assertNull(s.contact("john")); assertNotNull(s.contact("meena"))
        assertTrue(r.phone.first().justMoved); assertNull(r.prefs.oldKey()); assertEquals(0, drive.uploads)
        r.syncNow(); assertEquals(1, k.old.asked)
        r.connect("t"); assertEquals(data(r).keys, drive.newest.keys)
    }

    @Test fun updateWithoutAConnectionIsFinishedLater() = runBlocking<Unit> {
        val k = from010("old2.db"); k.old.problem = NetError.offline(); val r = open(k)
        assertFalse(r.syncNow()); assertFalse(r.phone.first().justMoved); r.change(listOf(person("n1", "Nisha"))); assertEquals("Nisha", r.snapshot.value!!.contact("n1")!!.name)
        k.old.problem = null; assertTrue(r.syncNow()); assertTrue(r.phone.first().justMoved); assertNotNull(r.snapshot.value!!.contact("n1"))
    }

    @Test fun anEndedOrMissingOldAccountIsNoProblem() = runBlocking<Unit> {
        val k = from010("old3.db"); k.old.problem = NetError(401, "ended"); val r = open(k); assertTrue(r.syncNow()); assertTrue(r.phone.first().justMoved); assertEquals("Salem", arun(r).city)
        val e = from010("old4.db"); e.old.records = emptyMap(); val q = open(e); assertTrue(q.syncNow()); assertEquals(Sample.items().size - 1, q.snapshot.value!!.let { data(q) }.size.coerceAtMost(Sample.items().size - 1))
        // Connecting Google does not wait for the old account.
        val c = from010("old5.db"); c.old.problem = NetError.offline(); val p = open(c); p.connect("t"); assertEquals(data(p).keys, drive.newest.keys)
    }

    @Test fun clearingThePhoneRemovesEverythingHereOnly() = runBlocking<Unit> { repo.syncNow(); repo.clearPhone(); assertTrue(repo.snapshot.value!!.contacts.isEmpty()); assertFalse(repo.phone.first().welcomeDone); assertEquals("", repo.phone.first().google); assertNotNull(drive.newest["arun"]) }
}
