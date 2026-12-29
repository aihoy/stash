package com.stash.app.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.stash.app.StashApplication
import com.stash.app.data.StashRepository
import com.stash.app.data.ai.AnalysisScheduler
import com.stash.app.data.ai.GeminiClient
import com.stash.app.data.ai.KeyTestResult
import com.stash.app.data.settings.AiSettingsStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AiSettingsUiState(
    val apiKey: String = "",
    val model: String = AiSettingsStore.DEFAULT_MODEL,
    val testing: Boolean = false,
    val testMessage: String? = null,
    val testOk: Boolean = false,
)

class AiSettingsViewModel(
    private val store: AiSettingsStore,
    private val appContext: Context,
    private val repository: StashRepository,
) : ViewModel() {
    private val client = GeminiClient()
    private val _state = MutableStateFlow(
        AiSettingsUiState(apiKey = store.geminiKey(), model = store.modelName()),
    )
    val state: StateFlow<AiSettingsUiState> = _state.asStateFlow()
    private var keySaveJob: Job? = null
    private var modelSaveJob: Job? = null

    fun onKeyChange(value: String) {
        _state.update { it.copy(apiKey = value, testMessage = null, testOk = false) }
        keySaveJob?.cancel()
        keySaveJob = viewModelScope.launch {
            delay(600)
            store.setGeminiKey(value)
            if (value.isNotBlank()) retryAndSchedule()
        }
    }

    fun onModelChange(value: String) {
        _state.update { it.copy(model = value, testMessage = null, testOk = false) }
        modelSaveJob?.cancel()
        modelSaveJob = viewModelScope.launch {
            delay(500)
            store.setModelName(value)
            if (store.geminiKey().isNotBlank()) retryAndSchedule()
        }
    }

    private suspend fun retryAndSchedule() {
        repository.retryFailedAnalyses()
        AnalysisScheduler.schedule(appContext)
    }

    fun testKey() {
        val key = _state.value.apiKey.trim()
        val model = AiSettingsStore.normalizeModel(_state.value.model)
        if (key.isEmpty()) {
            _state.update { it.copy(testMessage = "Paste your Gemini API key first.", testOk = false) }
            return
        }
        keySaveJob?.cancel()
        store.setGeminiKey(key)
        store.setModelName(model)
        _state.update { it.copy(testing = true, testMessage = null, testOk = false) }
        viewModelScope.launch {
            when (val result = client.testKey(key, model)) {
                KeyTestResult.Success -> {
                    _state.update { it.copy(testing = false, testMessage = "Key works with $model", testOk = true) }
                    retryAndSchedule()
                }
                is KeyTestResult.Failure -> {
                    _state.update { it.copy(testing = false, testMessage = result.message, testOk = false) }
                }
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as StashApplication
                AiSettingsViewModel(app.aiSettings, app.applicationContext, app.repository)
            }
        }
    }
}
