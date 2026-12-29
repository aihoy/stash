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

class AnalysisWorker(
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
                val pending = app.repository.getPendingAnalysis()
                if (pending.isEmpty()) return Result.success()
                val existingTypes = app.repository.existingTypeTags()
                var retry = false
                for (save in pending) {
                    when (val outcome = app.analyzer.analyze(save, settings.geminiKey, settings.modelName, existingTypes)) {
                        is AnalysisOutcome.Success -> app.repository.applyAnalysis(save, outcome.analysis)
                        is AnalysisOutcome.RateLimited -> {
                            app.repository.setWaitingMessageForSave(save.id, "Rate limited, will retry")
                            retry = true
                            break
                        }
                        AnalysisOutcome.TransientError -> {
                            app.repository.setWaitingMessageForSave(save.id, "Connection problem, will retry")
                            retry = true
                            break
                        }
                        is AnalysisOutcome.AuthOrConfigError -> {
                            // Keep saves pending; the user needs to fix the key or model in Settings.
                            app.repository.setWaitingMessageForAllPending(
                                outcome.message.ifBlank { "Check the API key and model" },
                            )
                            return Result.success()
                        }
                        is AnalysisOutcome.PermanentError -> {
                            app.repository.markAnalysisFailed(
                                save.id,
                                outcome.message.ifBlank { "AI could not analyze this save" },
                            )
                        }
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
        const val MAX_ROUNDS = 20
    }
}

object AnalysisScheduler {
    private const val WORK_NAME = "analyze_saves"

    fun schedule(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<AnalysisWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }
}
