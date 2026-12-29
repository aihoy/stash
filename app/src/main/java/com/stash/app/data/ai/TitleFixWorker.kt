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

/** Translates non-English titles and creates specific titles where the caption had none. */
class TitleFixWorker(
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
                val pending = app.repository.getPendingTitleFixes()
                if (pending.isEmpty()) return Result.success()
                var retry = false
                for (save in pending) {
                    val settings = app.aiSettings.current()
                    var outcome = app.repository.fixPendingTitle(save, settings.geminiKey, settings.modelName)
                    if (outcome is TitleOutcome.AuthOrConfigError &&
                        settings.fallbackModel.isNotBlank() &&
                        !settings.fallbackModel.equals(settings.modelName, true) &&
                        (outcome.message.contains("model", true) || outcome.message.contains("not found", true))
                    ) {
                        outcome = app.repository.fixPendingTitle(save, settings.geminiKey, settings.fallbackModel)
                    }
                    when (outcome) {
                        is TitleOutcome.Success -> Unit
                        is TitleOutcome.AuthOrConfigError -> return Result.success()
                        is TitleOutcome.RateLimited -> {
                            app.aiSettings.rotateGeminiKey()
                            retry = true
                            break
                        }
                        TitleOutcome.TransientError -> {
                            retry = true
                            break
                        }
                        is TitleOutcome.PermanentError -> app.repository.applyTitleFallback(save)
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
        const val MAX_ROUNDS = 30
    }
}

object TitleFixScheduler {
    private const val WORK_NAME = "fix_titles"

    fun schedule(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<TitleFixWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }
}
