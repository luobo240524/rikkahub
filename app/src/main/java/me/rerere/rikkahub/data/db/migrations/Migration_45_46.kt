package me.rerere.rikkahub.data.db.migrations

import android.util.Log
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import me.rerere.rikkahub.data.db.DatabaseMigrationTracker

private const val TAG = "Migration_45_46"

/**
 * 花园难度(纯增量):world_state 加 garden_difficulty,旧行默认 standard(= 现状数值)。
 * 与 WorldConstants.GardenDifficulty/GardenProfile 配套;标准档行为不变。
 */
val Migration_45_46 = object : Migration(45, 46) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Log.i(TAG, "migrate: start migrate from 45 to 46 (garden_difficulty)")
        DatabaseMigrationTracker.onMigrationStart(45, 46)
        db.beginTransaction()
        try {
            db.execSQL(
                "ALTER TABLE `world_state` ADD COLUMN `garden_difficulty` TEXT NOT NULL DEFAULT 'standard'"
            )
            db.setTransactionSuccessful()
            Log.i(TAG, "migrate: migrate from 45 to 46 success")
        } finally {
            db.endTransaction()
            DatabaseMigrationTracker.onMigrationEnd()
        }
    }
}
