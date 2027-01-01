package io.github.vedarathna.sociallink.desktop.google

import io.github.vedarathna.sociallink.data.GoogleAccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.future.await
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.util.Base64
import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Google sign-in did not work. [message] is written for the person using the app. */
class GoogleError(val kind: Kind, message: String) : IOException(message) {
    enum class Kind { OFFLINE, SIGN_IN, CANCELLED, NOT_SET_UP, SERVER }
    companion object {
        fun offline() = GoogleError(Kind.OFFLINE, "There is no connection to Google.")
        fun signIn() = GoogleError(Kind.SIGN_IN, "Google asks you to sign in again.")
        fun cancelled() = GoogleError(Kind.CANCELLED, "Google Drive was not connected.")
        fun notSetUp() = GoogleError(Kind.NOT_SET_UP, "Google sign-in is not set up for this version of Social Link yet. You can use the app on this computer meanwhile.")
        internal fun server(what: Any) = GoogleError(Kind.SERVER, "Google did not answer as expected ($what). Please try again.")
    }
}

/** How Google knows this program, see docs/GOOGLE_DRIVE.md. Google does not treat the [secret] of a desktop program as confidential. */
class GoogleClient(val id: String, val secret: String?) {
    companion object {
        /** What the build wrote into the program, or null when it was built without a client. */
        fun load(): GoogleClient? = parse(GoogleClient::class.java.getResource("client.txt")?.readText().orEmpty())
        internal fun parse(text: String): GoogleClient? {
            val lines = text.lines().map { it.trim() }
            return GoogleClient(lines[0].ifEmpty { return null }, lines.getOrNull(1)?.ifEmpty { null })
        }
    }
}

/** Google's addresses. Tests use their own. */
class GoogleAddresses(
    val ask: String = "https://accounts.google.com/o/oauth2/v2/auth",
    val token: String = "https://oauth2.googleapis.com/token",
    val revoke: String = "https://oauth2.googleapis.com/revoke",
)

/** One permission from Google. Each has a lasting key of its own, stored as [key]. [refused] is for a person who left its box empty. */
enum class GoogleKind(val scope: String, internal val key: String, internal val done: String, internal val refused: String) {
    /** Only the app's own hidden folder, none of the person's files. */
    COPY(GoogleAccess.SCOPE, "google", "Google Drive is connected.", "Social Link was not allowed to use its folder in Google Drive. Try again and leave that box ticked."),
    /** Files this app made, or that the person picked for it: what is shared with Lifora. */
    FILES(GoogleAccess.FILES, "files", "Social Link may use the folder it shares with Lifora.", "Social Link was not allowed to use the folder it shares with Lifora. Try again and leave that box ticked."),
}

/**
 * Permission from Google to use what [kind] says in the person's Drive, given in their own browser.
 * The lasting key (refresh token) is only in [store]. Tokens for an hour are only in memory. [browse] opens an address in the browser.
 */
class DesktopGoogle(
    private val store: SecretStore,
    private val client: GoogleClient? = GoogleClient.load(),
    private val at: GoogleAddresses = GoogleAddresses(),
    private val patience: kotlin.time.Duration = 5.minutes,
    private val now: () -> Long = System::currentTimeMillis,
    private val kind: GoogleKind = GoogleKind.COPY,
    private val browse: (String) -> Unit,
) {
    // Plain classes: a data class would print its tokens.
    private class Tokens(val access: String, val refresh: String?, val until: Long, val scopes: List<String>)
    private class Saved(val email: String, val refresh: String)
    private class Cached(val email: String, val access: String, val until: Long)

    private val http by lazy { HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build() }
    /** Held while the stored key is read, used or changed. */
    private val lock = Mutex()
    private val cache = AtomicReference<Cached?>()
    /** From [connect], until [remember] says whose it is. */
    private val fresh = AtomicReference<Tokens?>()

    /**
     * Opens Google's page in the browser and waits for the answer. [email] = the account to use again, null = let the person pick one.
     * Returns a token that works for an hour. Call [remember] once the account is known, or the next start has to ask again.
     */
    suspend fun connect(email: String?): String = ask(email, emptyList()).first

    /** Like [connect], and lets the person pick [files] on Google's page. Returns the token and the ids that were picked. */
    suspend fun pick(email: String?, files: List<String>): Pair<String, List<String>> = ask(email, files)

    private suspend fun ask(email: String?, files: List<String>): Pair<String, List<String>> {
        val c = client ?: throw GoogleError.notSetUp()
        val verifier = random()
        val state = random()
        return Loopback(state).use { page ->
            val url = at.ask + "?" + form(
                "client_id" to c.id, "redirect_uri" to page.address, "response_type" to "code", "scope" to kind.scope,
                "code_challenge" to challenge(verifier), "code_challenge_method" to "S256", "state" to state,
                "access_type" to "offline", "prompt" to if (files.isEmpty()) "select_account consent" else "consent", "login_hint" to email?.ifBlank { null },
                // Google's page for picking files. It allows no other permission in the same request.
                "trigger_onepick" to "true".takeIf { files.isNotEmpty() }, "allow_multiple" to "true".takeIf { files.isNotEmpty() }, "file_ids" to files.joinToString(",").ifEmpty { null },
            )
            try { runInterruptible(Dispatchers.IO) { browse(url) } } catch (e: CancellationException) { throw e } catch (_: Exception) {
                throw GoogleError(GoogleError.Kind.SERVER, "The browser could not be opened. Please try again.")
            }
            val answer = withTimeoutOrNull(patience) { page.answer.await() } ?: throw GoogleError.cancelled()
            // The page in the browser waits for this too, so that it never says "done" when it is not.
            val tokens = try { exchange(c, answer, verifier, page.address) } catch (e: GoogleError) {
                answer.reply("Not connected", e.message.orEmpty())
                throw e
            }
            fresh.set(tokens)
            answer.reply("Done", kind.done + " You can close this page and go back to Social Link.")
            tokens.access to answer.query["picked_file_ids"].orEmpty().split(',', ' ').filter { it.isNotEmpty() }
        }
    }

    private suspend fun exchange(c: GoogleClient, answer: Loopback.Answer, verifier: String, address: String): Tokens {
        when (val error = answer.query["error"]) { null -> {} "access_denied" -> throw GoogleError.cancelled() else -> throw GoogleError.server(error.take(60)) }
        val code = answer.query["code"]?.ifEmpty { null } ?: throw GoogleError.server("no code")
        val t = ask(c, "grant_type" to "authorization_code", "code" to code, "code_verifier" to verifier, "redirect_uri" to address)
        // Google's page has a tick box for the folder. Without it nothing can be saved there.
        if (kind.scope !in t.scopes) throw GoogleError(GoogleError.Kind.SERVER, kind.refused)
        if (t.refresh == null) throw GoogleError.server("no lasting key")
        return t
    }

    /** Keeps what [connect] got, for the account [email]. */
    suspend fun remember(email: String) = lock.withLock {
        val t = fresh.get()
        if (t == null) { if (saved()?.email.equals(email, ignoreCase = true)) return@withLock else throw GoogleError.signIn() }
        save(Saved(email, t.refresh!!))
        cache.set(Cached(email, t.access, t.until))
        fresh.compareAndSet(t, null)
        Unit
    }

    /** A token for [email] without showing anything. Throws [GoogleError.Kind.SIGN_IN] when the person has to agree again. */
    suspend fun token(email: String): String {
        val c = client ?: throw GoogleError.notSetUp()
        cached(email)?.let { return it }
        return lock.withLock {
            cached(email)?.let { return@withLock it }
            val key = saved()?.takeIf { it.email.equals(email, ignoreCase = true) } ?: throw GoogleError.signIn()
            val t = ask(c, "grant_type" to "refresh_token", "refresh_token" to key.refresh)
            if (t.refresh != null && t.refresh != key.refresh) save(Saved(key.email, t.refresh))
            cache.set(Cached(key.email, t.access, t.until))
            t.access
        }
    }

    private fun cached(email: String) = cache.get()?.takeIf { it.email.equals(email, ignoreCase = true) && now() < it.until }?.access

    /** Google refused [token], so the next one must be new. */
    suspend fun forget(token: String) { cache.get()?.let { if (it.access == token) cache.compareAndSet(it, null) } }

    /**
     * Deletes the key on this computer and tells Google that it is no longer used. Without a connection only the first happens.
     * Google takes the permission back for the whole project: the person's phones have to sign in again too. With [revoke] = false they stay connected.
     */
    suspend fun signOut(revoke: Boolean = true) = lock.withLock {
        val keys = listOfNotNull(runCatching { saved() }.getOrNull()?.refresh, fresh.getAndSet(null)?.refresh)
        cache.set(null)
        try { secret { store.remove(kind.key) } } finally {
            if (revoke) for (k in keys.distinct()) withTimeoutOrNull(10.seconds) { try { post(at.revoke, "token" to k) } catch (_: IOException) { } }
        }
    }

    // ---- The stored key ----

    private suspend fun saved(): Saved? {
        val o = secret { store.get(kind.key) }?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() } ?: return null
        return Saved(o.text("email") ?: return null, o.text("refresh") ?: return null)
    }

    private suspend fun save(s: Saved) = secret { store.set(kind.key, buildJsonObject { put("email", s.email); put("refresh", s.refresh) }.toString()) }

    /** Once begun it is finished, so that a closed window cannot lose the key. */
    private suspend fun <T> secret(work: () -> T): T = withContext(NonCancellable + Dispatchers.IO) {
        try { work() } catch (_: Exception) { throw GoogleError(GoogleError.Kind.SERVER, "The sign-in could not be read or saved on this computer. Unlock its password store and try again.") }
    }

    // ---- Google's answers ----

    private suspend fun ask(c: GoogleClient, vararg fields: Pair<String, String?>): Tokens {
        val (code, body) = post(at.token, "client_id" to c.id, "client_secret" to c.secret, *fields)
        val o = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()
        if (code != 200) throw explain(code, o?.text("error").orEmpty(), o?.text("error_description").orEmpty())
        // An answer that is not JSON does not come from Google, but from a Wi-Fi sign-in page or the like.
        if (o == null) throw GoogleError.offline()
        val seconds = (o["expires_in"] as? JsonPrimitive)?.longOrNull ?: 0
        // Two minutes less, so that a token does not end in the middle of a sync.
        return Tokens(o.text("access_token") ?: throw GoogleError.server("no token"), o.text("refresh_token"), now() + (seconds - 120) * 1000, o.text("scope").orEmpty().split(' '))
    }

    private suspend fun post(to: String, vararg fields: Pair<String, String?>): Pair<Int, String> {
        val r = HttpRequest.newBuilder(URI(to)).timeout(Duration.ofSeconds(30)).header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form(*fields))).build()
        val a = try { withTimeoutOrNull(60.seconds) { http.sendAsync(r, HttpResponse.BodyHandlers.ofString()).await() } } catch (_: IOException) { null }
        return a?.let { it.statusCode() to it.body() } ?: throw GoogleError.offline()
    }

    private fun JsonObject.text(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull?.ifEmpty { null }

    companion object {
        /** Google's error answers in the person's words. */
        internal fun explain(code: Int, error: String, about: String): GoogleError = when {
            error == "invalid_grant" -> GoogleError.signIn()
            // The client was deleted, mistyped, is not of the type "Desktop app", or was built in without its secret.
            error == "invalid_client" || error == "deleted_client" || error == "unauthorized_client" || "client_secret" in about -> GoogleError.notSetUp()
            else -> GoogleError.server(code)
        }

        private fun base64(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
        private fun random() = base64(ByteArray(32).also { SecureRandom().nextBytes(it) })
        internal fun challenge(verifier: String) = base64(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
        /** The fields as in an address. Those without a value are left out. */
        private fun form(vararg fields: Pair<String, String?>) =
            fields.filter { it.second != null }.joinToString("&") { (k, v) -> k + "=" + URLEncoder.encode(v!!, Charsets.UTF_8).replace("+", "%20") }
    }
}
