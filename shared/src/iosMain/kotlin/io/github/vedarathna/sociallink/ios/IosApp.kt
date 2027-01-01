@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.vedarathna.sociallink.ios

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.ComposeUIViewController
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.vedarathna.sociallink.AppContainer
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.platform.warn
import io.github.vedarathna.sociallink.platform.PickedFile
import io.github.vedarathna.sociallink.res.Res
import io.github.vedarathna.sociallink.ui.AppRoot
import io.github.vedarathna.sociallink.ui.Shared
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.today.wishText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okio.Path.Companion.toPath
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIDevice
import platform.UIKit.UIViewController

/** The app as iosApp/iosApp/SocialLinkApp.swift sees it. Every function is called on the main thread. */
object IosApp {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val reminders = IosReminders(scope)
    private val platform by lazy { IosPlatform(scope, reminders) }
    private val app: AppContainer by lazy {
        val folder = appDataDirectory()
        val prefs = Prefs(PreferenceDataStoreFactory.createWithPath { "$folder/settings.preferences_pb".toPath() }, NoVault, countryCode(platform.country))
        val repo = Repo(openDb("$folder/social-link.db").records(), prefs, Cloud(platform.google, ::deviceId, platform.http), OldAccount("", platform.http), scope)
        AppContainer(repo, scope, platform).also { reminders.app = it }
    }

    /** Where a notification, the widget or the icon's menu asked to go. */
    private var target by mutableStateOf<String?>(null)
    /** What another app left with its Share button. */
    private var shared by mutableStateOf<Shared?>(null)
    private var syncing: Job? = null

    /** Before the app has finished launching: iOS accepts these registrations only until then. */
    fun start() {
        runCatching { Keychain.clearAfterReinstall() }.onFailure { warn("Old keys not removed", it) }
        useIosWording()
        platform.crashes.watch(platform.version, UIDevice.currentDevice.let { it.systemName + " " + it.systemVersion })
        NotificationTaps.install(::tapped)
        BackgroundRefresh.register { val ok = app.repo.syncNow(); reminders.refresh(); ok }
        scope.launch { platform.learnNotifications() }
        app.start()
        if (NSProcessInfo.processInfo.environment["SOCIALLINK_SAMPLE"] == "1") scope.launch { showSample() }
        NSProcessInfo.processInfo.environment["SOCIALLINK_TAB"]?.let { target = it as String }
    }

    /** For the pictures that are taken of a test build: made-up people and no welcome. Never touches data that is there. */
    private suspend fun showSample() {
        if (app.repo.ready().contacts.isEmpty()) app.actions.addSample { name -> photoText(Res.readBytes("files/sample/$name.webp")) }
        app.repo.prefs.update { it.copy(welcomeDone = true) }
    }

    fun viewController(): UIViewController = ComposeUIViewController {
        AppRoot(app, target, { target = null }, shared, { shared = null })
    }

    fun open(url: String) { DeepLink.parse(url)?.let { target = it } }
    fun quickAction(type: String) { DeepLink.quickAction(type)?.let { target = it } }

    /** Changes from another phone come in when the app opens and every two minutes while it is open. */
    fun becameActive() {
        AppGroup.takeShared()?.let { s -> shared = Shared(s.text, s.image?.let { PickedFile("photo.jpg", it) }, s.vcard?.let { PickedFile("card.vcf", it.encodeToByteArray()) }) }
        scope.launch { platform.learnNotifications() }
        syncing?.cancel()
        syncing = scope.launch { while (true) { scope.launch { app.repo.syncNow() }.join(); delay(120_000) } }
    }

    fun enteredBackground() {
        syncing?.cancel()
        BackgroundRefresh.schedule()
        scope.launch { keepAlive { app.repo.syncNow(); reminders.refresh() } }
    }

    private suspend fun tapped(tap: NotificationTap) {
        val id = tap.target.substringAfter('/', "")
        val data = app.repo.ready()
        val event = if (tap.target.startsWith("event/")) data.event(id) else null
        when (tap.action) {
            NotificationAction.OPEN -> target = tap.target
            NotificationAction.CALL -> data.contact(id)?.let { c -> if (callPerson(app, c) != ContactResult.OPENED) target = tap.target }
            NotificationAction.WISH -> data.contact(id)?.let { c -> if (whatsApp(app, c, wishText(tap.dateKey, c.first, app.repo.phone.first())) != ContactResult.OPENED) target = tap.target }
            NotificationAction.DONE -> if (event != null) app.actions.remindDone(event) else if (tap.doneKey.isNotEmpty()) app.actions.reminderDone(tap.doneKey)
            NotificationAction.TOMORROW -> if (event != null) app.actions.remindTomorrow(event)
            NotificationAction.LATER -> app.actions.catchUpLater(id)
        }
        // iOS may stop the app right after this, so what was planned is changed now and not a moment later.
        if (tap.action != NotificationAction.OPEN) reminders.refresh()
    }
}
