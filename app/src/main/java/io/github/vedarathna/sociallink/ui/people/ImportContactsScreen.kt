package io.github.vedarathna.sociallink.ui.people

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.rules.samePhone
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.serialization.json.JsonObject

/** Adds several people from the phone's contacts at once, with their photos, and gives photos to people who are already here. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportContactsScreen() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val data = LocalData.current
    val rules = LocalRules.current
    val context = LocalContext.current.applicationContext
    val buzz = rememberBuzz()

    var allowed by remember { mutableStateOf(PhoneBook.allowed(context)) }
    LifecycleResumeEffect(Unit) { allowed = PhoneBook.allowed(context); onPauseOrDispose {} }
    var book by remember { mutableStateOf<List<PhoneContact>?>(null) }
    LaunchedEffect(allowed) { if (allowed) book = PhoneBook.read(context) }

    var query by rememberSaveable { mutableStateOf("") }
    var chosen by rememberSaveable { mutableStateOf(listOf<String>()) }
    var cat by rememberSaveable { mutableStateOf(Cat.KNOWN.key) }
    // How far the work is, 0 to 1, or null when nothing is being added.
    var progress by remember { mutableStateOf<Float?>(null) }

    val people = book.orEmpty()
    // Someone is already here when a number is the same, or the name when there is no number to compare.
    val here = remember(people, data) { people.associateWith { p -> data.contacts.firstOrNull { c -> p.phones.any { samePhone(it, c.phone) } || (c.phone.isBlank() && c.name.trim().equals(p.name, true)) } } }
    val fresh = remember(here) { people.filter { here[it] == null } }
    val photos = remember(here) { here.entries.mapNotNull { (p, c) -> if (c != null && c.photo.isEmpty() && p.photo != null) c to p.photo else null }.distinctBy { it.first.id } }
    val shown = remember(fresh, query) { fresh.filter { query.isBlank() || it.name.contains(query.trim(), true) || it.phones.any { n -> n.contains(query.trim()) } } }

    /** Reads the photo of each of [list] and saves everything as one action. */
    fun <T> work(list: List<T>, message: Message, photo: (T) -> Uri?, record: (T, String) -> JsonObject?) {
        progress = 0f
        var size = 0; var left = 0
        app.run({ done ->
            progress = null
            if (left > 0) nav.say(context.resources.getQuantityString(R.plurals.import_photos_left, left, left)) else nav.say(done)
            if (message == Message.IMPORTED && nav.top == Route.ImportContacts) nav.back()
        }) {
            val records = list.mapIndexedNotNull { i, x ->
                var p = photo(x)?.let { personPhoto(context, it, many = true) } ?: ""
                if (p.isNotEmpty() && data.photoSize + size + p.length > PHOTO_ROOM) { p = ""; left++ }
                size += p.length
                progress = (i + 1f) / list.size
                record(x, p)
            }
            saveAll(message, records)
        }
    }
    fun add() {
        val list = fresh.filter { it.id in chosen }
        val now = System.currentTimeMillis()
        work(list, Message.IMPORTED, { it.photo }) { p, photo ->
            newItem("contact", "c", "name" to p.name, "phone" to p.phones.firstOrNull().orEmpty(), "email" to p.email, "birthday" to p.birthday, "photo" to photo, "cats" to listOf(cat), "cat" to cat, "added" to now)
        }
    }
    fun addPhotos() = work(photos, Message.PHOTOS_SAVED, { it.second }) { (c, _), photo -> if (photo.isEmpty()) null else (data.contact(c.id) ?: c).with("photo" to photo) }

    val busy = progress != null
    val low = roomForBottomButton
    Column(Modifier.fillMaxSize()) {
        ScreenBar(stringResource(R.string.import_title), onBack = { nav.back() }) {
            if (!low && fresh.isNotEmpty()) MainButton(if (chosen.isEmpty()) stringResource(R.string.add) else stringResource(R.string.import_add, chosen.size), ::add, Modifier.padding(end = 8.dp).animateContentSize(), enabled = chosen.isNotEmpty() && !busy)
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(Modifier.widthIn(max = MaxContentWidth).fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = EndSpace)) {
                if (!allowed) { item("ask") { AskForContacts { allowed = true } }; return@LazyColumn }
                progress?.let { part -> item("progress") {
                    val done by animateFloatAsState(part, label = "progress")
                    Panel(Modifier.padding(bottom = CardGap).animateItem()) {
                        Text(stringResource(R.string.import_working), style = MaterialTheme.typography.titleMedium)
                        LinearProgressIndicator({ done }, Modifier.fillMaxWidth().padding(top = 12.dp))
                    }
                } }
                if (book == null) { item("loading") { Panel { Text(stringResource(R.string.import_reading), style = MaterialTheme.typography.titleMedium); LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp)) } }; return@LazyColumn }
                if (photos.isNotEmpty()) item("photos") {
                    TitledPanel(stringResource(R.string.import_photos_title), Modifier.animateItem()) {
                        Text(pluralStringResource(R.plurals.import_photos_text, photos.size, photos.size), CardPadding, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        MainButton(stringResource(R.string.import_photos_add), ::addPhotos, CardPadding.padding(top = 12.dp, bottom = 8.dp).fillMaxWidth(), enabled = !busy)
                    }
                }
                if (fresh.isEmpty()) {
                    if (photos.isEmpty()) item("none") { EmptyState(Icons.Rounded.CheckCircle, stringResource(R.string.import_none), stringResource(R.string.import_none_text)) }
                    return@LazyColumn
                }
                item("as") {
                    TitledPanel(stringResource(R.string.import_as)) {
                        Choices(rules.settings.catOrder, Cat.of(cat), { it.label }, { cat = it.key }, CardPadding)
                        val days = rules.settings.keepDays(Cat.of(cat)!!)
                        Text(if (days > 0) pluralStringResource(R.plurals.person_goal, days, days) else stringResource(R.string.person_goal_off), CardPadding.padding(top = 4.dp, bottom = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                item("search") { TextBox(query, { query = it }, stringResource(R.string.search_people), Modifier.padding(bottom = CardGap)) }
                val all = shown.isNotEmpty() && shown.all { it.id in chosen }
                cardItems("list", shown, { it.id }, title = {
                    CardTitle(pluralStringResource(R.plurals.people_count, shown.size, shown.size), action = if (shown.isEmpty()) null else stringResource(if (all) R.string.import_clear else R.string.import_all),
                        onAction = { buzz.tick(); chosen = if (all) chosen - shown.map { it.id }.toSet() else (chosen + shown.map { it.id }).distinct() })
                }) { p ->
                    val on = p.id in chosen
                    Row(Modifier.fillMaxWidth().toggleable(on, enabled = !busy, role = Role.Checkbox) { buzz.tick(); chosen = if (it) chosen + p.id else chosen - p.id }.padding(horizontal = 16.dp).heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(on, null)
                        Column(Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(p.phones.firstOrNull() ?: p.email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        p.photo?.let { ContactPhoto(it) }
                    }
                }
            }
        }
        if (low && allowed && fresh.isNotEmpty()) BottomButton(if (chosen.isEmpty()) stringResource(R.string.add) else stringResource(R.string.import_add, chosen.size), ::add, chosen.isNotEmpty() && !busy)
    }
}

@Composable
private fun ContactPhoto(uri: Uri) {
    val context = LocalContext.current
    val photo by produceState<Bitmap?>(null, uri) { value = loadPicture(context, uri, 96) }
    photo?.let { Image(remember(it) { it.asImageBitmap() }, null, Modifier.size(44.dp).clip(MaterialTheme.shapes.medium), contentScale = ContentScale.Crop) }
}

/** Says why before Android asks. After two refusals Android no longer asks, so the button then opens the settings. */
@Composable
private fun AskForContacts(onAllowed: () -> Unit) {
    val context = LocalContext.current
    val activity: Activity? = LocalActivity.current
    val nav = LocalNav.current
    var refused by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) onAllowed() else refused = activity?.shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS) != true
    }
    EmptyState(Icons.Rounded.Contacts, stringResource(R.string.import_ask), stringResource(if (refused) R.string.import_refused else R.string.import_ask_text), action = stringResource(if (refused) R.string.set_battery_open else R.string.import_allow)) {
        if (!refused) ask.launch(Manifest.permission.READ_CONTACTS)
        else runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { nav.say(context.getString(R.string.no_app)) }
    }
}
