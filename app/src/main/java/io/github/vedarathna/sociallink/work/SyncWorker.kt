package io.github.vedarathna.sociallink.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/** Sends and fetches changes in the background. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = containerOf(applicationContext) ?: return Result.success()
        // After five tries, stop. The next change or the regular sync starts again.
        return if (app.repo.syncNow() || runAttemptCount >= 4) Result.success() else Result.retry()
    }
}
