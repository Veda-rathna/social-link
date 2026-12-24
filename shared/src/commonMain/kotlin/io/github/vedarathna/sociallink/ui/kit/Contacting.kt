package io.github.vedarathna.sociallink.ui.kit

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.runtime.Composable
import io.github.vedarathna.sociallink.AppContainer
import io.github.vedarathna.sociallink.data.Contact
import io.github.vedarathna.sociallink.data.urlPart
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.rules.whatsAppNumber
import io.github.vedarathna.sociallink.time.*
import io.github.vedarathna.sociallink.ui.nav.LocalApp
import io.github.vedarathna.sociallink.ui.nav.Nav
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class ContactResult { OPENED, NO_APP, UNCLEAR_NUMBER }

/** The picture for calling, or for copying the number where that is what happens. */
val callIcon @Composable get() = if (LocalApp.current.platform.features.call) Icons.Rounded.Call else Icons.Rounded.ContentCopy

/** Calls [c], or copies the number on a device that cannot call. */
fun Nav.call(app: AppContainer, c: Contact) {
    if (app.platform.features.call) report(callPerson(app, c)) else { copy(c.phone); ask(app, c, "call"); say(text(Res.string.number_copied, c.phone)) }
}

/** Opens the phone dialler with the number filled in. The user presses call. Afterwards the app asks "Did you talk?". */
fun callPerson(app: AppContainer, c: Contact): ContactResult = open(app, "tel:" + urlPart(c.phone)).also { if (it == ContactResult.OPENED) ask(app, c, "call") }

/** Opens a WhatsApp chat, with [text] ready to edit. UNCLEAR_NUMBER = ask the user to check the number and country code. */
suspend fun whatsApp(app: AppContainer, c: Contact, text: String = ""): ContactResult {
    val n = whatsAppNumber(c.phone, app.repo.phone.first().countryCode) ?: return ContactResult.UNCLEAR_NUMBER
    return open(app, "https://wa.me/$n" + if (text.isEmpty()) "" else "?text=" + urlPart(text)).also { if (it == ContactResult.OPENED) ask(app, c, "message") }
}

fun emailPerson(app: AppContainer, c: Contact): ContactResult = open(app, "mailto:" + urlPart(c.email).replace("%40", "@"))

private fun open(app: AppContainer, address: String): ContactResult = if (app.platform.open(address)) ContactResult.OPENED else ContactResult.NO_APP
private fun ask(app: AppContainer, c: Contact, type: String) { app.scope.launch { app.repo.prefs.update { it.copy(askAbout = c.id, askType = type, askAt = nowMillis()) } } }
