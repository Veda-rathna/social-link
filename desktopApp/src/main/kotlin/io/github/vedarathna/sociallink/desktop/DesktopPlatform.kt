package io.github.vedarathna.sociallink.desktop

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.desktop.platform.SaveResult
import io.github.vedarathna.sociallink.desktop.platform.copyText
import io.github.vedarathna.sociallink.desktop.platform.openUri
import io.github.vedarathna.sociallink.desktop.platform.pickFile
import io.github.vedarathna.sociallink.desktop.platform.saveFile
import io.github.vedarathna.sociallink.platform.*
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.ui.kit.MainButton
import io.github.vedarathna.sociallink.ui.kit.SoftButton
import io.github.vedarathna.sociallink.ui.kit.TextBox
import io.github.vedarathna.sociallink.ui.kit.stringResource
import io.github.vedarathna.sociallink.ui.kit.text
import io.github.vedarathna.sociallink.ui.nav.LocalNav
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Window
import java.util.Locale

/** What a computer can do for the shared app. */
class DesktopPlatform(
    override val http: Http, override val google: GoogleAccess, override val contacts: ContactFile, override val calendar: FileCalendars,
    override val reminders: Reminders, override val switches: List<DeviceSwitch>, private val window: () -> Window?, override val crashes: CrashFile? = null,
) : Platform {
    /** A Mac calls through the person's iPhone. Windows and Linux seldom have a program for calls, so there the number is copied. */
    override val features = Features(
        call = Os.current == Os.MAC, camera = false, cardScan = false, contactPicker = false, accountSettings = false, lockScreen = false,
        exactTime = false, batterySettings = false, widget = false, shareInto = false, touch = false, contactFile = true, calendarFile = true,
    )
    override val version: String = System.getProperty("sociallink.version") ?: "dev"
    override val tie: Tie? = Edition.current.tie
    override val country: String = Locale.getDefault().country
    override val pickers: Pickers = DesktopPickers()

    override fun open(address: String): Boolean {
        // Only a Mac is sure to have something that calls. A button on a notification comes here on every system.
        if (address.startsWith("tel:") && Os.current != Os.MAC) return copyText(java.net.URLDecoder.decode(address.removePrefix("tel:"), Charsets.UTF_8))
        return openUri(address)
    }
    override fun openSettings(page: SettingsPage): Boolean = false
    override fun allowed(permission: Permission): Boolean = when (permission) {
        Permission.CONTACTS -> contacts.allowed()
        Permission.CALENDAR -> calendar.allowed()
        else -> true
    }
    override suspend fun clear() { contacts.clear(); calendar.clear() }

    @OptIn(ExperimentalLayoutApi::class)
    private inner class DesktopPickers : Pickers {
        @Composable private fun open(title: String, extensions: List<String>, onPicked: (PickedFile?) -> Unit): Start {
            val scope = rememberCoroutineScope()
            val then by rememberUpdatedState(onPicked)
            var busy by remember { mutableStateOf(false) }
            return Start {
                if (!busy) { busy = true; scope.launch { try { then(pickFile(window(), title, extensions)?.let { f -> PickedFile(f.name) { f.bytes.takeIf { it.isNotEmpty() } } }) } finally { busy = false } } }
                true
            }
        }

        @Composable override fun photo(onPicked: (PickedFile?) -> Unit) = open(stringResource(Res.string.pc_file_picture), PICTURES, onPicked)
        @Composable override fun camera(onTaken: (PickedFile?) -> Unit) = Start { false }
        @Composable override fun contact(onPicked: (PhoneContact?) -> Unit) = Start { false }
        @Composable override fun file(mimes: List<String>, extensions: List<String>, onPicked: (PickedFile?) -> Unit) = open(stringResource(Res.string.pc_file_open), extensions, onPicked)

        @Composable override fun save(onDone: (Boolean?) -> Unit): StartWith<NewFile> {
            val scope = rememberCoroutineScope()
            val then by rememberUpdatedState(onDone)
            val title = stringResource(Res.string.pc_file_save)
            return StartWith { file ->
                scope.launch {
                    val bytes = withContext(Dispatchers.Default) { file.bytes() }
                    then(when (saveFile(window(), title, file.name, bytes)) { SaveResult.SAVED -> true; SaveResult.FAILED -> false; SaveResult.CANCELLED -> null })
                }
                true
            }
        }

        @Composable override fun permission(permission: Permission, onAnswer: (Answer) -> Unit): Start = when (permission) {
            Permission.CONTACTS -> {
                val nav = LocalNav.current
                val scope = rememberCoroutineScope()
                open(stringResource(Res.string.pc_file_contacts), CONTACTS) { f ->
                    if (f == null) onAnswer(Answer.NO) else scope.launch {
                        val n = withContext(Dispatchers.Default) { f.read()?.let { contacts.take(f.name, it) } ?: 0 }
                        if (n == 0) nav.say(text(Res.string.pc_file_empty))
                        onAnswer(if (n > 0) Answer.YES else Answer.NO)
                    }
                }
            }
            Permission.CALENDAR -> {
                var shown by remember { mutableStateOf(false) }
                if (shown) CalendarPlaces { shown = false; onAnswer(if (calendar.allowed()) Answer.YES else Answer.NO) }
                Start { shown = true; true }
            }
            else -> Start { onAnswer(Answer.YES); true }
        }

        /** The calendars that were added, and ways to add another. */
        @Composable private fun CalendarPlaces(onClose: () -> Unit) {
            val scope = rememberCoroutineScope()
            var list by remember { mutableStateOf(calendar.all) }
            var address by remember { mutableStateOf("") }
            var busy by remember { mutableStateOf(false) }
            var error by remember { mutableStateOf<String?>(null) }
            fun work(block: suspend () -> Boolean) {
                busy = true; error = null
                scope.launch {
                    try { if (withContext(Dispatchers.Default) { block() }) address = "" else error = text(Res.string.pc_cal_unreadable) } catch (_: NetError) { error = text(Res.string.pc_cal_offline) } finally { busy = false; list = calendar.all }
                }
            }
            val file = open(stringResource(Res.string.pc_file_open), listOf("ics")) { f -> if (f != null) work { f.read()?.let { calendar.addFile(f.name, it) } ?: false } }
            AlertDialog(
                onClose, title = { Text(stringResource(Res.string.pc_cal_title)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        list.forEach { p ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(p.name, style = MaterialTheme.typography.titleMedium)
                                    Text(stringResource(if (p.address.isEmpty()) Res.string.pc_cal_from_file else Res.string.pc_cal_from_web), style = MaterialTheme.typography.bodyMedium)
                                }
                                IconButton({ scope.launch { calendar.remove(p.id); list = calendar.all } }) { Icon(Icons.Rounded.Close, stringResource(Res.string.pc_cal_remove, p.name)) }
                            }
                        }
                        Text(stringResource(Res.string.pc_cal_help), style = MaterialTheme.typography.bodyMedium)
                        TextBox(address, { address = it; error = null }, stringResource(Res.string.pc_cal_address), maxLength = 2000)
                        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SoftButton(stringResource(Res.string.pc_cal_add), { if (FileCalendars.asHttps(address) == null) error = text(Res.string.pc_cal_not_address) else work { calendar.addAddress(address) } }, enabled = !busy && address.isNotBlank())
                            SoftButton(stringResource(Res.string.pc_cal_file), { file() }, enabled = !busy)
                        }
                    }
                },
                confirmButton = { MainButton(stringResource(Res.string.done), onClose) },
            )
        }

        override suspend fun cardText(picture: ByteArray): List<String>? = null
    }

    companion object {
        val PICTURES = listOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
        val CONTACTS = listOf("vcf", "csv")
    }
}
