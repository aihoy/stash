package com.stash.app.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.stash.app.StashApplication
import com.stash.app.data.QueueSnapshot
import com.stash.app.data.StashRepository
import com.stash.app.data.StorageBreakdown
import com.stash.app.data.VideoDownloadResult
import com.stash.app.data.db.CollectionEntity
import com.stash.app.data.db.EntityEntity
import com.stash.app.data.db.SaveEntity
import com.stash.app.data.entities.EntityCandidate
import com.stash.app.data.settings.AppPreferences
import com.stash.app.data.settings.AppPreferencesState
import com.stash.app.data.settings.HomeLayoutOption
import com.stash.app.data.settings.HomeSortOption
import com.stash.app.data.settings.PromptDetailLevel
import com.stash.app.ui.model.LibraryCollection
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

class StashViewModel(
    private val repository: StashRepository,
    private val appPreferences: AppPreferences,
) : ViewModel() {
    private val allSaves: StateFlow<List<SaveEntity>> = repository.saves
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val preferences: StateFlow<AppPreferencesState> = appPreferences.state

    /** Active saves shown in Saves, Library and collections. */
    val saves: StateFlow<List<SaveEntity>> = allSaves
        .map { list -> list.filter { !it.archived && it.trashedAt == 0L } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Archived saves, hidden from Saves and Library. */
    val archivedSaves: StateFlow<List<SaveEntity>> = allSaves
        .map { list -> list.filter { it.archived && it.trashedAt == 0L } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val trashedSaves: StateFlow<List<SaveEntity>> = allSaves
        .map { list -> list.filter { it.trashedAt > 0L }.sortedByDescending { it.trashedAt } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val collections: StateFlow<List<CollectionEntity>> = combine(repository.collections, appPreferences.state) { cols, prefs ->
        val recentIndex = prefs.recentCollectionIds.withIndex().associate { it.value to it.index }
        cols.sortedWith(
            compareByDescending<CollectionEntity> { it.pinned }
                .thenByDescending { it.favourite }
                .thenBy { recentIndex[it.id] ?: Int.MAX_VALUE }
                .thenBy { it.name.lowercase() },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val entities: StateFlow<List<EntityEntity>> = repository.entities
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val types: StateFlow<List<String>> = combine(allSaves, appPreferences.state) { list, prefs ->
        val fromSaves = list.filter { it.trashedAt == 0L }
            .mapNotNull { it.type.takeIf(String::isNotBlank) }
        (fromSaves + prefs.customTypeTags)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val library: StateFlow<List<LibraryCollection>> = combine(repository.collections, repository.saves) { collections, saves ->
        val activeSaves = saves.filter { !it.archived && it.trashedAt == 0L }
        collections.map { collection ->
            val items = activeSaves.filter { it.collectionId == collection.id }
            LibraryCollection(
                id = collection.id,
                name = collection.name,
                coverPath = collection.coverPath,
                pinned = collection.pinned,
                saveCount = items.size,
                previewPaths = items.take(3).map { it.thumbnailPath },
                favourite = collection.favourite,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _videoLoading = MutableStateFlow<Set<String>>(emptySet())
    val videoLoading: StateFlow<Set<String>> = _videoLoading.asStateFlow()

    private val _videoErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    val videoErrors: StateFlow<Map<String, String>> = _videoErrors.asStateFlow()

    private val _storage = MutableStateFlow<StorageBreakdown?>(null)
    val storage: StateFlow<StorageBreakdown?> = _storage.asStateFlow()

    private val _queue = MutableStateFlow<QueueSnapshot?>(null)
    val queue: StateFlow<QueueSnapshot?> = _queue.asStateFlow()

    // ---- Preferences ----

    fun setHomeLayout(value: HomeLayoutOption) = appPreferences.setHomeLayout(value)
    fun setHomeSort(value: HomeSortOption) = appPreferences.setHomeSort(value)
    fun setWifiOnlyVideos(value: Boolean) = appPreferences.setWifiOnlyVideos(value)
    fun setNotificationEnabled(value: Boolean) = appPreferences.setNotificationEnabled(value)
    fun setNotificationBackgroundOnly(value: Boolean) = appPreferences.setNotificationBackgroundOnly(value)
    fun setNotificationSound(value: Boolean) = appPreferences.setNotificationSound(value)
    fun setNotificationVibrate(value: Boolean) = appPreferences.setNotificationVibrate(value)
    fun setNotificationFailures(value: Boolean) = appPreferences.setNotificationFailures(value)
    fun setPromptDetail(value: PromptDetailLevel) {
        appPreferences.setPromptDetail(value)
        viewModelScope.launch { repository.retryFailedAnalyses() }
    }

    fun setAutoDeleteVideosDays(days: Int) {
        appPreferences.setAutoDeleteVideosDays(days)
        viewModelScope.launch {
            if (days > 0) repository.cleanupOldVideos(days)
            refreshStorage()
        }
    }

    fun setTrashRetentionDays(days: Int) {
        appPreferences.setTrashRetentionDays(days)
        viewModelScope.launch { repository.purgeExpiredTrash() }
    }

    // ---- Collections ----

    fun createCollection(name: String, coverUri: Uri?) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            if (repository.createCollection(clean, coverUri) == null) {
                _messages.tryEmit("Couldn't use that cover photo. Try another one.")
            }
        }
    }

    fun renameCollection(id: String, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch { repository.renameCollection(id, clean) }
    }

    fun setCollectionCover(id: String, uri: Uri) {
        viewModelScope.launch {
            if (!repository.setCover(id, uri)) {
                _messages.tryEmit("Couldn't use that cover photo. Try another one.")
            }
        }
    }

    fun removeCollectionCover(id: String) {
        viewModelScope.launch { repository.removeCover(id) }
    }

    fun setCollectionPinned(id: String, pinned: Boolean) {
        viewModelScope.launch { repository.setPinned(id, pinned) }
    }

    fun setCollectionFavourite(id: String, favourite: Boolean) {
        viewModelScope.launch { repository.setCollectionFavourite(id, favourite) }
    }

    fun deleteCollection(id: String) {
        viewModelScope.launch { repository.deleteCollection(id) }
    }

    // ---- Saves ----

    fun moveSaves(saveIds: List<String>, collectionId: String?) {
        viewModelScope.launch { repository.moveSaves(saveIds, collectionId) }
    }

    fun updateSave(id: String, title: String, note: String, collectionId: String?) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        viewModelScope.launch {
            repository.updateSave(id, cleanTitle, note.trim(), collectionId)
        }
    }

    fun deleteSaves(saveIds: List<String>) {
        viewModelScope.launch {
            repository.deleteSaves(saveIds)
            if (saveIds.isNotEmpty()) _messages.tryEmit("Moved to Trash")
        }
    }

    fun restoreTrashedSaves(saveIds: List<String>) {
        viewModelScope.launch {
            repository.restoreSaves(saveIds)
            _messages.tryEmit("Restored")
        }
    }

    fun deleteTrashedSavesForever(saveIds: List<String>) {
        viewModelScope.launch { repository.deleteSavesPermanently(saveIds) }
    }

    fun setFavourite(id: String, favourite: Boolean) {
        viewModelScope.launch { repository.setFavourite(id, favourite) }
    }

    fun updateTags(id: String, tags: List<String>) {
        viewModelScope.launch { repository.updateTags(id, tags) }
    }

    fun renameTypeTag(oldType: String, newType: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = repository.renameTypeTag(oldType, newType)
            onDone(ok)
            if (ok) _messages.tryEmit("Renamed type")
        }
    }

    fun addTypeTag(raw: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = repository.addTypeTag(raw)
            onDone(ok)
            if (!ok) _messages.tryEmit("That tag is empty or already exists.")
        }
    }

    fun removeTypeTagSuggestion(tag: String) {
        viewModelScope.launch {
            val ok = repository.removeTypeTagSuggestion(tag)
            if (ok) _messages.tryEmit("Tag suggestion removed")
        }
    }

    fun archiveSave(saveId: String) {
        viewModelScope.launch { repository.setArchived(saveId, true) }
    }

    fun restoreSave(saveId: String) {
        viewModelScope.launch { repository.setArchived(saveId, false) }
    }

    // ---- Entity correction ----

    fun searchEntities(query: String, category: String, onResult: (List<EntityCandidate>) -> Unit) {
        viewModelScope.launch {
            onResult(repository.searchEntityCandidates(query, category))
        }
    }

    fun addEntityToSave(saveId: String, candidate: EntityCandidate, category: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = repository.addEntityToSave(saveId, candidate, category)
            onDone(ok)
            if (!ok) _messages.tryEmit("Couldn't add that entity.")
        }
    }

    fun changeEntityForSave(
        saveId: String,
        oldEntityName: String?,
        candidate: EntityCandidate,
        category: String,
        onDone: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            val ok = repository.changeEntityForSave(saveId, oldEntityName, candidate, category)
            onDone(ok)
            if (!ok) _messages.tryEmit("Couldn't change that entity.")
        }
    }

    fun removeEntityFromSave(saveId: String, entityName: String) {
        viewModelScope.launch {
            repository.removeEntityFromSave(saveId, entityName)
            _messages.tryEmit("Entity removed from this save")
        }
    }

    fun changeEntityEverywhere(
        oldEntityKey: String,
        candidate: EntityCandidate,
        category: String,
        onDone: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            val ok = repository.changeEntityEverywhere(oldEntityKey, candidate, category)
            onDone(ok)
            if (!ok) _messages.tryEmit("Couldn't change that entity.")
        }
    }

    fun removeEntityEverywhere(entityKey: String) {
        viewModelScope.launch {
            repository.removeEntityEverywhere(entityKey)
            _messages.tryEmit("Entity removed")
        }
    }

    fun mergeEntities(sourceKey: String, targetKey: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = repository.mergeEntities(sourceKey, targetKey)
            onDone(ok)
            _messages.tryEmit(if (ok) "Entities merged" else "Couldn't merge those entities")
        }
    }

    fun pickEntityCandidate(entityKey: String, candidateId: String) {
        viewModelScope.launch {
            if (!repository.pickEntityCandidate(entityKey, candidateId)) {
                _messages.tryEmit("Couldn't load those details. Check your connection and try again.")
            }
        }
    }

    fun retryEntityLookup(entityKey: String) {
        viewModelScope.launch { repository.retryEntityLookup(entityKey) }
    }

    // ---- Storage / queue ----

    fun refreshStorage() {
        viewModelScope.launch { _storage.value = repository.storageBreakdown() }
    }

    fun clearOrphanedFiles() {
        viewModelScope.launch {
            val freed = repository.clearOrphanedFiles()
            _storage.value = repository.storageBreakdown()
            _messages.tryEmit(if (freed > 0) "Freed ${formatBytes(freed)}" else "No orphaned files to clear")
        }
    }

    fun refreshQueue() {
        viewModelScope.launch { _queue.value = repository.queueSnapshot() }
    }

    fun retryQueueItem(item: com.stash.app.data.QueueItem) {
        viewModelScope.launch {
            repository.retryQueueItem(item.kind, item.id)
            _queue.value = repository.queueSnapshot()
            _messages.tryEmit("Retry queued")
        }
    }

    fun retryAllQueue() {
        viewModelScope.launch {
            repository.retryAllQueue()
            _queue.value = repository.queueSnapshot()
            _messages.tryEmit("Retrying all queued work")
        }
    }

    // ---- Media / AI ----

    fun reanalyzeSave(saveId: String) {
        viewModelScope.launch {
            val needsVideo = repository.needsVideoDownload(saveId)
            if (needsVideo) {
                _videoLoading.update { it + saveId }
                _videoErrors.update { it - saveId }
                try {
                    val result = repository.ensureVideoForSave(saveId)
                    if (result is VideoDownloadResult.Failed) {
                        _videoErrors.update { it + (saveId to result.reason) }
                    }
                } finally {
                    _videoLoading.update { it - saveId }
                }
            }
            repository.reanalyzeSave(saveId)
            _messages.tryEmit("Reanalyzing.")
        }
    }

    fun ensureVideo(saveId: String) {
        if (saveId in _videoLoading.value) return
        viewModelScope.launch {
            if (!repository.needsVideoDownload(saveId)) {
                _videoErrors.update { it - saveId }
                return@launch
            }
            downloadVideo(saveId)
        }
    }

    fun retryVideo(saveId: String) {
        if (saveId in _videoLoading.value) return
        viewModelScope.launch {
            _videoErrors.update { it - saveId }
            downloadVideo(saveId)
        }
    }

    private suspend fun downloadVideo(saveId: String) {
        _videoLoading.update { it + saveId }
        _videoErrors.update { it - saveId }
        try {
            when (val result = repository.ensureVideoForSave(saveId)) {
                is VideoDownloadResult.Failed -> {
                    _videoErrors.update { it + (saveId to result.reason) }
                }
                else -> _videoErrors.update { it - saveId }
            }
        } finally {
            _videoLoading.update { it - saveId }
        }
    }

    private fun formatBytes(bytes: Long): String {
        val kb = 1024.0
        val mb = kb * 1024.0
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / kb)
            else -> String.format(Locale.US, "%.1f MB", bytes / mb)
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as StashApplication
                StashViewModel(app.repository, app.appPreferences)
            }
        }
    }
}
