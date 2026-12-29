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
import com.stash.app.data.fetch.ContentFetchScheduler
import com.stash.app.data.settings.AppPreferences
import com.stash.app.data.share.ShareLinks
import com.stash.app.data.share.SharePayload
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ShareCollectionRow(
    val id: String,
    val name: String,
    val coverPath: String?,
    val previewPaths: List<String?>,
    val saveCount: Int,
    val pinned: Boolean,
    val favourite: Boolean,
)

data class ShareUiState(
    val duplicateTitle: String? = null,
    val duplicateCollection: String? = null,
    val duplicateId: String? = null,
    val saving: Boolean = false,
)

sealed interface ShareEvent {
    data class Saved(val message: String) : ShareEvent
    data class Failed(val message: String) : ShareEvent
}

class ShareViewModel(
    private val repository: StashRepository,
    private val appContext: Context,
    private val appPreferences: AppPreferences,
) : ViewModel() {
    val collections: StateFlow<List<ShareCollectionRow>> =
        combine(repository.collections, repository.saves, appPreferences.state) { cols, saves, prefs ->
            val recentIndex = prefs.recentCollectionIds.withIndex().associate { it.value to it.index }
            val activeSaves = saves.filter { !it.archived && it.trashedAt == 0L }
            cols.sortedWith(
                compareByDescending<com.stash.app.data.db.CollectionEntity> { it.pinned }
                    .thenByDescending { it.favourite }
                    .thenBy { recentIndex[it.id] ?: Int.MAX_VALUE }
                    .thenBy { it.name.lowercase() },
            ).map { collection ->
                val items = activeSaves
                    .filter { it.collectionId == collection.id }
                    .sortedByDescending { it.createdAt }
                ShareCollectionRow(
                    id = collection.id,
                    name = collection.name,
                    coverPath = collection.coverPath,
                    previewPaths = items.take(3).map { it.thumbnailPath },
                    saveCount = items.size,
                    pinned = collection.pinned,
                    favourite = collection.favourite,
                )
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _state = MutableStateFlow(ShareUiState())
    val state: StateFlow<ShareUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<ShareEvent>(extraBufferCapacity = 2)
    val events: SharedFlow<ShareEvent> = _events.asSharedFlow()

    private val resolvedLinks = mutableMapOf<String, String>()
    private var checkedUrl: String? = null

    fun checkDuplicate(payload: SharePayload) {
        val url = payload.primaryUrl ?: return
        if (checkedUrl == url) return
        checkedUrl = url
        viewModelScope.launch {
            val canonical = repository.resolveLink(url) ?: url
            if (canonical != url) resolvedLinks[url] = canonical
            val existing = repository.findDuplicateLink(canonical) ?: return@launch
            val collection = existing.collectionId?.let { repository.getCollectionName(it) }
            _state.update {
                it.copy(
                    duplicateTitle = existing.title,
                    duplicateCollection = collection,
                    duplicateId = existing.id,
                )
            }
        }
    }

    fun save(payload: SharePayload, collectionId: String?, collectionName: String?) {
        if (_state.value.saving) return
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            if (performSave(payload, collectionId)) {
                scheduleContentFetch(payload)
                _events.emit(ShareEvent.Saved(savedMessage(payload, collectionName)))
            } else {
                _state.update { it.copy(saving = false) }
                _events.emit(ShareEvent.Failed("Couldn't save that. Please try again."))
            }
        }
    }

    fun createCollectionAndSave(payload: SharePayload, name: String) {
        if (_state.value.saving) return
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            val id = repository.createCollection(clean, null)
            if (id != null && performSave(payload, id)) {
                scheduleContentFetch(payload)
                _events.emit(ShareEvent.Saved(savedMessage(payload, clean)))
            } else {
                _state.update { it.copy(saving = false) }
                _events.emit(ShareEvent.Failed("Couldn't save that. Please try again."))
            }
        }
    }

    private suspend fun performSave(payload: SharePayload, collectionId: String?): Boolean =
        if (payload.images.isNotEmpty()) {
            repository.saveSharedImages(payload.images, collectionId)
        } else {
            repository.saveSharedTexts(payload.texts, collectionId, resolvedLinks.toMap())
        }

    private fun scheduleContentFetch(payload: SharePayload) {
        if (payload.texts.any { ShareLinks.firstUrl(it) != null }) {
            ContentFetchScheduler.schedule(appContext)
        } else {
            AnalysisScheduler.schedule(appContext)
        }
    }

    private fun savedMessage(payload: SharePayload, collectionName: String?): String {
        val what = when {
            payload.images.size > 1 -> "${payload.images.size} images"
            payload.texts.size > 1 -> "${payload.texts.size} links"
            else -> null
        }
        return when {
            collectionName != null && what != null -> "Saved $what to $collectionName"
            collectionName != null -> "Saved to $collectionName"
            what != null -> "Saved $what"
            else -> "Saved"
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as StashApplication
                ShareViewModel(app.repository, app.applicationContext, app.appPreferences)
            }
        }
    }
}
