package io.github.vedarathna.sociallink.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import io.github.vedarathna.sociallink.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Keeps the process alive until [block] has finished. */
private fun BroadcastReceiver.background(context: Context, block: suspend (AppContainer) -> Unit) {
    val app = containerOf(context) ?: return
    val pending = goAsync()
    CoroutineScope(Dispatchers.Default).launch {
        try { block(app) } catch (e: Exception) { Log.w("SocialLink", "Background work failed", e) } finally { pending?.finish() }
    }
}

class SummaryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = background(context) { app ->
        if (intent.action == ReminderAlarm.ACTION) ReminderAlarm.update(context, app)
        else if (intent.action == SummaryScheduler.MIDNIGHT) {
            SummaryScheduler.scheduleMidnight(context)
            Background.refreshWidget(context)
        } else SummaryScheduler.fire(context, app)
    }
}

/** After a restart, a clock or time zone change, or an update of the app, alarms have to be set again. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = background(context) { app ->
        app.repo.ready()
        Background.reschedule(context, app)
        Background.refreshWidget(context)
    }
}

/** "Done", "Later" and "Tomorrow" on a notification. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        NotificationManagerCompat.from(context).cancel(intent.getIntExtra(NOTIFICATION, 0))
        background(context) { app ->
            val id = intent.getStringExtra(ID) ?: return@background
            val reminder = app.repo.ready().event(id)
            when (intent.action) { REMIND_DONE -> reminder?.let { app.actions.remindDone(it) }; REMIND_TOMORROW -> reminder?.let { app.actions.remindTomorrow(it) }; DONE -> app.actions.reminderDone(id); LATER -> app.actions.catchUpLater(id) }
        }
    }

    companion object {
        const val DONE = "done"
        const val LATER = "later"
        const val REMIND_DONE = "remindDone"
        const val REMIND_TOMORROW = "remindTomorrow"
        private const val ID = "id"
        private const val NOTIFICATION = "notification"

        private fun intent(context: Context, action: String, id: String, notification: Int) =
            Intent(context, ActionReceiver::class.java).setAction(action).setData(Uri.fromParts("sociallink", "$action/$id", null))
                .putExtra(ID, id).putExtra(NOTIFICATION, notification)

        fun done(context: Context, key: String, notification: Int) = intent(context, DONE, key, notification)
        fun remindDone(context: Context, eventId: String, notification: Int) = intent(context, REMIND_DONE, eventId, notification)
        fun remindTomorrow(context: Context, eventId: String, notification: Int) = intent(context, REMIND_TOMORROW, eventId, notification)
        fun later(context: Context, contactId: String, notification: Int) = intent(context, LATER, contactId, notification)
    }
}
