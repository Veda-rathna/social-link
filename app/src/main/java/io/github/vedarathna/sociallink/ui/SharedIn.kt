package io.github.vedarathna.sociallink.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.IntentCompat
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.rules.readContactCards
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import io.github.vedarathna.sociallink.ui.people.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Something another app sent with its Share button. One of the three is set. */
class Shared(val text: String = "", val picture: Uri? = null, val card: Uri? = null) {
    companion object {
        /** Null when [intent] is not a share, or holds nothing this app can use. */
        fun from(context: Context, intent: Intent): Shared? {
            if (intent.action != Intent.ACTION_SEND) return null
            val type = intent.type.orEmpty().lowercase()
            // Only files that the other app offers itself. A path, or this app's own file, is never opened for it.
            val file = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.takeIf { it.scheme == "content" && it.authority?.startsWith(context.packageName) == false }
            val text = listOf(Intent.EXTRA_SUBJECT, Intent.EXTRA_TEXT).mapNotNull { intent.getCharSequenceExtra(it)?.toString()?.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n")
            return when {
                file != null && type.startsWith("image/") -> Shared(picture = file)
                file != null && "vcard" in type -> Shared(card = file)
                text.isNotEmpty() -> Shared(text = text.take(2000))
                else -> null
            }
        }
    }
}

/** Takes what was shared to the right place: text to a note, a contact to a new person, and a picture to a choice. */
@Composable
internal fun OpenShared(shared: Shared, onDone: () -> Unit) {
    val nav = LocalNav.current
    val context = LocalContext.current
    if (shared.picture != null) { SharedPicture(shared.picture, onDone); return }
    LaunchedEffect(shared) {
        if (shared.card == null) nav.note("", shared.text)
        else {
            val people = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openInputStream(shared.card)!!.use { input -> readContactCards(input.readAtMost(2_000_000).decodeToString()) } }.getOrDefault(emptyList()) }
            if (people.isEmpty()) nav.say(context.getString(R.string.share_unreadable))
            else { nav.open(Route.EditPerson(card = people[0])); if (people.size > 1) nav.say(context.getString(R.string.share_first, people.size)) }
        }
        onDone()
    }
}

private fun java.io.InputStream.readAtMost(max: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream(); val buffer = ByteArray(16_384)
    while (out.size() < max) { val n = read(buffer); if (n < 0) break; out.write(buffer, 0, n) }
    return out.toByteArray()
}

@Composable
private fun SharedPicture(uri: Uri, onDone: () -> Unit) {
    val nav = LocalNav.current
    val app = LocalApp.current
    val data = LocalData.current
    val context = LocalContext.current
    var memory by rememberSaveable { mutableStateOf<Boolean?>(null) }
    fun use(id: String) {
        val asMemory = memory == true
        app.scope.launch {
            val photo = if (asMemory) memoryPhoto(context, uri) else personPhoto(context, uri)
            val c = data.contact(id)
            when {
                photo == null || c == null -> nav.say(context.getString(R.string.share_unreadable))
                !data.hasRoomFor(photo, if (asMemory) "" else c.photo) -> nav.say(context.getString(R.string.photo_no_room))
                asMemory -> nav.open(Route.EditMemory(id, photoKey = holdPhoto(photo)))
                else -> { nav.open(Route.Person(id)); app.run({ nav.say(it) }) { setPhoto(c, photo) } }
            }
            onDone()
        }
    }
    if (memory == null) Sheet(onDone) {
        SheetTitle(stringResource(R.string.share_picture))
        Column {
            SheetRow(Icons.Rounded.PhotoLibrary, stringResource(R.string.share_memory)) { memory = true }
            SheetRow(Icons.Rounded.AccountCircle, stringResource(R.string.share_photo)) { memory = false }
        }
    } else PeoplePicker(emptyList(), single = true, onDismiss = onDone) { it.firstOrNull()?.let(::use) ?: onDone() }
}
