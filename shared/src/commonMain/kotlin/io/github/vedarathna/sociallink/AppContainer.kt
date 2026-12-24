package io.github.vedarathna.sociallink

import io.github.vedarathna.sociallink.data.Actions
import io.github.vedarathna.sociallink.data.Done
import io.github.vedarathna.sociallink.data.Repo
import io.github.vedarathna.sociallink.platform.Platform
import io.github.vedarathna.sociallink.time.dateToday
import io.github.vedarathna.sociallink.time.timeNow
import io.github.vedarathna.sociallink.work.CalendarSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * Builds and holds the parts of the app. Tests make their own with their own Google Drive and a fixed date.
 * [scope] lives as long as the app and runs on the main thread.
 */
class AppContainer(val repo: Repo, val scope: CoroutineScope, val platform: Platform, val today: () -> LocalDate = { dateToday() }, now: () -> LocalTime = { timeNow() }) {
    val actions = Actions(repo, today, now)
    /** Runs an action that must finish even if the screen closes. */
    fun run(then: (Done) -> Unit = {}, block: suspend Actions.() -> Done) { scope.launch { then(actions.block()) } }

    /** Call once when the app starts: opens the data, and keeps Google Drive, reminders and calendars up to date with it. */
    fun start() {
        // Goes to Google Drive now while the app is open, if it is connected. Work in the background does it later when there is no connection.
        repo.onChange = { repo.syncSoon(); platform.reminders.dataChanged() }
        repo.onSynced = { platform.reminders.synced() }
        repo.beforeClear = { CalendarSync.leave(this); platform.clear() }
        scope.launch { repo.load(); platform.reminders.start() }
    }
}
