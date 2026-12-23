package io.github.vedarathna.sociallink.ui.auth

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import io.github.vedarathna.sociallink.data.GoogleAccess
import io.github.vedarathna.sociallink.data.NetError
import io.github.vedarathna.sociallink.ui.nav.LocalApp
import kotlinx.coroutines.launch

/** Connecting Google Drive: [start] it, [busy] from the tap until it worked or not, and [error] says why it did not. */
class GoogleConnect internal constructor(val busy: Boolean, val error: String?, val start: () -> Unit)

/**
 * Google's own page asks for the account and the permission. [email] = the account to use again, null = the person picks one.
 * [onDone] is called when Drive is connected and the data is in step.
 */
@Composable
fun rememberGoogleConnect(email: String? = null, onDone: () -> Unit = {}): GoogleConnect {
    val app = LocalApp.current
    val google = app.repo.cloud.google
    val done by rememberUpdatedState(onDone)
    var busy by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    // In the app's own scope: the first sync has to finish even if the screen changes.
    fun run(step: suspend () -> Boolean) {
        busy = true; error = null
        app.scope.launch {
            val waiting = try { step() } catch (e: NetError) { error = if (e.status == NetError.CANCELLED) null else e.message; false }
            if (!waiting) busy = false
        }
    }
    suspend fun finish(token: String): Boolean { app.repo.connect(token); done(); return false }

    val page = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        if (r.resultCode != Activity.RESULT_OK && r.data == null) busy = false
        else run { finish(google.finish(r.data)) }
    }
    return GoogleConnect(busy, error) {
        if (!busy) run {
            when (val s = google.begin(email)) {
                is GoogleAccess.Step.Token -> finish(s.token)
                is GoogleAccess.Step.Ask -> { page.launch(IntentSenderRequest.Builder(s.page.intentSender).build()); true }
            }
        }
    }
}
