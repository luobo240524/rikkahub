package me.rerere.rikkahub.data.db.migrations

import android.util.Log
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import me.rerere.rikkahub.data.db.DatabaseMigrationTracker

private const val TAG = "Migration_43_44"

/**
 * 情感-动机层(纯增量):
 * 1. affect_state:每助手一行,情绪尖峰 / 心境 / 气质基线分开存;
 * 2. affect_events:情绪事件(带对象、12 维评价原始分、反刍计数、按类别算出的存活截止)。
 * 旧 vitals_state 不动,两张表并行,便于回滚与对照。
 */
val Migration_43_44 = object : Migration(43, 44) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Log.i(TAG, "migrate: start migrate from 43 to 44 (affect)")
        DatabaseMigrationTracker.onMigrationStart(43, 44)
        db.beginTransaction()
        try {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `affect_state` (
                    `subject` TEXT NOT NULL,
                    `valence` REAL NOT NULL DEFAULT 0,
                    `arousal` REAL NOT NULL DEFAULT 0.12,
                    `dominance` REAL NOT NULL DEFAULT 0,
                    `mood` REAL NOT NULL DEFAULT 0,
                    `baseline` REAL NOT NULL DEFAULT 0,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`subject`)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `affect_events` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `subject` TEXT NOT NULL,
                    `source` TEXT NOT NULL,
                    `target` TEXT NOT NULL DEFAULT '',
                    `category` TEXT NOT NULL,
                    `intensity` REAL NOT NULL,
                    `tendency` TEXT NOT NULL,
                    `trigger` TEXT NOT NULL DEFAULT '',
                    `appraisal` TEXT NOT NULL DEFAULT '',
                    `rumination_count` INTEGER NOT NULL DEFAULT 0,
                    `created_at` INTEGER NOT NULL,
                    `decay_at` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_affect_events_subject_created_at` " +
                    "ON `affect_events` (`subject`, `created_at`)"
            )
            db.setTransactionSuccessful()
            Log.i(TAG, "migrate: migrate from 43 to 44 success")
        } finally {
            db.endTransaction()
            DatabaseMigrationTracker.onMigrationEnd()
        }
    }
}
