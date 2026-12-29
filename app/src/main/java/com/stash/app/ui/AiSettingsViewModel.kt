package com.stash.app.ui

import android.content.Context
import android.net.Uri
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
import com.stash.app.data.ai.IdentifyScheduler
import com.stash.app.data.ai.KeyTestResult
import com.stash.app.data.ai.TitleFixScheduler
import com.stash.app.data.backup.AlboImportResult
import com.stash.app.data.backup.AlboImporter
import com.stash.app.data.backup.BackupImportResult
import com.stash.app.data.backup.BackupManager
import com.stash.app.data.db.EntityProvider
import com.stash.app.data.entities.EntityLookupScheduler
import com.stash.app.data.entities.RawgClient
import com.stash.app.data.entities.TmdbClient
import com.stash.app.data.fetch.ContentFetchScheduler
import com.stash.app.data.fetch.ThumbnailFetchScheduler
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
    val additionalKeys: String = "",
    val model: String = AiSettingsStore.DEFAULT_MODEL,
    val fallbackModel: String = AiSettingsStore.DEFAULT_FALLBACK_MODEL,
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
    val dataBusy: Boolean = false,
    val dataMessage: String? = null,
    val dataOk: Boolean = false,
)

class AiSettingsViewModel(
    private val store: AiSettingsStore,
    private val providerKeys: ProviderKeysStore,
    private val appContext: Context,
    private val repository: StashRepository,
    private val backupManager: BackupManager,
    private val alboImporter: AlboImporter,
) : ViewModel() {
    private val client = GeminiClient()
    private val initialKeys = store.geminiKeys()
    private val _state = MutableStateFlow(
        AiSettingsUiState(
            apiKey = initialKeys.firstOrNull().orEmpty(),
            additionalKeys = initialKeys.drop(1).joinToString("\n"),
            model = store.modelName(),
            fallbackModel = store.fallbackModel(),
            tmdbKey = providerKeys.tmdbKey(),
            rawgKey = providerKeys.rawgKey(),
        ),
    )
    val state: StateFlow<AiSettingsUiState> = _state.asStateFlow()
    private var keySaveJob: Job? = null
    private var additionalKeysSaveJob: Job? = null
    private var modelSaveJob: Job? = null
    private var fallbackSaveJob: Job? = null
    private var tmdbSaveJob: Job? = null
    private var rawgSaveJob: Job? = null

    private fun combinedKeys(primary: String, additional: String): List<String> =
        (listOf(primary) + additional.lines()).map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    fun onKeyChange(value: String) {
        _state.update { it.copy(apiKey = value, testMessage = null, testOk = false) }
        keySaveJob?.cancel()
        keySaveJob = viewModelScope.launch {
            delay(600)
            val keys = combinedKeys(value, _state.value.additionalKeys)
            store.setGeminiKeys(keys)
            if (keys.isNotEmpty()) retryAndSchedule()
        }
    }

    fun onAdditionalKeysChange(value: String) {
        _state.update { it.copy(additionalKeys = value, testMessage = null, testOk = false) }
        additionalKeysSaveJob?.cancel()
        additionalKeysSaveJob = viewModelScope.launch {
            delay(600)
            val keys = combinedKeys(_state.value.apiKey, value)
            store.setGeminiKeys(keys)
            if (keys.isNotEmpty()) retryAndSchedule()
        }
    }

    fun onFallbackModelChange(value: String) {
        _state.update { it.copy(fallbackModel = value, testMessage = null, testOk = false) }
        fallbackSaveJob?.cancel()
        fallbackSaveJob = viewModelScope.launch {
            delay(500)
            store.setFallbackModel(value)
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
        if (repository.hasPendingWorkIdentifications()) IdentifyScheduler.schedule(appContext)
        repository.resetEntitiesForProvider(EntityProvider.OFFICIAL)
        if (repository.hasPendingEntityLookups()) EntityLookupScheduler.schedule(appContext)
    }

    fun testKey() {
        val key = _state.value.apiKey.trim()
        val model = AiSettingsStore.normalizeModel(_state.value.model)
        if (key.isEmpty()) {
            _state.update { it.copy(testMessage = "Paste your Gemini API key first.", testOk = false) }
            return
        }
        val keys = combinedKeys(key, _state.value.additionalKeys)
        keySaveJob?.cancel()
        additionalKeysSaveJob?.cancel()
        store.setGeminiKeys(keys)
        store.resetActiveGeminiKey()
        store.setModelName(model)
        store.setFallbackModel(_state.value.fallbackModel)
        _state.update { it.copy(testing = true, testMessage = null, testOk = false) }
        viewModelScope.launch {
            when (val result = client.testKey(key, model)) {
                KeyTestResult.Success -> {
                    val suffix = if (keys.size > 1) " (${keys.size} keys saved, first key works)" else ""
                    _state.update { it.copy(testing = false, testMessage = "Key works with $model$suffix", testOk = true) }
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

    fun importAlbo(uri: Uri) {
        if (_state.value.dataBusy) return
        _state.update { it.copy(dataBusy = true, dataMessage = null, dataOk = false) }
        viewModelScope.launch {
            val result = try {
                appContext.contentResolver.openInputStream(uri)?.use { alboImporter.importAlbo(it) }
                    ?: AlboImportResult(false, "Couldn't open that file.")
            } catch (e: Exception) {
                AlboImportResult(false, "Couldn't read that file.")
            }
            if (result.success) {
                if (result.needingThumbnails > 0) ThumbnailFetchScheduler.schedule(appContext)
                if (result.needsTitleAi) TitleFixScheduler.schedule(appContext)
                if (repository.hasPendingAnalysis()) AnalysisScheduler.schedule(appContext)
            }
            _state.update {
                it.copy(dataBusy = false, dataMessage = result.message, dataOk = result.success)
            }
        }
    }

    fun exportBackup(uri: Uri, includeVideos: Boolean) {
        if (_state.value.dataBusy) return
        _state.update { it.copy(dataBusy = true, dataMessage = null, dataOk = false) }
        viewModelScope.launch {
            val message = try {
                val result = appContext.contentResolver.openOutputStream(uri)?.use {
                    backupManager.exportBackup(it, includeVideos)
                }
                if (result == null) {
                    "Couldn't write the backup file."
                } else {
                    "Backup saved: ${result.saves} saves, ${result.collections} collections, ${result.videos} videos."
                }
            } catch (e: Exception) {
                "Couldn't write the backup file."
            }
            _state.update {
                it.copy(dataBusy = false, dataMessage = message, dataOk = message.startsWith("Backup saved"))
            }
        }
    }

    fun importBackup(uri: Uri) {
        if (_state.value.dataBusy) return
        _state.update { it.copy(dataBusy = true, dataMessage = null, dataOk = false) }
        viewModelScope.launch {
            val result = try {
                appContext.contentResolver.openInputStream(uri)?.use { backupManager.importBackup(it) }
                    ?: BackupImportResult(false, "Couldn't open that file.")
            } catch (e: Exception) {
                BackupImportResult(false, "Couldn't read that file.")
            }
            if (result.success) {
                if (repository.hasPendingContentWork()) ContentFetchScheduler.schedule(appContext)
                if (repository.hasPendingThumbnailFetches()) ThumbnailFetchScheduler.schedule(appContext)
                if (repository.hasPendingAnalysis()) AnalysisScheduler.schedule(appContext)
                if (repository.hasPendingTitleFixes()) TitleFixScheduler.schedule(appContext)
                if (repository.hasPendingEntityLookups()) EntityLookupScheduler.schedule(appContext)
            }
            _state.update {
                it.copy(dataBusy = false, dataMessage = result.message, dataOk = result.success)
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as StashApplication
                AiSettingsViewModel(
                    app.aiSettings,
                    app.providerKeys,
                    app.applicationContext,
                    app.repository,
                    app.backupManager,
                    app.alboImporter,
                )
            }
        }
    }
}
