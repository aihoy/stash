package com.stash.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "collections")
data class CollectionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val coverPath: String? = null,
    val pinned: Boolean = false,
    val createdAt: Long,
)

@Entity(
    tableName = "saves",
    foreignKeys = [
        ForeignKey(
            entity = CollectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["collectionId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("collectionId")],
)
data class SaveEntity(
    @PrimaryKey val id: String,
    val title: String,
    val type: String,
    val source: String,
    val thumbnailPath: String? = null,
    val sourceUrl: String? = null,
    val collectionId: String? = null,
    val createdAt: Long,
)
