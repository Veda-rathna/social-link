package io.github.vedarathna.sociallink

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import io.github.vedarathna.sociallink.data.Actions
import io.github.vedarathna.sociallink.data.Api
import io.github.vedarathna.sociallink.data.AppDb
import io.github.vedarathna.sociallink.data.Done
import io.github.vedarathna.sociallink.data.Prefs
import io.github.vedarathna.sociallink.data.Repo
import java.time.LocalDate
import java.time.LocalTime

/** Builds and holds the parts of the app. Tests make their own with a fake server and a fixed date. */
class AppContainer(val repo: Repo, val scope: CoroutineScope, val today: () -> LocalDate = LocalDate::now, now: () -> LocalTime = LocalTime::now) {
    val actions = Actions(repo, today, now)
    /** Runs an action that must finish even if the screen closes. */
    fun run(then: (Done) -> Unit = {}, block: suspend Actions.() -> Done) { scope.launch { then(actions.block()) } }
}

class App : Application() {
    val container: AppContainer by lazy {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val prefs = Prefs(this)
        val repo = Repo(AppDb.open(this).records(), prefs, Api(BuildConfig.SERVER_URL, prefs::token), scope)
        AppContainer(repo, scope)
    }

    override fun onCreate() {
        super.onCreate()
        val c = container
        // Send now while the app is open. The background work sends it later when there is no connection.
        c.repo.onChange = { c.repo.syncSoon(); io.github.vedarathna.sociallink.work.Background.dataChanged(this) }
        c.repo.onSynced = { io.github.vedarathna.sociallink.work.Background.synced(this) }
        c.repo.beforeSignOut = { io.github.vedarathna.sociallink.work.CalendarSync.leave(this, c) }
        c.scope.launch { c.repo.load(); io.github.vedarathna.sociallink.work.Background.start(this@App) }
    }
}

val Context.container: AppContainer get() = (applicationContext as App).container
