package io.github.vedarathna.sociallink.work

import android.content.Context
import android.util.Log
import androidx.glance.appwidget.updateAll
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import io.github.vedarathna.sociallink.App
import io.github.vedarathna.sociallink.AppContainer
import io.github.vedarathna.sociallink.widget.TodayWidget
import io.github.vedarathna.sociallink.widget.WidgetRefresh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/** Null outside the real app, for example in tests. */
internal fun containerOf(context: Context): AppContainer? = (context.applicationContext as? App)?.container

/** Keeps sync, reminders and the widget up to date. */
object Background {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var widgetJob: Job? = null
    private var calendarJob: Job? = null
    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** The app started: schedule the regular sync and the next morning summary. */
    fun start(context: Context) {
        val app = containerOf(context) ?: return
        work(context) {
            enqueueUniquePeriodicWork("sync", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<SyncWorker>(6, TimeUnit.HOURS).setConstraints(online).build())
        }
        Notifications.channels(context)
        scope.launch { reschedule(context, app) }
        updateWidget(context)
        updateCalendar(context, app)
    }

    /** A record changed on the phone: send it when there is a connection, and refresh reminders and the widget. */
    fun dataChanged(context: Context) {
        val app = containerOf(context) ?: return
        // The open app sends it within seconds. This is for when that fails or the app is closed first.
        work(context) {
            enqueueUniqueWork(
                "send", ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(online).setInitialDelay(20, TimeUnit.SECONDS)
                    .setInputData(workDataOf(SyncWorker.ONLY_WAITING to true))
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build(),
            )
        }
        // Clearing the phone must not leave names behind.
        scope.launch { if (!app.repo.phone.first().welcomeDone) Notifications.cancelAll(context); ReminderAlarm.update(context, app) }
        updateWidget(context)
        updateCalendar(context, app)
    }

    /** New data came from Google Drive: refresh reminders and the widget. */
    fun synced(context: Context) {
        val app = containerOf(context) ?: return
        scope.launch { reschedule(context, app) }
        updateWidget(context)
        updateCalendar(context, app)
    }

    /** A reminder setting changed: move the morning summary. */
    fun settingsChanged(context: Context) {
        val app = containerOf(context) ?: return
        scope.launch { reschedule(context, app) }
        updateWidget(context)
    }

    /** Posts a test notification now. */
    fun sendTest(context: Context) = Notifications.test(context)

    internal suspend fun reschedule(context: Context, app: AppContainer) {
        SummaryScheduler.schedule(context, app.repo.phone.first())
        SummaryScheduler.scheduleMidnight(context)
        ReminderAlarm.update(context, app)
    }

    internal suspend fun refreshWidget(context: Context) {
        WidgetRefresh.now()
        runCatching { TodayWidget().updateAll(context.applicationContext) }.onFailure { Log.w("SocialLink", "Widget not updated", it) }
    }

    /** Waits a moment, so that several changes in a row redraw the widget once. */
    @Synchronized
    private fun updateWidget(context: Context) {
        widgetJob?.cancel()
        widgetJob = scope.launch { delay(500); refreshWidget(context) }
    }

    /** Writes birthdays and events to the phone's calendar a moment after the last change, if the user wants that. */
    @Synchronized
    fun updateCalendar(context: Context, app: AppContainer) {
        calendarJob?.cancel()
        calendarJob = scope.launch { delay(2000); scope.launch { CalendarSync.run(context, app) } }
    }

    private fun work(context: Context, block: WorkManager.() -> Unit) {
        runCatching { WorkManager.getInstance(context.applicationContext).block() }.onFailure { Log.w("SocialLink", "Work not scheduled", it) }
    }
}
