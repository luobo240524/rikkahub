package me.rerere.rikkahub.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import me.rerere.rikkahub.data.db.entity.InnerDreamEntity
import me.rerere.rikkahub.data.db.entity.InnerDriveEntity
import me.rerere.rikkahub.data.db.entity.InnerThoughtEntity

@Dao
interface InnerWorldDAO {
    // ---- 驱力状态(每助手每股一行) ----

    @Upsert
    suspend fun upsertDrives(drives: List<InnerDriveEntity>)

    @Query("SELECT * FROM inner_drives WHERE subject = :subject")
    suspend fun getDrives(subject: String): List<InnerDriveEntity>

    @Query("SELECT * FROM inner_drives WHERE subject = :subject AND `key` = :key")
    suspend fun getDrive(subject: String, key: String): InnerDriveEntity?

    @Query("DELETE FROM inner_drives WHERE subject = :subject")
    suspend fun deleteDrives(subject: String)

    // ---- 念头池 ----

    @Insert
    suspend fun insertThought(thought: InnerThoughtEntity): Long

    @Query("SELECT * FROM inner_thoughts WHERE subject = :subject ORDER BY created_at DESC LIMIT :limit")
    suspend fun latestThoughts(subject: String, limit: Int): List<InnerThoughtEntity>

    @Query("SELECT * FROM inner_thoughts WHERE subject = :subject ORDER BY created_at DESC LIMIT :limit")
    fun flowLatestThoughts(subject: String, limit: Int): Flow<List<InnerThoughtEntity>>

    @Query("SELECT COUNT(*) FROM inner_thoughts WHERE subject = :subject AND read = 0")
    suspend fun unreadThoughtCount(subject: String): Int

    @Query("SELECT COUNT(*) FROM inner_thoughts WHERE subject = :subject")
    suspend fun countThoughts(subject: String): Int

    @Query("UPDATE inner_thoughts SET read = 1 WHERE subject = :subject")
    suspend fun markAllThoughtsRead(subject: String)

    @Query("SELECT * FROM inner_thoughts WHERE subject = :subject ORDER BY created_at DESC LIMIT 1")
    suspend fun latestThought(subject: String): InnerThoughtEntity?

    /** 保留最近 limit 条,裁掉更旧的 */
    @Query(
        "DELETE FROM inner_thoughts WHERE subject = :subject AND id NOT IN " +
            "(SELECT id FROM inner_thoughts WHERE subject = :subject ORDER BY created_at DESC LIMIT :limit)"
    )
    suspend fun trimThoughts(subject: String, limit: Int)

    @Query("DELETE FROM inner_thoughts WHERE subject = :subject")
    suspend fun deleteThoughts(subject: String)

    // ---- 梦 ----

    @Insert
    suspend fun insertDream(dream: InnerDreamEntity): Long

    @Query("SELECT * FROM inner_dreams WHERE subject = :subject ORDER BY created_at DESC LIMIT :limit")
    suspend fun latestDreams(subject: String, limit: Int): List<InnerDreamEntity>

    @Query("SELECT * FROM inner_dreams WHERE subject = :subject ORDER BY created_at DESC LIMIT 1")
    suspend fun latestDream(subject: String): InnerDreamEntity?

    /** 当天(白天区间)是否已生成过,防重复 */
    @Query(
        "SELECT COUNT(*) FROM inner_dreams WHERE subject = :subject AND created_at >= :dayStart AND created_at < :dayEnd"
    )
    suspend fun countDreamsBetween(subject: String, dayStart: Long, dayEnd: Long): Int

    @Query("DELETE FROM inner_dreams WHERE subject = :subject")
    suspend fun deleteDreams(subject: String)
}
