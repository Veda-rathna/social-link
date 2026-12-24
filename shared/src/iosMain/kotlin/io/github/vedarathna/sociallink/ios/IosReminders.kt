package io.github.vedarathna.sociallink.ios

import io.github.vedarathna.sociallink.AppContainer
import io.github.vedarathna.sociallink.platform.Reminders
import io.github.vedarathna.sociallink.platform.warn
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.time.dateToday
import io.github.vedarathna.sociallink.time.timeNow
import io.github.vedarathna.sociallink.ui.kit.text
import io.github.vedarathna.sociallink.work.CalendarSync
import io.github.vedarathna.sociallink.work.notificationsAhead
import io.github.vedarathna.sociallink.work.widgetAhead
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime
import platform.Foundation.NSNotificationCenter

/** Keeps the planned notifications, the widget and the calendar in line with the data. */
class IosReminders(private val scope: CoroutineScope) : Reminders {
    lateinit var app: AppContainer
    private var job: Job? = null

    override fun start() {
        Notifications.registerCategories(NotificationLabels(text(Res.string.send_wish), text(Res.string.done), text(Res.string.call), text(Res.string.later), text(Res.string.tomorrow), text(Res.string.app_name)))
        soon()
    }
    override fun dataChanged() = soon()
    override fun synced() = soon()
    override fun settingsChanged() = soon()
    override fun test() { scope.launch { Notifications.test(text(Res.string.test_title), text(Res.string.test_text)) } }

    /** Waits a moment, so that several changes in a row count as one. Work that has begun is never cut off. */
    private fun soon() {
        job?.cancel()
        job = scope.launch { delay(700); scope.launch { refresh() } }
    }

    /** Also called when the app is left or woken in the background, because the days have to move on. */
    suspend fun refresh() {
        try {
            val data = app.repo.ready()
            val phone = app.repo.phone.first()
            withContext(Dispatchers.Default) {
                // Clearing the phone must not leave names behind.
                if (!phone.welcomeDone) Notifications.cancelAll()
                else Notifications.apply(notificationsAhead(data, phone, LocalDateTime(dateToday(), timeNow())))
                if (AppGroup.writeWidget(widgetAhead(data, phone, dateToday()))) withContext(Dispatchers.Main) {
                    // Heard in SocialLinkApp.swift, because only Swift can redraw a widget.
                    NSNotificationCenter.defaultCenter.postNotificationName("io.github.vedarathna.sociallink.widgetChanged", null)
                }
            }
            CalendarSync.run(app)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            warn("Reminders not updated", e)
        }
    }
}
