package com.stash.app.data.fetch

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.stash.app.StashApplication
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/** Slowly fetches thumbnails for imported saves that had no local cover. */
class ThumbnailFetchWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? StashApplication ?: return Result.success()
        return try {
            val batch = app.repository.fetchPendingThumbnails(MAX_PER_RUN)
            if (batch.retryNeeded || batch.hasMore) Result.retry() else Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.retry()
        }
    }

    private companion object {
        const val MAX_PER_RUN = 40
    }
}

object ThumbnailFetchScheduler {
    private const val WORK_NAME = "fetch_thumbnails"

    fun schedule(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<ThumbnailFetchWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }
}
