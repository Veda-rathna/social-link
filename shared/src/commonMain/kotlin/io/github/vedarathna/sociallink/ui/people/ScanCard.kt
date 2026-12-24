package io.github.vedarathna.sociallink.ui.people

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.platform.PickedFile
import io.github.vedarathna.sociallink.platform.Start
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.rules.VisitingCard
import io.github.vedarathna.sociallink.rules.readCard
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.LocalApp
import io.github.vedarathna.sociallink.ui.nav.LocalNav
import kotlinx.coroutines.launch

/** Takes or picks a picture of a visiting card and reads it. The camera app takes the photo, so no camera permission is needed. */
@Composable
fun ScanSheet(onClose: () -> Unit, onRead: (VisitingCard) -> Unit) {
    val nav = LocalNav.current
    val device = LocalApp.current.platform
    val scope = rememberCoroutineScope()
    var reading by remember { mutableStateOf(false) }
    var nothing by rememberSaveable { mutableStateOf(false) }

    fun read(file: PickedFile) {
        reading = true; nothing = false
        scope.launch {
            val card = contentOf(file)?.let { runCatching { device.pickers.cardText(it) }.getOrNull() }?.let(::readCard)
            reading = false
            if (card == null || card.isEmpty) nothing = true else onRead(card)
        }
    }
    val camera = if (device.features.camera) device.pickers.camera { if (it != null) read(it) } else null
    val picker = device.pickers.photo { if (it != null) read(it) }
    fun open(start: Start) { if (!start()) nav.say(text(Res.string.no_app)) }

    Sheet(onClose) {
        SheetTitle(stringResource(Res.string.scan_title))
        Text(stringResource(Res.string.scan_text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (nothing) Text(stringResource(Res.string.scan_nothing), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
        if (reading) Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(28.dp)); Spacer(Modifier.width(16.dp)); Text(stringResource(Res.string.scan_reading), style = MaterialTheme.typography.titleMedium)
        } else {
            if (camera != null) MainButton(stringResource(Res.string.scan_camera), { open(camera) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.PhotoCamera)
            SoftButton(stringResource(Res.string.scan_picture), { open(picker) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.PhotoLibrary)
        }
    }
}
