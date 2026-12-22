package io.github.vedarathna.sociallink.ui.people

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.Relation
import io.github.vedarathna.sociallink.data.newItem
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Picked memory photos wait here until saved. They are too big for the saved instance state,
 * which only keeps the key, so the photo survives rotation.
 */
private val pickedPhotos = HashMap<String, String>()

@Composable
fun EditMemoryScreen(personId: String, id: String?) {
    val data = LocalData.current
    val nav = LocalNav.current
    val app = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = LocalRules.current.today
    val route = Route.EditMemory(personId, id)
    val old = id?.let { data.memory(it) }
    if (data.contact(personId) == null || (id != null && old == null)) return Gone(route) { it.contact(personId) != null && (id == null || it.memory(id) != null) }

    val start = rememberSaveable { (old?.date ?: today) to (old?.text ?: "") }
    var date by rememberSaveable { mutableStateOf<LocalDate>(start.first) }
    var text by rememberSaveable { mutableStateOf(start.second) }
    // Null = the saved photo is unchanged.
    var photoKey by rememberSaveable { mutableStateOf<String?>(null) }
    val photo = photoKey?.let { pickedPhotos[it] } ?: old?.photo ?: ""
    var tried by rememberSaveable { mutableStateOf(false) }
    var discard by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val dirty = date != start.first || text != start.second || photoKey != null
    fun setPhoto(p: String) { val k = System.nanoTime().toString(); pickedPhotos.clear(); pickedPhotos[k] = p; photoKey = k }

    BackHandler(dirty) { discard = true }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val p = memoryPhoto(context, uri)
            if (p == null) nav.say(context.getString(R.string.edit_photo_failed)) else setPhoto(p)
        }
    }
    val empty = text.isBlank() && photo.isEmpty()

    FormScreen(stringResource(if (id == null) R.string.memory_new_title else R.string.memory_edit_title), { if (dirty) discard = true else nav.back() }, {
        tried = true
        if (!empty && !saving) {
            saving = true
            val fields = arrayOf("contact" to personId, "date" to date, "text" to text.trim(), "photo" to photo)
            val record = old?.with(*fields) ?: newItem("memory", "m", *fields)
            app.run({ nav.say(it); nav.back() }) { save(record) }
        }
    }) {
        DateBox(date, { if (it != null) date = it }, stringResource(R.string.memory_date), canClear = false)
        TextBox(text, { text = it }, stringResource(R.string.memory_text), lines = 3, maxLength = 2000, error = if (tried && empty) stringResource(R.string.memory_needs) else null)
        val image = rememberPhoto(photo)
        if (image != null) Image(image, stringResource(R.string.memory_photo), Modifier.fillMaxWidth().heightIn(max = 320.dp).clip(MaterialTheme.shapes.medium), contentScale = ContentScale.Fit)
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(stringResource(if (photo.isEmpty()) R.string.edit_add_photo else R.string.edit_change_photo),
                { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, icon = Icons.Rounded.AddAPhoto)
            if (photo.isNotEmpty()) TextButton({ setPhoto("") }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.edit_remove_photo)) }
        }
        if (old != null) SoftButton(stringResource(R.string.memory_delete), {
            app.run({ nav.say(it) }) { delete(old) }
            nav.back()
        }, icon = Icons.Rounded.Delete, danger = true)
    }
    if (discard) DiscardDialog({ discard = false; nav.back() }) { discard = false }
}

@Composable
fun LinkPeopleScreen(personId: String) {
    val data = LocalData.current
    val nav = LocalNav.current
    val app = LocalApp.current
    val person = data.contact(personId) ?: return Gone(Route.LinkPeople(personId)) { it.contact(personId) != null }
    var other by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf("friend") }
    var tried by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    FormScreen(stringResource(R.string.link_title), { nav.back() }, {
        tried = true
        if (data.contact(other) != null && !saving) {
            saving = true
            val record = newItem("rel", "r", "a" to personId, "b" to other, "type" to type, "since" to "", "note" to "")
            app.run({ nav.say(it); nav.back() }) { save(record) }
        }
    }) {
        Text(stringResource(R.string.link_with, person.name), style = MaterialTheme.typography.titleMedium)
        PeopleBox(listOfNotNull(other.ifEmpty { null }), { other = it.firstOrNull() ?: "" }, stringResource(R.string.link_person), single = true,
            exclude = setOf(personId), error = if (tried && other.isEmpty()) stringResource(R.string.link_person_error) else null)
        Column {
            Text(stringResource(R.string.link_type), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
            Choices(Relation.TYPES, type, { relationName(it) }, { type = it })
        }
    }
}
