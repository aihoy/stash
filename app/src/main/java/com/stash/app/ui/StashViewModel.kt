package com.stash.app.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.stash.app.StashApplication
import com.stash.app.data.StashRepository
import com.stash.app.data.VideoDownloadResult
import com.stash.app.data.db.CollectionEntity
import com.stash.app.data.db.EntityEntity
import com.stash.app.data.db.SaveEntity
import com.stash.app.ui.model.LibraryCollection
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class StashViewModel(private val repository: StashRepository) : ViewModel() {
    private val allSaves: StateFlow<List<SaveEntity>> = repository.saves
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Active saves shown in Saves, Library and collections. */
    val saves: StateFlow<List<SaveEntity>> = allSaves
        .map { list -> list.filterNot { it.archived } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Archived saves, only shown in Settings → Archive. */
    val archivedSaves: StateFlow<List<SaveEntity>> = allSaves
        .map { list -> list.filter { it.archived } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val collections: StateFlow<List<CollectionEntity>> = repository.collections
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val entities: StateFlow<List<EntityEntity>> = repository.entities
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val library: StateFlow<List<LibraryCollection>> = combine(repository.collections, repository.saves) { collections, saves ->
        val activeSaves = saves.filterNot { it.archived }
        collections.map { collection ->
            val items = activeSaves.filter { it.collectionId == collection.id }
            LibraryCollection(
                id = collection.id,
                name = collection.name,
                coverPath = collection.coverPath,
                pinned = collection.pinned,
                saveCount = items.size,
                previewPaths = items.take(3).map { it.thumbnailPath },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _videoLoading = MutableStateFlow<Set<String>>(emptySet())
    val videoLoading: StateFlow<Set<String>> = _videoLoading.asStateFlow()

    private val _videoErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    val videoErrors: StateFlow<Map<String, String>> = _videoErrors.asStateFlow()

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

    fun deleteCollection(id: String) {
        viewModelScope.launch { repository.deleteCollection(id) }
    }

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
        viewModelScope.launch { repository.deleteSaves(saveIds) }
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
            _messages.tryEmit("Reanalyzing…")
        }
    }

    /** Downloads the video again for old Instagram/TikTok saves that were analyzed before videos were kept. */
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

    fun archiveSave(saveId: String) {
        viewModelScope.launch { repository.setArchived(saveId, true) }
    }

    fun restoreSave(saveId: String) {
        viewModelScope.launch { repository.setArchived(saveId, false) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as StashApplication
                StashViewModel(app.repository)
            }
        }
    }
}
