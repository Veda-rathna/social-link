package io.github.vedarathna.sociallink.ui.people

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.rules.VisitingCard
import io.github.vedarathna.sociallink.rules.readCard
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.LocalNav
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume

private fun photoFile(context: Context) = File(File(context.cacheDir, "cards").apply { mkdirs() }, "card.jpg")

/** Takes or picks a picture of a visiting card and reads it. The camera app takes the photo, so no camera permission is needed. */
@Composable
fun ScanSheet(onClose: () -> Unit, onRead: (VisitingCard) -> Unit) {
    val context = LocalContext.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var reading by remember { mutableStateOf(false) }
    var nothing by rememberSaveable { mutableStateOf(false) }

    fun read(uri: Uri) {
        reading = true; nothing = false
        scope.launch {
            val card = try { cardLines(context, uri)?.let(::readCard) } finally { photoFile(context).delete() }
            reading = false
            if (card == null || card.isEmpty) nothing = true else onRead(card)
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken -> if (taken) read(Uri.fromFile(photoFile(context))) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) read(uri) }

    Sheet(onClose) {
        SheetTitle(stringResource(R.string.scan_title))
        Text(stringResource(R.string.scan_text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (nothing) Text(stringResource(R.string.scan_nothing), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
        if (reading) Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(28.dp)); Spacer(Modifier.width(16.dp)); Text(stringResource(R.string.scan_reading), style = MaterialTheme.typography.titleMedium)
        } else {
            MainButton(stringResource(R.string.scan_camera), {
                try { camera.launch(FileProvider.getUriForFile(context, context.packageName + ".files", photoFile(context))) }
                catch (e: ActivityNotFoundException) { nav.say(context.getString(R.string.no_app)) }
            }, Modifier.fillMaxWidth(), icon = Icons.Rounded.PhotoCamera)
            SoftButton(stringResource(R.string.scan_picture), { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.PhotoLibrary)
        }
    }
}

/** Reads the text on the phone itself. Lines come from top to bottom. Null when the picture cannot be read. */
internal suspend fun cardLines(context: Context, uri: Uri): List<String>? {
    val picture = loadPicture(context, uri, 2000) ?: return null
    val reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    return suspendCancellableCoroutine { c ->
        reader.process(InputImage.fromBitmap(picture, 0))
            .addOnSuccessListener { t -> c.resume(t.textBlocks.flatMap { it.lines }.sortedBy { it.boundingBox?.top ?: 0 }.map { it.text }) }
            .addOnFailureListener { c.resume(null) }
            .addOnCompleteListener { reader.close() }
    }
}
