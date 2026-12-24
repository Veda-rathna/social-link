@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.vedarathna.sociallink.ios

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.ComposeUIViewController
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.vedarathna.sociallink.AppContainer
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.platform.warn
import io.github.vedarathna.sociallink.rules.whatsAppNumber
import io.github.vedarathna.sociallink.time.nowMillis
import io.github.vedarathna.sociallink.ui.today.wishText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okio.Path.Companion.toPath
import platform.Foundation.NSProcessInfo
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
    private var shared by mutableStateOf<SharedContent?>(null)
    private var syncing: Job? = null

    /** Before the app has finished launching: iOS accepts these registrations only until then. */
    fun start() {
        runCatching { Keychain.clearAfterReinstall() }.onFailure { warn("Old keys not removed", it) }
        NotificationTaps.install(::tapped)
        BackgroundRefresh.register { val ok = app.repo.syncNow(); reminders.refresh(); ok }
        scope.launch { platform.learnNotifications() }
        app.start()
        if (NSProcessInfo.processInfo.environment["SOCIALLINK_SAMPLE"] == "1") scope.launch { showSample() }
        NSProcessInfo.processInfo.environment["SOCIALLINK_TAB"]?.let { target = it as String }
    }

    /** For the pictures that are taken of a test build: made-up people and no welcome. Never touches data that is there. */
    private suspend fun showSample() {
        if (app.repo.ready().contacts.isEmpty()) app.actions.addSample()
        app.repo.prefs.update { it.copy(welcomeDone = true) }
    }

    /** A plain test screen, until the shared screens are here. */
    fun viewController(): UIViewController = ComposeUIViewController {
        val data by app.repo.snapshot.collectAsState()
        BasicText("Social Link\n${target ?: "no target"}\n\n" + data?.contacts?.joinToString("\n") { it.name }.orEmpty(), Modifier.background(Color.White).safeDrawingPadding().fillMaxSize())
    }

    fun open(url: String) { DeepLink.parse(url)?.let { target = it } }
    fun quickAction(type: String) { DeepLink.quickAction(type)?.let { target = it } }

    /** Changes from another phone come in when the app opens and every two minutes while it is open. */
    fun becameActive() {
        AppGroup.takeShared()?.let { shared = it }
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
            NotificationAction.CALL -> data.contact(id)?.let { c -> if (platform.open("tel:" + c.phone)) ask(c, "call") else target = tap.target }
            NotificationAction.WISH -> data.contact(id)?.let { c ->
                val number = whatsAppNumber(c.phone, app.repo.phone.first().countryCode)
                if (number != null && Open.whatsApp(number, wishText(tap.dateKey, c.first))) ask(c, "message") else target = tap.target
            }
            NotificationAction.DONE -> if (event != null) app.actions.remindDone(event) else if (tap.doneKey.isNotEmpty()) app.actions.reminderDone(tap.doneKey)
            NotificationAction.TOMORROW -> if (event != null) app.actions.remindTomorrow(event)
            NotificationAction.LATER -> app.actions.catchUpLater(id)
        }
        // iOS may stop the app right after this, so what was planned is changed now and not a moment later.
        if (tap.action != NotificationAction.OPEN) reminders.refresh()
    }

    /** Afterwards the app asks "Did you talk?". */
    private suspend fun ask(c: Contact, type: String) = app.repo.prefs.update { it.copy(askAbout = c.id, askType = type, askAt = nowMillis()) }
}
