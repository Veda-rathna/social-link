package io.github.vedarathna.sociallink.device

import android.Manifest
import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.telephony.TelephonyManager
import io.github.vedarathna.sociallink.BuildConfig
import io.github.vedarathna.sociallink.data.GoogleAccess
import io.github.vedarathna.sociallink.data.Http
import io.github.vedarathna.sociallink.data.OkHttp
import io.github.vedarathna.sociallink.data.PhoneBook
import io.github.vedarathna.sociallink.data.PhoneCalendar
import io.github.vedarathna.sociallink.platform.CrashFile
import io.github.vedarathna.sociallink.platform.DeviceLock
import io.github.vedarathna.sociallink.platform.Features
import io.github.vedarathna.sociallink.platform.Permission
import io.github.vedarathna.sociallink.platform.Pickers
import io.github.vedarathna.sociallink.platform.Platform
import io.github.vedarathna.sociallink.platform.Reminders
import io.github.vedarathna.sociallink.platform.SettingsPage
import io.github.vedarathna.sociallink.platform.Tie
import io.github.vedarathna.sociallink.work.Background
import io.github.vedarathna.sociallink.work.Notifications
import java.util.Locale

/** What the shared app can use on an Android phone. Tests put their own parts here. */
class AndroidPlatform(
    private val context: Context,
    override val http: Http = OkHttp(),
    override val google: GoogleAccess = PlayGoogleAccess(context),
    override val contacts: PhoneBook = AndroidContacts(context),
    override val calendar: PhoneCalendar = AndroidCalendar(context),
    override val features: Features = Features(contactsPicker = Build.VERSION.SDK_INT >= 37),
    override val tie: Tie? = if (BuildConfig.TOGETHER) Tie.TEST else null,
) : Platform {
    override val version: String = BuildConfig.VERSION_NAME
    override val country: String get() = context.getSystemService(TelephonyManager::class.java)?.simCountryIso?.ifEmpty { null } ?: Locale.getDefault().country
    override val pickers: Pickers = AndroidPickers(context)
    override val deviceLock: DeviceLock? get() = screenLock(context)
    override val crashes = CrashFile(java.io.File(context.noBackupFilesDir, "crash.txt").path)
    override val reminders = object : Reminders {
        override fun start() = Background.start(context)
        override fun dataChanged() = Background.dataChanged(context)
        override fun synced() = Background.synced(context)
        override fun settingsChanged() = Background.settingsChanged(context)
        override fun test() = Notifications.test(context)
    }

    override fun open(address: String): Boolean {
        val action = when { address.startsWith("tel:") -> Intent.ACTION_DIAL; address.startsWith("mailto:") -> Intent.ACTION_SENDTO; else -> Intent.ACTION_VIEW }
        return context.show(Intent(action, Uri.parse(address)))
    }

    override fun openSettings(page: SettingsPage): Boolean {
        val own = Uri.fromParts("package", context.packageName, null)
        return context.show(when (page) {
            SettingsPage.APP -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, own)
            SettingsPage.NOTIFICATIONS -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            SettingsPage.ACCOUNTS -> Intent(Settings.ACTION_SYNC_SETTINGS)
            SettingsPage.EXACT_TIME -> if (Build.VERSION.SDK_INT < 31) return false else Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, own)
        })
    }

    override fun allowed(permission: Permission): Boolean = when (permission) {
        Permission.NOTIFICATIONS -> Notifications.allowed(context)
        // Before Android 12 every app may use exact alarms. After that the person decides.
        Permission.EXACT_TIME -> Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
        else -> context.has(permission)
    }
}

/** The names Android has for [Permission]. */
internal val Permission.names: Array<String> get() = when (this) {
    Permission.CONTACTS -> arrayOf(Manifest.permission.READ_CONTACTS)
    Permission.CALENDAR -> arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
    Permission.NOTIFICATIONS -> if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray()
    Permission.EXACT_TIME -> emptyArray()
}
internal fun Context.has(permission: Permission) = permission.names.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

/** Opens [intent] in another app. False when no app on the phone can do it. */
internal fun Context.show(intent: Intent): Boolean = try { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (e: ActivityNotFoundException) { false }
