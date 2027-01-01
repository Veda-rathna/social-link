package io.github.vedarathna.sociallink

import io.github.vedarathna.sociallink.data.Actions
import io.github.vedarathna.sociallink.data.Done
import io.github.vedarathna.sociallink.data.NetError
import io.github.vedarathna.sociallink.data.Repo
import io.github.vedarathna.sociallink.platform.Platform
import io.github.vedarathna.sociallink.time.dateToday
import io.github.vedarathna.sociallink.time.timeNow
import io.github.vedarathna.sociallink.work.AppLock
import io.github.vedarathna.sociallink.work.CalendarSync
import io.github.vedarathna.sociallink.work.Together
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** [tries] and [done] count how often connecting Google Drive was started, and how often it worked. [error] says why the last one did not. */
data class Connecting(val tries: Int = 0, val done: Int = 0, val busy: Boolean = false, val error: String? = null)

/**
 * Builds and holds the parts of the app. Tests make their own with their own Google Drive and a fixed date.
 * [scope] lives as long as the app and runs on the main thread.
 */
class AppContainer(val repo: Repo, val scope: CoroutineScope, val platform: Platform, val today: () -> LocalDate = { dateToday() }, now: () -> LocalTime = { timeNow() }) {
    val actions = Actions(repo, today, now)
    val lock = AppLock(repo.prefs)
    /** Working together with Lifora. Null when this version does not. */
    val together = platform.tie?.let { Together(this, it) }?.also { repo.afterSync = it::run }
    private val _connecting = MutableStateFlow(Connecting())
    /** How connecting Google Drive goes. It is kept here because Google's page may outlive the screen that opened it. */
    val connecting: StateFlow<Connecting> = _connecting

    /** Shows Google's page and gets the data in step. [email] = the account to use again, null = the person picks one. */
    fun connect(email: String?) {
        if (_connecting.value.busy) return
        _connecting.update { Connecting(it.tries + 1, it.done, busy = true) }
        scope.launch {
            try { repo.connect(repo.cloud.google.connect(email)); _connecting.update { it.copy(done = it.done + 1) } }
            catch (e: NetError) { _connecting.update { it.copy(error = if (e.status == NetError.CANCELLED) null else e.message) } }
            finally { _connecting.update { it.copy(busy = false) } }
        }
    }

    /** Runs an action that must finish even if the screen closes. */
    fun run(then: (Done) -> Unit = {}, block: suspend Actions.() -> Done) { scope.launch { then(actions.block()) } }

    /** Call once when the app starts: opens the data, and keeps Google Drive, reminders and calendars up to date with it. */
    fun start() {
        // Goes to Google Drive now while the app is open, if it is connected. Work in the background does it later when there is no connection.
        repo.onChange = { repo.syncSoon(); platform.reminders.dataChanged() }
        repo.onSynced = { platform.reminders.synced() }
        repo.beforeClear = { CalendarSync.leave(this); platform.clear() }
        scope.launch { repo.load(); together?.open(); actions.topUp(); platform.reminders.start() }
    }
}
