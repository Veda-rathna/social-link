package io.github.vedarathna.sociallink.ui.auth

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.newItem
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.LocalApp
import io.github.vedarathna.sociallink.ui.nav.LocalData
import io.github.vedarathna.sociallink.ui.nav.LocalNav
import io.github.vedarathna.sociallink.ui.nav.LocalPhone
import io.github.vedarathna.sociallink.work.Background
import kotlinx.coroutines.launch

private const val MAX_PEOPLE = 5

/** A chosen person, kept as "name<tab>number" so it survives rotation. */
private fun entry(name: String, phone: String = "") = name.trim().replace('\t', ' ') + "\t" + phone.trim()

@Composable
internal fun FirstSteps() {
    val app = LocalApp.current
    val data = LocalData.current
    val phone = LocalPhone.current
    val sync by app.repo.sync.collectAsState()
    // Which steps to show is decided once, after the first sync has shown whether the account already has people.
    var existing by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val ready = !sync.running && (data.contacts.isNotEmpty() || phone.lastSync > 0 || sync.error != null)
    LaunchedEffect(ready) { if (ready && existing == null) existing = data.contacts.isNotEmpty() }
    var step by rememberSaveable { mutableIntStateOf(1) }
    var people by rememberSaveable { mutableStateOf(listOf<String>()) }
    var keep by rememberSaveable { mutableStateOf("14") }

    val has = existing
    if (has == null) {
        AuthPage(center = true) { Busy(stringResource(R.string.step_loading)) }
        return
    }
    val now = if (has) 3 else step
    val back: (() -> Unit)? = when {
        has || now == 1 -> null
        now == 3 && people.isEmpty() -> { { step = 1 } }
        else -> { { step = now - 1 } }
    }
    BackHandler(back != null) { back?.invoke() }
    AuthPage(back) {
        if (back == null) Spacer(Modifier.height(24.dp))
        if (!has) Text(stringResource(R.string.step_count, now), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
        when (now) {
            1 -> Who(people, { people = it }) { step = if (people.isEmpty()) 3 else 2 }
            2 -> HowOften(keep, { keep = it }) { step = 3 }
            else -> Reminders(if (has) emptyList() else people, keep)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Who(people: List<String>, onChange: (List<String>) -> Unit, onNext: () -> Unit) {
    val context = LocalContext.current
    val nav = LocalNav.current
    var typed by rememberSaveable { mutableStateOf("") }
    val current by rememberUpdatedState(people)
    fun add(name: String, number: String = "") {
        if (name.isBlank() || current.size >= MAX_PEOPLE || current.any { it.substringBefore('\t').equals(name.trim(), true) }) return
        onChange(current + entry(name, number))
    }
    // The system's own picker hands over one number, so the app never needs access to all contacts.
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val uri = r.data?.data
        if (r.resultCode == Activity.RESULT_OK && uri != null) readContact(context, uri)?.let { add(it.first, it.second) }
    }
    var noApp by remember { mutableStateOf(false) }

    Headline(stringResource(R.string.step_who), stringResource(R.string.step_who_text))
    if (people.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        people.forEach { p ->
            val name = p.substringBefore('\t')
            val remove = stringResource(R.string.step_remove, name)
            InputChip(true, { onChange(people - p) }, { Text(name) }, Modifier.heightIn(min = 40.dp), trailingIcon = { Icon(Icons.Rounded.Close, remove, Modifier.size(18.dp)) })
        }
    }
    if (people.size < MAX_PEOPLE) {
        SoftButton(stringResource(R.string.step_from_contacts), {
            try { pick.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI)) } catch (e: ActivityNotFoundException) { noApp = true }
        }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Contacts)
        if (noApp) ErrorLine(stringResource(R.string.no_app))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextBox(typed, { typed = it }, stringResource(R.string.step_type_name), Modifier.weight(1f), capitalize = KeyboardCapitalization.Words, maxLength = 80)
            Spacer(Modifier.width(8.dp))
            FilledTonalIconButton({ add(typed); typed = "" }, Modifier.size(48.dp), enabled = typed.isNotBlank()) { Icon(Icons.Rounded.Add, stringResource(R.string.step_add)) }
        }
    } else Text(stringResource(R.string.step_full), style = MaterialTheme.typography.bodyMedium)
    Spacer(Modifier.height(8.dp))
    // A name still in the box counts when continuing.
    if (people.isNotEmpty() || typed.isNotBlank()) MainButton(stringResource(R.string.step_continue), { add(typed); typed = ""; onNext() }, Modifier.fillMaxWidth())
    else TextButton(onNext, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.step_skip)) }
}

private fun readContact(context: Context, uri: Uri): Pair<String, String>? = runCatching {
    context.contentResolver.query(uri, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null)?.use {
        if (it.moveToFirst()) (it.getString(0) ?: "") to (it.getString(1) ?: "") else null
    }
}.getOrNull()

@Composable
private fun ColumnScope.HowOften(keep: String, onPick: (String) -> Unit, onNext: () -> Unit) {
    Headline(stringResource(R.string.step_often), stringResource(R.string.step_often_text))
    Column(Modifier.selectableGroup()) {
        listOf("7" to R.string.step_weekly, "14" to R.string.step_fortnight, "30" to R.string.step_monthly).forEach { (days, label) ->
            Row(Modifier.fillMaxWidth().selectable(keep == days, role = Role.RadioButton) { onPick(days) }.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(keep == days, null)
                Spacer(Modifier.width(16.dp))
                Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
    MainButton(stringResource(R.string.step_continue), onNext, Modifier.fillMaxWidth())
}

@Composable
private fun ColumnScope.Reminders(people: List<String>, keep: String) {
    val app = LocalApp.current
    val context = LocalContext.current.applicationContext
    val phone = LocalPhone.current
    var minute by rememberSaveable { mutableIntStateOf(phone.summaryMinute) }
    var finishing by remember { mutableStateOf(false) }

    fun finish(on: Boolean) {
        if (finishing) return
        finishing = true
        app.scope.launch {
            val added = System.currentTimeMillis()
            val items = people.map {
                val (name, number) = it.split('\t', limit = 2)
                newItem("contact", "c", "name" to name, "phone" to number.ifEmpty { null }, "cats" to listOf("close"), "cat" to "close", "keep" to keep, "added" to added)
            }
            if (items.isNotEmpty()) app.actions.save(*items.toTypedArray())
            app.repo.prefs.update { it.copy(welcomeDone = true, remindersOn = on, summaryMinute = minute) }
            Background.settingsChanged(context)
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { finish(it) }

    Headline(stringResource(R.string.step_remind), stringResource(R.string.step_remind_text))
    TimeBox("%02d:%02d".format(java.util.Locale.ROOT, minute / 60, minute % 60), { v ->
        val (h, m) = v.split(':').map { it.toInt() }
        minute = h * 60 + m
    }, stringResource(R.string.step_time), canClear = false)
    MainButton(stringResource(R.string.step_turn_on), {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else finish(true)
    }, Modifier.fillMaxWidth(), enabled = !finishing)
    TextButton({ finish(false) }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !finishing) { Text(stringResource(R.string.step_not_now)) }
}
