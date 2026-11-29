package me.rerere.rikkahub.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 念头池:TA 每轮对话后「冒出来的念头」与心声,第一人称一句。
 * surfaced = 兜底分析器每轮真吐(零额外请求);dream = 梦醒后的余韵。
 * 未读数给小屋念头卡角标;只保留最近 50 条(插入时顺手裁剪)。
 */
@Entity(
    tableName = "inner_thoughts",
    indices = [
        Index(value = ["subject", "created_at"], unique = false),
    ]
)
data class InnerThoughtEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo("subject")
    val subject: String, // assistantId
    @ColumnInfo("text")
    val text: String,
    @ColumnInfo("source")
    val source: String, // surfaced / dream
    @ColumnInfo("read")
    val read: Int = 0,
    @ColumnInfo("created_at")
    val createdAt: Long,
)
