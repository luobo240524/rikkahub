package me.rerere.rikkahub.data.world

import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 花园 v3 结算引擎(纯函数,可单测)。growth 0~1000 = 播种到盛放的进度。
 *
 * decay-on-read:每次读取按「距上次结算的小时数」推进水分/生长/品质再落回,不需要后台任务。
 * - 生长:有水分才长,水分耗尽即暂停;生虫 ×0.5、长草 ×0.7(两个都有 ×0.35)。
 * - 水分:thirst 每小时 +4,到 100 为干透;浇水清零。
 * - 品质:干透每小时 -0.5、带虫每小时 -0.25(长草不掉品质);盛放时按品质定星级与收成朵数。
 */
object GardenEngine {
    const val GROWTH_MAX = 1000
    const val STAGE_WILTED = 6
    const val HOUR_MS = 3600_000L

    /** 六段:下标 0~5;[GardenEngine.STAGE_WILTED] = 凋谢 */
    val STAGES = listOf("种子", "发芽", "幼苗", "抽枝", "打苞", "盛放")

    /** growth 达到即进位;盛放 = 1000 */
    val STAGE_THRESHOLDS = listOf(0, 60, 280, 550, 780, 1000)

    data class Settle(
        val growth: Int,
        val thirst: Int,
        val quality: Int,
        val justBloomed: Boolean, // 这次结算刚好长满(还没开过的花)
    )

    /** 推进 hours 小时。growHours = 该花种播种到盛放的小时数;profile 为花园难度倍率(默认标准) */
    fun settle(
        growth: Int,
        thirst: Int,
        hasPest: Boolean,
        hasWeed: Boolean,
        quality: Int,
        bloomAt: Long,
        growHours: Int,
        hours: Float,
        profile: WorldConstants.GardenProfile = WorldConstants.gardenProfile(null),
    ): Settle {
        val h = hours.coerceAtLeast(0f)
        val thirstPerHour = WorldConstants.THIRST_PER_HOUR * profile.thirstRate
        val dryIn = (WorldConstants.THIRST_MAX - thirst).coerceAtLeast(0).toFloat() / thirstPerHour
        val wateredHours = min(h, dryIn)
        val dryHours = (h - dryIn).coerceAtLeast(0f)
        val speed = (if (hasPest) 0.5f else 1f) * (if (hasWeed) 0.7f else 1f)
        var nextGrowth = growth.coerceIn(0, GROWTH_MAX)
        var justBloomed = false
        if (bloomAt <= 0L) {
            // 四舍五入而不是截断:虫草叠加时 0.5×0.7 的浮点误差会把 175 截成 174
            val effectiveGrowHours = growHours.coerceAtLeast(1) * profile.growHoursRate
            nextGrowth = (nextGrowth + wateredHours * speed * GROWTH_MAX / effectiveGrowHours.coerceAtLeast(1f)).roundToInt()
                .coerceIn(0, GROWTH_MAX)
            justBloomed = nextGrowth >= GROWTH_MAX
        }
        val nextThirst = (thirst + h * thirstPerHour).toInt().coerceIn(0, WorldConstants.THIRST_MAX)
        val nextQuality = (quality - profile.qualityDryRate * dryHours - (if (hasPest) profile.qualityPestRate * h else 0f)).roundToInt()
            .coerceIn(0, WorldConstants.QUALITY_MAX)
        return Settle(nextGrowth, nextThirst, nextQuality, justBloomed)
    }

    /** -1 = 空盆;0~5 六段;[STAGE_WILTED] = 盛放后超过 BLOOM_KEEP_HOURS 没剪 */
    fun stageOf(growth: Int, bloomAt: Long, now: Long): Int {
        if (bloomAt > 0L) {
            return if (now >= bloomAt + WorldConstants.BLOOM_KEEP_HOURS * HOUR_MS) STAGE_WILTED else 5
        }
        var stage = 0
        STAGE_THRESHOLDS.forEachIndexed { i, t -> if (growth >= t) stage = i }
        return stage
    }

    /** 品质星级 1~3:≥85 ★★★ 上品,≥60 ★★,其余 ★ */
    fun tierOf(quality: Int): Int = when {
        quality >= WorldConstants.QUALITY_TIER3 -> 3
        quality >= WorldConstants.QUALITY_TIER2 -> 2
        else -> 1
    }

    /** 剪花可得朵数:★★★ 两朵,其余一朵 */
    fun harvestCount(tier: Int): Int = if (tier >= 3) 2 else 1

    /** 当前段内进度 0~100(详情卡小进度条);已到盛放阈值没有下一段,恒 100 */
    fun stageProgress(growth: Int): Int {
        val stage = stageOf(growth, 0L, 0L)
        if (stage >= STAGE_THRESHOLDS.lastIndex) return 100
        val lo = STAGE_THRESHOLDS[stage]
        val hi = STAGE_THRESHOLDS[stage + 1]
        return ((growth - lo) * 100f / (hi - lo)).toInt().coerceIn(0, 100)
    }

    /** 盛放还剩多久可剪(毫秒);不到 0 当 0 */
    fun bloomLeftMs(bloomAt: Long, now: Long): Long =
        (bloomAt + WorldConstants.BLOOM_KEEP_HOURS * HOUR_MS - now).coerceAtLeast(0L)

    /** 多年生这一茬剪完/修剪后还能不能再开 */
    fun canRegrow(species: String, cycle: Int): Boolean =
        WorldConstants.FLOWERS[species]?.perennial == true && cycle + 1 < WorldConstants.PERENNIAL_MAX_CYCLES

    /** 「1 天 8 小时」这类剩余时间文案;不足一天只报小时 */
    fun leftText(ms: Long): String {
        val totalHours = ms / HOUR_MS
        val days = totalHours / 24
        val hours = totalHours % 24
        return when {
            days > 0 && hours > 0 -> "${days}天${hours}小时"
            days > 0 -> "${days}天"
            else -> "${hours}小时"
        }
    }
}
