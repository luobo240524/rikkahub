package me.rerere.rikkahub.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 关系账本:每个助手一行,存「我和 TA 现在是什么关系」。
 *
 * 与 affect_state 的区别:情感是此刻的(分钟到小时),关系是慢变量(周-月),
 * 存三本账:
 *  - trust    信任 0..1:TA 说话算不算数、会不会伤我
 *  - intimacy 亲密 0..1:愿意让 TA 靠多近
 *  - debt     亏欠 0..1:我欠 TA 多少(TA 给过的好处还没回)
 *
 * 理论依据(结构有据、数值无依据,见 docs/AFFECT-NUMBERS.md 十一):
 *  - 关系质量是慢变量、且与即时情绪分离——Rusbult 投资模型把 commitment 与 satisfaction 分开;
 *  - 信任的不对称:破坏比建立快(Slovic 1993 的 trust asymmetry;人际关系研究同方向);
 *  - 亏欠来自互惠规范:受惠产生回馈义务(Gouldner 1960 的 norm of reciprocity)。
 */
@Entity(tableName = "affect_relationship")
data class AffectRelationshipEntity(
    @PrimaryKey
    @ColumnInfo("subject")
    val subject: String, // assistantId
    @ColumnInfo("trust", defaultValue = "0.35")
    val trust: Float = 0.35f, // 信任 0..1
    @ColumnInfo("intimacy", defaultValue = "0.2")
    val intimacy: Float = 0.2f, // 亲密 0..1
    @ColumnInfo("debt", defaultValue = "0")
    val debt: Float = 0f, // 亏欠 0..1
    @ColumnInfo("updated_at")
    val updatedAt: Long,
)
