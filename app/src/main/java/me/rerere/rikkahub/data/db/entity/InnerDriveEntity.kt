package me.rerere.rikkahub.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity

/**
 * 内心世界驱力状态:每个助手每股一行(复合主键 upsert)。
 * 11 股驱力(想她/偏爱/分享欲/好奇/牵挂/野心/反思/无聊/情欲/难过/愤怒),
 * value 0~1 由 DriveEngine 纯函数结算:时间自然上涨 + 互动满足扣减,
 * 全部可追溯到事件或时长,不调模型(心潮机制本地化,数值先保守跑一周再调)。
 */
@Entity(tableName = "inner_drives", primaryKeys = ["subject", "key"])
data class InnerDriveEntity(
    @ColumnInfo("subject")
    val subject: String, // assistantId
    @ColumnInfo("key")
    val key: String, // DriveEngine.Drive.key
    @ColumnInfo("value")
    val value: Float = 0f,
    @ColumnInfo("trend")
    val trend: Int = 0, // 最近一次变化方向:+1 涨 / -1 落 / 0 平(页面箭头用)
    @ColumnInfo("updated_at")
    val updatedAt: Long,
)
