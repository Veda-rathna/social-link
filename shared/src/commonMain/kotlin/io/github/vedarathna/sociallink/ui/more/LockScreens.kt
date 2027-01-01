package io.github.vedarathna.sociallink.ui.more

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.data.PhoneSettings
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.time.nowMillis
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import io.github.vedarathna.sociallink.work.PIN_LENGTH
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A box for a PIN or a password. What is typed is never kept when the screen turns. */
@Composable
internal fun SecretBox(value: String, onChange: (String) -> Unit, label: String, digits: Boolean = false, error: String? = null, helper: String? = null, enabled: Boolean = true, onDone: () -> Unit = {}) =
    InputBox(value, { v -> onChange(if (digits) v.filter { it in '0'..'9' }.take(PIN_LENGTH.last) else v.take(200)) }, label, Modifier.fillMaxWidth(), helper, error, enabled = enabled, hide = PasswordVisualTransformation(),
        keyboard = KeyboardOptions(keyboardType = if (digits) KeyboardType.NumberPassword else KeyboardType.Password, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { onDone() }))

/** In place of the whole app until the PIN is typed. */
@Composable
fun LockScreen(phone: PhoneSettings) {
    val app = LocalApp.current
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var lost by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(nowMillis()) }
    LaunchedEffect(phone.lockUntil) { while (phone.lockUntil > nowMillis()) { now = nowMillis(); delay(1000) }; now = nowMillis() }
    val wait = ((phone.lockUntil - now + 999) / 1000).toInt()
    val device = app.platform.deviceLock?.takeIf { phone.lockDevice }
    val title = stringResource(Res.string.app_name)
    fun ask() { if (device != null) app.scope.launch { if (device.confirm(title)) app.lock.opened() } }
    LaunchedEffect(Unit) { ask() }
    fun check() {
        if (busy || wait > 0 || pin.length < PIN_LENGTH.first) return
        busy = true
        app.scope.launch { wrong = !app.lock.tryPin(pin); pin = ""; busy = false }
    }
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 400.dp).verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(Icons.Rounded.Lock, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(Res.string.lock_closed), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            SecretBox(pin, { pin = it; wrong = false }, stringResource(Res.string.lock_pin), digits = true, enabled = !busy && wait <= 0, onDone = ::check,
                error = if (wait > 0) pluralStringResource(Res.plurals.lock_wait, wait, wait) else if (wrong) stringResource(Res.string.lock_wrong) else null)
            MainButton(stringResource(Res.string.lock_open), ::check, Modifier.fillMaxWidth(), enabled = !busy && wait <= 0 && pin.length >= PIN_LENGTH.first)
            if (device != null) SoftButton(stringResource(Res.string.lock_device_use), ::ask, Modifier.fillMaxWidth())
            TextButton({ lost = true }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(Res.string.lock_lost)) }
        }
    }
    if (lost) ConfirmDialog(stringResource(Res.string.lock_lost), stringResource(if (phone.google.isEmpty()) Res.string.lock_lost_text else Res.string.lock_lost_drive), stringResource(Res.string.lock_lost_yes),
        { lost = false; app.scope.launch { app.repo.clearPhone() } }, { lost = false })
}

/** Turns the PIN on and off. */
@Composable
fun LockSettingsScreen() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val phone = LocalPhone.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var changing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val on = phone.lock.isNotEmpty()
    val differ = second.isNotEmpty() && !first.startsWith(second)
    val good = first.length in PIN_LENGTH && first == second
    fun save() {
        if (!good || busy) return
        busy = true
        app.scope.launch { app.lock.setPin(first); first = ""; second = ""; changing = false; busy = false; nav.say(text(Res.string.lock_saved)) }
    }
    ListScreen(stringResource(Res.string.lock_title), onBack = { nav.back() }) {
        item {
            Panel(Modifier.padding(bottom = CardGap)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(Res.string.lock_text), style = MaterialTheme.typography.bodyLarge, color = muted)
                    if (!on || changing) {
                        SecretBox(first, { first = it }, stringResource(Res.string.lock_new), digits = true, helper = stringResource(Res.string.lock_digits), enabled = !busy)
                        SecretBox(second, { second = it }, stringResource(Res.string.lock_again), digits = true, error = if (differ) stringResource(Res.string.lock_differ) else null, enabled = !busy, onDone = ::save)
                        MainButton(stringResource(if (on) Res.string.lock_change else Res.string.lock_turn_on), ::save, Modifier.endButton(), enabled = good && !busy)
                    } else Buttons {
                        SoftButton(stringResource(Res.string.lock_change), { changing = true }, Modifier.buttonWidth())
                        SoftButton(stringResource(Res.string.lock_turn_off), { app.scope.launch { app.lock.remove() } }, Modifier.buttonWidth())
                    }
                }
            }
        }
        if (on && app.platform.deviceLock != null) item {
            Panel(Modifier.padding(bottom = CardGap)) { SwitchRow(stringResource(Res.string.lock_device), phone.lockDevice, { v -> app.scope.launch { app.repo.prefs.update { it.copy(lockDevice = v) } } }) }
        }
        item { Text(stringResource(Res.string.lock_note), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyMedium, color = muted) }
    }
}
