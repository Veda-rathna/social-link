package io.github.vedarathna.sociallink.device

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import io.github.vedarathna.sociallink.data.GoogleAccess
import io.github.vedarathna.sociallink.data.NetError
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Shows Google's own page from the open activity and waits for the answer. The page may outlive the activity that opened it,
 * for example when the phone is turned, so the waiting happens here.
 */
object GooglePage {
    private var opener: ActivityResultLauncher<IntentSenderRequest>? = null
    private var waiting: CompletableDeferred<Intent?>? = null

    /** The activity can show the page from now on. [launcher] gives its answer to [answered]. */
    fun ready(launcher: ActivityResultLauncher<IntentSenderRequest>) { opener = launcher }
    fun gone(launcher: ActivityResultLauncher<IntentSenderRequest>) { if (opener === launcher) opener = null }
    fun answered(r: ActivityResult) { waiting?.complete(r.data); waiting = null }

    /** Google's answer, or null when the person closed the page. */
    internal suspend fun show(page: PendingIntent): Intent? = withContext(Dispatchers.Main) {
        waiting?.complete(null)
        val answer = CompletableDeferred<Intent?>()
        val launcher = opener ?: return@withContext null
        waiting = answer
        launcher.launch(IntentSenderRequest.Builder(page.intentSender).build())
        answer.await()
    }
}

/** [GoogleAccess] through Google Play services. The app keeps no password and no lasting key. */
class PlayGoogleAccess(private val context: Context) : GoogleAccess {
    private val client by lazy { Identity.getAuthorizationClient(context) }

    private suspend fun authorize(email: String?): AuthorizationResult {
        val request = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(GoogleAccess.SCOPE)))
        if (email != null) request.setAccount(Account(email, "com.google")) else request.setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT)
        return try { client.authorize(request.build()).await() } catch (e: ApiException) { throw explain(e.statusCode, e.message) }
    }

    override suspend fun connect(email: String?): String {
        val r = authorize(email)
        val page = r.pendingIntent
        if (!r.hasResolution() || page == null) return checked(r)
        val answer = GooglePage.show(page) ?: throw NetError(NetError.CANCELLED, "Google Drive was not connected.")
        return try { checked(client.getAuthorizationResultFromIntent(answer)) } catch (e: ApiException) { throw explain(e.statusCode, e.message) }
    }

    override suspend fun token(email: String): String {
        val r = authorize(email)
        if (r.hasResolution()) throw NetError.signIn()
        return r.accessToken ?: throw NetError.signIn()
    }

    override suspend fun forget(token: String) { runCatching { client.clearToken(ClearTokenRequest.builder().setToken(token).build()).await() } }

    override suspend fun fileToken(email: String): String {
        val r = asked(files(email).build())
        if (r.hasResolution()) throw NetError.signIn()
        return r.accessToken ?: throw NetError.signIn()
    }

    override suspend fun allowFiles(email: String, files: List<String>): List<String> {
        val request = files(email)
        // Google's page for picking files. It allows no other permission in the same request.
        if (files.isNotEmpty()) request.addResourceParameter(AuthorizationRequest.ResourceParameter.PICKER_OAUTH_TRIGGER, "true")
            .addResourceParameter(AuthorizationRequest.ResourceParameter.PICKER_ALLOW_MULTIPLE, "true")
            .addResourceParameter(AuthorizationRequest.ResourceParameter.PICKER_FILE_IDS, files.joinToString(","))
            .setOptOutIncludingGrantedScopes(true).setPrompt(AuthorizationRequest.Prompt.CONSENT)
        var r = asked(request.build())
        if (r.hasResolution()) {
            val answer = r.pendingIntent?.let { GooglePage.show(it) } ?: throw NetError(NetError.CANCELLED, "Lifora was not connected.")
            r = try { client.getAuthorizationResultFromIntent(answer) } catch (e: ApiException) { throw explain(e.statusCode, e.message) }
        }
        if (GoogleAccess.FILES !in r.grantedScopes) throw NetError(403, "Social Link was not allowed to use the folder it shares with Lifora. Try again and leave that box ticked.")
        return r.tokenResponseParams?.getString("picked_file_ids").orEmpty().split(',', ' ').filter { it.isNotEmpty() }
    }
    private fun files(email: String) = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(GoogleAccess.FILES))).setAccount(Account(email, "com.google"))
    private suspend fun asked(r: AuthorizationRequest): AuthorizationResult = try { client.authorize(r).await() } catch (e: ApiException) { throw explain(e.statusCode, e.message) }

    private fun checked(r: AuthorizationResult): String {
        // Google's page has a tick box for the folder. Without it nothing can be saved there.
        if (GoogleAccess.SCOPE !in r.grantedScopes) throw NetError(403, "Social Link was not allowed to use its folder in Google Drive. Try again and leave that box ticked.")
        return r.accessToken ?: throw NetError.signIn()
    }

    companion object {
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
