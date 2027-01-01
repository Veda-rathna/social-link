package io.github.vedarathna.sociallink.ui.people

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.data.PhoneContact
import io.github.vedarathna.sociallink.platform.*
import io.github.vedarathna.sociallink.ui.nav.LocalApp
import androidx.compose.runtime.saveable.rememberSaveable
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.LocalData
import io.github.vedarathna.sociallink.ui.nav.LocalNav
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Reads the photo of a contact that was picked. Some systems want the person's permission for that, which is then asked for.
 * Where contacts are picked without permission, it is not asked for just for a photo.
 * [onPhoto] gets the picture file, or null when there is none. [onDenied] is called when the person refused.
 */
@Composable
internal fun rememberContactPhoto(onDenied: () -> Unit = {}, onPhoto: (ByteArray?) -> Unit): (PhoneContact) -> Unit {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val device = LocalApp.current.platform
    var waiting by rememberSaveable { mutableStateOf<String?>(null) }
    suspend fun photo(address: String) = withContext(Dispatchers.Default) { runCatching { device.contacts.photo(address) }.getOrNull() }
    val ask = device.pickers.permission(Permission.CONTACTS) { answer ->
        val address = waiting; waiting = null
        if (address != null) { if (answer == Answer.YES) scope.launch { onPhoto(photo(address)) } else { nav.say(text(Res.string.photo_contacts_denied)); onDenied() } }
    }
    return { contact ->
        val address = contact.photo
        scope.launch {
            val found = address?.let { photo(it) }
            if (found == null && address != null && !device.features.contactsPicker && !device.allowed(Permission.CONTACTS)) { waiting = address; if (!ask()) onPhoto(null) } else onPhoto(found)
        }
    }
}

/**
 * Where a photo can come from: the camera, the gallery or, for a person, the phone's contacts.
 * [read] makes the picture small. [onPhoto] gets the finished photo, or "" to remove [old].
 */
@Composable
fun PhotoSheet(old: String, onClose: () -> Unit, fromContacts: Boolean, read: suspend (PickedFile) -> String?, onPhoto: (String) -> Unit) {
    val nav = LocalNav.current
    val data = LocalData.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val device = LocalApp.current.platform

    fun use(file: PickedFile) {
        busy = true
        scope.launch {
            val photo = read(file)
            busy = false
            when {
                photo == null -> nav.say(text(Res.string.edit_photo_failed))
                !data.hasRoomFor(photo, old) -> nav.say(text(Res.string.photo_no_room))
                else -> onPhoto(photo)
            }
            onClose()
        }
    }
    val camera = if (device.features.camera) device.pickers.camera { if (it != null) use(it) } else null
    val gallery = device.pickers.photo { if (it != null) use(it) }
    val readContact = rememberContactPhoto(onClose) { if (it == null) { nav.say(text(Res.string.photo_none_in_contact)); onClose() } else use(PickedFile("contact", it)) }
    val photosInContacts = !device.features.contactsPicker || device.allowed(Permission.CONTACTS)
    val contact = if (fromContacts && device.features.contactPicker && photosInContacts) device.pickers.contact { if (it != null) readContact(it) } else null
    fun open(start: Start) { if (!start()) nav.say(text(Res.string.no_app)) }

    Sheet(onClose, width = 400.dp) {
        SheetTitle(stringResource(if (old.isEmpty()) Res.string.edit_add_photo else Res.string.edit_change_photo))
        if (busy) Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(28.dp)); Spacer(Modifier.width(16.dp)); Text(stringResource(Res.string.photo_preparing), style = MaterialTheme.typography.titleMedium)
        } else Column {
            SheetRow(Icons.Rounded.PhotoLibrary, stringResource(Res.string.photo_gallery)) { open(gallery) }
            if (camera != null) SheetRow(Icons.Rounded.PhotoCamera, stringResource(Res.string.photo_camera)) { open(camera) }
            if (contact != null) SheetRow(Icons.Rounded.Contacts, stringResource(Res.string.photo_contacts)) { open(contact) }
            if (old.isNotEmpty()) SheetRow(Icons.Rounded.Delete, stringResource(Res.string.edit_remove_photo), danger = true) { onPhoto(""); onClose() }
        }
    }
}
