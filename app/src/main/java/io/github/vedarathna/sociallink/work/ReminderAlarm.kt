package io.github.vedarathna.sociallink.work

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import io.github.vedarathna.sociallink.AppContainer
import io.github.vedarathna.sociallink.platform.Permission
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone

/** Notifies about reminders whose time has come, then sets one alarm for the next. Safe to call at any time. */
internal object ReminderAlarm {
    const val ACTION = "reminder"
    private val lock = Mutex()

    suspend fun update(context: Context, app: AppContainer) = lock.withLock {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return@withLock
        val store = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        val intent = PendingIntent.getBroadcast(context, 0, Intent(context, SummaryReceiver::class.java).setAction(ACTION), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val phone = app.repo.phone.first()
        val data = app.repo.ready()
        val now = System.currentTimeMillis()
        val plan = reminderPlan(data, TimeZone.currentSystemDefault(), store.getLong("shownUntil", now), now)
        store.edit().putLong("shownUntil", now).apply()
        alarms.cancel(intent)
        if (!phone.welcomeDone || !phone.remindersOn) return@withLock
        plan.now.forEach { Notifications.remind(context, it, data.names(it.people), phone) }
        val next = plan.next ?: return@withLock
        if (app.platform.allowed(Permission.EXACT_TIME)) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, intent)
        // The shortest window Android gives without that permission.
        else alarms.setWindow(AlarmManager.RTC_WAKEUP, next, 10 * 60_000L, intent)
    }
}
