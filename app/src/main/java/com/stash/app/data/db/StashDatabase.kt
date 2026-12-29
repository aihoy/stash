package com.stash.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [CollectionEntity::class, SaveEntity::class],
    version = 6,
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

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE saves ADD COLUMN tags TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE saves ADD COLUMN takeaways TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE saves ADD COLUMN entities TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE saves ADD COLUMN entityName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE saves ADD COLUMN confidence REAL NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE saves ADD COLUMN statusMessage TEXT NOT NULL DEFAULT ''")
                val capitalised = listOf(
                    "anime" to "Anime", "series" to "Series", "film" to "Film", "manga" to "Manga",
                    "manhwa" to "Manhwa", "book" to "Book", "software" to "Software", "game" to "Game",
                    "recipe" to "Recipe", "workout" to "Workout", "product" to "Product", "place" to "Place",
                    "article" to "Article", "video" to "Video", "note" to "Note", "other" to "Other",
                )
                capitalised.forEach { (lower, display) ->
                    db.execSQL("UPDATE saves SET type = '$display' WHERE type = '$lower'")
                }
            }
        }

        fun create(context: Context): StashDatabase =
            Room.databaseBuilder(context, StashDatabase::class.java, "stash.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .build()
    }
}
