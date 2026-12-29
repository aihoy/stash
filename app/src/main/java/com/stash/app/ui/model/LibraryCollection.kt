package com.stash.app.ui.model

data class LibraryCollection(
    val id: String,
    val name: String,
    val coverPath: String?,
    val pinned: Boolean,
    val saveCount: Int,
    /** Up to three newest saves' thumbnails, newest first. Null entries have no thumbnail. */
    val previewPaths: List<String?>,
    val favourite: Boolean = false,
)
