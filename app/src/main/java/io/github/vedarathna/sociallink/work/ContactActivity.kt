package io.github.vedarathna.sociallink.work

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.lifecycleScope
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.ui.kit.ContactResult
import io.github.vedarathna.sociallink.ui.kit.callPerson
import io.github.vedarathna.sociallink.ui.kit.text
import io.github.vedarathna.sociallink.ui.kit.whatsApp
import io.github.vedarathna.sociallink.ui.today.wishText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Has no screen of its own. Notifications and the widget start it to open the dialler or WhatsApp,
 * because Android does not let a background receiver open another app.
 */
class ContactActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = containerOf(this)
        val id = intent.getStringExtra(ID)
        if (app == null || id == null || savedInstanceState != null) return finish()
        if (intent.hasExtra(NOTIFICATION)) NotificationManagerCompat.from(this).cancel(intent.getIntExtra(NOTIFICATION, 0))
        lifecycleScope.launch {
            val c = app.repo.ready().contact(id)
            if (c != null) {
                val date = intent.getStringExtra(DATE)
                val result = if (date == null) callPerson(app, c)
                else whatsApp(app, c, wishText(date, c.first, app.repo.phone.first()))
                val problem = when (result) { ContactResult.OPENED -> null; ContactResult.NO_APP -> Res.string.no_app; ContactResult.UNCLEAR_NUMBER -> Res.string.unclear_number }
                if (problem != null) Toast.makeText(applicationContext, text(problem), Toast.LENGTH_LONG).show()
            }
            finish()
        }
    }

    companion object {
        private const val ID = "id"
        private const val DATE = "date"
        private const val NOTIFICATION = "notification"

        private fun intent(context: Context, what: String, id: String, notification: Int?) =
            Intent(context, ContactActivity::class.java).setData(Uri.fromParts("sociallink", "$what/$id", null)).putExtra(ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
                .apply { if (notification != null) putExtra(NOTIFICATION, notification) }

        fun call(context: Context, contactId: String, notification: Int? = null) = intent(context, "call", contactId, notification)
        fun wish(context: Context, contactId: String, dateKey: String, notification: Int? = null) =
            intent(context, "wish", contactId, notification).putExtra(DATE, dateKey)
    }
}
