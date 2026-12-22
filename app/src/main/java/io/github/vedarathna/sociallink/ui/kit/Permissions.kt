package io.github.vedarathna.sociallink.ui.kit

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.ui.nav.LocalNav

/** Asks Android for [permissions] and then calls the given function. After two refusals Android no longer asks, so [refused] then explains the way to the settings. */
@Composable
fun rememberAsk(permissions: Array<String>, refused: Int): (then: () -> Unit) -> Unit {
    val context = LocalContext.current
    val nav = LocalNav.current
    val activity: Activity? = LocalActivity.current
    var blocked by rememberSaveable { mutableStateOf(false) }
    var next by remember { mutableStateOf({}) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { got ->
        if (got.values.all { it }) next() else blocked = permissions.none { activity?.shouldShowRequestPermissionRationale(it) == true }
    }
    if (blocked) AlertDialog(
        { blocked = false }, title = { Text(stringResource(R.string.perm_title)) }, text = { Text(stringResource(refused)) },
        confirmButton = { MainButton(stringResource(R.string.set_battery_open), {
            blocked = false
            runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { nav.say(context.getString(R.string.no_app)) }
        }) },
        dismissButton = { TextButton({ blocked = false }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.cancel)) } },
    )
    return { then -> if (permissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) then() else { next = then; ask.launch(permissions) } }
}
