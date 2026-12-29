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
import com.stash.app.data.db.SaveEntity
import com.stash.app.data.settings.PromptDetailLevel
import com.stash.app.notifications.AnalysisNotifier
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

class AnalysisWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? StashApplication ?: return Result.success()
        return try {
            var rounds = 0
            while (rounds < MAX_ROUNDS) {
                val pending = app.repository.getPendingAnalysis()
                if (pending.isEmpty()) return Result.success()
                val existingTypes = app.repository.existingTypeTags()
                val promptDetail = app.appPreferences.state.value.promptDetail
                var retry = false
                for (save in pending) {
                    when (val outcome = analyzeWithFallback(app, save, existingTypes, promptDetail)) {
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
                            app.repository.setWaitingMessageForAllPending(
                                outcome.message.ifBlank { "Check the API key and model" },
                            )
                            return Result.success()
                        }
                        is AnalysisOutcome.PermanentError -> {
                            val message = outcome.message.ifBlank { "AI could not analyze this save" }
                            app.repository.markAnalysisFailed(save.id, message)
                            AnalysisNotifier.notifyFailure(app, save.id, save.title, message)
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

    private suspend fun analyzeWithFallback(
        app: StashApplication,
        save: SaveEntity,
        existingTypes: List<String>,
        promptDetail: PromptDetailLevel,
    ): AnalysisOutcome {
        val initial = app.aiSettings.current()
        val keys = initial.geminiKeys.ifEmpty { listOf(initial.geminiKey) }.filter { it.isNotBlank() }
        if (keys.isEmpty()) return AnalysisOutcome.AuthOrConfigError("Add a Gemini API key in Settings.")
        val primaryModel = initial.modelName.trim().ifBlank { app.aiSettings.modelName() }
        val models = buildList {
            add(primaryModel)
            val fallback = initial.fallbackModel.trim()
            if (fallback.isNotEmpty() && !fallback.equals(primaryModel, ignoreCase = true)) add(fallback)
        }.distinctBy { it.lowercase() }
        var last: AnalysisOutcome = AnalysisOutcome.AuthOrConfigError("No model configured")
        for (model in models) {
            for (key in keys) {
                val outcome = app.analyzer.analyze(save, key, model, existingTypes, promptDetail)
                if (outcome is AnalysisOutcome.Success) return outcome
                last = outcome
                if (outcome is AnalysisOutcome.TransientError || outcome is AnalysisOutcome.PermanentError) {
                    return outcome
                }
                if (outcome is AnalysisOutcome.AuthOrConfigError && !isModelError(outcome.message)) {
                    continue
                }
                // Rate limited or model unavailable: try the next key, then the fallback model.
            }
        }
        if (last is AnalysisOutcome.RateLimited) app.aiSettings.rotateGeminiKey()
        return last
    }

    private fun isModelError(message: String): Boolean {
        val lower = message.lowercase()
        return lower.contains("model") || lower.contains("not found") ||
            lower.contains("no longer available") || lower.contains("not supported")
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
