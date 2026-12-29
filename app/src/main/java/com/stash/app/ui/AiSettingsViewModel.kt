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
import com.stash.app.data.ai.TitleFixScheduler
import com.stash.app.data.db.EntityProvider
import com.stash.app.data.entities.EntityLookupScheduler
import com.stash.app.data.entities.RawgClient
import com.stash.app.data.entities.TmdbClient
import com.stash.app.data.settings.AiSettingsStore
import com.stash.app.data.settings.ProviderKeysStore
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
    val tmdbKey: String = "",
    val tmdbTesting: Boolean = false,
    val tmdbMessage: String? = null,
    val tmdbOk: Boolean = false,
    val rawgKey: String = "",
    val rawgTesting: Boolean = false,
    val rawgMessage: String? = null,
    val rawgOk: Boolean = false,
    val videoBytes: Long = 0L,
    val videoCount: Int = 0,
    val videosLoaded: Boolean = false,
    val deletingVideos: Boolean = false,
)

class AiSettingsViewModel(
    private val store: AiSettingsStore,
    private val providerKeys: ProviderKeysStore,
    private val appContext: Context,
    private val repository: StashRepository,
) : ViewModel() {
    private val client = GeminiClient()
    private val _state = MutableStateFlow(
        AiSettingsUiState(
            apiKey = store.geminiKey(),
            model = store.modelName(),
            tmdbKey = providerKeys.tmdbKey(),
            rawgKey = providerKeys.rawgKey(),
        ),
    )
    val state: StateFlow<AiSettingsUiState> = _state.asStateFlow()
    private var keySaveJob: Job? = null
    private var modelSaveJob: Job? = null
    private var tmdbSaveJob: Job? = null
    private var rawgSaveJob: Job? = null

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
        if (repository.hasPendingTitleFixes()) TitleFixScheduler.schedule(appContext)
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

    fun onTmdbKeyChange(value: String) {
        _state.update { it.copy(tmdbKey = value, tmdbMessage = null, tmdbOk = false) }
        tmdbSaveJob?.cancel()
        tmdbSaveJob = viewModelScope.launch {
            delay(600)
            providerKeys.setTmdbKey(value)
            if (value.isNotBlank()) retryEntitiesFor(EntityProvider.TMDB)
        }
    }

    fun testTmdbKey() {
        val key = _state.value.tmdbKey.trim()
        if (key.isEmpty()) {
            _state.update { it.copy(tmdbMessage = "Paste your TMDB key first.", tmdbOk = false) }
            return
        }
        tmdbSaveJob?.cancel()
        providerKeys.setTmdbKey(key)
        _state.update { it.copy(tmdbTesting = true, tmdbMessage = null, tmdbOk = false) }
        viewModelScope.launch {
            when (val result = TmdbClient.testKey(key)) {
                KeyTestResult.Success -> {
                    _state.update { it.copy(tmdbTesting = false, tmdbMessage = "Key works with TMDB", tmdbOk = true) }
                    retryEntitiesFor(EntityProvider.TMDB)
                }
                is KeyTestResult.Failure -> {
                    _state.update { it.copy(tmdbTesting = false, tmdbMessage = result.message, tmdbOk = false) }
                }
            }
        }
    }

    fun onRawgKeyChange(value: String) {
        _state.update { it.copy(rawgKey = value, rawgMessage = null, rawgOk = false) }
        rawgSaveJob?.cancel()
        rawgSaveJob = viewModelScope.launch {
            delay(600)
            providerKeys.setRawgKey(value)
            if (value.isNotBlank()) retryEntitiesFor(EntityProvider.RAWG)
        }
    }

    fun testRawgKey() {
        val key = _state.value.rawgKey.trim()
        if (key.isEmpty()) {
            _state.update { it.copy(rawgMessage = "Paste your RAWG key first.", rawgOk = false) }
            return
        }
        rawgSaveJob?.cancel()
        providerKeys.setRawgKey(key)
        _state.update { it.copy(rawgTesting = true, rawgMessage = null, rawgOk = false) }
        viewModelScope.launch {
            when (val result = RawgClient.testKey(key)) {
                KeyTestResult.Success -> {
                    _state.update { it.copy(rawgTesting = false, rawgMessage = "Key works with RAWG", rawgOk = true) }
                    retryEntitiesFor(EntityProvider.RAWG)
                }
                is KeyTestResult.Failure -> {
                    _state.update { it.copy(rawgTesting = false, rawgMessage = result.message, rawgOk = false) }
                }
            }
        }
    }

    private suspend fun retryEntitiesFor(provider: String) {
        repository.resetEntitiesForProvider(provider)
        EntityLookupScheduler.schedule(appContext)
    }

    fun refreshVideoStorage() {
        viewModelScope.launch {
            val storage = repository.videoStorage()
            _state.update {
                it.copy(
                    videoBytes = storage.bytes,
                    videoCount = storage.videos,
                    videosLoaded = true,
                )
            }
        }
    }

    fun deleteAllVideos() {
        if (_state.value.deletingVideos) return
        _state.update { it.copy(deletingVideos = true) }
        viewModelScope.launch {
            try {
                repository.deleteAllVideos()
                val storage = repository.videoStorage()
                _state.update {
                    it.copy(
                        videoBytes = storage.bytes,
                        videoCount = storage.videos,
                        videosLoaded = true,
                        deletingVideos = false,
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(deletingVideos = false) }
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as StashApplication
                AiSettingsViewModel(app.aiSettings, app.providerKeys, app.applicationContext, app.repository)
            }
        }
    }
}
