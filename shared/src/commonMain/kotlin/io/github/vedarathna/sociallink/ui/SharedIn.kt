package io.github.vedarathna.sociallink.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import io.github.vedarathna.sociallink.platform.PickedFile
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.rules.readContactCards
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import io.github.vedarathna.sociallink.ui.people.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Something another app sent with its Share button. One of the three is set. */
class Shared(val text: String = "", val picture: PickedFile? = null, /** A contact, as a vCard. */ val card: PickedFile? = null)

/** Takes what was shared to the right place: text to a note, a contact to a new person, and a picture to a choice. */
@Composable
internal fun OpenShared(shared: Shared, onDone: () -> Unit) {
    val nav = LocalNav.current
    if (shared.picture != null) { SharedPicture(shared.picture, onDone); return }
    LaunchedEffect(shared) {
        if (shared.card == null) nav.note("", shared.text)
        else {
            val people = withContext(Dispatchers.Default) { contentOf(shared.card)?.takeIf { it.size <= MAX_CARDS }?.let { file -> runCatching { readContactCards(file.decodeToString()) }.getOrNull() }.orEmpty() }
            if (people.isEmpty()) nav.say(text(Res.string.share_unreadable))
            else { nav.open(Route.EditPerson(card = people[0])); if (people.size > 1) nav.say(text(Res.string.share_first, people.size)) }
        }
        onDone()
    }
}

private const val MAX_CARDS = 2_000_000

@Composable
private fun SharedPicture(file: PickedFile, onDone: () -> Unit) {
    val nav = LocalNav.current
    val app = LocalApp.current
    val data = LocalData.current
    var memory by rememberSaveable { mutableStateOf<Boolean?>(null) }
    fun use(id: String) {
        val asMemory = memory == true
        app.scope.launch {
            val photo = if (asMemory) memoryPhoto(file) else personPhoto(file)
            val c = data.contact(id)
            when {
                photo == null || c == null -> nav.say(text(Res.string.share_unreadable))
                !data.hasRoomFor(photo, if (asMemory) "" else c.photo) -> nav.say(text(Res.string.photo_no_room))
                asMemory -> nav.open(Route.EditMemory(id, photoKey = holdPhoto(photo)))
                else -> { nav.open(Route.Person(id)); app.run({ nav.say(it) }) { setPhoto(c, photo) } }
            }
            onDone()
        }
    }
    if (memory == null) Sheet(onDone) {
        SheetTitle(stringResource(Res.string.share_picture))
        Column {
            SheetRow(Icons.Rounded.PhotoLibrary, stringResource(Res.string.share_memory)) { memory = true }
            SheetRow(Icons.Rounded.AccountCircle, stringResource(Res.string.share_photo)) { memory = false }
        }
    } else PeoplePicker(emptyList(), single = true, onDismiss = onDone) { it.firstOrNull()?.let(::use) ?: onDone() }
}
