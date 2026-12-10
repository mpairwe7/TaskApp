package me.mpairwelauben.taskapp.sync

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import me.mpairwelauben.taskapp.TaskApp

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val syncer = (applicationContext as TaskApp).container.syncer
        return try {
            if (syncer.sync()) Result.success() else Result.retry()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Sync failed; WorkManager will retry with backoff", e)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "SyncWorker"
        private const val WORK_NAME = "task-sync"

        /** Failing uploads are retried quietly; after this many attempts the screen tells the user. */
        private const val ATTEMPTS_BEFORE_WARNING = 3

        fun failing(workManager: WorkManager): Flow<Boolean> =
            workManager.getWorkInfosForUniqueWorkFlow(WORK_NAME).map { infos ->
                infos.any { keepsFailing(it.state, it.runAttemptCount) }
            }

        /** Waiting to retry or retrying again, after several failures. Clears once the work finishes. */
        internal fun keepsFailing(state: WorkInfo.State, attempts: Int) =
            !state.isFinished && attempts >= ATTEMPTS_BEFORE_WARNING

        /**
         * Runs only with a network connection, and retries with exponential backoff from 10 s.
         * KEEP is enough: an edit that lands during a running sync stays pending, and that run
         * returns retry, so the edit goes out on the next attempt.
         */
        fun enqueue(workManager: WorkManager) {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
                .build()
            workManager.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}
