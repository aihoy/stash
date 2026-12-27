package com.stash.app.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.stash.app.data.db.SaveEntity
import com.stash.app.ui.components.EmptyState
import com.stash.app.ui.components.PillSegmentedControl
import com.stash.app.ui.components.SaveCard
import com.stash.app.ui.model.LibraryCollection

enum class HomeTab(val label: String) {
    Saves("Saves"),
    Library("Library"),
}

@Composable
fun HomeScreen(
    saves: List<SaveEntity>,
    library: List<LibraryCollection>,
    onOpenCollection: (String) -> Unit,
    onCreateCollection: (String, Uri?) -> Unit,
    onRenameCollection: (String, String) -> Unit,
    onSetCollectionCover: (String, Uri) -> Unit,
    onRemoveCollectionCover: (String) -> Unit,
    onSetCollectionPinned: (String, Boolean) -> Unit,
    onDeleteCollection: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var tab by rememberSaveable { mutableStateOf(HomeTab.Saves) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PillSegmentedControl(
            options = HomeTab.entries,
            selected = tab,
            label = { it.label },
            onSelect = { tab = it },
        )
        AnimatedContent(
            targetState = tab,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
            label = "homeTabContent",
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) { current ->
            when (current) {
                HomeTab.Saves -> SavesTab(saves = saves)
                HomeTab.Library -> LibraryTab(
                    library = library,
                    onOpenCollection = onOpenCollection,
                    onCreateCollection = onCreateCollection,
                    onRenameCollection = onRenameCollection,
                    onSetCollectionCover = onSetCollectionCover,
                    onRemoveCollectionCover = onRemoveCollectionCover,
                    onSetCollectionPinned = onSetCollectionPinned,
                    onDeleteCollection = onDeleteCollection,
                )
            }
        }
    }
}

@Composable
private fun SavesTab(
    saves: List<SaveEntity>,
    modifier: Modifier = Modifier,
) {
    if (saves.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.BookmarkBorder,
            title = "Nothing saved yet",
            body = "Share a link or image to Stash and it will show up here.",
            modifier = modifier,
        )
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 118.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(saves, key = { it.id }) { save ->
            SaveCard(save = save, modifier = Modifier.animateItem())
        }
    }
}
