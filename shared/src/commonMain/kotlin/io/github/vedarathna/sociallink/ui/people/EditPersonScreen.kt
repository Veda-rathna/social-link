package io.github.vedarathna.sociallink.ui.people

import io.github.vedarathna.sociallink.time.*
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.res.*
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
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/** What is typed in the person form. Kept as text so it survives rotation. */
@Serializable
private data class PersonForm(
    val photo: String, val name: String, val phone: String, val cats: List<String>,
    val birthday: LocalDate?, val nick: String, val email: String, val anniv: LocalDate?,
    val otherLabel: String, val otherDate: LocalDate?, val keep: String, val customKeep: Boolean,
    val city: String, val home: String, val work: String, val edu: String, val met: LocalDate?, val metWhere: String, val metHow: String,
    val likes: String, val dislikes: String, val tags: String, val notes: String,
    val phones: List<Labelled>, val emails: List<Labelled>, val company: String, val job: String, val links: List<Labelled>, val custom: List<Labelled>,
)
private val keepForm = formSaver(PersonForm.serializer())

private val KeepPresets = listOf("", "7", "14", "30", "0")

private fun formOf(c: Contact?): PersonForm {
    val other = ((c?.json?.get("dates") as? JsonArray)?.firstOrNull() as? JsonObject)
    return PersonForm(
        photo = c?.photo ?: "", name = c?.name ?: "", phone = c?.phone ?: "",
        cats = c?.cats?.map { it.key }?.ifEmpty { null } ?: listOf(Cat.FRIEND.key),
        birthday = c?.birthday, nick = c?.nick ?: "", email = c?.email ?: "", anniv = c?.anniv,
        otherLabel = other?.str("label") ?: "", otherDate = parseDate(other?.str("date")), keep = c?.keep ?: "", customKeep = (c?.keep ?: "") !in KeepPresets,
        city = c?.city ?: "", home = c?.home ?: "", work = c?.work ?: "", edu = c?.edu ?: "", met = c?.met, metWhere = c?.metWhere ?: "", metHow = c?.metHow ?: "",
        likes = c?.likes ?: "", dislikes = c?.dislikes ?: "", tags = c?.tags ?: "", notes = c?.notes ?: "",
        phones = c?.morePhones.orEmpty(), emails = c?.moreEmails.orEmpty(), company = c?.company ?: "", job = c?.job ?: "", links = c?.links.orEmpty(), custom = c?.custom.orEmpty(),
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
    // Only what is there, so that other people keep short records.
    fun more(key: String, now: List<Labelled>, old: List<Labelled>?) { if (now != old.orEmpty()) fields += key to labelledJson(now).ifEmpty { null } }
    more("phones", phones, c?.morePhones); more("emails", emails, c?.moreEmails); more("links", links, c?.links); more("custom", custom, c?.custom)
    if (company.trim() != (c?.company ?: "")) fields += "company" to company.trim()
    if (job.trim() != (c?.job ?: "")) fields += "job" to job.trim()
    if (otherChanged) fields += "dates" to (listOfNotNull(changedFirst) + oldDates.drop(1))
    return if (c != null) c.with(*fields.toTypedArray()) else newItem("contact", "c", *fields.toTypedArray(), "added" to nowMillis())
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditPersonScreen(id: String?, scan: Boolean = false, card: ContactCard? = null) {
    val data = LocalData.current
    val rules = LocalRules.current
    val nav = LocalNav.current
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val existing = id?.let { data.contact(it) }
    if (id != null && existing == null) return Gone(Route.EditPerson(id)) { it.contact(id) != null }

    val start = rememberSaveable(saver = keepForm) { formOf(existing) }
    var f by rememberSaveable(stateSaver = keepForm) { mutableStateOf(if (card == null) start else start.copy(name = card.name, phone = card.phone, email = card.email, work = card.work, birthday = parseDate(card.birthday))) }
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
        val top = rules.topCat(Contact(record, rules.settings::cat))
        record = record.edit("cat" to top.key)
        app.run({ done ->
            nav.say(done)
            if (id == null) nav.replace(Route.Person(record.str("id"))) else nav.back()
        }) { save(record, name = f.name.trim()) }
    }
    fun save() {
        tried = true
        if (f.name.isBlank()) return nav.say(text(Res.string.field_name_error))
        val same = if (id == null) data.contacts.firstOrNull { c -> c.phones.any { samePhone(it, f.phone) } } else null
        if (same != null) duplicate = same.id else write()
    }

    val device = app.platform
    val contactPhoto = rememberContactPhoto { file ->
        if (file != null) scope.launch { personPhoto(file)?.let { if (data.hasRoomFor(it, existing?.photo ?: "")) f = f.copy(photo = it) else nav.say(text(Res.string.photo_no_room)) } }
    }
    val contactPicker = if (id == null && device.features.contactPicker) device.pickers.contact { p ->
        if (p != null) { f = f.copy(name = p.name.ifBlank { f.name }, phone = p.phones.firstOrNull().orEmpty().ifBlank { f.phone }); contactPhoto(p) }
    } else null

    FormScreen(stringResource(if (id == null) Res.string.edit_new_title else Res.string.edit_title), ::close, ::save) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            val label = stringResource(if (f.photo.isEmpty()) Res.string.edit_add_photo else Res.string.edit_change_photo)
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
            if (contactPicker != null) SoftButton(stringResource(Res.string.edit_from_contacts), { if (!contactPicker()) nav.say(text(Res.string.no_app)) }, icon = Icons.Rounded.Contacts)
            if (device.features.cardScan) SoftButton(stringResource(Res.string.scan_button), { scanning = true }, icon = Icons.Rounded.DocumentScanner)
        }

        TextBox(f.name, { f = f.copy(name = it) }, stringResource(Res.string.field_name), error = if (tried && f.name.isBlank()) stringResource(Res.string.field_name_error) else null, capitalize = KeyboardCapitalization.Words)
        TextBox(f.phone, { f = f.copy(phone = it) }, stringResource(Res.string.field_phone), keyboard = KeyboardType.Phone, maxLength = 40)

        Column {
            Text(stringResource(Res.string.field_categories), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rules.settings.catOrder.forEach { cat ->
                    val on = cat.key in f.cats
                    PickChip(on, cat.label) {
                        if (!on) f = f.copy(cats = f.cats + cat.key) else if (f.cats.size > 1) f = f.copy(cats = f.cats - cat.key) else nav.say(text(Res.string.edit_one_category))
                    }
                }
            }
        }

        YearlyDateBox(f.birthday, { f = f.copy(birthday = it) }, stringResource(Res.string.field_birthday))

        MoreDetails(more, { more = true }) {
            TextBox(f.nick, { f = f.copy(nick = it) }, stringResource(Res.string.field_nick), capitalize = KeyboardCapitalization.Words)
            TextBox(f.email, { f = f.copy(email = it) }, stringResource(Res.string.field_email), keyboard = KeyboardType.Email)
            MoreValues(f.phones, { f = f.copy(phones = it) }, Res.string.more_phone, Res.string.field_phone, KeyboardType.Phone)
            MoreValues(f.emails, { f = f.copy(emails = it) }, Res.string.more_email, Res.string.field_email, KeyboardType.Email)
            TextBox(f.company, { f = f.copy(company = it) }, stringResource(Res.string.field_company), capitalize = KeyboardCapitalization.Words)
            TextBox(f.job, { f = f.copy(job = it) }, stringResource(Res.string.field_job))
            MoreValues(f.links, { f = f.copy(links = it) }, Res.string.more_link, Res.string.more_link_value, KeyboardType.Uri)
            YearlyDateBox(f.anniv, { f = f.copy(anniv = it) }, stringResource(Res.string.field_anniv), icon = Icons.Rounded.Favorite)
            TextBox(f.otherLabel, { f = f.copy(otherLabel = it) }, stringResource(Res.string.field_other_label))
            YearlyDateBox(f.otherDate, { f = f.copy(otherDate = it) }, stringResource(Res.string.field_other_date), icon = Icons.Rounded.CalendarMonth)

            Column {
                Text(stringResource(Res.string.field_keep), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
                val days = rules.settings.keepDays(rules.ranked(Contact(JsonObject(emptyMap()).edit("cats" to f.cats), rules.settings::cat)).first())
                val fallback = if (days > 0) pluralStringResource(Res.plurals.keep_days, days, days) else stringResource(Res.string.keep_off_word)
                Choices(KeepPresets + "custom", if (f.customKeep) "custom" else f.keep, { o ->
                    when (o) {
                        "" -> stringResource(Res.string.keep_default, fallback); "7" -> stringResource(Res.string.keep_weekly); "14" -> stringResource(Res.string.keep_two_weeks)
                        "30" -> stringResource(Res.string.keep_monthly); "0" -> stringResource(Res.string.keep_off); else -> stringResource(Res.string.keep_custom)
                    }
                }, { o -> f = if (o == "custom") f.copy(customKeep = true) else f.copy(customKeep = false, keep = o) })
                Reveal(f.customKeep) { TextBox(f.keep, { v -> f = f.copy(keep = v.filter { it.isDigit() }) }, stringResource(Res.string.keep_custom_days), keyboard = KeyboardType.Number, maxLength = 4) }
            }

            TextBox(f.city, { f = f.copy(city = it) }, stringResource(Res.string.field_city), capitalize = KeyboardCapitalization.Words)
            TextBox(f.home, { f = f.copy(home = it) }, stringResource(Res.string.field_home), capitalize = KeyboardCapitalization.Words)
            TextBox(f.work, { f = f.copy(work = it) }, stringResource(Res.string.field_work))
            TextBox(f.edu, { f = f.copy(edu = it) }, stringResource(Res.string.field_edu))
            DateBox(f.met, { f = f.copy(met = it) }, stringResource(Res.string.field_met))
            TextBox(f.metWhere, { f = f.copy(metWhere = it) }, stringResource(Res.string.field_met_where))
            TextBox(f.metHow, { f = f.copy(metHow = it) }, stringResource(Res.string.field_met_how))
            TextBox(f.likes, { f = f.copy(likes = it) }, stringResource(Res.string.field_likes), lines = 2, maxLength = 1000)
            TextBox(f.dislikes, { f = f.copy(dislikes = it) }, stringResource(Res.string.field_dislikes), lines = 2, maxLength = 1000)
            TextBox(f.tags, { f = f.copy(tags = it) }, stringResource(Res.string.field_tags), helper = stringResource(Res.string.field_tags_help), capitalize = KeyboardCapitalization.None)
            TextBox(f.notes, { f = f.copy(notes = it) }, stringResource(Res.string.field_notes), lines = 3, maxLength = 20_000)
            MoreValues(f.custom, { f = f.copy(custom = it) }, Res.string.more_field, Res.string.more_field_value, KeyboardType.Text)
        }
    }

    if (scanning && device.features.cardScan) ScanSheet({ scanning = false }) { card ->
        scanning = false; more = true
        f = f.copy(
            name = card.name.ifEmpty { f.name }, phone = card.phone.ifEmpty { f.phone }, email = card.email.ifEmpty { f.email }, work = card.work.ifEmpty { f.work },
            notes = (listOf(f.notes) + if (card.rest.isEmpty()) emptyList() else listOf(text(Res.string.scan_from_card, card.rest.joinToString(", ")))).filter { it.isNotBlank() }.joinToString("\n"),
        )
        nav.say(text(Res.string.scan_done))
    }
    if (addingPhoto) PhotoSheet(f.photo, { addingPhoto = false }, true, { personPhoto(it) }) { f = f.copy(photo = it) }
    if (discard) DiscardDialog({ discard = false; nav.back() }) { discard = false }
    duplicate?.let { data.contact(it) }?.let { other ->
        AlertDialog(
            onDismissRequest = { duplicate = null },
            title = { Text(stringResource(Res.string.edit_dup_title)) },
            text = { Text(stringResource(Res.string.edit_dup_text, other.name)) },
            confirmButton = { MainButton(stringResource(Res.string.edit_dup_open, other.first), { duplicate = null; nav.replace(Route.Person(other.id)) }) },
            dismissButton = { TextButton({ duplicate = null; write() }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(Res.string.edit_dup_save)) } },
        )
    }
}

/** Any number of values, each with a name of its own, and a button that adds one. */
@Composable
private fun MoreValues(list: List<Labelled>, onChange: (List<Labelled>) -> Unit, add: org.jetbrains.compose.resources.StringResource, value: org.jetbrains.compose.resources.StringResource, keyboard: KeyboardType) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    list.forEachIndexed { i, x ->
        fun set(n: Labelled) = onChange(list.toMutableList().also { it[i] = n })
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextBox(x.label, { set(x.copy(label = it)) }, stringResource(Res.string.more_label), Modifier.weight(0.4f), maxLength = 40)
            Spacer(Modifier.width(8.dp))
            TextBox(x.value, { set(x.copy(value = it)) }, stringResource(value), Modifier.weight(0.6f), keyboard = keyboard)
            IconButton({ onChange(list.filterIndexed { n, _ -> n != i }) }) { Icon(Icons.Rounded.Close, stringResource(Res.string.more_remove, x.label.ifBlank { stringResource(value) })) }
        }
    }
    TextButton({ onChange(list + Labelled("", "")) }, Modifier.heightIn(min = 48.dp)) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); Text(stringResource(add)) }
}

@Composable
internal fun DiscardDialog(onDiscard: () -> Unit, onDismiss: () -> Unit) =
    ConfirmDialog(stringResource(Res.string.discard_title), stringResource(Res.string.discard_text), stringResource(Res.string.discard_confirm), onDiscard, onDismiss)
