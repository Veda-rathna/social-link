package io.github.vedarathna.sociallink.ui.people

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.data.dated
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.rules.Tone
import io.github.vedarathna.sociallink.rules.TONGUES
import io.github.vedarathna.sociallink.rules.Tongue
import io.github.vedarathna.sociallink.rules.draftMessage
import io.github.vedarathna.sociallink.rules.toneOf
import io.github.vedarathna.sociallink.rules.tongueOf
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.launch

/**
 * A message to [id] that is ready to send and easy to change: how it sounds, its language, and things from the notes to put in.
 * [dateKey] is the date it is for, or empty to say hello. Nothing is sent by the app: WhatsApp opens with the text in it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WishSheet(id: String, dateKey: String, onClose: () -> Unit) {
    val data = LocalData.current
    val app = LocalApp.current
    val nav = LocalNav.current
    val phone = LocalPhone.current
    val c = data.contact(id)
    if (c == null) { LaunchedEffect(Unit) { onClose() }; return }
    var tone by rememberSaveable { mutableStateOf(toneOf(phone.tone)) }
    var tongue by rememberSaveable { mutableStateOf(tongueOf(phone.tongue)) }
    var message by rememberSaveable { mutableStateOf(draftMessage(dateKey, c.first, tone, tongue)) }
    fun change(t: Tone, l: Tongue) {
        // What was added below the ready-written text is kept.
        val old = draftMessage(dateKey, c.first, tone, tongue)
        val next = draftMessage(dateKey, c.first, t, l)
        message = if (message.startsWith(old)) next + message.removePrefix(old) else next
        tone = t; tongue = l
        app.scope.launch { app.repo.prefs.update { it.copy(tone = t.key, tongue = l.key) } }
    }
    val notes = remember(c, data) { (listOfNotNull(data.lastTalk(id)?.note) + c.notes.lines().reversed().map { dated(it) }).map { it.trim() }.filter { it.isNotEmpty() && it.length <= 120 }.distinct().take(4) }

    Sheet(onClose) {
        SheetTitle(stringResource(Res.string.wish_title, c.first))
        Choices(Tone.entries, tone, { stringResource(when (it) { Tone.WARM -> Res.string.wish_warm; Tone.PLAYFUL -> Res.string.wish_playful; Tone.FORMAL -> Res.string.wish_formal }) }, { change(it, tongue) })
        if (TONGUES.size > 1) Choices(TONGUES, tongue, { it.label }, { change(tone, it) })
        TextBox(message, { message = it }, stringResource(Res.string.wish_text), lines = 4, maxLength = 1000)
        if (notes.isNotEmpty()) Column {
            Text(stringResource(Res.string.wish_notes), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                notes.forEach { n -> PickChip(n in message, n) { message = if (n in message) message.replace("\n$n", "") else message.trimEnd() + "\n" + n } }
            }
        }
        if (c.phone.isNotBlank()) MainButton(stringResource(Res.string.whatsapp), { val m = message.trim(); onClose(); app.scope.launch { nav.report(whatsApp(app, c, m)) } }, Modifier.fillMaxWidth(), enabled = message.isNotBlank())
        SoftButton(stringResource(Res.string.wish_copy), { nav.copy(message.trim()); onClose(); nav.say(text(Res.string.wish_copied)) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.ContentCopy, enabled = message.isNotBlank())
    }
}
