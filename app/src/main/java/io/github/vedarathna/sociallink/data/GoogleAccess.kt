package io.github.vedarathna.sociallink.data

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Something on the internet did not work. [message] is written for the person using the app. */
class NetError(val status: Int, message: String) : IOException(message) {
    /** It may work when tried again later. */
    val later get() = status == OFFLINE || status == 429 || status >= 500 && status != NOT_SET_UP
    companion object {
        const val OFFLINE = 0
        const val SIGN_IN = 401
        const val CANCELLED = 499
        const val NOT_SET_UP = 501
        fun offline() = NetError(OFFLINE, "There is no connection to Google.")
        fun signIn() = NetError(SIGN_IN, "Google asks you to sign in again.")
    }
}

/** Permission from Google to use Social Link's own hidden folder in the person's Drive. The app keeps no password and no lasting key. */
interface GoogleAccess {
    /** Either a token, or Google's own page that has to be shown first. */
    sealed interface Step {
        class Token(val token: String) : Step
        class Ask(val page: PendingIntent) : Step
    }

    /** Starts connecting. [email] = the account to use again, null = let the person pick one. */
    suspend fun begin(email: String?): Step
    /** Reads the answer of the page from [begin]. */
    fun finish(answer: Intent?): String
    /** A token for [email] without showing anything. Throws [NetError.SIGN_IN] when the person has to agree again. */
    suspend fun token(email: String): String
    /** Google refused [token], so the next one must be new. */
    suspend fun forget(token: String)
}

/** [GoogleAccess] through Google Play services. */
class PlayGoogleAccess(private val context: Context) : GoogleAccess {
    private val client by lazy { Identity.getAuthorizationClient(context) }

    private suspend fun authorize(email: String?): AuthorizationResult {
        val request = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE)))
        if (email != null) request.setAccount(Account(email, "com.google")) else request.setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT)
        return try { client.authorize(request.build()).await() } catch (e: ApiException) { throw explain(e.statusCode, e.message) }
    }

    override suspend fun begin(email: String?): GoogleAccess.Step {
        val r = authorize(email)
        val page = r.pendingIntent
        return if (r.hasResolution() && page != null) GoogleAccess.Step.Ask(page) else GoogleAccess.Step.Token(checked(r))
    }

    override fun finish(answer: Intent?): String = try { checked(client.getAuthorizationResultFromIntent(answer)) } catch (e: ApiException) { throw explain(e.statusCode, e.message) }

    override suspend fun token(email: String): String {
        val r = authorize(email)
        if (r.hasResolution()) throw NetError.signIn()
        return r.accessToken ?: throw NetError.signIn()
    }

    override suspend fun forget(token: String) { runCatching { client.clearToken(ClearTokenRequest.builder().setToken(token).build()).await() } }

    private fun checked(r: AuthorizationResult): String {
        // Google's page has a tick box for the folder. Without it nothing can be saved there.
        if (SCOPE !in r.grantedScopes) throw NetError(403, "Social Link was not allowed to use its folder in Google Drive. Try again and leave that box ticked.")
        return r.accessToken ?: throw NetError.signIn()
    }

    companion object {
        /** Only the app's own hidden folder, none of the person's files. */
        const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"

        /** The error numbers of Google Play services, in the person's words. */
        internal fun explain(code: Int, message: String?): NetError = when {
            code == CommonStatusCodes.NETWORK_ERROR || code == CommonStatusCodes.TIMEOUT -> NetError.offline()
            code == CommonStatusCodes.CANCELED || code == 12501 -> NetError(NetError.CANCELLED, "Google Drive was not connected.")
            // This package name and signing key are not registered in a Google Cloud project, see docs/GOOGLE_DRIVE.md.
            code == CommonStatusCodes.DEVELOPER_ERROR || message.orEmpty().contains("28444") -> NetError(NetError.NOT_SET_UP, "Google sign-in is not set up for this version of Social Link yet. You can use the app on this phone meanwhile.")
            code == CommonStatusCodes.SIGN_IN_REQUIRED || code == CommonStatusCodes.INVALID_ACCOUNT || code == CommonStatusCodes.RESOLUTION_REQUIRED -> NetError.signIn()
            code in 1..3 || code == 9 || code == CommonStatusCodes.API_NOT_CONNECTED -> NetError(NetError.NOT_SET_UP, "This needs Google Play services, which are missing or out of date on this phone.")
            else -> NetError(500, "Google did not answer as expected ($code). Please try again.")
        }
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
    addOnCompleteListener { t -> val e = t.exception; if (e != null) c.resumeWithException(e) else if (t.isCanceled) c.cancel() else c.resume(t.result) }
}
