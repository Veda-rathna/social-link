package io.github.vedarathna.sociallink.ui.kit

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import io.github.vedarathna.sociallink.AppContainer
import io.github.vedarathna.sociallink.data.Contact
import io.github.vedarathna.sociallink.rules.whatsAppNumber

enum class ContactResult { OPENED, NO_APP, UNCLEAR_NUMBER }

/** Opens the phone dialler with the number filled in. The user presses call. Afterwards the app asks "Did you talk?". */
fun callPerson(context: Context, app: AppContainer, c: Contact): ContactResult = open(context, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", c.phone, null))).also { if (it == ContactResult.OPENED) ask(app, c, "call") }

/** Opens a WhatsApp chat, with [text] ready to edit. UNCLEAR_NUMBER = ask the user to check the number and country code. */
suspend fun whatsApp(context: Context, app: AppContainer, c: Contact, text: String = ""): ContactResult {
    val n = whatsAppNumber(c.phone, app.repo.phone.first().countryCode) ?: return ContactResult.UNCLEAR_NUMBER
    val uri = Uri.parse("https://wa.me/$n").buildUpon().apply { if (text.isNotEmpty()) appendQueryParameter("text", text) }.build()
    return open(context, Intent(Intent.ACTION_VIEW, uri)).also { if (it == ContactResult.OPENED) ask(app, c, "message") }
}

fun emailPerson(context: Context, c: Contact): ContactResult = open(context, Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", c.email, null)))

private fun open(context: Context, i: Intent): ContactResult = try { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); ContactResult.OPENED } catch (e: ActivityNotFoundException) { ContactResult.NO_APP }
private fun ask(app: AppContainer, c: Contact, type: String) { app.scope.launch { app.repo.prefs.update { it.copy(askAbout = c.id, askType = type, askAt = System.currentTimeMillis()) } } }
