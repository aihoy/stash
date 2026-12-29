package com.stash.app.data.entities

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

/** Looks up official covers and info for entities found by the AI, one queue with backoff. */
class EntityLookupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? StashApplication ?: return Result.success()
        return try {
            var retry = false
            var rounds = 0
            while (rounds < MAX_ROUNDS && app.repository.hasPendingEntityLookups()) {
                retry = app.repository.lookupPendingEntities()
                if (retry) {
                    app.aiSettings.rotateGeminiKey()
                    break
                }
                rounds++
            }
            if (retry) Result.retry() else Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.retry()
        }
    }

    private companion object {
        const val MAX_ROUNDS = 30
    }
}

object EntityLookupScheduler {
    private const val WORK_NAME = "lookup_entities"

    fun schedule(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<EntityLookupWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }
}
