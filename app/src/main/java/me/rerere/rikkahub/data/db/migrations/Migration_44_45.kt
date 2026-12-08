package me.rerere.rikkahub.data.db.migrations

import android.util.Log
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import me.rerere.rikkahub.data.db.DatabaseMigrationTracker

private const val TAG = "Migration_44_45"

/**
 * 关系账本(纯增量):affect_relationship,每助手一行,存信任/亲密/亏欠三本慢账。
 * 与 affect_state 分开:情绪是快变量、关系是慢变量,衰减常数完全不同。
 */
val Migration_44_45 = object : Migration(44, 45) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Log.i(TAG, "migrate: start migrate from 44 to 45 (affect_relationship)")
        DatabaseMigrationTracker.onMigrationStart(44, 45)
        db.beginTransaction()
        try {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `affect_relationship` (
                    `subject` TEXT NOT NULL,
                    `trust` REAL NOT NULL DEFAULT 0.35,
                    `intimacy` REAL NOT NULL DEFAULT 0.2,
                    `debt` REAL NOT NULL DEFAULT 0,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`subject`)
                )
                """.trimIndent()
            )
            db.setTransactionSuccessful()
            Log.i(TAG, "migrate: migrate from 44 to 45 success")
        } finally {
            db.endTransaction()
            DatabaseMigrationTracker.onMigrationEnd()
        }
    }
}
