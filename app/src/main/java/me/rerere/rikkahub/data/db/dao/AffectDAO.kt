package me.rerere.rikkahub.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import me.rerere.rikkahub.data.db.entity.AffectEventEntity
import me.rerere.rikkahub.data.db.entity.AffectRelationshipEntity
import me.rerere.rikkahub.data.db.entity.AffectStateEntity

@Dao
interface AffectDAO {

    // ---- 状态(每助手一行) ----

    @Query("SELECT * FROM affect_state WHERE subject = :subject LIMIT 1")
    suspend fun getState(subject: String): AffectStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertState(state: AffectStateEntity)

    // ---- 情绪事件 ----

    @Insert
    suspend fun insertEvent(event: AffectEventEntity): Long

    @Query("SELECT * FROM affect_events WHERE subject = :subject ORDER BY created_at DESC LIMIT :limit")
    suspend fun recentEvents(subject: String, limit: Int): List<AffectEventEntity>

    @Query("SELECT * FROM affect_events WHERE subject = :subject AND created_at >= :since ORDER BY created_at DESC")
    suspend fun eventsSince(subject: String, since: Long): List<AffectEventEntity>

    /** 还活着的情绪(未过 decay_at),按强度降序 */
    @Query(
        "SELECT * FROM affect_events WHERE subject = :subject AND decay_at > :now " +
            "ORDER BY intensity DESC LIMIT :limit"
    )
    suspend fun liveEvents(subject: String, now: Long, limit: Int): List<AffectEventEntity>

    @Query("UPDATE affect_events SET rumination_count = rumination_count + 1 WHERE id = :id")
    suspend fun bumpRumination(id: Long)

    /** 反刍续命:每次又想起,存活截止往后推 */
    @Query("UPDATE affect_events SET decay_at = decay_at + :extraMs WHERE id = :id")
    suspend fun extendDecay(id: Long, extraMs: Long)

    @Query("DELETE FROM affect_events WHERE decay_at < :before")
    suspend fun purgeExpired(before: Long)

    // ---- r435:清零回归初始值 ----

    @Query("DELETE FROM affect_state WHERE subject = :subject")
    suspend fun clearState(subject: String)

    @Query("DELETE FROM affect_events WHERE subject = :subject")
    suspend fun clearEvents(subject: String)

    @Query("DELETE FROM affect_relationship WHERE subject = :subject")
    suspend fun clearRelationship(subject: String)

    // ---- 关系账本(每助手一行) ----

    @Query("SELECT * FROM affect_relationship WHERE subject = :subject LIMIT 1")
    suspend fun getRelationship(subject: String): AffectRelationshipEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRelationship(row: AffectRelationshipEntity)

    /** 展示层用:状态行变化时自动重组 */
    @Query("SELECT * FROM affect_state WHERE subject = :subject LIMIT 1")
    fun flowState(subject: String): Flow<AffectStateEntity?>

    /** 展示层用:最近事件(活着的由调用方按 decay_at 过滤,30 秒 ticker 会重算) */
    @Query("SELECT * FROM affect_events WHERE subject = :subject ORDER BY created_at DESC LIMIT 10")
    fun flowRecentEvents(subject: String): Flow<List<AffectEventEntity>>

    /** 展示层用:关系账本(信任/亲密/亏欠)。关系是慢变量,不需要 ticker 重算,但页面要能实时看到变化 */
    @Query("SELECT * FROM affect_relationship WHERE subject = :subject")
    fun flowRelationship(subject: String): Flow<AffectRelationshipEntity?>
}
