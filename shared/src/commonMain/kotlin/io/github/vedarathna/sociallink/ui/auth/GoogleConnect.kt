package io.github.vedarathna.sociallink.ui.auth

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import io.github.vedarathna.sociallink.ui.nav.LocalApp

/** Connecting Google Drive: [start] it, [busy] from the tap until it worked or not, and [error] says why it did not. */
class GoogleConnect internal constructor(val busy: Boolean, val error: String?, val start: () -> Unit)

/**
 * Google's own page asks for the account and the permission. [email] = the account to use again, null = the person picks one.
 * [onDone] is called when Drive is connected and the data is in step.
 */
@Composable
fun rememberGoogleConnect(email: String? = null, onDone: () -> Unit = {}): GoogleConnect {
    val app = LocalApp.current
    val state by app.connecting.collectAsState()
    val done by rememberUpdatedState(onDone)
    // Only what happens after this screen opened belongs to it.
    val before = rememberSaveable { state.tries }
    var told by rememberSaveable { mutableIntStateOf(state.done) }
    LaunchedEffect(state.done) { if (state.done > told) { told = state.done; done() } }
    return GoogleConnect(state.busy, state.error.takeIf { state.tries > before }) { app.connect(email) }
}
