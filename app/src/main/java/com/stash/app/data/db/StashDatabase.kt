package com.stash.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [CollectionEntity::class, SaveEntity::class, EntityEntity::class],
    version = 12,
    exportSchema = true,
)
abstract class StashDatabase : RoomDatabase() {
    abstract fun collectionDao(): CollectionDao

    abstract fun saveDao(): SaveDao

    abstract fun entityDao(): EntityDao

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

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `entities` (" +
                        "`entityKey` TEXT NOT NULL, `name` TEXT NOT NULL, `rawName` TEXT NOT NULL, " +
                        "`category` TEXT NOT NULL, `provider` TEXT NOT NULL, `providerId` TEXT NOT NULL, " +
                        "`coverUrl` TEXT NOT NULL, `year` TEXT NOT NULL, `genres` TEXT NOT NULL, " +
                        "`synopsis` TEXT NOT NULL, `score` TEXT NOT NULL, `link` TEXT NOT NULL, " +
                        "`status` TEXT NOT NULL, `statusMessage` TEXT NOT NULL, `candidatesJson` TEXT NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`entityKey`))",
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE saves ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE saves ADD COLUMN originalTitle TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE saves ADD COLUMN titleEdited INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE saves ADD COLUMN titleNeedsAi INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE saves ADD COLUMN titlePrepared INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE saves ADD COLUMN needsThumbnailFetch INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE saves ADD COLUMN favourite INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE saves ADD COLUMN entitiesEdited INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE saves ADD COLUMN trashedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE collections ADD COLUMN favourite INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entities ADD COLUMN recipeJson TEXT NOT NULL DEFAULT ''")
            }
        }

        fun create(context: Context): StashDatabase =
            Room.databaseBuilder(context, StashDatabase::class.java, "stash.db")
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10,
                    MIGRATION_10_11,
                    MIGRATION_11_12,
                )
                .build()
    }
}
