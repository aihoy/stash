package com.stash.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [CollectionEntity::class, SaveEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class StashDatabase : RoomDatabase() {
    abstract fun collectionDao(): CollectionDao

    abstract fun saveDao(): SaveDao

    companion object {
        fun create(context: Context): StashDatabase =
            Room.databaseBuilder(context, StashDatabase::class.java, "stash.db").build()
    }
}
