package me.rerere.rikkahub.data.db.migrations

import android.util.Log
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import me.rerere.rikkahub.data.db.DatabaseMigrationTracker

private const val TAG = "Migration_43_44"

/**
 * 关系账本(纯增量):affect_relationship,每助手一行,存信任/亲密/亏欠三本慢账。
 * 与 affect_state 分开:情绪是快变量、关系是慢变量,衰减常数完全不同。
 */
val Migration_43_44 = object : Migration(43, 44) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Log.i(TAG, "migrate: start migrate from 43 to 44 (affect_relationship)")
        DatabaseMigrationTracker.onMigrationStart(43, 44)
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
            Log.i(TAG, "migrate: migrate from 43 to 44 success")
        } finally {
            db.endTransaction()
            DatabaseMigrationTracker.onMigrationEnd()
        }
    }
}
