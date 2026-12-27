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
import com.stash.app.data.db.CollectionEntity
import com.stash.app.data.db.SaveEntity
import com.stash.app.ui.model.LibraryCollection
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class StashViewModel(private val repository: StashRepository) : ViewModel() {
    val saves: StateFlow<List<SaveEntity>> = repository.saves
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val collections: StateFlow<List<CollectionEntity>> = repository.collections
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val library: StateFlow<List<LibraryCollection>> = combine(repository.collections, repository.saves) { collections, saves ->
        collections.map { collection ->
            val items = saves.filter { it.collectionId == collection.id }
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

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as StashApplication
                StashViewModel(app.repository)
            }
        }
    }
}
