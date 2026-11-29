package me.rerere.rikkahub.data.db.migrations

import android.util.Log
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import me.rerere.rikkahub.data.db.DatabaseMigrationTracker

private const val TAG = "Migration_40_41"

val Migration_40_41 = object : Migration(40, 41) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Log.i(TAG, "migrate: start migrate from 40 to 41 (inner_drives/inner_thoughts/inner_dreams)")
        DatabaseMigrationTracker.onMigrationStart(40, 41)
        db.beginTransaction()
        try {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `inner_drives` (
                    `subject` TEXT NOT NULL,
                    `key` TEXT NOT NULL,
                    `value` REAL NOT NULL,
                    `trend` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`subject`, `key`)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `inner_thoughts` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `subject` TEXT NOT NULL,
                    `text` TEXT NOT NULL,
                    `source` TEXT NOT NULL,
                    `read` INTEGER NOT NULL,
                    `created_at` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_inner_thoughts_subject_created_at` ON `inner_thoughts` (`subject`, `created_at`)"
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `inner_dreams` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `subject` TEXT NOT NULL,
                    `text` TEXT NOT NULL,
                    `imagery` TEXT NOT NULL,
                    `wake_mood` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_inner_dreams_subject_created_at` ON `inner_dreams` (`subject`, `created_at`)"
            )
            db.setTransactionSuccessful()
            Log.i(TAG, "migrate: migrate from 40 to 41 success")
        } finally {
            db.endTransaction()
            DatabaseMigrationTracker.onMigrationEnd()
        }
    }
}
