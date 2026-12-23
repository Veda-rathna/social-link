package io.github.vedarathna.sociallink

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import io.github.vedarathna.sociallink.data.Actions
import io.github.vedarathna.sociallink.data.AppDb
import io.github.vedarathna.sociallink.data.Cloud
import io.github.vedarathna.sociallink.data.Done
import io.github.vedarathna.sociallink.data.OldAccount
import io.github.vedarathna.sociallink.data.PlayGoogleAccess
import io.github.vedarathna.sociallink.data.Prefs
import io.github.vedarathna.sociallink.data.Repo
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/** Builds and holds the parts of the app. Tests make their own with their own Google Drive and a fixed date. */
class AppContainer(val repo: Repo, val scope: CoroutineScope, val today: () -> LocalDate = LocalDate::now, now: () -> LocalTime = LocalTime::now) {
    val actions = Actions(repo, today, now)
    /** Runs an action that must finish even if the screen closes. */
    fun run(then: (Done) -> Unit = {}, block: suspend Actions.() -> Done) { scope.launch { then(actions.block()) } }
}

class App : Application() {
    val container: AppContainer by lazy {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val prefs = Prefs(this)
        val repo = Repo(AppDb.open(this).records(), prefs, Cloud(PlayGoogleAccess(this), ::deviceName), OldAccount(BuildConfig.OLD_SERVER), scope)
        AppContainer(repo, scope)
    }

    /** A random name for this phone, for DriveCopy. It is kept where Android never copies it to another phone. */
    private fun deviceName(): String {
        val file = java.io.File(noBackupFilesDir, "device")
        return runCatching { file.readText() }.getOrNull()?.ifBlank { null } ?: UUID.randomUUID().toString().also { file.writeText(it) }
    }

    override fun onCreate() {
        super.onCreate()
        val c = container
        // Goes to Google Drive now while the app is open, if it is connected. The background work does it later when there is no connection.
        c.repo.onChange = { c.repo.syncSoon(); io.github.vedarathna.sociallink.work.Background.dataChanged(this) }
        c.repo.onSynced = { io.github.vedarathna.sociallink.work.Background.synced(this) }
        c.repo.beforeClear = { io.github.vedarathna.sociallink.work.CalendarSync.leave(this, c) }
        c.scope.launch { c.repo.load(); io.github.vedarathna.sociallink.work.Background.start(this@App) }
    }
}

val Context.container: AppContainer get() = (applicationContext as App).container
