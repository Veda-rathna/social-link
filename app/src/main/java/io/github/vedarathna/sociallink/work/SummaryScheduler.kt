package io.github.vedarathna.sociallink.work

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import io.github.vedarathna.sociallink.AppContainer
import io.github.vedarathna.sociallink.data.PhoneSettings
import io.github.vedarathna.sociallink.rules.Rules
import io.github.vedarathna.sociallink.time.*
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDateTime

/** Inexact alarms: the morning summary, and a widget refresh just after midnight. */
internal object SummaryScheduler {
    const val SUMMARY = "summary"
    const val MIDNIGHT = "midnight"

    private fun store(context: Context) = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    private fun intent(context: Context, action: String) = PendingIntent.getBroadcast(
        context, 0, Intent(context, SummaryReceiver::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun schedule(context: Context, phone: PhoneSettings, now: LocalDateTime = localTimeOf(nowMillis())) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        if (!phone.remindersOn) {
            alarms.cancel(intent(context, SUMMARY)); store(context).edit().remove("pending").apply(); return
        }
        val time = alarmTime(now, phone.summaryMinute, store(context).getLong("pending", 0).takeIf { it > 0 })
        store(context).edit().putLong("pending", time).apply()
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, intent(context, SUMMARY))
    }

    fun scheduleMidnight(context: Context, now: LocalDateTime = localTimeOf(nowMillis())) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val time = now.date.plusDays(1).startMillis() + 5000
        // Not a wake-up alarm: a sleeping phone shows no widget.
        alarms.setAndAllowWhileIdle(AlarmManager.RTC, time, intent(context, MIDNIGHT))
    }

    /** The alarm went off: notify once for the day. */
    suspend fun fire(context: Context, app: AppContainer) {
        store(context).edit().remove("pending").apply()
        val data = app.repo.ready()
        val phone = app.repo.phone.first()
        schedule(context, phone)
        val today = app.today()
        if (!phone.remindersOn || !phone.welcomeDone || !Notifications.allowed(context)) return
        if (store(context).getString("lastDay", null) == today.toString()) return
        val summary = buildSummary(Rules(data, today)) ?: return
        Notifications.post(context, summary, phone)
        store(context).edit().putString("lastDay", today.toString()).apply()
    }
}
