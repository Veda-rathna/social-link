package io.github.vedarathna.sociallink.ui.kit

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.vedarathna.sociallink.R

/** Before Android 12 every app may use exact alarms. After that the person decides. */
fun exactAlarmsAllowed(context: Context): Boolean =
    Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true

/** Says that a reminder may be late, with the way to change that. Shows nothing when exact alarms are allowed. */
@Composable
fun ExactTimeHint() {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(exactAlarmsAllowed(context)) }
    LifecycleResumeEffect(Unit) { allowed = exactAlarmsAllowed(context); onPauseOrDispose {} }
    if (allowed || Build.VERSION.SDK_INT < 31) return
    Column {
        Text(stringResource(R.string.rem_inexact), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton({
            runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.fromParts("package", context.packageName, null))) }
        }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.rem_exact)) }
    }
}
