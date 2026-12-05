package me.rerere.rikkahub.data.db.migrations

import android.util.Log
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import me.rerere.rikkahub.data.db.DatabaseMigrationTracker

private const val TAG = "Migration_42_43"

/**
 * 花园 v3:一茬一茬的循环。纯增量,现有花不丢。
 * - world_plants 加 4 列(settled_at 结算锚点 / quality 品质 / bloom_at 盛放时间 / cycle 茬数);
 *   旧 growth 是「园务动作计数」(0/6/14/26 四档),按原档位平移到新进度(0~1000);
 *   原本盛放的花把 bloom_at 记成现在,升级后还有 48 小时可剪;
 *   水分/照料/结算时间也重置成现在(v3 的计时从升级这一刻起算,旧时长不追罚);
 * - world_state 加 compost 堆肥(默认起始 2 袋);
 * - 新表 world_flowers(剪下来的花 = 花瓶 + 押花册)。
 */
val Migration_42_43 = object : Migration(42, 43) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Log.i(TAG, "migrate: start migrate from 42 to 43 (garden v3)")
        DatabaseMigrationTracker.onMigrationStart(42, 43)
        db.beginTransaction()
        try {
            val now = System.currentTimeMillis()
            db.execSQL("ALTER TABLE `world_plants` ADD COLUMN `settled_at` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `world_plants` ADD COLUMN `quality` INTEGER NOT NULL DEFAULT 100")
            db.execSQL("ALTER TABLE `world_plants` ADD COLUMN `bloom_at` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `world_plants` ADD COLUMN `cycle` INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                """
                UPDATE `world_plants` SET `growth` = CASE
                    WHEN `growth` >= 26 THEN 1000
                    WHEN `growth` >= 14 THEN 780
                    WHEN `growth` >= 6 THEN 60
                    ELSE 0
                END
                """.trimIndent()
            )
            db.execSQL("UPDATE `world_plants` SET `bloom_at` = $now WHERE `growth` >= 1000")
            // 升级这一刻重新起算:水分清零、照料/结算时间记成现在——旧时长不算到新系统头上,
            // 否则一升级就满盆虫草、原本盛放的花品质直接归零
            db.execSQL("UPDATE `world_plants` SET `thirst` = 0, `last_care_at` = $now, `settled_at` = $now")

            db.execSQL("ALTER TABLE `world_state` ADD COLUMN `compost` INTEGER NOT NULL DEFAULT 2")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `world_flowers` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `assistant_id` TEXT NOT NULL,
                    `species` TEXT NOT NULL,
                    `tier` INTEGER NOT NULL,
                    `actor` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    `gifted_to` TEXT,
                    `gifted_at` INTEGER,
                    `gift_note` TEXT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_world_flowers_assistant_id` ON `world_flowers` (`assistant_id`)")
            db.setTransactionSuccessful()
            Log.i(TAG, "migrate: migrate from 42 to 43 success")
        } finally {
            db.endTransaction()
            DatabaseMigrationTracker.onMigrationEnd()
        }
    }
}
