package io.github.vedarathna.sociallink.desktop.google

import io.github.vedarathna.sociallink.desktop.google.GoogleError.Kind
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URI
import java.net.http.HttpResponse
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

class DesktopGoogleTest {
    private val fake = FakeGoogle()
    private val store = MemorySecrets()
    private var time = 1_000_000L
    /** The address that Google was opened with, and the page the browser ended on. */
    @Volatile private var asked = emptyMap<String, String>()
    @Volatile private var page = CompletableFuture<HttpResponse<String>>()

    @After fun stop() = fake.close()

    private fun google(patience: kotlin.time.Duration = 1.minutes, client: GoogleClient? = GoogleClient("id", "s&cret"), at: GoogleAddresses = fake.addresses, browse: (String) -> Unit = person { yes(it) }) =
        DesktopGoogle(store, client, at, patience, { time }, browse = browse)

    /** A browser that opens the page and then goes where [then] says. */
    private fun person(then: (Map<String, String>) -> String): (String) -> Unit = { url ->
        asked = FakeGoogle.fields(url.substringAfter('?'))
        fake.challenge = asked.getValue("code_challenge")
        page = CompletableFuture.supplyAsync { FakeGoogle.get(then(asked)) }
    }
    private fun yes(q: Map<String, String>) = "${q["redirect_uri"]}?state=${q["state"]}&code=${FakeGoogle.enc("c+/=1")}&scope=x"
    private fun seen() = page.get(10, TimeUnit.SECONDS)
    private suspend fun fails(kind: Kind, work: suspend () -> Unit): GoogleError {
        try { work() } catch (e: GoogleError) { assertEquals(kind, e.kind); return e }
        fail("expected $kind"); error("")
    }
    private fun assertReleased() {
        val port = URI(asked.getValue("redirect_uri")).port
        // The system lets go of the port a moment after the program has closed it.
        val end = System.nanoTime() + 5_000_000_000
        while (true) {
            try { Socket("127.0.0.1", port).close() } catch (_: ConnectException) { return }
            if (System.nanoTime() > end) fail("still listening")
            Thread.sleep(20)
        }
    }

    @Test fun `picks the files shared with Lifora and keeps that permission apart`() = runBlocking {
        val copy = google(); copy.connect(null); copy.remember("a@example.com")
        fake.granted = GoogleKind.FILES.scope
        val g = DesktopGoogle(store, GoogleClient("id", "s&cret"), fake.addresses, 1.minutes, { time }, GoogleKind.FILES, person { yes(it) + "&picked_file_ids=${FakeGoogle.enc("one,two")}" })
        fails(Kind.SIGN_IN) { g.token("a@example.com") }
        assertEquals("first" to listOf("one", "two"), g.pick("a@example.com", listOf("one", "two")))
        assertEquals(GoogleKind.FILES.scope, asked["scope"])
        assertEquals(listOf("true", "true", "one,two", "consent"), listOf("trigger_onepick", "allow_multiple", "file_ids", "prompt").map { asked[it] })
        g.remember("a@example.com")
        assertEquals("first", g.token("a@example.com"))
        assertTrue("the copy keeps its own", store.get("google") != null && store.get("files") != null)
        g.signOut(revoke = false)
        assertEquals("first", copy.token("a@example.com"))

        // Making the files needs no page for picking.
        assertEquals("first" to emptyList<String>(), DesktopGoogle(store, GoogleClient("id", "s&cret"), fake.addresses, 1.minutes, { time }, GoogleKind.FILES, person { yes(it) }).pick("a@example.com", emptyList()))
        assertNull(asked["trigger_onepick"]); assertNull(asked["file_ids"])
        fake.granted = GoogleKind.COPY.scope
        assertTrue("Lifora" in fails(Kind.SERVER) { g.pick("a@example.com", emptyList()) }.message!!)
    }

    @Test fun `connects, remembers and refreshes`() = runBlocking {
        val g = google()
        assertEquals("first", g.connect("a+b@example.com"))
        assertEquals("code", asked["response_type"])
        assertEquals(GoogleKind.COPY.scope, asked["scope"])
        assertEquals("S256", asked["code_challenge_method"])
        assertEquals("offline", asked["access_type"])
        assertEquals("select_account consent", asked["prompt"])
        assertEquals("a+b@example.com", asked["login_hint"])
        assertTrue(asked.getValue("redirect_uri").matches(Regex("http://127\\.0\\.0\\.1:\\d+")))
        assertEquals(asked["redirect_uri"], fake.tokenCalls[0]["redirect_uri"])
        assertTrue(fake.tokenCalls[0].getValue("code_verifier").length in 43..128)
        assertEquals(200, seen().statusCode())
        assertTrue("Google Drive is connected" in seen().body())
        assertReleased()

        assertNull("nothing is kept before the account is known", store.get("google"))
        g.remember("A+B@example.com")
        assertEquals("first", g.token("a+b@example.com"))
        assertEquals(1, fake.tokenCalls.size)
        // The next start of the program.
        val next = google()
        assertEquals("token2", next.token("a+b@example.com"))
        assertEquals("token2", next.token("a+b@example.com"))
        next.forget("another"); assertEquals("token2", next.token("a+b@example.com"))
        next.forget("token2"); assertEquals("token3", next.token("a+b@example.com"))
        time += 3_500_000; assertEquals("token4", next.token("a+b@example.com"))
        fails(Kind.SIGN_IN) { next.token("other@example.com") }
        Unit
    }

    @Test fun `every try has its own secrets and no hint without an account`() = runBlocking {
        val g = google()
        g.connect(null); val one = asked
        g.connect(null)
        assertFalse("login_hint" in asked)
        assertNotEquals(one["state"], asked["state"]); assertNotEquals(one["code_challenge"], asked["code_challenge"])
    }

    @Test fun `a wrong state is turned away and the right answer still counts`() = runBlocking {
        val token = google(browse = person { q ->
            val home = q.getValue("redirect_uri")
            assertEquals(400, FakeGoogle.get("$home?state=wrong&code=evil").statusCode())
            assertEquals(400, FakeGoogle.get("$home?error=access_denied").statusCode())
            assertEquals(404, FakeGoogle.get("$home/favicon.ico").statusCode())
            assertEquals("a page that uses another name for this computer", 404, FakeGoogle.get(yes(q).replace("127.0.0.1", "localhost")).statusCode())
            // Browsers open connections ahead and say nothing.
            Socket("127.0.0.1", URI(home).port)
            yes(q)
        }).connect(null)
        assertEquals("first", token)
        assertEquals(listOf("c+/=1"), fake.tokenCalls.map { it["code"] })
    }

    @Test fun `only a wrong state ends in not connected`() = runBlocking {
        fails(Kind.CANCELLED) { google(400.milliseconds, browse = person { "${it["redirect_uri"]}?state=wrong&code=evil" }).connect(null) }
        assertTrue(fake.tokenCalls.isEmpty())
        assertReleased()
    }

    @Test fun `denied`() = runBlocking {
        fails(Kind.CANCELLED) { google(browse = person { "${it["redirect_uri"]}?error=access_denied&state=${it["state"]}" }).connect(null) }
        assertTrue("Google Drive was not connected." in seen().body())
        assertTrue(fake.tokenCalls.isEmpty())
        assertReleased()
    }

    @Test fun `text from outside is escaped`() = runBlocking {
        fails(Kind.SERVER) { google(browse = person { "${it["redirect_uri"]}?error=${FakeGoogle.enc("<script>'\"&")}&state=${it["state"]}" }).connect(null) }
        assertFalse("<script" in seen().body())
        assertTrue("&lt;script&gt;&#39;&quot;&amp;" in seen().body())
    }

    @Test fun `without the folder it is not connected`() = runBlocking {
        fake.granted = "openid https://www.googleapis.com/auth/drive.appdata.readonly"
        val g = google()
        val e = fails(Kind.SERVER) { g.connect(null) }
        assertEquals("Social Link was not allowed to use its folder in Google Drive. Try again and leave that box ticked.", e.message)
        assertTrue("leave that box ticked" in seen().body())
        fails(Kind.SIGN_IN) { g.remember("a@example.com") }
        assertNull(store.get("google"))
    }

    @Test fun `permission taken back`() = runBlocking {
        val g = google(); g.connect(null); g.remember("a@example.com")
        g.forget("first"); fake.failure = 400 to """{"error":"invalid_grant"}"""
        assertEquals("Google asks you to sign in again.", fails(Kind.SIGN_IN) { g.token("a@example.com") }.message)
    }

    @Test fun `offline, busy and wrongly set up`() = runBlocking {
        val g = google(); g.connect(null); g.remember("a@example.com"); g.forget("first")
        fake.failure = 200 to "<html>Welcome to the hotel</html>"; fails(Kind.OFFLINE) { g.token("a@example.com") }
        fake.failure = 503 to "busy"; fails(Kind.SERVER) { g.token("a@example.com") }
        fake.failure = 400 to """{"error":"invalid_request","error_description":"client_secret is missing."}"""; fails(Kind.NOT_SET_UP) { g.token("a@example.com") }
        fake.failure = null; assertTrue(g.token("a@example.com").startsWith("token"))
        g.forget(g.token("a@example.com")); fake.close()
        assertEquals("There is no connection to Google.", fails(Kind.OFFLINE) { g.token("a@example.com") }.message)
        assertTrue("the key stays", store.get("google") != null)
    }

    @Test fun `offline during connect`() = runBlocking {
        val gone = GoogleAddresses(fake.addresses.ask, "http://127.0.0.1:1/token", "http://127.0.0.1:1/revoke")
        fails(Kind.OFFLINE) { google(at = gone).connect(null) }
        assertTrue("There is no connection to Google." in seen().body())
        assertReleased()
    }

    @Test fun `many at once refresh only once`() = runBlocking {
        val g = google(); g.connect(null); g.remember("a@example.com"); g.forget("first"); fake.slow = 200
        assertEquals(setOf("token2"), List(20) { async(Dispatchers.IO) { g.token("a@example.com") } }.awaitAll().toSet())
        assertEquals(2, fake.tokenCalls.size)
    }

    @Test fun `cancelling frees the port`() = runBlocking {
        val opened = CompletableDeferred<Unit>()
        val job = launch(Dispatchers.IO) { google { asked = FakeGoogle.fields(it.substringAfter('?')); opened.complete(Unit) }.connect(null) }
        opened.await()
        Socket("127.0.0.1", URI(asked.getValue("redirect_uri")).port).close()
        job.cancelAndJoin()
        assertReleased()
    }

    @Test fun `only this computer can reach the page`() = runBlocking {
        val others = NetworkInterface.networkInterfaces().flatMap { it.inetAddresses() }.filter { !it.isLoopbackAddress }.toList()
        Loopback("s").use { l ->
            // A Mac stays silent instead of refusing, and would wait 75 seconds for each address. This computer answers itself at once.
            fun reachable(a: InetAddress) = try { Socket().use { it.connect(InetSocketAddress(a, URI(l.address).port), 2_000) }; true } catch (_: java.io.IOException) { false }
            assertTrue("the page is open", reachable(InetAddress.getByName("127.0.0.1")))
            for (a in others) assertFalse("reachable at $a", reachable(a))
        }
    }

    @Test fun `a browser that does not open`() = runBlocking {
        fails(Kind.SERVER) { google { asked = FakeGoogle.fields(it.substringAfter('?')); throw UnsupportedOperationException() }.connect(null) }
        assertReleased()
    }

    @Test fun `built without a client`() = runBlocking {
        val g = google(client = null)
        val e = fails(Kind.NOT_SET_UP) { g.connect(null) }
        assertEquals("Google sign-in is not set up for this version of Social Link yet. You can use the app on this computer meanwhile.", e.message)
        fails(Kind.NOT_SET_UP) { g.token("a@example.com") }
        assertNull(GoogleClient.parse("")); assertNull(GoogleClient.parse("\nsecret\n"))
        assertEquals("s", GoogleClient.parse("id\ns\n")!!.secret); assertNull(GoogleClient.parse("id\n\n")!!.secret)
    }

    @Test fun `sign out deletes the key and tells Google`() = runBlocking {
        val g = google(); g.connect(null); g.remember("a@example.com")
        g.signOut()
        assertEquals(listOf("lasting"), fake.revoked)
        assertNull(store.get("google"))
        fails(Kind.SIGN_IN) { g.token("a@example.com") }
        Unit
    }

    @Test fun `sign out works offline and can leave the phones connected`() = runBlocking {
        val g = google(); g.connect(null); g.remember("a@example.com"); g.signOut(revoke = false)
        assertTrue(fake.revoked.isEmpty()); assertNull(store.get("google"))
        g.connect(null); g.remember("a@example.com"); fake.close(); g.signOut()
        assertNull(store.get("google"))
    }

    @Test fun `a store that does not open`() = runBlocking {
        val broken = object : SecretStore {
            override fun get(key: String): String? = throw java.io.IOException("lasting")
            override fun set(key: String, value: String) = throw java.io.IOException(value)
            override fun remove(key: String) = Unit
        }
        val g = DesktopGoogle(broken, GoogleClient("id", "s&cret"), fake.addresses, browse = person { yes(it) })
        g.connect(null)
        assertFalse("lasting" in fails(Kind.SERVER) { g.remember("a@example.com") }.stackTraceToString())
        fails(Kind.SERVER) { g.token("a@example.com") }
        Unit
    }
}
