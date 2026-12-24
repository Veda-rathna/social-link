@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.vedarathna.sociallink.ios

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import platform.BackgroundTasks.BGAppRefreshTaskRequest
import platform.BackgroundTasks.BGTask
import platform.BackgroundTasks.BGTaskScheduler
import platform.Foundation.NSDate
import platform.Foundation.NSLog
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.UIKit.UIApplication
import platform.UIKit.UIBackgroundTaskInvalid
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** The app refresh that iOS runs now and then, to sync and to plan notifications again. */
object BackgroundRefresh {
    const val ID = "io.github.vedarathna.sociallink.refresh"
    private const val EVERY_SECONDS = 6 * 3600.0

    /**
     * Call once, before the app has finished launching; iOS stops the app otherwise.
     * [block] returns whether it succeeded and must stop when cancelled.
     */
    fun register(block: suspend () -> Boolean): Boolean =
        BGTaskScheduler.sharedScheduler.registerForTaskWithIdentifier(ID, usingQueue = dispatch_get_main_queue()) { task ->
            if (task != null) run(task, block)
        }

    /** Asks for the next run, not before six hours from now. iOS decides the real time. A new request replaces the old. */
    fun schedule(): Boolean {
        val request = BGAppRefreshTaskRequest(identifier = ID)
        request.earliestBeginDate = NSDate.dateWithTimeIntervalSinceNow(EVERY_SECONDS)
        return BGTaskScheduler.sharedScheduler.submitTaskRequest(request, null)
    }

    private fun run(task: BGTask, block: suspend () -> Boolean) {
        schedule()
        // Only the main thread touches this.
        var completed = false
        fun complete(ok: Boolean) {
            if (!completed) { completed = true; task.setTaskCompletedWithSuccess(ok) }
        }
        val job = MainScope().launch {
            val ok = try {
                withContext(Dispatchers.Default) { block() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                NSLog("%@", "Background refresh failed: ${e.message}")
                false
            }
            complete(ok)
        }
        task.expirationHandler = { dispatch_async(dispatch_get_main_queue()) { job.cancel(); complete(false) } }
    }
}

/**
 * Lets [block] go on for a short while after the app is left, so that a just-made edit still reaches Google Drive.
 * When iOS says the time is over, [block] is cancelled and this throws [CancellationException].
 */
suspend fun <T> keepAlive(block: suspend () -> T): T = withContext(Dispatchers.Main.immediate) {
    supervisorScope {
        val app = UIApplication.sharedApplication
        var task = UIBackgroundTaskInvalid
        fun end() {
            if (task != UIBackgroundTaskInvalid) { app.endBackgroundTask(task); task = UIBackgroundTaskInvalid }
        }
        val work = async(Dispatchers.IO) { block() }
        task = app.beginBackgroundTaskWithName("sociallink") { work.cancel(); end() }
        try { work.await() } finally { end() }
    }
}
