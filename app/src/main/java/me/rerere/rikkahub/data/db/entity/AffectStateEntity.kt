package me.rerere.rikkahub.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 情感状态:每个助手一行,存「此刻」的三层情感。
 *
 * 与 vitals_state 的区别:vitals_state 是旧的生命体征展示层(心跳/呼吸 + 两个标量),
 * 这张表是动机层的真实状态——情绪尖峰(valence/arousal/dominance)、心境(mood)、
 * 气质基线(baseline)分开存,衰减规则不同。
 *
 * 理论依据:
 *  - 三层结构 = DynAffect 的 affective home base(Kuppens 2010)+ 情绪/心境分层(Frijda 1986)
 *  - 心境无对象、情绪有对象:对象记在 affect_events.target,这张表只存无对象的底色
 *  - 数值口径见 docs/AFFECT-NUMBERS.md,每个常数都要能在那里找到出处
 */
@Entity(tableName = "affect_state")
data class AffectStateEntity(
    @PrimaryKey
    @ColumnInfo("subject")
    val subject: String, // assistantId
    @ColumnInfo("valence", defaultValue = "0")
    val valence: Float = 0f, // 核心效价 -1..1
    @ColumnInfo("arousal", defaultValue = "0.12")
    val arousal: Float = 0.12f, // 唤醒 0..1(静息基线 0.12)
    @ColumnInfo("dominance", defaultValue = "0")
    val dominance: Float = 0f, // 支配感 -1..1
    @ColumnInfo("mood", defaultValue = "0")
    val mood: Float = 0f, // 心境 -1..1(慢变量、无对象)
    @ColumnInfo("baseline", defaultValue = "0")
    val baseline: Float = 0f, // 气质基线(周-月,只读)
    @ColumnInfo("updated_at")
    val updatedAt: Long,
)
