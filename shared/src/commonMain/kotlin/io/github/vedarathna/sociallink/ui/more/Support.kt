package io.github.vedarathna.sociallink.ui.more

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.data.urlPart
import io.github.vedarathna.sociallink.platform.Platform
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Where people can write to. While it is empty, the app opens the public list of issues instead. */
internal const val SUPPORT_EMAIL = ""
private const val ISSUES = "https://github.com/Veda-rathna/social-link/issues"

/** Where a message with [subject] and [body] goes. */
internal fun supportAddress(subject: String, body: String, email: String = SUPPORT_EMAIL) =
    if (email.isEmpty()) "$ISSUES/new?title=${urlPart(subject)}&body=${urlPart(body)}" else "mailto:$email?subject=${urlPart(subject)}&body=${urlPart(body)}"

internal fun contactSupport(platform: Platform) = platform.open(supportAddress("Social Link ${platform.version}", ""))

/** After the app closed by itself: shows what would be sent, and sends nothing by itself. */
@Composable
fun CrashNotice() {
    val platform = LocalApp.current.platform
    val nav = LocalNav.current
    var report by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { report = withContext(Dispatchers.Default) { platform.crashes?.read() } }
    val r = report ?: return
    fun close() { report = null; platform.crashes?.clear() }
    AlertDialog(
        onDismissRequest = { close() },
        title = { Text(stringResource(Res.string.crash_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(if (SUPPORT_EMAIL.isEmpty()) Res.string.crash_text_public else Res.string.crash_text))
                Text(r, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        // A very long address is not opened by every browser.
        confirmButton = { TextButton({ val ok = platform.open(supportAddress("Social Link closed by itself", r.take(3000))); close(); if (!ok) nav.say(text(Res.string.no_app)) }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(Res.string.crash_send)) } },
        dismissButton = { TextButton({ close() }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(Res.string.crash_no)) } },
    )
}
