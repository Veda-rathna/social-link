package io.github.vedarathna.sociallink.work

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.vedarathna.sociallink.MainActivity
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.Event
import io.github.vedarathna.sociallink.data.PhoneSettings
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.ui.kit.text
import org.jetbrains.compose.resources.StringResource

internal object Notifications {
    const val DATES = "dates"
    const val EVENTS = "events"
    const val CATCH_UP = "catchup"
    const val REMINDERS = "reminders"
    private const val GROUP = "today"
    private const val GROUP_ID = 1
    private const val SUMMARY_ID = 2
    private const val TEST_ID = 3
    private const val PERSON_ID = 4
    private const val BIRTHDAY_ID = 100
    private const val REMINDER_ID = 1000

    fun channels(context: Context) {
        val m = context.getSystemService(NotificationManager::class.java) ?: return
        m.createNotificationChannels(listOf(DATES to Res.string.channel_dates, EVENTS to Res.string.channel_events, REMINDERS to Res.string.channel_reminders, CATCH_UP to Res.string.channel_catchup)
            .map { NotificationChannel(it.first, text(it.second), if (it.first == REMINDERS) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT) })
    }

    fun allowed(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun cancelAll(context: Context) = NotificationManagerCompat.from(context).cancelAll()

    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    private fun openApp(context: Context, target: String): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).setData(Uri.parse("sociallink://open/$target")).putExtra(MainActivity.TARGET, target)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        FLAGS,
    )

    private fun contactAction(context: Context, label: StringResource, intent: Intent) =
        NotificationCompat.Action(0, text(label), PendingIntent.getActivity(context, 0, intent, FLAGS))

    private fun receiverAction(context: Context, label: StringResource, intent: Intent) =
        NotificationCompat.Action(0, text(label), PendingIntent.getBroadcast(context, 0, intent, FLAGS))

    /** [count] is all a locked phone shows when names are hidden. */
    private fun builder(context: Context, phone: PhoneSettings, channel: String, count: Int, title: String, text: String?): NotificationCompat.Builder {
        val b = NotificationCompat.Builder(context, channel).setSmallIcon(R.drawable.ic_notification).setContentTitle(title).setContentText(text)
            .setAutoCancel(true).setCategory(Notification.CATEGORY_REMINDER)
        if (phone.namesOnLockScreen) return b.setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        val hidden = NotificationCompat.Builder(context, channel).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(text(Res.plurals.private_count, count, count)).build()
        return b.setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(hidden)
    }

    @SuppressLint("MissingPermission")
    fun post(context: Context, summary: Summary, phone: PhoneSettings) {
        if (!allowed(context)) return
        channels(context)
        val manager = NotificationManagerCompat.from(context)
        val children = summary.birthdays.isNotEmpty() || summary.person != null
        val count = summary.lines.size.coerceAtLeast(1)
        fun send(id: Int, b: NotificationCompat.Builder) =
            manager.notify(id, b.setGroup(GROUP).setGroupAlertBehavior(if (id == GROUP_ID || !children) NotificationCompat.GROUP_ALERT_ALL else NotificationCompat.GROUP_ALERT_SUMMARY).build())

        if (summary.lines.isNotEmpty()) {
            val title = summary.lines.singleOrNull() ?: text(Res.plurals.things_today, count, count)
            val text = if (summary.lines.size == 1) null else summary.lines.first()
            val channel = when { summary.birthdays.isNotEmpty() -> DATES; summary.person != null -> CATCH_UP; else -> EVENTS }
            fun lines() = builder(context, phone, channel, count, title, text).setContentIntent(openApp(context, "today")).apply {
                if (summary.lines.size > 1) setStyle(NotificationCompat.InboxStyle().also { s -> summary.lines.forEach(s::addLine) })
                else setStyle(NotificationCompat.BigTextStyle())
            }
            // The list is its own notification, because Android hides the text of a group's header.
            send(SUMMARY_ID, lines())
            if (children) send(GROUP_ID, lines().setGroupSummary(true))
        }
        for ((i, d) in summary.birthdays.withIndex()) {
            val c = d.contact
            val id = BIRTHDAY_ID + i
            val b = builder(context, phone, DATES, 1, text(Res.string.notify_birthday, c.name), null).setContentIntent(openApp(context, "person/" + c.id))
            if (c.phone.isNotBlank()) b.addAction(contactAction(context, Res.string.send_wish, ContactActivity.wish(context, c.id, d.date.key, id)))
            b.addAction(receiverAction(context, Res.string.done, ActionReceiver.done(context, d.key, id)))
            send(id, b)
        }
        summary.person?.let { p ->
            val c = p.contact
            val b = builder(context, phone, CATCH_UP, 1, text(Res.string.notify_catchup, c.name),
                p.daysSince?.let { text(Res.plurals.last_talked, it, it) } ?: text(Res.string.no_talk))
                .setContentIntent(openApp(context, "person/" + c.id))
            if (c.phone.isNotBlank()) b.addAction(contactAction(context, Res.string.call, ContactActivity.call(context, c.id, PERSON_ID)))
            b.addAction(receiverAction(context, Res.string.later, ActionReceiver.later(context, c.id, PERSON_ID)))
            send(PERSON_ID, b)
        }
    }

    /** One reminder whose time has come. */
    @SuppressLint("MissingPermission")
    fun remind(context: Context, e: Event, who: String, phone: PhoneSettings) {
        if (!allowed(context)) return
        channels(context)
        val id = REMINDER_ID + (e.id.hashCode() and 0xFFFFF)
        val b = builder(context, phone, REMINDERS, 1, e.title, who.ifEmpty { null }).setContentIntent(openApp(context, "event/" + e.id)).setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(receiverAction(context, Res.string.done, ActionReceiver.remindDone(context, e.id, id)))
            .addAction(receiverAction(context, Res.string.tomorrow, ActionReceiver.remindTomorrow(context, e.id, id)))
        NotificationManagerCompat.from(context).notify(id, b.build())
    }

    @SuppressLint("MissingPermission")
    fun test(context: Context) {
        channels(context)
        if (!allowed(context)) return
        NotificationManagerCompat.from(context).notify(
            TEST_ID,
            NotificationCompat.Builder(context, DATES).setSmallIcon(R.drawable.ic_notification).setContentTitle(text(Res.string.test_title))
                .setContentText(text(Res.string.test_text)).setContentIntent(openApp(context, "today")).setAutoCancel(true).build(),
        )
    }
}
