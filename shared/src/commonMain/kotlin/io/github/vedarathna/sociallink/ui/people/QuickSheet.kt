package io.github.vedarathna.sociallink.ui.people

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.launch

/** What holding a person opens: the things done most, without opening their page. */
@Composable
fun QuickSheet(id: String, onClose: () -> Unit) {
    val nav = LocalNav.current
    val app = LocalApp.current
    val c = LocalData.current.contact(id)
    if (c == null) { LaunchedEffect(Unit) { onClose() }; return }
    Sheet(onClose, width = 400.dp) {
        SheetTitle(c.name)
        Column {
            if (c.phone.isNotBlank()) {
                SheetRow(callIcon, stringResource(Res.string.call)) { onClose(); nav.call(app, c) }
                SheetRow(Icons.AutoMirrored.Rounded.Chat, stringResource(Res.string.whatsapp)) { onClose(); app.scope.launch { nav.report(whatsApp(app, c)) } }
            }
            SheetRow(Icons.Rounded.Lightbulb, stringResource(Res.string.brief_title)) { onClose(); nav.brief = listOf(id) }
            SheetRow(Icons.Rounded.Edit, stringResource(Res.string.wish_write)) { onClose(); nav.wish = id to "" }
            SheetRow(Icons.Rounded.Check, stringResource(Res.string.log_a_talk)) { onClose(); nav.log(LogRequest(listOf(id))) }
            SheetRow(Icons.Rounded.EditNote, stringResource(Res.string.add_note)) { onClose(); nav.note(id) }
            SheetRow(Icons.Rounded.Alarm, stringResource(Res.string.add_reminder)) { onClose(); nav.open(Route.EditReminder(listOf(id))) }
            SheetRow(if (c.star) Icons.Rounded.StarBorder else Icons.Rounded.Star, stringResource(if (c.star) Res.string.star_remove else Res.string.star_add)) { onClose(); app.run({ nav.say(it) }) { star(c) } }
        }
    }
}
