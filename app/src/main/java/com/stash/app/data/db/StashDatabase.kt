package com.stash.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [CollectionEntity::class, SaveEntity::class],
    version = 4,
    exportSchema = true,
)
abstract class StashDatabase : RoomDatabase() {
    abstract fun collectionDao(): CollectionDao

    abstract fun saveDao(): SaveDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE saves ADD COLUMN note TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE saves ADD COLUMN imagePaths TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE saves ADD COLUMN author TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE saves ADD COLUMN description TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE saves ADD COLUMN contentText TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE saves ADD COLUMN mediaPaths TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE saves ADD COLUMN status TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE saves ADD COLUMN aspectRatio REAL NOT NULL DEFAULT 0")
            }
        }

        fun create(context: Context): StashDatabase =
            Room.databaseBuilder(context, StashDatabase::class.java, "stash.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
    }
}
