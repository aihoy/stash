package com.stash.app.data.fetch

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.stash.app.StashApplication
import com.stash.app.data.ai.AnalysisScheduler
import com.stash.app.data.settings.AppPreferences
import kotlinx.coroutines.CancellationException

class ContentFetchWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? StashApplication ?: return Result.success()
        return try {
            app.repository.resolvePendingShareLinks()
            var retry = false
            var rounds = 0
            while (rounds < MAX_ROUNDS && app.repository.hasPendingContentWork()) {
                retry = app.repository.fetchPendingContent()
                if (retry) break
                rounds++
            }
            if (app.repository.hasPendingAnalysis()) {
                AnalysisScheduler.schedule(app)
            }
            if (retry) Result.retry() else Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.retry()
        }
    }

    private companion object {
        const val MAX_ROUNDS = 20
    }
}

object ContentFetchScheduler {
    private const val WORK_NAME = "content_fetch"

    fun schedule(context: Context) {
        val wifiOnly = AppPreferences(context.applicationContext).state.value.wifiOnlyVideos
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<ContentFetchWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }
}
