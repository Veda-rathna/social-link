package io.github.vedarathna.sociallink.ios

import io.github.vedarathna.sociallink.time.millisAt
import io.github.vedarathna.sociallink.work.NotificationCategory
import io.github.vedarathna.sociallink.work.PlannedNotification
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitEra
import platform.Foundation.NSCalendarUnitHour
import platform.Foundation.NSCalendarUnitMinute
import platform.Foundation.NSCalendarUnitMonth
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSDate
import platform.Foundation.NSDateComponents
import platform.Foundation.NSLog
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.UserNotifications.*
import platform.darwin.NSObject

enum class NotificationStatus { ALLOWED, DENIED, NOT_ASKED }

/** The words on the buttons, and what a hidden preview says ("%u" is the number of grouped notifications). */
data class NotificationLabels(
    val sendWish: String = "Send wish",
    val done: String = "Done",
    val call: String = "Call",
    val later: String = "Later",
    val tomorrow: String = "Tomorrow",
    val hiddenPreview: String = "Reminder",
)

/** Schedules local notifications. iOS cannot run the app when they are due, so all of them are planned ahead. */
object Notifications {
    private const val PREFIX = "sl."
    private const val TEST_ID = "sl-test"
    private const val NO_CONTACT = ".nocontact"
    private val lock = Mutex()
    private val center get() = UNUserNotificationCenter.currentNotificationCenter()

    private suspend fun settings(): UNNotificationSettings? = suspendCoroutine { c -> center.getNotificationSettingsWithCompletionHandler { c.resume(it) } }

    suspend fun status(): NotificationStatus = when (settings()?.authorizationStatus) {
        UNAuthorizationStatusNotDetermined -> NotificationStatus.NOT_ASKED
        UNAuthorizationStatusAuthorized, UNAuthorizationStatusProvisional, UNAuthorizationStatusEphemeral -> NotificationStatus.ALLOWED
        else -> NotificationStatus.DENIED
    }

    /** Shows the system question the first time; afterwards it only answers. True when allowed. */
    suspend fun ask(): Boolean = suspendCoroutine { c ->
        center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound or UNAuthorizationOptionBadge) { ok, _ -> c.resume(ok) }
    }

    /** Call at every start, before notifications are planned. */
    fun registerCategories(labels: NotificationLabels = NotificationLabels()) {
        fun action(id: String, title: String, foreground: Boolean = false) =
            UNNotificationAction.actionWithIdentifier(id, title, if (foreground) UNNotificationActionOptionForeground else 0uL)
        fun category(id: String, vararg actions: UNNotificationAction) =
            UNNotificationCategory.categoryWithIdentifier(id, actions.toList(), emptyList<String>(), labels.hiddenPreview, 0uL)
        val wish = action(NotificationAction.WISH.id, labels.sendWish, true)
        val call = action(NotificationAction.CALL.id, labels.call, true)
        val done = action(NotificationAction.DONE.id, labels.done)
        val later = action(NotificationAction.LATER.id, labels.later)
        val tomorrow = action(NotificationAction.TOMORROW.id, labels.tomorrow)
        val birthday = NotificationCategory.BIRTHDAY.name
        val catchUp = NotificationCategory.CATCH_UP.name
        center.setNotificationCategories(setOf(
            category(NotificationCategory.SUMMARY.name),
            category(birthday, wish, done),
            category(birthday + NO_CONTACT, done),
            category(catchUp, call, later),
            category(catchUp + NO_CONTACT, later),
            category(NotificationCategory.REMINDER.name, done, tomorrow),
        ))
    }

    /**
     * Makes what waits on the phone equal to [all]: removes the rest, adds what is new or changed.
     * False when iOS refused one. Calls run one after another.
     */
    suspend fun apply(all: List<PlannedNotification>): Boolean = lock.withLock {
        val plan = all.associateBy { PREFIX + it.id }
        // A hidden preview is up to the phone's setting. When that shows everything, leave the names out.
        val showsAll = settings()?.showPreviewsSetting == UNShowPreviewsSetting.UNShowPreviewsSettingAlways
        val pending: List<UNNotificationRequest> = suspendCoroutine { c ->
            center.getPendingNotificationRequestsWithCompletionHandler { list -> c.resume(list.orEmpty().filterIsInstance<UNNotificationRequest>()) }
        }
        val old = pending.filter { it.identifier.startsWith(PREFIX) }.associate { it.identifier to it.content.userInfo["hash"] as? String }
        center.removePendingNotificationRequestsWithIdentifiers((old.keys - plan.keys).toList())
        var ok = true
        for ((id, n) in plan) {
            val hide = showsAll && n.hidden != null
            val hash = listOf(n, hide).toString()
            if (old[id] == hash) continue
            val content = content(if (hide) n.hidden.orEmpty() else n.title, if (hide) "" else n.body, n.category, n.canContact)
            content.setUserInfo(mapOf<Any?, Any?>("target" to n.target, "dateKey" to n.dateKey, "doneKey" to n.doneKey, "hash" to hash))
            val trigger = UNCalendarNotificationTrigger.triggerWithDateMatchingComponents(components(n.at), false)
            if (!add(UNNotificationRequest.requestWithIdentifier(id, content, trigger))) ok = false
        }
        ok
    }

    /** Shows one notification a second from now, to prove that they arrive. */
    suspend fun test(title: String = "Reminders are working", body: String = "Your morning summary will look like this."): Boolean {
        val content = content(title, body, NotificationCategory.SUMMARY, true)
        content.setUserInfo(mapOf<Any?, Any?>("target" to "today"))
        return add(UNNotificationRequest.requestWithIdentifier(TEST_ID, content, UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(1.0, false)))
    }

    /** Also clears what is already shown, so that no names stay behind. */
    suspend fun cancelAll() = lock.withLock {
        center.removeAllPendingNotificationRequests()
        center.removeAllDeliveredNotifications()
    }

    private fun content(title: String, body: String, category: NotificationCategory, canContact: Boolean) = UNMutableNotificationContent().apply {
        setTitle(title)
        setBody(body)
        setSound(UNNotificationSound.defaultSound)
        val buttons = category == NotificationCategory.BIRTHDAY || category == NotificationCategory.CATCH_UP
        setCategoryIdentifier(if (buttons && !canContact) category.name + NO_CONTACT else category.name)
        if (category != NotificationCategory.REMINDER) setThreadIdentifier("today")
    }

    private suspend fun add(request: UNNotificationRequest): Boolean = suspendCoroutine { c ->
        center.addNotificationRequest(request) { error ->
            if (error != null) NSLog("Notification not scheduled: %@", error)
            c.resume(error == null)
        }
    }

    /** Fields in the phone's own calendar and no time zone, so the trigger follows the local clock. */
    private fun components(at: LocalDateTime): NSDateComponents = NSCalendar.currentCalendar.components(
        NSCalendarUnitEra or NSCalendarUnitYear or NSCalendarUnitMonth or NSCalendarUnitDay or NSCalendarUnitHour or NSCalendarUnitMinute,
        fromDate = NSDate.dateWithTimeIntervalSince1970(at.date.millisAt(at.time) / 1000.0),
    )
}

/** What was tapped: the notification itself, or one of its buttons. */
enum class NotificationAction(val id: String) { OPEN(""), WISH("wish"), CALL("call"), DONE("done"), LATER("later"), TOMORROW("tomorrow") }

/** [target] is as planned: "today", "person/<id>" or "event/<id>". */
data class NotificationTap(val action: NotificationAction, val target: String, val dateKey: String, val doneKey: String)

/** Receives taps on notifications and shows them also while the app is open. */
object NotificationTaps {
    // The system holds its delegate weakly.
    private val delegate = TapDelegate()

    /** Call before the app has finished launching, or the tap that opened it is lost. [handle] runs on the main thread. */
    fun install(handle: suspend (NotificationTap) -> Unit) {
        delegate.handle = handle
        UNUserNotificationCenter.currentNotificationCenter().delegate = delegate
    }
}

private class TapDelegate : NSObject(), UNUserNotificationCenterDelegateProtocol {
    var handle: (suspend (NotificationTap) -> Unit)? = null

    override fun userNotificationCenter(center: UNUserNotificationCenter, willPresentNotification: UNNotification, withCompletionHandler: (UNNotificationPresentationOptions) -> Unit) {
        withCompletionHandler(UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionList or UNNotificationPresentationOptionSound)
    }

    override fun userNotificationCenter(center: UNUserNotificationCenter, didReceiveNotificationResponse: UNNotificationResponse, withCompletionHandler: () -> Unit) {
        val response = didReceiveNotificationResponse
        val info = response.notification.request.content.userInfo
        val action = if (response.actionIdentifier == UNNotificationDefaultActionIdentifier) NotificationAction.OPEN
        else NotificationAction.entries.firstOrNull { it.id == response.actionIdentifier }
        val target = info["target"] as? String
        MainScope().launch {
            try {
                val handler = handle
                if (action != null && target != null && handler != null) {
                    val tap = NotificationTap(action, target, info["dateKey"] as? String ?: "", info["doneKey"] as? String ?: "")
                    keepAlive { withContext(Dispatchers.Main) { handler(tap) } }
                }
            } catch (e: Exception) {
                NSLog("%@", "Notification action failed: ${e.message}")
            } finally {
                withCompletionHandler()
            }
        }
    }
}
