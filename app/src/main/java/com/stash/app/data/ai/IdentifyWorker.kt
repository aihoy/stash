package com.stash.app.data.ai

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

/**
 * Finds the real name of manga, manhwa, anime, novels, films, series and games that the
 * first analysis could not identify. Runs only for "unknown" saves of those types.
 */
class IdentifyWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? StashApplication ?: return Result.success()
        val settings = app.aiSettings.current()
        if (settings.geminiKey.isBlank()) return Result.success()
        return try {
            var rounds = 0
            while (rounds < MAX_ROUNDS) {
                val pending = app.repository.getPendingWorkIdentifications()
                if (pending.isEmpty()) return Result.success()
                var retry = false
                for (save in pending) {
                    when (val outcome = app.analyzer.identifyWork(save, settings.geminiKey, settings.modelName)) {
                        is IdentifyOutcome.Success -> app.repository.applyIdentifiedWork(save, outcome)
                        IdentifyOutcome.NotFound -> app.repository.markWorkIdentificationTried(save.id)
                        is IdentifyOutcome.AuthOrConfigError -> return Result.success()
                        is IdentifyOutcome.RateLimited -> {
                            if (app.aiSettings.rotateGeminiKey()) {
                                retry = true
                                break
                            }
                            // Search grounding is not always available on free-tier models; don't
                            // loop forever on quota errors. Reanalyzing the save retries later.
                            app.repository.markWorkIdentificationTried(save.id)
                        }
                        IdentifyOutcome.TransientError -> {
                            retry = true
                            break
                        }
                        is IdentifyOutcome.PermanentError -> app.repository.markWorkIdentificationTried(save.id)
                    }
                }
                if (retry) return Result.retry()
                rounds++
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.retry()
        }
    }

    private companion object {
        const val MAX_ROUNDS = 10
    }
}

object IdentifyScheduler {
    private const val WORK_NAME = "identify_unknown_works"

    fun schedule(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<IdentifyWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }
}
