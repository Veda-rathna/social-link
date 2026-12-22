package io.github.vedarathna.sociallink.ui.people

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.rules.ContactCard
import io.github.vedarathna.sociallink.rules.samePhone
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.io.Serializable
import java.time.LocalDate

/** What is typed in the person form. Serializable so it survives rotation. */
private data class PersonForm(
    val photo: String, val name: String, val phone: String, val cats: ArrayList<String>,
    val birthday: LocalDate?, val nick: String, val email: String, val anniv: LocalDate?,
    val otherLabel: String, val otherDate: LocalDate?, val keep: String, val customKeep: Boolean,
    val city: String, val home: String, val work: String, val edu: String, val met: LocalDate?, val metWhere: String, val metHow: String,
    val likes: String, val dislikes: String, val tags: String, val notes: String,
) : Serializable

private val KeepPresets = listOf("", "7", "14", "30", "0")

private fun formOf(c: Contact?): PersonForm {
    val other = ((c?.json?.get("dates") as? JsonArray)?.firstOrNull() as? JsonObject)
    return PersonForm(
        photo = c?.photo ?: "", name = c?.name ?: "", phone = c?.phone ?: "",
        cats = ArrayList(c?.cats?.map { it.key }?.ifEmpty { null } ?: listOf(Cat.FRIEND.key)),
        birthday = c?.birthday, nick = c?.nick ?: "", email = c?.email ?: "", anniv = c?.anniv,
        otherLabel = other?.str("label") ?: "", otherDate = parseDate(other?.str("date")), keep = c?.keep ?: "", customKeep = (c?.keep ?: "") !in KeepPresets,
        city = c?.city ?: "", home = c?.home ?: "", work = c?.work ?: "", edu = c?.edu ?: "", met = c?.met, metWhere = c?.metWhere ?: "", metHow = c?.metHow ?: "",
        likes = c?.likes ?: "", dislikes = c?.dislikes ?: "", tags = c?.tags ?: "", notes = c?.notes ?: "",
    )
}

/** Keeps the saved text when the date was not changed. */
private fun dateText(old: String, date: LocalDate?): String = if (date == parseDate(old)) old else date?.toString() ?: ""

private fun PersonForm.toRecord(c: Contact?): JsonObject {
    val oldCats = c?.cats?.map { it.key }.orEmpty()
    val ordered = oldCats.filter { it in cats } + cats.filter { it !in oldCats }
    val oldBirthday = c?.json?.str("birthday") ?: ""
    val bday = dateText(oldBirthday, birthday)

    val oldDates = (c?.json?.get("dates") as? JsonArray).orEmpty()
    val first = oldDates.firstOrNull() as? JsonObject
    val changedFirst = otherDate?.let { (first ?: JsonObject(emptyMap())).edit("label" to otherLabel.trim().ifEmpty { "Special day" }, "date" to it) }
    val otherChanged = otherDate != parseDate(first?.str("date")) || otherLabel != (first?.str("label") ?: "")

    val fields = mutableListOf<Pair<String, Any?>>(
        "name" to name.trim(), "phone" to phone.trim(), "cats" to ordered, "birthday" to bday, "photo" to photo, "nick" to nick.trim(), "email" to email.trim(),
        "anniv" to dateText(c?.json?.str("anniv") ?: "", anniv), "keep" to keep.trim(), "city" to city.trim(), "home" to home.trim(), "work" to work.trim(), "edu" to edu.trim(),
        "met" to dateText(c?.json?.str("met") ?: "", met), "metWhere" to metWhere.trim(), "metHow" to metHow.trim(), "likes" to likes.trim(), "dislikes" to dislikes.trim(),
        "tags" to tags.trim(), "notes" to notes.trim(),
    )
    if (otherChanged) fields += "dates" to (listOfNotNull(changedFirst) + oldDates.drop(1))
    return if (c != null) c.with(*fields.toTypedArray()) else newItem("contact", "c", *fields.toTypedArray(), "added" to System.currentTimeMillis())
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditPersonScreen(id: String?, scan: Boolean = false, card: ContactCard? = null) {
    val data = LocalData.current
    val rules = LocalRules.current
    val nav = LocalNav.current
    val app = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val existing = id?.let { data.contact(it) }
    if (id != null && existing == null) return Gone(Route.EditPerson(id)) { it.contact(id) != null }

    val start = rememberSaveable { formOf(existing) }
    var f by rememberSaveable { mutableStateOf(if (card == null) start else start.copy(name = card.name, phone = card.phone, email = card.email, work = card.work, birthday = parseDate(card.birthday))) }
    var more by rememberSaveable { mutableStateOf(id != null || card?.run { email + work }.orEmpty().isNotEmpty()) }
    var tried by rememberSaveable { mutableStateOf(false) }
    var discard by rememberSaveable { mutableStateOf(false) }
    var duplicate by rememberSaveable { mutableStateOf<String?>(null) }
    var scanning by rememberSaveable { mutableStateOf(scan) }
    var addingPhoto by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val dirty = f != start

    fun close() { if (dirty) discard = true else nav.back() }
    BackHandler(dirty) { discard = true }

    fun write() {
        if (saving) return
        saving = true
        var record = f.toRecord(existing)
        val top = rules.topCat(Contact(record))
        record = record.edit("cat" to top.key)
        app.run({ done ->
            nav.say(done)
            if (id == null) nav.replace(Route.Person(record.str("id"))) else nav.back()
        }) { save(record, name = f.name.trim()) }
    }
    fun save() {
        tried = true
        if (f.name.isBlank()) return nav.say(context.getString(R.string.field_name_error))
        val same = if (id == null) data.contacts.firstOrNull { samePhone(it.phone, f.phone) } else null
        if (same != null) duplicate = same.id else write()
    }

    // The photo of a contact can only be read when the app may see contacts, so that is asked for when there is one.
    var contactPhoto by rememberSaveable { mutableStateOf<String?>(null) }
    fun useContactPhoto(uri: Uri) { scope.launch { personPhoto(context, uri)?.let { if (data.hasRoomFor(it, existing?.photo ?: "")) f = f.copy(photo = it) else nav.say(context.getString(R.string.photo_no_room)) } } }
    val contactsAllowed = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val uri = contactPhoto; contactPhoto = null
        if (uri != null) if (ok) useContactPhoto(Uri.parse(uri)) else nav.say(context.getString(R.string.photo_contacts_denied))
    }
    val contactPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) scope.launch {
            readPicked(context, uri)?.let { (name, number) -> f = f.copy(name = name.ifBlank { f.name }, phone = number.ifBlank { f.phone }) }
            withContext(Dispatchers.IO) { photoAddress(context, uri) }?.let { if (PhoneBook.allowed(context)) useContactPhoto(it) else { contactPhoto = it.toString(); contactsAllowed.launch(Manifest.permission.READ_CONTACTS) } }
        }
    }

    FormScreen(stringResource(if (id == null) R.string.edit_new_title else R.string.edit_title), ::close, ::save) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            val label = stringResource(if (f.photo.isEmpty()) R.string.edit_add_photo else R.string.edit_change_photo)
            val photo = rememberPhoto(f.photo)
            val taps = remember { MutableInteractionSource() }
            Box(Modifier.pressed(taps).size(96.dp).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerLow).clickable(taps, ripple(), role = Role.Button, onClickLabel = label) { addingPhoto = true }, contentAlignment = Alignment.Center) {
                Crossfade(photo, label = "photo") { p ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (p != null) Image(p, label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else Icon(Icons.Rounded.AddAPhoto, label, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        if (id == null) FlowRow(Modifier.align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(stringResource(R.string.edit_from_contacts), {
                try { contactPicker.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)) }
                catch (e: ActivityNotFoundException) { nav.say(context.getString(R.string.no_app)) }
            }, icon = Icons.Rounded.Contacts)
            SoftButton(stringResource(R.string.scan_button), { scanning = true }, icon = Icons.Rounded.DocumentScanner)
        }

        TextBox(f.name, { f = f.copy(name = it) }, stringResource(R.string.field_name), error = if (tried && f.name.isBlank()) stringResource(R.string.field_name_error) else null, capitalize = KeyboardCapitalization.Words)
        TextBox(f.phone, { f = f.copy(phone = it) }, stringResource(R.string.field_phone), keyboard = KeyboardType.Phone, maxLength = 40)

        Column {
            Text(stringResource(R.string.field_categories), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rules.settings.catOrder.forEach { cat ->
                    val on = cat.key in f.cats
                    PickChip(on, cat.label) {
                        if (!on) f = f.copy(cats = ArrayList(f.cats + cat.key)) else if (f.cats.size > 1) f = f.copy(cats = ArrayList(f.cats - cat.key)) else nav.say(context.getString(R.string.edit_one_category))
                    }
                }
            }
        }

        YearlyDateBox(f.birthday, { f = f.copy(birthday = it) }, stringResource(R.string.field_birthday))

        MoreDetails(more, { more = true }) {
            TextBox(f.nick, { f = f.copy(nick = it) }, stringResource(R.string.field_nick), capitalize = KeyboardCapitalization.Words)
            TextBox(f.email, { f = f.copy(email = it) }, stringResource(R.string.field_email), keyboard = KeyboardType.Email)
            YearlyDateBox(f.anniv, { f = f.copy(anniv = it) }, stringResource(R.string.field_anniv), icon = Icons.Rounded.Favorite)
            TextBox(f.otherLabel, { f = f.copy(otherLabel = it) }, stringResource(R.string.field_other_label))
            YearlyDateBox(f.otherDate, { f = f.copy(otherDate = it) }, stringResource(R.string.field_other_date), icon = Icons.Rounded.CalendarMonth)

            Column {
                Text(stringResource(R.string.field_keep), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
                val days = rules.settings.keepDays(rules.ranked(Contact(JsonObject(emptyMap()).edit("cats" to f.cats))).first())
                val fallback = if (days > 0) pluralStringResource(R.plurals.keep_days, days, days) else stringResource(R.string.keep_off_word)
                Choices(KeepPresets + "custom", if (f.customKeep) "custom" else f.keep, { o ->
                    when (o) {
                        "" -> stringResource(R.string.keep_default, fallback); "7" -> stringResource(R.string.keep_weekly); "14" -> stringResource(R.string.keep_two_weeks)
                        "30" -> stringResource(R.string.keep_monthly); "0" -> stringResource(R.string.keep_off); else -> stringResource(R.string.keep_custom)
                    }
                }, { o -> f = if (o == "custom") f.copy(customKeep = true) else f.copy(customKeep = false, keep = o) })
                Reveal(f.customKeep) { TextBox(f.keep, { v -> f = f.copy(keep = v.filter { it.isDigit() }) }, stringResource(R.string.keep_custom_days), keyboard = KeyboardType.Number, maxLength = 4) }
            }

            TextBox(f.city, { f = f.copy(city = it) }, stringResource(R.string.field_city), capitalize = KeyboardCapitalization.Words)
            TextBox(f.home, { f = f.copy(home = it) }, stringResource(R.string.field_home), capitalize = KeyboardCapitalization.Words)
            TextBox(f.work, { f = f.copy(work = it) }, stringResource(R.string.field_work))
            TextBox(f.edu, { f = f.copy(edu = it) }, stringResource(R.string.field_edu))
            DateBox(f.met, { f = f.copy(met = it) }, stringResource(R.string.field_met))
            TextBox(f.metWhere, { f = f.copy(metWhere = it) }, stringResource(R.string.field_met_where))
            TextBox(f.metHow, { f = f.copy(metHow = it) }, stringResource(R.string.field_met_how))
            TextBox(f.likes, { f = f.copy(likes = it) }, stringResource(R.string.field_likes), lines = 2, maxLength = 1000)
            TextBox(f.dislikes, { f = f.copy(dislikes = it) }, stringResource(R.string.field_dislikes), lines = 2, maxLength = 1000)
            TextBox(f.tags, { f = f.copy(tags = it) }, stringResource(R.string.field_tags), helper = stringResource(R.string.field_tags_help), capitalize = KeyboardCapitalization.None)
            TextBox(f.notes, { f = f.copy(notes = it) }, stringResource(R.string.field_notes), lines = 3, maxLength = 20_000)
        }
    }

    if (scanning) ScanSheet({ scanning = false }) { card ->
        scanning = false; more = true
        f = f.copy(
            name = card.name.ifEmpty { f.name }, phone = card.phone.ifEmpty { f.phone }, email = card.email.ifEmpty { f.email }, work = card.work.ifEmpty { f.work },
            notes = (listOf(f.notes) + if (card.rest.isEmpty()) emptyList() else listOf(context.getString(R.string.scan_from_card, card.rest.joinToString(", ")))).filter { it.isNotBlank() }.joinToString("\n"),
        )
        nav.say(context.getString(R.string.scan_done))
    }
    if (addingPhoto) PhotoSheet(f.photo, { addingPhoto = false }, true, { c, uri -> personPhoto(c, uri) }) { f = f.copy(photo = it) }
    if (discard) DiscardDialog({ discard = false; nav.back() }) { discard = false }
    duplicate?.let { data.contact(it) }?.let { other ->
        AlertDialog(
            onDismissRequest = { duplicate = null },
            title = { Text(stringResource(R.string.edit_dup_title)) },
            text = { Text(stringResource(R.string.edit_dup_text, other.name)) },
            confirmButton = { MainButton(stringResource(R.string.edit_dup_open, other.first), { duplicate = null; nav.replace(Route.Person(other.id)) }) },
            dismissButton = { TextButton({ duplicate = null; write() }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.edit_dup_save)) } },
        )
    }
}

@Composable
internal fun DiscardDialog(onDiscard: () -> Unit, onDismiss: () -> Unit) =
    ConfirmDialog(stringResource(R.string.discard_title), stringResource(R.string.discard_text), stringResource(R.string.discard_confirm), onDiscard, onDismiss)

/** Name and number of the row picked in the phone's contacts. The picker grants access to that row only. */
private suspend fun readPicked(context: Context, uri: Uri): Pair<String, String>? = withContext(Dispatchers.IO) {
    runCatching {
        val columns = arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER)
        context.contentResolver.query(uri, columns, null, null, null)?.use { if (it.moveToFirst()) (it.getString(0) ?: "") to (it.getString(1) ?: "") else null }
    }.getOrNull()
}
