package io.github.vedarathna.sociallink.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/** Sends and fetches changes in the background. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = containerOf(applicationContext) ?: return Result.success()
        app.repo.ready()
        if (inputData.getBoolean(ONLY_WAITING, false) && app.repo.sync.value.waiting == 0) return Result.success()
        // Changes made here are sent by the work that every change starts.
        ContactSync.run(applicationContext, app)
        CalendarSync.run(applicationContext, app)
        // After five tries, stop. The next change or the regular sync starts again.
        return if (app.repo.syncNow() || runAttemptCount >= 4) Result.success() else Result.retry()
    }

    companion object {
        /** Do nothing when every change has already been sent. */
        const val ONLY_WAITING = "onlyWaiting"
    }
}
