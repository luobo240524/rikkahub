package me.rerere.rikkahub.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * TA 的梦:每天早上由快速模型从近期念头/对话/记忆原料生成一条(真睡过才有),
 * 梦带意象与醒来心情;页面折角纸点开读。
 */
@Entity(
    tableName = "inner_dreams",
    indices = [
        Index(value = ["subject", "created_at"], unique = false),
    ]
)
data class InnerDreamEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo("subject")
    val subject: String, // assistantId
    @ColumnInfo("text")
    val text: String,
    @ColumnInfo("imagery")
    val imagery: String = "", // 意象关键词,顿号分隔
    @ColumnInfo("wake_mood")
    val wakeMood: String = "", // 醒来心情一个词
    @ColumnInfo("created_at")
    val createdAt: Long,
)
