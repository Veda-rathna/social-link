package io.github.vedarathna.sociallink.ui.auth

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
    val done by rememberUpdatedState(onDone)
    var busy by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    return GoogleConnect(busy, error) {
        if (!busy) {
            busy = true; error = null
            // In the app's own scope: the first sync has to finish even if the screen changes.
            app.scope.launch {
                try { app.repo.connect(app.repo.cloud.google.connect(email)); done() }
                catch (e: NetError) { error = if (e.status == NetError.CANCELLED) null else e.message }
                finally { busy = false }
            }
        }
    }
}
