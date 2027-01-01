@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.vedarathna.sociallink.ios

import io.github.vedarathna.sociallink.data.GoogleAccess
import io.github.vedarathna.sociallink.data.urlPart
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import platform.AuthenticationServices.ASPresentationAnchor
import platform.AuthenticationServices.ASWebAuthenticationPresentationContextProvidingProtocol
import platform.AuthenticationServices.ASWebAuthenticationSession
import platform.AuthenticationServices.ASWebAuthenticationSessionErrorCodeCanceledLogin
import platform.Foundation.NSBundle
import platform.Foundation.NSDate
import platform.Foundation.NSURL
import platform.Foundation.NSURLComponents
import platform.Foundation.NSURLQueryItem
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIApplication
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Why Google could not be used. [message] is written for the person; [status] is the Android app's NetError number. */
class GoogleError(val kind: Kind, message: String) : Exception(message) {
    enum class Kind(val status: Int) { OFFLINE(0), SIGN_IN(401), NOT_ALLOWED(403), BUSY(429), FAILED(500), CANCELLED(499), NOT_SET_UP(501) }
    val status get() = kind.status
}

/**
 * One permission from Google for the person's Drive (OAuth for installed apps, with PKCE). [refused] is for a person who left its box empty.
 * The lasting key is kept in the Keychain, under a name that begins with [name]. Every function throws only [GoogleError].
 */
class GoogleSignIn private constructor(private val scope: String, private val name: String, private val refused: String) {
    companion object {
        /** Only the app's own hidden folder, none of the person's files. */
        val Copy = GoogleSignIn(GoogleAccess.SCOPE, "google", "Social Link was not allowed to use its folder in Google Drive. Try again and leave that box ticked.")
        /** Files this app made, or that the person picked for it: what is shared with Lifora. */
        val Files = GoogleSignIn(GoogleAccess.FILES, "google-files", "Social Link was not allowed to use the folder it shares with Lifora. Try again and leave that box ticked.")
        private const val AUTHORIZE = "https://accounts.google.com/o/oauth2/v2/auth"
        private const val TOKEN = "https://oauth2.googleapis.com/token"
        private const val SUFFIX = ".apps.googleusercontent.com"
    }

    private class Access(val token: String, val until: Double)
    private class Grant(val access: Access, val refresh: String)

    private val lock = Mutex()
    private val cache = HashMap<String, Access>()
    /** From [begin] until [keep] says whose it is. */
    private var fresh: Grant? = null
    /** The ids of the files the person picked at the last [begin]. */
    var picked: List<String> = emptyList()
        private set

    /**
     * Shows Google's page and returns an access token. [email] = the account to use again, null = the person picks one.
     * Ask Drive whose token it is, then call [keep]. With [files] the person picks these on Google's page, see [picked].
     */
    suspend fun begin(email: String?, files: List<String> = emptyList()): String {
        val id = clientId()
        val back = "com.googleusercontent.apps." + id.removeSuffix(SUFFIX)
        val redirect = "$back:/oauth2redirect"
        val verifier = base64Url(randomBytes(32))
        val state = base64Url(randomBytes(16))
        val url = NSURLComponents(string = AUTHORIZE)
        // Encoded by hand: NSURLComponents would leave a "+" in an address, which Google reads as a space.
        url.percentEncodedQuery = query(listOfNotNull(
            "client_id" to id, "redirect_uri" to redirect, "response_type" to "code", "scope" to scope,
            "code_challenge" to base64Url(sha256(verifier.encodeToByteArray())), "code_challenge_method" to "S256", "state" to state,
            email?.let { "login_hint" to it },
            // "consent" makes sure a new lasting key comes back.
            "prompt" to if (email == null) "select_account consent" else "consent",
            // Google's page for picking files. It allows no other permission in the same request.
            "trigger_onepick".takeIf { files.isNotEmpty() }?.let { it to "true" }, "allow_multiple".takeIf { files.isNotEmpty() }?.let { it to "true" },
            "file_ids".takeIf { files.isNotEmpty() }?.let { it to files.joinToString(",") },
        ).toMap())

        val answer = page(url.URL!!, back)
        val parts = NSURLComponents(uRL = answer, resolvingAgainstBaseURL = false).queryItems.orEmpty()
            .filterIsInstance<NSURLQueryItem>().associate { it.name to it.value.orEmpty() }
        if (parts["state"] != state) throw GoogleError(GoogleError.Kind.FAILED, "Google's answer did not match. Please try again.")
        parts["error"]?.let { throw if (it == "access_denied") cancelled() else GoogleError(GoogleError.Kind.FAILED, "Google did not answer as expected ($it). Please try again.") }
        val code = parts["code"] ?: throw unexpected(200)

        val o = post(mapOf("client_id" to id, "code" to code, "code_verifier" to verifier, "grant_type" to "authorization_code", "redirect_uri" to redirect), retry = false)
        // Google's page has a tick box for the folder. Without it nothing can be saved there.
        if (!allowed(o)) throw GoogleError(GoogleError.Kind.NOT_ALLOWED, refused)
        picked = parts["picked_file_ids"].orEmpty().split(',', ' ').filter { it.isNotEmpty() }
        val grant = Grant(access(o), o.text("refresh_token") ?: throw unexpected(200))
        lock.withLock { fresh = grant }
        return grant.access.token
    }

    /** Stores the lasting key from [begin] under [email]. [token] is what [begin] returned. */
    suspend fun keep(email: String, token: String) = lock.withLock {
        val grant = fresh?.takeIf { it.access.token == token } ?: throw signIn()
        keychain { Keychain.set(key(email), grant.refresh) }
        cache[key(email)] = grant.access
        fresh = null
    }

    /** A token for [email] without showing anything. Throws [GoogleError.Kind.SIGN_IN] when the person has to agree again. */
    suspend fun token(email: String): String = lock.withLock {
        val own = key(email)
        cache[own]?.takeIf { now() < it.until }?.let { return@withLock it.token }
        val refresh = keychain { Keychain.get(own) } ?: throw signIn()
        val o = try {
            post(mapOf("client_id" to clientId(), "refresh_token" to refresh, "grant_type" to "refresh_token"), retry = true)
        } catch (e: GoogleError) {
            if (e.kind == GoogleError.Kind.SIGN_IN) { cache.remove(own); keychain { Keychain.delete(own) } }
            throw e
        }
        o.text("refresh_token")?.let { keychain { Keychain.set(own, it) } }
        if (o.text("scope") != null && !allowed(o)) throw signIn()
        access(o).also { cache[own] = it }.token
    }

    /** Google refused [token], so the next one must be new. */
    suspend fun forget(token: String) = lock.withLock {
        cache.entries.filter { it.value.token == token }.map { it.key }.forEach { cache.remove(it) }
    }

    /**
     * Removes the lasting keys from this phone. Google is not asked to withdraw the permission, because that counts for the
     * whole project and would disconnect the person's other phones too.
     */
    suspend fun signOut() = lock.withLock {
        cache.clear()
        fresh = null
        keychain { Keychain.clear() }
    }

    private fun key(email: String) = "$name:${email.lowercase()}"
    private fun now() = NSDate().timeIntervalSince1970

    private suspend fun <T> keychain(block: () -> T): T = withContext(Dispatchers.IO) {
        try { block() } catch (e: KeychainError) { throw GoogleError(GoogleError.Kind.FAILED, e.message!!) }
    }

    private fun clientId(): String {
        val id = (NSBundle.mainBundle.objectForInfoDictionaryKey("GIDClientID") as? String)?.trim().orEmpty()
        if (!id.endsWith(SUFFIX) || id.length == SUFFIX.length) throw notSetUp()
        return id
    }

    private fun notSetUp() = GoogleError(GoogleError.Kind.NOT_SET_UP, "Google sign-in is not set up for this version of Social Link yet. You can use the app on this phone meanwhile.")
    private fun signIn() = GoogleError(GoogleError.Kind.SIGN_IN, "Google asks you to sign in again.")
    private fun offline() = GoogleError(GoogleError.Kind.OFFLINE, "There is no connection to Google.")
    private fun cancelled() = GoogleError(GoogleError.Kind.CANCELLED, "Google Drive was not connected.")
    private fun unexpected(code: Int) = GoogleError(GoogleError.Kind.FAILED, "Google did not answer as expected ($code). Please try again.")

    private fun JsonObject.text(name: String) = (get(name) as? JsonPrimitive)?.contentOrNull?.ifEmpty { null }
    private fun allowed(o: JsonObject) = scope in o.text("scope").orEmpty().split(' ')

    /** Counted as old a minute early, so it does not run out on the way. */
    private fun access(o: JsonObject) = Access(o.text("access_token") ?: throw unexpected(200), now() + (o.text("expires_in")?.toDoubleOrNull() ?: 0.0) - 60)

    private val FORM = mapOf("Content-Type" to "application/x-www-form-urlencoded")

    private fun query(fields: Map<String, String>) = fields.entries.joinToString("&") { "${urlPart(it.key)}=${urlPart(it.value)}" }
    private fun form(fields: Map<String, String>) = query(fields).encodeToByteArray()

    private suspend fun post(fields: Map<String, String>, retry: Boolean): JsonObject {
        val r = try { UrlSession.request("POST", TOKEN, FORM, form(fields), retry) } catch (_: NoConnection) { throw offline() }
        // An answer that is not JSON comes from a Wi-Fi sign-in page or the like, unless Google itself is in trouble.
        val o = runCatching { Json.parseToJsonElement(r.body.decodeToString()).jsonObject }.getOrNull()
        if (r.code == 200) return o ?: throw offline()
        val error = o?.text("error")
        throw when {
            error == "invalid_grant" || error == "admin_policy_enforced" -> signIn()
            error == "invalid_client" || error == "unauthorized_client" || error == "deleted_client" -> notSetUp()
            r.code == 429 -> GoogleError(GoogleError.Kind.BUSY, "Google is busy. It will be tried again.")
            r.code >= 500 -> unexpected(500)
            o == null -> offline()
            else -> unexpected(r.code)
        }
    }

    /** The system's sign-in sheet. Returns the address Google sent the person back to. */
    private suspend fun page(url: NSURL, scheme: String): NSURL = withContext(Dispatchers.Main) {
        val anchor = Anchor(window() ?: throw GoogleError(GoogleError.Kind.FAILED, "Google's page could not be shown. Please try again."))
        // Held here until the answer: the session keeps only a weak link to its anchor provider.
        var session: ASWebAuthenticationSession? = null
        try {
            suspendCancellableCoroutine { c ->
                val s = ASWebAuthenticationSession(uRL = url, callbackURLScheme = scheme) { back, error ->
                    dispatch_async(dispatch_get_main_queue()) {
                        // A failed start() has already answered.
                        if (!c.isActive) return@dispatch_async
                        when {
                            back != null -> c.resume(back)
                            error?.code == ASWebAuthenticationSessionErrorCodeCanceledLogin -> c.resumeWithException(cancelled())
                            else -> c.resumeWithException(GoogleError(GoogleError.Kind.FAILED, "Google's page could not be shown. Please try again."))
                        }
                    }
                }
                session = s
                s.presentationContextProvider = anchor
                c.invokeOnCancellation { dispatch_async(dispatch_get_main_queue()) { s.cancel() } }
                if (!s.start()) c.resumeWithException(GoogleError(GoogleError.Kind.FAILED, "Google's page could not be shown. Please try again."))
            }
        } finally {
            session?.presentationContextProvider = null
        }
    }

    private fun window(): UIWindow? {
        val windows = UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>()
            .flatMap { it.windows.filterIsInstance<UIWindow>() }
        return windows.firstOrNull { it.isKeyWindow() } ?: windows.firstOrNull()
    }

    private class Anchor(private val window: UIWindow) : NSObject(), ASWebAuthenticationPresentationContextProvidingProtocol {
        override fun presentationAnchorForWebAuthenticationSession(session: ASWebAuthenticationSession): ASPresentationAnchor = window
    }
}
