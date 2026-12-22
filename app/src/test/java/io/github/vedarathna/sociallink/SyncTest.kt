package io.github.vedarathna.sociallink

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import io.github.vedarathna.sociallink.data.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SyncTest {
    private val api = FakeApi(Sample.items())
    private val repo by lazy { testContainer(api).repo }
    private fun arun() = repo.snapshot.value!!.contact("arun")!!
    private fun server(id: String) = api.items[id]

    @Test fun offlineChangeIsKeptAndSentLater() = runBlocking<Unit> {
        repo.snapshot.value; api.online = false
        repo.change(listOf(arun().with("city" to "Salem")))
        assertFalse(repo.syncNow())
        assertEquals("Salem", arun().city); assertEquals(1, repo.sync.value.waiting)
        api.online = true
        assertTrue(repo.syncNow())
        assertEquals("Salem", server("arun")!!.str("city")); assertEquals(0, repo.sync.value.waiting)
    }

    @Test fun changesToDifferentFieldsAreBothKept() = runBlocking<Unit> {
        repo.change(listOf(arun().with("city" to "Salem")))
        api.items["arun"] = server("arun")!!.edit("work" to "Manager", "somethingNew" to "keep me")
        repo.syncNow()
        for (j in listOf(server("arun")!!, arun().json)) { assertEquals("Salem", j.str("city")); assertEquals("Manager", j.str("work")); assertEquals("keep me", j.str("somethingNew")) }
    }

    @Test fun sameFieldLastToArriveWins() = runBlocking<Unit> {
        repo.change(listOf(arun().with("city" to "Salem"))); api.items["arun"] = server("arun")!!.edit("city" to "Ooty")
        repo.syncNow(); assertEquals("Salem", server("arun")!!.str("city"))
    }

    @Test fun deletionStandsOnBothSides() = runBlocking<Unit> {
        val c = arun(); repo.change(listOf(c.with("city" to "Salem"))); api.items.remove("arun")
        repo.syncNow(); assertNull(repo.snapshot.value!!.contact("arun")); assertNull(server("arun"))
        repo.change(delete = listOf("meena")); api.items["meena"] = server("meena")!!.edit("city" to "Ooty")
        repo.syncNow(); assertNull(server("meena")); assertNull(repo.snapshot.value!!.contact("meena"))
    }

    @Test fun undoAfterTheDeletionWasSentBringsItBack() = runBlocking<Unit> {
        val undo = repo.change(delete = listOf("arun")); repo.syncNow(); assertNull(server("arun"))
        undo(); repo.syncNow(); assertEquals("Arun Kumar", server("arun")!!.str("name"))
    }

    @Test fun editDuringDownloadIsNotLost() = runBlocking<Unit> {
        repo.ready(); api.duringItems = { api.duringItems = {}; repo.change(listOf(arun().with("city" to "Salem"))) }
        repo.syncNow(); assertEquals("Salem", arun().city); assertEquals("Salem", server("arun")!!.str("city"))
    }

    @Test fun newRecordAndManyRecordsAreUploaded() = runBlocking<Unit> {
        repo.change((1..60).map { newItem("contact", "c", "name" to "P$it").edit("id" to "c_$it") })
        repo.syncNow(); assertEquals("P60", server("c_60")!!.str("name")); assertEquals(0, repo.sync.value.waiting)
    }

    @Test fun refusedChangeIsShownAndCanBeDiscarded() = runBlocking<Unit> {
        repo.ready(); api.refuse = setOf("arun"); repo.change(listOf(arun().with("city" to "Salem"), repo.snapshot.value!!.contact("meena")!!.with("city" to "Salem")))
        assertTrue(repo.syncNow()); assertEquals(1, repo.sync.value.refused); assertEquals("Salem", server("meena")!!.str("city"))
        repo.discardRefused(); assertEquals("Chennai", arun().city); assertEquals(0, repo.sync.value.refused)
    }

    @Test fun endedSessionKeepsDataAndSamePersonContinues() = runBlocking<Unit> {
        repo.change(listOf(arun().with("city" to "Salem"))); api.expired = true; repo.syncNow()
        assertFalse(repo.phone.first().hasSession); assertEquals("Salem", arun().city)
        api.expired = false
        assertTrue(runCatching { repo.signIn { it.login("b@example.com", "password123") } }.exceptionOrNull() is Repo.OtherAccount)
        assertEquals("Salem", arun().city)
        repo.signIn { it.login("a@example.com", "password123") }; assertEquals("Salem", server("arun")!!.str("city"))
    }

    @Test fun signOutRemovesEverything() = runBlocking<Unit> {
        repo.ready(); repo.signOut(); assertTrue(repo.snapshot.value!!.contacts.isEmpty()); assertFalse(repo.phone.first().signedIn); assertEquals(Sample.items().size, api.items.size)
    }

    @Test fun changesSurviveARestart() = runBlocking<Unit> {
        val c = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDb.open(c, "restart.db"); val prefs = Prefs(androidx.datastore.preferences.core.PreferenceDataStoreFactory.create { java.io.File.createTempFile("phone", ".preferences_pb").also { it.delete() } }, PlainVault, "91")
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default)
        Repo(db.records(), prefs, api, scope).apply { signIn { it.login("a@example.com", "password123") }; this@SyncTest.api.online = false; change(listOf(snapshot.value!!.contact("arun")!!.with("city" to "Salem"))) }
        val again = Repo(db.records(), prefs, api, scope); again.load()
        assertEquals("Salem", again.snapshot.value!!.contact("arun")!!.city); api.online = true; again.syncNow(); assertEquals("Salem", server("arun")!!.str("city"))
    }
}
