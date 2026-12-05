package me.rerere.rikkahub.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 「你的世界」剪下来的花:花园收成流水,也是花瓶与押花册的数据源。
 * - 花瓶 = gifted_to 为空的行;送给 TA 记 'assistant',TA 送给你记 'user'(同一束共用 gifted_at)。
 * - 押花册按 species 聚合本表(朵数/最高星级/首采日期),不另建表。
 */
// 注解保持单行:KSP 2.3.10 下多行 @Entity(indices = [...]) 会让 Room 误报「未注解 @Entity」(2026-12-05 实测)
@Entity(tableName = "world_flowers", indices = [Index(value = ["assistant_id"])])
data class WorldFlowerEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo("assistant_id")
    val assistantId: String,
    @ColumnInfo("species")
    val species: String, // 8 种花 key
    @ColumnInfo("tier")
    val tier: Int, // 剪下时的品质星级 1~3
    @ColumnInfo("actor")
    val actor: String, // 谁剪的:user | assistant
    @ColumnInfo("created_at")
    val createdAt: Long,
    @ColumnInfo("gifted_to")
    val giftedTo: String? = null, // null=还在花瓶;assistant=送给了 TA;user=TA 送给了你
    @ColumnInfo("gifted_at")
    val giftedAt: Long? = null,
    @ColumnInfo("gift_note")
    val giftNote: String? = null,
)
