package me.rerere.rikkahub.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import me.rerere.rikkahub.data.db.entity.WorldFlowerEntity

@Dao
interface WorldFlowerDAO {
    @Insert
    suspend fun insert(flower: WorldFlowerEntity): Long

    @Query("SELECT * FROM world_flowers WHERE assistant_id = :assistantId ORDER BY created_at DESC")
    suspend fun getByAssistant(assistantId: String): List<WorldFlowerEntity>

    /** 花瓶里还没送出去的花 */
    @Query("SELECT * FROM world_flowers WHERE assistant_id = :assistantId AND gifted_to IS NULL ORDER BY created_at DESC")
    suspend fun getInVase(assistantId: String): List<WorldFlowerEntity>

    /** 扎束送出:只动还在花瓶里的那些行,顺带把花卡祝福写进同一束。返回实际送出的支数 */
    @Query("UPDATE world_flowers SET gifted_to = :to, gifted_at = :at, gift_note = :note WHERE assistant_id = :assistantId AND id IN (:ids) AND gifted_to IS NULL")
    suspend fun markGifted(assistantId: String, ids: List<Long>, to: String, at: Long, note: String?): Int

    @Query("SELECT * FROM world_flowers WHERE assistant_id = :assistantId AND id IN (:ids) ORDER BY created_at DESC")
    suspend fun getByIds(assistantId: String, ids: List<Long>): List<WorldFlowerEntity>
}
