package io.github.vedarathna.sociallink.device

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Data
import android.provider.ContactsPickerSessionContract
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import io.github.vedarathna.sociallink.data.PhoneContact
import io.github.vedarathna.sociallink.platform.Answer
import io.github.vedarathna.sociallink.platform.NewFile
import io.github.vedarathna.sociallink.platform.Permission
import io.github.vedarathna.sociallink.platform.PickedFile
import io.github.vedarathna.sociallink.platform.Pickers
import io.github.vedarathna.sociallink.platform.Start
import io.github.vedarathna.sociallink.platform.StartWith
import io.github.vedarathna.sociallink.platform.readPicture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.coroutines.resume

/** Android's own pickers, the camera app and the questions for permission. */
class AndroidPickers(private val context: Context) : Pickers {
    /** What was picked is still handled when the screen turns meanwhile. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    /** Kept here, because Android may draw the screen anew while the person chooses a place. */
    private var saving: NewFile? = null

    private fun <T> ActivityResultLauncher<T>.open(what: T): Boolean = try { launch(what); true } catch (e: ActivityNotFoundException) { false }

    @Composable
    override fun photo(onPicked: (PickedFile?) -> Unit): Start {
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { onPicked(it?.let { uri -> pickedFile(context, uri) }) }
        return Start { picker.open(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }

    /** Where the camera app puts a photo until it has been made small. */
    private fun cameraFile() = File(File(context.cacheDir, "cards").apply { mkdirs() }, "photo.jpg")

    /** The camera app takes the photo, so no camera permission is needed. */
    @Composable
    override fun camera(onTaken: (PickedFile?) -> Unit): Start {
        val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
            onTaken(if (!taken) null else PickedFile("photo.jpg") { withContext(Dispatchers.IO) { val file = cameraFile(); try { file.readBytes() } finally { file.delete() } } })
        }
        return Start { camera.open(FileProvider.getUriForFile(context, context.packageName + ".files", cameraFile())) }
    }

    /** The system's own picker hands over one row, so the app never needs access to all contacts for it. */
    @Composable
    override fun contact(onPicked: (PhoneContact?) -> Unit): Start {
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
            val uri = r.data?.data
            if (r.resultCode != Activity.RESULT_OK || uri == null) onPicked(null) else scope.launch { onPicked(withContext(Dispatchers.IO) { readRow(uri) }) }
        }
        return Start { picker.open(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI)) }
    }
    private fun readRow(uri: Uri): PhoneContact? = runCatching {
        context.contentResolver.query(uri, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER, Phone.PHOTO_URI), null, null, null)?.use {
            if (it.moveToFirst()) PhoneContact(uri.toString(), it.getString(0).orEmpty(), listOfNotNull(it.getString(1)?.ifBlank { null }), photo = it.getString(2)) else null
        }
    }.getOrNull()

    /** Android 17's picker. The app can read what was picked only for a while, so it is read at once. */
    @Composable
    override fun contacts(onPicked: (List<PhoneContact>?) -> Unit): Start {
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
            val uri = r.data?.data
            if (r.resultCode != Activity.RESULT_OK || uri == null) onPicked(null) else scope.launch { onPicked(withContext(Dispatchers.IO) { readPicked(uri) }) }
        }
        return Start {
            picker.open(Intent(ContactsPickerSessionContract.ACTION_PICK_CONTACTS)
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                .putExtra(ContactsPickerSessionContract.EXTRA_PICK_CONTACTS_SELECTION_LIMIT, MOST_PICKED)
                .putStringArrayListExtra(ContactsPickerSessionContract.EXTRA_PICK_CONTACTS_REQUESTED_DATA_FIELDS, arrayListOf(Phone.CONTENT_ITEM_TYPE, Email.CONTENT_ITEM_TYPE)))
        }
    }
    /** One row for each number and email. This address takes no conditions and no order. */
    private fun readPicked(uri: Uri): List<PhoneContact>? = runCatching {
        class Row(val name: String) { val phones = LinkedHashSet<String>(); var email = "" }
        val rows = LinkedHashMap<String, Row>()
        context.contentResolver.query(uri, arrayOf(Data.LOOKUP_KEY, Data.DISPLAY_NAME_PRIMARY, Data.MIMETYPE, Data.DATA1), null, null, null)?.use { q ->
            while (q.moveToNext()) {
                val key = q.getString(0) ?: continue
                val name = q.getString(1)?.trim().orEmpty()
                val value = q.getString(3)?.trim().orEmpty()
                if (name.isEmpty() || value.isEmpty()) continue
                val r = rows.getOrPut(key) { Row(name) }
                when (q.getString(2)) {
                    Phone.CONTENT_ITEM_TYPE -> r.phones += value
                    Email.CONTENT_ITEM_TYPE -> if (r.email.isEmpty()) r.email = value
                }
            }
        }
        rows.map { (key, r) -> PhoneContact(key, r.name, r.phones.toList(), r.email) }.sortedBy { it.name.lowercase() }
    }.getOrNull()

    @Composable
    override fun file(mimes: List<String>, extensions: List<String>, onPicked: (PickedFile?) -> Unit): Start {
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { onPicked(it?.let { uri -> pickedFile(context, uri) }) }
        return Start { picker.open(mimes.toTypedArray()) }
    }

    private object CreateFile : ActivityResultContract<NewFile, Uri?>() {
        override fun createIntent(context: Context, input: NewFile) = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(input.mime).putExtra(Intent.EXTRA_TITLE, input.name)
        override fun parseResult(resultCode: Int, intent: Intent?): Uri? = intent?.data.takeIf { resultCode == Activity.RESULT_OK }
    }

    @Composable
    override fun save(onDone: (Boolean?) -> Unit): StartWith<NewFile> {
        val picker = rememberLauncherForActivityResult(CreateFile) { uri ->
            val file = saving; saving = null
            if (uri == null) onDone(null) else scope.launch {
                onDone(withContext(Dispatchers.IO) { runCatching { val bytes = file!!.text().toByteArray(); context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) } }.isSuccess })
            }
        }
        return StartWith { saving = it; picker.open(it) }
    }

    @Composable
    override fun permission(permission: Permission, onAnswer: (Answer) -> Unit): Start {
        val activity: Activity? = LocalActivity.current
        val names = permission.names
        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { got ->
            // After two refusals Android no longer asks.
            onAnswer(if (got.values.all { it }) Answer.YES else if (names.any { activity?.shouldShowRequestPermissionRationale(it) == true }) Answer.NO else Answer.BLOCKED)
        }
        return Start { if (context.has(permission)) { onAnswer(Answer.YES); true } else ask.open(names) }
    }

    /** Reads the text on the phone itself. Lines come from top to bottom. */
    override suspend fun cardText(picture: ByteArray): List<String>? {
        val bitmap = withContext(Dispatchers.Default) { readPicture(picture, 2000)?.bitmap } ?: return null
        val reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return suspendCancellableCoroutine { c ->
            reader.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { t -> c.resume(t.textBlocks.flatMap { it.lines }.sortedBy { it.boundingBox?.top ?: 0 }.map { it.text }) }
                .addOnFailureListener { c.resume(null) }
                .addOnCompleteListener { reader.close() }
        }
    }
}

/** The most that Android's picker allows at once. */
private const val MOST_PICKED = 100

/** More than any photo or backup that the app takes. */
private const val MOST = 50_000_000

internal fun pickedFile(context: Context, uri: Uri) = PickedFile(uri.lastPathSegment.orEmpty()) { withContext(Dispatchers.IO) { readUri(context, uri) } }

/** The content of [uri], or null when it cannot be read or is far too large. */
internal fun readUri(context: Context, uri: Uri): ByteArray? = runCatching {
    context.contentResolver.openInputStream(uri)!!.use { input ->
        val out = ByteArrayOutputStream(); val part = ByteArray(64 * 1024)
        while (true) { val n = input.read(part); if (n < 0) return@use out.toByteArray(); out.write(part, 0, n); if (out.size() > MOST) return@use null }
        null
    }
}.getOrNull()
