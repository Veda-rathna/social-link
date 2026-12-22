package io.github.vedarathna.sociallink.ui.people

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.PhoneBook
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.LocalData
import io.github.vedarathna.sociallink.ui.nav.LocalNav
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Where the camera app puts a photo until it has been made small. */
private fun cameraFile(context: Context) = File(File(context.cacheDir, "cards").apply { mkdirs() }, "photo.jpg")

/**
 * Where a photo can come from: the camera, the gallery or, for a person, the phone's contacts.
 * [read] makes the picture small. [onPhoto] gets the finished photo, or "" to remove [old].
 */
@Composable
fun PhotoSheet(old: String, onClose: () -> Unit, fromContacts: Boolean, read: suspend (Context, Uri) -> String?, onPhoto: (String) -> Unit) {
    val context = LocalContext.current
    val nav = LocalNav.current
    val data = LocalData.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    fun say(text: Int) = nav.say(context.getString(text))

    fun use(uri: Uri) {
        busy = true
        scope.launch {
            val photo = try { read(context, uri) } finally { cameraFile(context).delete() }
            busy = false
            when {
                photo == null -> say(R.string.edit_photo_failed)
                !data.hasRoomFor(photo, old) -> say(R.string.photo_no_room)
                else -> onPhoto(photo)
            }
            onClose()
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken -> if (taken) use(Uri.fromFile(cameraFile(context))) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) use(uri) }
    val contact = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val uri = r.data?.data
        if (r.resultCode == Activity.RESULT_OK && uri != null) scope.launch {
            val photo = withContext(Dispatchers.IO) { photoAddress(context, uri) }
            if (photo == null) { say(R.string.photo_none_in_contact); onClose() } else use(photo)
        }
    }
    fun pickContact() = try { contact.launch(Intent(Intent.ACTION_PICK, ContactsContract.Contacts.CONTENT_URI)) } catch (e: ActivityNotFoundException) { say(R.string.no_app) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) pickContact() else { say(R.string.photo_contacts_denied); onClose() } }

    Sheet(onClose) {
        SheetTitle(stringResource(if (old.isEmpty()) R.string.edit_add_photo else R.string.edit_change_photo))
        if (busy) Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(28.dp)); Spacer(Modifier.width(16.dp)); Text(stringResource(R.string.photo_preparing), style = MaterialTheme.typography.titleMedium)
        } else Column {
            SheetRow(Icons.Rounded.PhotoLibrary, stringResource(R.string.photo_gallery)) { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            SheetRow(Icons.Rounded.PhotoCamera, stringResource(R.string.photo_camera)) {
                try { camera.launch(FileProvider.getUriForFile(context, context.packageName + ".files", cameraFile(context))) } catch (e: ActivityNotFoundException) { say(R.string.no_app) }
            }
            if (fromContacts) SheetRow(Icons.Rounded.Contacts, stringResource(R.string.photo_contacts)) { if (PhoneBook.allowed(context)) pickContact() else permission.launch(Manifest.permission.READ_CONTACTS) }
            if (old.isNotEmpty()) SheetRow(Icons.Rounded.Delete, stringResource(R.string.edit_remove_photo), danger = true) { onPhoto(""); onClose() }
        }
    }
}

/** The address of the photo of a contact or number that was picked, or null when it has none. */
internal fun photoAddress(context: Context, picked: Uri): Uri? = runCatching {
    context.contentResolver.query(picked, arrayOf(ContactsContract.Contacts.PHOTO_URI), null, null, null)?.use { if (it.moveToFirst()) it.getString(0)?.let(Uri::parse) else null }
}.getOrNull()
