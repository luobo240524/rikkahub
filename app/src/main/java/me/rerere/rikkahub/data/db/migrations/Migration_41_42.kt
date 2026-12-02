package me.rerere.rikkahub.data.db.migrations

import android.util.Log
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import me.rerere.rikkahub.data.db.DatabaseMigrationTracker

private const val TAG = "Migration_41_42"

/** 记忆文件夹表:只存空文件夹/标题/排序,文件归属仍由 memory_file.path 决定。 */
val Migration_41_42 = object : Migration(41, 42) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Log.i(TAG, "migrate: start migrate from 41 to 42 (memory_folder)")
        DatabaseMigrationTracker.onMigrationStart(41, 42)
        db.beginTransaction()
        try {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `memory_folder` (
                    `assistant_id` TEXT NOT NULL,
                    `path` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `sort_order` INTEGER NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    PRIMARY KEY(`assistant_id`, `path`)
                )
                """.trimIndent()
            )
            db.setTransactionSuccessful()
            Log.i(TAG, "migrate: migrate from 41 to 42 success")
        } finally {
            db.endTransaction()
            DatabaseMigrationTracker.onMigrationEnd()
        }
    }
}
