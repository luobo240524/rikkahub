package me.rerere.rikkahub.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 「你的世界」花园花盆:每助手 4 盆(slot 0-3),8 种花 species key。
 * v3 起按时间成长(growth 0~1000 = 播种到盛放的进度),数值真源在 WorldConstants/GardenEngine。
 * decay-on-read:仓库层读取时按距 settled_at/last_care_at 的小时数推进水分/生长/品质并落回;
 * 浇水只解渴,施肥催长;阶段由 growth + bloom_at 派生不落列,盛放 48 小时没剪即凋谢。
 * 换新种=删行重播种;多年生剪花后回到抽枝(cycle +1)。
 */
// 注解保持单行:KSP 2.3.10 下多行 @Entity(indices = [...]) 会让 Room 误报「未注解 @Entity」(2026-12-05 实测)
@Entity(tableName = "world_plants", indices = [Index(value = ["assistant_id"])])
data class WorldPlantEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo("assistant_id")
    val assistantId: String,
    @ColumnInfo("slot")
    val slot: Int, // 0-3 四盆
    @ColumnInfo("species")
    val species: String, // 8 种花 key,仓库层常量表映射显示名
    @ColumnInfo("growth")
    val growth: Int = 0, // 0~1000,播种到盛放的进度
    @ColumnInfo("waters")
    val waters: Int = 0, // 浇水次数(页面详情卡展示)
    @ColumnInfo("thirst")
    val thirst: Int = 0, // 0-100,越高越渴;浇水清零
    @ColumnInfo("has_pest")
    val hasPest: Boolean = false,
    @ColumnInfo("has_weed")
    val hasWeed: Boolean = false,
    @ColumnInfo("last_care_at")
    val lastCareAt: Long = 0,
    @ColumnInfo("planted_at")
    val plantedAt: Long,
    @ColumnInfo("settled_at", defaultValue = "0")
    val settledAt: Long = 0, // 上次结算时间(与 last_care_at 取较大者为锚点推进)
    @ColumnInfo("quality", defaultValue = "100")
    val quality: Int = 100, // 0~100 品质,干透/带虫会掉,盛放时折算星级
    @ColumnInfo("bloom_at", defaultValue = "0")
    val bloomAt: Long = 0, // 到达盛放的时间;0 = 还没开
    @ColumnInfo("cycle", defaultValue = "0")
    val cycle: Int = 0, // 多年生第几茬(0 起)
)
