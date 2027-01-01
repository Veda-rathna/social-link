package io.github.vedarathna.sociallink.ui.people

import androidx.compose.foundation.lazy.rememberLazyListState
import io.github.vedarathna.sociallink.time.*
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.vedarathna.sociallink.platform.*
import io.github.vedarathna.sociallink.res.*
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.rules.samePhone
import io.github.vedarathna.sociallink.rules.spread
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
    val buzz = rememberBuzz()

    val contacts = app.platform.contacts
    var allowed by remember { mutableStateOf(contacts.allowed()) }
    LifecycleResumeEffect(Unit) { allowed = contacts.allowed(); onPauseOrDispose {} }
    var book by remember { mutableStateOf<List<PhoneContact>?>(null) }

    val fromFile = app.platform.features.contactFile
    var turn by remember { mutableIntStateOf(0) }
    val another = app.platform.pickers.permission(Permission.CONTACTS) { if (it == Answer.YES) { allowed = true; book = null; turn++ } }
    // The system shows the contacts and hands over the chosen ones. With access to all contacts the app shows its own list, which has photos too.
    val picking = app.platform.features.contactsPicker && !allowed
    var newlyPicked by remember { mutableStateOf(false) }
    val picker = if (picking) app.platform.pickers.contacts { if (it != null) { book = it; newlyPicked = true } } else null
    fun pick() { if (picker?.invoke() != true) nav.say(text(Res.string.no_app)) }
    LaunchedEffect(allowed, turn) { if (allowed) book = withContext(Dispatchers.Default) { contacts.read() } }

    var query by rememberSaveable { mutableStateOf("") }
    var chosen by rememberSaveable { mutableStateOf(listOf<String>()) }
    var cat by rememberSaveable { mutableStateOf(Cat.KNOWN.key) }
    // How far the work is, 0 to 1, or null when nothing is being added.
    var progress by remember { mutableStateOf<Float?>(null) }

    val people = book.orEmpty()
    // Someone is already here when a number is the same, or the name when there is no number to compare.
    val here = remember(people, data) { people.associateWith { p -> data.contacts.firstOrNull { c -> p.phones.any { n -> c.phones.any { samePhone(n, it) } } || (c.phone.isBlank() && c.name.trim().equals(p.name, true)) } } }
    val fresh = remember(here) { people.filter { here[it] == null } }
    val photos = remember(here) { here.entries.mapNotNull { (p, c) -> if (c != null && c.photo.isEmpty() && p.photo != null) c to p.photo else null }.distinctBy { it.first.id } }
    // Whoever was just picked is meant to be added.
    LaunchedEffect(newlyPicked) { if (newlyPicked) { chosen = fresh.map { it.id }; query = ""; newlyPicked = false } }
    val shown = remember(fresh, query) { fresh.filter { query.isBlank() || it.name.contains(query.trim(), true) || it.phones.any { n -> n.contains(query.trim()) } } }

    /** Reads the photo of each of [list] and saves everything as one action. */
    fun <T> work(list: List<T>, message: Message, photo: (T) -> String?, record: (T, String) -> JsonObject?) {
        progress = 0f
        var size = 0; var left = 0
        app.run({ done ->
            progress = null
            if (left > 0) nav.say(text(Res.plurals.import_photos_left, left, left)) else nav.say(done)
            if (message == Message.IMPORTED && nav.top == Route.ImportContacts) nav.back()
        }) {
            val records = list.mapIndexedNotNull { i, x ->
                var p = photo(x)?.let { personPhoto(contacts.photo(it), many = true) } ?: ""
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
        val now = nowMillis()
        // Everyone at once would all be due on the same morning.
        val waits = spread(list.size, rules.settings.keepDays(rules.settings.cat(cat)!!))
        work(list, Message.IMPORTED, { it.photo }) { p, photo ->
            val i = list.indexOf(p)
            newItem("contact", "c", "name" to p.name, "phone" to p.phones.firstOrNull().orEmpty(), "phones" to labelledJson(p.phones.drop(1).filter { n -> !samePhone(n, p.phones[0]) }.map { Labelled("", it) }).ifEmpty { null }, "email" to p.email, "birthday" to p.birthday, "photo" to photo, "cats" to listOf(cat), "cat" to cat, "added" to now, "wait" to waits[i].takeIf { it != 0 })
        }
    }
    fun addPhotos() = work(photos, Message.PHOTOS_SAVED, { it.second }) { (c, _), photo -> if (photo.isEmpty()) null else (data.contact(c.id) ?: c).with("photo" to photo) }

    val busy = progress != null
    val low = roomForBottomButton
    val columns = pageColumns.coerceAtMost(2)
    Page(if (columns > 1) TwoColumns else OneColumn) { Column(Modifier.fillMaxSize()) {
        ScreenBar(stringResource(Res.string.import_title), onBack = { nav.back() }) {
            if (fromFile && allowed) TextButton({ another() }, Modifier.heightIn(min = 48.dp).padding(end = 8.dp), enabled = !busy) { Text(stringResource(Res.string.import_other_file)) }
            if (picking && book != null) TextButton(::pick, Modifier.heightIn(min = 48.dp).padding(end = 8.dp), enabled = !busy) { Text(stringResource(Res.string.import_pick_again)) }
            if (!low && fresh.isNotEmpty()) MainButton(if (chosen.isEmpty()) stringResource(Res.string.add) else stringResource(Res.string.import_add, chosen.size), ::add, Modifier.padding(end = if (roomy) 0.dp else 8.dp).animateContentSize(), enabled = chosen.isNotEmpty() && !busy)
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            val state = rememberLazyListState()
            val large = roomy
            val room = if (large) pagePadding() else PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = EndSpace)
            LazyColumn((if (large) Modifier.fillMaxWidth().wrapContentWidth(pageSide).pageWidth() else Modifier.widthIn(max = MaxContentWidth)).fillMaxSize(), state, contentPadding = room) {
                if (picking && book == null) {
                    item("pick") { EmptyState(Icons.Rounded.Contacts, stringResource(Res.string.import_ask), stringResource(Res.string.import_pick_text), action = stringResource(Res.string.import_pick)) { pick() } }
                    return@LazyColumn
                }
                if (!allowed && !picking) { item("ask") { AskForContacts { allowed = true } }; return@LazyColumn }
                progress?.let { part -> item("progress") {
                    val done by animateFloatAsState(part, label = "progress")
                    Panel(Modifier.padding(bottom = CardGap).animateItem()) {
                        Text(stringResource(Res.string.import_working), style = MaterialTheme.typography.titleMedium)
                        LinearProgressIndicator({ done }, Modifier.fillMaxWidth().padding(top = 12.dp))
                    }
                } }
                if (book == null) { item("loading") { Panel { Text(stringResource(Res.string.import_reading), style = MaterialTheme.typography.titleMedium); LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp)) } }; return@LazyColumn }
                if (photos.isNotEmpty()) item("photos") {
                    TitledPanel(stringResource(Res.string.import_photos_title), Modifier.animateItem()) {
                        Text(pluralStringResource(Res.plurals.import_photos_text, photos.size, photos.size), CardPadding, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        MainButton(stringResource(Res.string.import_photos_add), ::addPhotos, CardPadding.padding(top = 12.dp, bottom = 8.dp).fillMaxWidth(), enabled = !busy)
                    }
                }
                if (fresh.isEmpty()) {
                    if (photos.isEmpty()) item("none") { EmptyState(Icons.Rounded.CheckCircle, stringResource(Res.string.import_none), stringResource(if (picking) Res.string.import_picked_none_text else Res.string.import_none_text)) }
                    return@LazyColumn
                }
                item("as") {
                    TitledPanel(stringResource(Res.string.import_as)) {
                        Choices(rules.settings.catOrder, rules.settings.cat(cat), { it.label }, { cat = it.key }, CardPadding)
                        val days = rules.settings.keepDays(rules.settings.cat(cat)!!)
                        Text(if (days > 0) pluralStringResource(Res.plurals.person_goal, days, days) else stringResource(Res.string.person_goal_off), CardPadding.padding(top = 4.dp, bottom = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                item("search") { TextBox(query, { query = it }, stringResource(Res.string.search_people), Modifier.padding(bottom = CardGap)) }
                val all = shown.isNotEmpty() && shown.all { it.id in chosen }
                cardItems("list", shown, { it.id }, title = {
                    CardTitle(pluralStringResource(Res.plurals.people_count, shown.size, shown.size), action = if (shown.isEmpty()) null else stringResource(if (all) Res.string.import_clear else Res.string.import_all),
                        onAction = { buzz.tick(); chosen = if (all) chosen - shown.map { it.id }.toSet() else (chosen + shown.map { it.id }).distinct() })
                }, columns = columns) { p ->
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
            if (large) ScrollBar(state, Modifier.align(Alignment.CenterEnd))
        }
        if (low && (allowed || picking) && fresh.isNotEmpty()) BottomButton(if (chosen.isEmpty()) stringResource(Res.string.add) else stringResource(Res.string.import_add, chosen.size), ::add, chosen.isNotEmpty() && !busy)
    } }
}

@Composable
private fun ContactPhoto(address: String) {
    val contacts = LocalApp.current.platform.contacts
    val photo by produceState<ImageBitmap?>(null, address) { value = withContext(Dispatchers.Default) { runCatching { contacts.photo(address)?.let { readPicture(it, 96)?.image() } }.getOrNull() } }
    photo?.let { Image(it, null, Modifier.size(44.dp).clip(MaterialTheme.shapes.medium), contentScale = ContentScale.Crop) }
}

/** Says why before the system asks. After it was refused the system may not ask again, so the button then opens the settings. */
@Composable
private fun AskForContacts(onAllowed: () -> Unit) {
    val device = LocalApp.current.platform
    val nav = LocalNav.current
    var refused by rememberSaveable { mutableStateOf(false) }
    val ask = device.pickers.permission(Permission.CONTACTS) { if (it == Answer.YES) onAllowed() else refused = it == Answer.BLOCKED }
    // A computer reads a file that the person chooses, and asks for nothing else.
    val file = device.features.contactFile
    EmptyState(Icons.Rounded.Contacts, stringResource(if (file) Res.string.computer_import_title else Res.string.import_ask),
        stringResource(if (file) Res.string.computer_import_text else if (refused) Res.string.import_refused else Res.string.import_ask_text),
        action = stringResource(if (file) Res.string.pc_file_contacts else if (refused) Res.string.set_battery_open else Res.string.import_allow)) {
        if (!refused) ask() else if (!device.openSettings(SettingsPage.APP)) nav.say(text(Res.string.no_app))
    }
}
