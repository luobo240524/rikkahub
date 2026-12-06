package me.rerere.rikkahub.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 情绪事件:一条 = 一次评价产生的情绪。
 *
 * 为什么单独一张表:
 *  1. **对象**——情绪必须指向某人/某事(target)。没有对象的是心境,留在 affect_state。
 *  2. **反刍**——同一件事被反复想起会延长情绪(Response Styles Theory, Nolen-Hoeksema 1991),
 *     rumination_count 就是「又想起一次」的计数,念头池里同主题重现时 +1。
 *  3. **可审计**——appraisal 存 12 维原始分,任何一次情绪变化都能倒查是哪个事件、哪几个维度导致的。
 *
 * 类别与行动倾向的取值见 AffectEngine.Category / Tendency。
 */
@Entity(
    tableName = "affect_events",
    indices = [
        Index(value = ["subject", "created_at"], unique = false),
    ]
)
data class AffectEventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo("subject")
    val subject: String, // assistantId
    @ColumnInfo("source")
    val source: String, // chat / moment / letter / pet / checkin / secret / dream / idle
    @ColumnInfo("target", defaultValue = "")
    val target: String = "", // 对象:user / self / world / 空=无对象
    @ColumnInfo("category")
    val category: String, // AffectEngine.Category.name
    @ColumnInfo("intensity")
    val intensity: Float, // 0..1
    @ColumnInfo("tendency")
    val tendency: String, // AffectEngine.Tendency.name
    @ColumnInfo("trigger", defaultValue = "")
    val trigger: String = "", // 起因一句话(给人看的)
    @ColumnInfo("appraisal", defaultValue = "")
    val appraisal: String = "", // 12 维原始分 JSON(可审计)
    @ColumnInfo("rumination_count", defaultValue = "0")
    val ruminationCount: Int = 0,
    @ColumnInfo("created_at")
    val createdAt: Long,
    @ColumnInfo("decay_at")
    val decayAt: Long, // 按类别给的存活截止(Verduyn 表换算),到点后可清理
)
