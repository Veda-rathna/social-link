package io.github.vedarathna.sociallink

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import io.github.vedarathna.sociallink.data.Cloud
import io.github.vedarathna.sociallink.data.OldAccount
import io.github.vedarathna.sociallink.data.Prefs
import io.github.vedarathna.sociallink.data.Repo
import io.github.vedarathna.sociallink.data.countryCode
import io.github.vedarathna.sociallink.data.openDb
import io.github.vedarathna.sociallink.device.AndroidPlatform
import io.github.vedarathna.sociallink.device.KeystoreVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import java.util.UUID

private val Context.store by preferencesDataStore("phone")

class App : Application() {
    val container: AppContainer by lazy {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val platform = AndroidPlatform(this)
        val prefs = Prefs(store, KeystoreVault, countryCode(platform.country))
        AppContainer(Repo(openDb(this).records(), prefs, Cloud(platform.google, ::deviceName, platform.http), OldAccount(BuildConfig.OLD_SERVER, platform.http), scope), scope, platform)
    }

    /** A random name for this phone, for DriveCopy. It is kept where Android never copies it to another phone. */
    private fun deviceName(): String {
        val file = File(noBackupFilesDir, "device")
        return runCatching { file.readText() }.getOrNull()?.ifBlank { null } ?: UUID.randomUUID().toString().also { file.writeText(it) }
    }

    override fun onCreate() { super.onCreate(); container.platform.crashes?.watch(BuildConfig.VERSION_NAME, "Android ${android.os.Build.VERSION.RELEASE}"); container.start() }
}

val Context.container: AppContainer get() = (applicationContext as App).container
