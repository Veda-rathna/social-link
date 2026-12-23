package io.github.vedarathna.sociallink.work

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import io.github.vedarathna.sociallink.AppContainer
import io.github.vedarathna.sociallink.data.Event
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.ui.kit.exactAlarmsAllowed
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalTime
import java.time.ZoneId

/** When a reminder with a time is due. Null when it has no time, is done, or is not a reminder. */
fun reminderTime(e: Event, zone: ZoneId): Long? {
    if (!e.reminder || e.status.isNotEmpty() || e.date == null || e.time.isEmpty()) return null
    return runCatching { e.date.atTime(LocalTime.parse(e.time)).atZone(zone).toInstant().toEpochMilli() }.getOrNull()
}

/** What to show now, and when to look again. [shownUntil] is the last moment that was already handled. */
class ReminderPlan(val now: List<Event>, val next: Long?)

fun reminderPlan(data: Snapshot, zone: ZoneId, shownUntil: Long, now: Long): ReminderPlan {
    val timed = data.events.mapNotNull { e -> reminderTime(e, zone)?.let { it to e } }
    // After a day without power, older ones are left to Today and the morning summary.
    val from = maxOf(shownUntil, now - 12 * 3600_000L)
    return ReminderPlan(timed.filter { it.first > from && it.first <= now }.map { it.second }, timed.map { it.first }.filter { it > now }.minOrNull())
}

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
        val plan = reminderPlan(data, ZoneId.systemDefault(), store.getLong("shownUntil", now), now)
        store.edit().putLong("shownUntil", now).apply()
        alarms.cancel(intent)
        if (!phone.welcomeDone || !phone.remindersOn) return@withLock
        plan.now.forEach { Notifications.remind(context, it, data.names(it.people), phone) }
        val next = plan.next ?: return@withLock
        if (exactAlarmsAllowed(context)) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, intent)
        // The shortest window Android gives without that permission.
        else alarms.setWindow(AlarmManager.RTC_WAKEUP, next, 10 * 60_000L, intent)
    }
}
