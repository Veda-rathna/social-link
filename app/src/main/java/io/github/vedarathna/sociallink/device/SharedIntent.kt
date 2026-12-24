package io.github.vedarathna.sociallink.device

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import io.github.vedarathna.sociallink.ui.Shared

/** What another app sent with its Share button. Null when [intent] is not a share, or holds nothing this app can use. */
fun sharedFrom(context: Context, intent: Intent): Shared? {
    if (intent.action != Intent.ACTION_SEND) return null
    val type = intent.type.orEmpty().lowercase()
    // Only files that the other app offers itself. A path, or this app's own file, is never opened for it.
    val file = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.takeIf { it.scheme == "content" && it.authority?.startsWith(context.packageName) == false }
    val text = listOf(Intent.EXTRA_SUBJECT, Intent.EXTRA_TEXT).mapNotNull { intent.getCharSequenceExtra(it)?.toString()?.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n")
    val app = context.applicationContext
    return when {
        file != null && type.startsWith("image/") -> Shared(picture = pickedFile(app, file))
        file != null && "vcard" in type -> Shared(card = pickedFile(app, file))
        text.isNotEmpty() -> Shared(text = text.take(2000))
        else -> null
    }
}
