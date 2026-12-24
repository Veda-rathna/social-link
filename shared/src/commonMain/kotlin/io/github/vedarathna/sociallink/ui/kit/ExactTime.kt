package io.github.vedarathna.sociallink.ui.kit

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.vedarathna.sociallink.platform.Permission
import io.github.vedarathna.sociallink.platform.SettingsPage
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.ui.nav.LocalApp

/** Says that a reminder may be late, with the way to change that. Shows nothing when reminders may come on the minute. */
@Composable
fun ExactTimeHint() {
    val device = LocalApp.current.platform
    if (!device.features.exactTime) return
    var allowed by remember { mutableStateOf(device.allowed(Permission.EXACT_TIME)) }
    LifecycleResumeEffect(Unit) { allowed = device.allowed(Permission.EXACT_TIME); onPauseOrDispose {} }
    if (allowed) return
    Column {
        Text(stringResource(Res.string.rem_inexact), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton({ device.openSettings(SettingsPage.EXACT_TIME) }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(Res.string.rem_exact)) }
    }
}
