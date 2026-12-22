package io.github.vedarathna.sociallink.ui.people

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.launch

/** What holding a person opens: the things done most, without opening their page. */
@Composable
fun QuickSheet(id: String, onClose: () -> Unit) {
    val nav = LocalNav.current
    val app = LocalApp.current
    val context = LocalContext.current
    val c = LocalData.current.contact(id)
    if (c == null) { LaunchedEffect(Unit) { onClose() }; return }
    Sheet(onClose) {
        SheetTitle(c.name)
        Column {
            if (c.phone.isNotBlank()) {
                SheetRow(Icons.Rounded.Call, stringResource(R.string.call)) { onClose(); nav.report(callPerson(context, app, c), context) }
                SheetRow(Icons.AutoMirrored.Rounded.Chat, stringResource(R.string.whatsapp)) { onClose(); app.scope.launch { nav.report(whatsApp(context, app, c), context) } }
            }
            SheetRow(Icons.Rounded.Check, stringResource(R.string.log_a_talk)) { onClose(); nav.log(LogRequest(listOf(id))) }
            SheetRow(Icons.Rounded.EditNote, stringResource(R.string.add_note)) { onClose(); nav.note(id) }
            SheetRow(Icons.Rounded.Alarm, stringResource(R.string.add_reminder)) { onClose(); nav.open(Route.EditReminder(listOf(id))) }
            SheetRow(if (c.star) Icons.Rounded.StarBorder else Icons.Rounded.Star, stringResource(if (c.star) R.string.star_remove else R.string.star_add)) { onClose(); app.run({ nav.say(it) }) { star(c) } }
        }
    }
}
