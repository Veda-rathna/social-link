package io.github.vedarathna.sociallink.ui.kit

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.platform.Answer
import io.github.vedarathna.sociallink.platform.Permission
import io.github.vedarathna.sociallink.platform.SettingsPage
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.ui.nav.LocalApp
import io.github.vedarathna.sociallink.ui.nav.LocalNav
import org.jetbrains.compose.resources.StringResource

/** Asks for [permission] and then calls the given function. When the system no longer asks, [refused] explains the way to the settings. */
@Composable
fun rememberAsk(permission: Permission, refused: StringResource): (then: () -> Unit) -> Unit {
    val nav = LocalNav.current
    val device = LocalApp.current.platform
    var blocked by rememberSaveable { mutableStateOf(false) }
    var next by remember { mutableStateOf({}) }
    val ask = device.pickers.permission(permission) { if (it == Answer.YES) next() else blocked = it == Answer.BLOCKED }
    if (blocked) AlertDialog(
        { blocked = false }, title = { Text(stringResource(Res.string.perm_title)) }, text = { Text(stringResource(refused)) },
        confirmButton = { MainButton(stringResource(Res.string.set_battery_open), { blocked = false; if (!device.openSettings(SettingsPage.APP)) nav.say(text(Res.string.no_app)) }) },
        dismissButton = { TextButton({ blocked = false }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(Res.string.cancel)) } },
    )
    return { then -> if (device.allowed(permission)) then() else { next = then; ask() } }
}
