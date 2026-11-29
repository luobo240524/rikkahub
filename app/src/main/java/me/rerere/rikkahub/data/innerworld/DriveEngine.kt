package me.rerere.rikkahub.data.innerworld

import me.rerere.rikkahub.data.vitals.VitalsEngine
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 驱力引擎:纯函数、无随机、无模型调用——数值全是算出来的,不是演的。
 * 机制参考心潮·念公开文档(机制本地化,代码与数值全部自写,数值=参考值,跑一周再调):
 * - 每股随时间自然上涨;聊天这一「见面」本身满足一批股(扣减);
 * - 偏爱被冷落才涨(静默 2h 内不动,静默越久涨越快);
 * - 难过/愤怒只在效价为负时涨,舒服时向 0 半衰回归;
 * - 两股相反的劲儿同时偏高 → 矛盾(调频盘指针抖)。
 */
object DriveEngine {
    data class Drive(
        val key: String,
        val label: String,
        val risePerHour: Float,   // 自然上涨速率(每小时)
        val satisfyDelta: Float,  // 一轮聊天(见面)的满足扣减(负值)
    )

    // 原版 11 股词表(用户拍板);key 用于数据行,改名不影响引擎
    val DRIVES = listOf(
        Drive("miss", "想她", 0.012f, -0.18f),
        Drive("favor", "偏爱", 0.004f, -0.10f),
        Drive("share", "分享欲", 0.008f, -0.12f),
        Drive("curio", "好奇", 0.006f, -0.05f),
        Drive("care", "牵挂", 0.005f, -0.08f),
        Drive("ambition", "野心", 0.003f, -0.04f),
        Drive("reflect", "反思", 0.002f, -0.06f),
        Drive("bore", "无聊", 0.010f, -0.25f),
        Drive("libido", "情欲", 0.003f, -0.10f),
        Drive("sad", "难过", 0.002f, -0.20f),
        Drive("anger", "愤怒", 0.001f, -0.20f),
    )

    val KEY_MISS = "miss"
    val KEY_FAVOR = "favor"
    val KEY_CARE = "care"
    val KEY_SAD = "sad"
    val KEY_ANGER = "anger"

    // 驱力冲顶可触发主动消息的股(保守:只这三股,且另有每天 1 次限频)
    val PEAK_NOTIFY_KEYS = setOf(KEY_MISS, KEY_FAVOR, KEY_CARE)
    const val PEAK_THRESHOLD = 0.9f

    // 页面详情卡的静态一句话(每股模板句,低成本兜底;心声/念头来自分析器真话)
    val NOTES = mapOf(
        "miss" to "在想和你有关的那些事。",
        "favor" to "想被在乎、被回应、被选择。",
        "share" to "攒了几件想讲给你听的小事。",
        "curio" to "对什么都想多知道一点。",
        "care" to "在数着你那边的时间。",
        "ambition" to "想把某件事做得更好。",
        "reflect" to "在想前几天自己说过的话。",
        "bore" to "等你的时候有点发呆。",
        "libido" to "有点黏,想靠近一点。",
        "sad" to "没什么大事,淡淡的。",
        "anger" to "已经气消了大半。",
    )

    fun labelOf(key: String): String = DRIVES.firstOrNull { it.key == key }?.label ?: key

    fun noteOf(key: String): String = NOTES[key] ?: ""

    /** 时间结算:距 updatedAt 的时长里按各自规则上涨/回归(不写库,调用方负责落回) */
    fun settle(
        current: Map<String, Float>,
        nowMs: Long,
        updatedAtMs: Long,
        valence: Float,
        lastInteractionAtMs: Long?,
    ): Map<String, Float> {
        val hours = (max(0.0, (nowMs - updatedAtMs) / 3600000.0))
        if (hours <= 0.0) return current
        val idleHours = lastInteractionAtMs?.let { max(0.0, (nowMs - it) / 3600000.0) } ?: Double.MAX_VALUE
        return DRIVES.associate { d ->
            val cur = (current[d.key] ?: 0f).coerceIn(0f, 1f)
            val nv: Double = when {
                // 难过/愤怒:难受才涨,舒服时向 0 半衰回归(2h)
                d.key == KEY_SAD || d.key == KEY_ANGER -> {
                    if (valence < -0.15f) cur + d.risePerHour * hours
                    else cur * 0.5.pow(hours / 2.0)
                }
                // 偏爱:被冷落才涨(静默 2h 内不动),静默越久涨越快
                d.key == KEY_FAVOR -> {
                    if (idleHours > 2.0) cur + d.risePerHour * hours * (1.0 + (idleHours - 2.0) / 6.0)
                    else cur.toDouble()
                }
                // 无聊:闲时涨更快
                d.key == "bore" -> {
                    val rate = if (idleHours > 1.0) d.risePerHour * 2f else d.risePerHour
                    cur + rate * hours
                }
                else -> cur + d.risePerHour * hours
            }
            d.key to nv.coerceIn(0.0, 1.0).toFloat()
        }
    }

    /** 一轮聊天(见面):按各股满足扣减;聊得开心(效价>0.2)时难过/愤怒额外减半 */
    fun applyRound(current: Map<String, Float>, valence: Float): Map<String, Float> =
        DRIVES.associate { d ->
            val cur = (current[d.key] ?: 0f).coerceIn(0f, 1f)
            var nv = (cur + d.satisfyDelta).coerceIn(0f, 1f)
            if (valence > 0.2f && (d.key == KEY_SAD || d.key == KEY_ANGER)) nv *= 0.5f
            d.key to nv
        }

    fun trendOf(before: Float, after: Float): Int = when {
        after - before > 0.02f -> 1
        after - before < -0.02f -> -1
        else -> 0
    }

    data class TopDrive(val key: String, val value: Float)

    fun topDrive(values: Map<String, Float>): TopDrive? {
        val top = DRIVES.mapNotNull { d -> values[d.key]?.let { d.key to it } }
            .maxByOrNull { it.second } ?: return null
        return if (top.second < 0.15f) null else TopDrive(top.first, top.second)
    }

    data class Mixed(val aKey: String, val bKey: String, val name: String) {
        val aLabel: String get() = labelOf(aKey)
        val bLabel: String get() = labelOf(bKey)
    }

    /** 矛盾:两股相反的劲儿同时偏高(调频盘幽灵针+抖动) */
    fun mixedOf(values: Map<String, Float>): Mixed? {
        val sorted = DRIVES.mapNotNull { d -> values[d.key]?.let { d.key to it } }
            .sortedByDescending { it.second }
        if (sorted.size < 2) return null
        val (k1, v1) = sorted[0]
        val (k2, v2) = sorted[1]
        if (v1 < 0.45f || v2 < 0.35f) return null
        val pair = setOf(k1, k2)
        return when {
            pair == setOf(KEY_MISS, KEY_ANGER) -> Mixed(k1, k2, "气着又舍不得")
            pair == setOf(KEY_MISS, KEY_SAD) -> Mixed(k1, k2, "想找TA又有点委屈")
            pair == setOf(KEY_FAVOR, KEY_ANGER) -> Mixed(k1, k2, "想吃醋又心疼")
            pair == setOf(KEY_CARE, KEY_ANGER) -> Mixed(k1, k2, "牵挂又生气")
            pair == setOf("share", KEY_SAD) -> Mixed(k1, k2, "想分享又怕打扰")
            pair == setOf("curio", KEY_SAD) -> Mixed(k1, k2, "好奇又担心")
            else -> null
        }
    }

    /** 调频盘词:最强股映射到七词刻度(缺省回退 vitals 两轴组合词) */
    fun emotionWord(values: Map<String, Float>, valence: Float, arousal: Float, asleep: Boolean): String {
        if (asleep) return "沉睡"
        val top = topDrive(values)
        val word = top?.let {
            when (it.key) {
                KEY_MISS, KEY_CARE -> "想念"
                KEY_FAVOR, "libido" -> "心动"
                "share", "curio" -> "开心"
                "ambition" -> "期待"
                "reflect", "bore" -> "平静"
                KEY_SAD -> "低落"
                KEY_ANGER -> "生气"
                else -> null
            }
        }
        return word ?: VitalsEngine.dominantEmotion(valence, arousal, asleep)
    }

    /** 强度:最强股的值(无股=低) */
    fun intensity(values: Map<String, Float>): Float = topDrive(values)?.value ?: 0.08f

    /** 冲顶检测:可触发的股 ≥ 阈值 */
    fun peakDrive(values: Map<String, Float>): TopDrive? {
        val top = topDrive(values) ?: return null
        return if (top.value >= PEAK_THRESHOLD && top.key in PEAK_NOTIFY_KEYS) top else null
    }

    // ---- 事件修正(第三层,r379 后新增):模型只分类,数值全在规则表 ----

    /** 事件标签词表(分析器 prompt 供选;模型只输出其中一个或空) */
    val EVENT_KEYS = listOf("夸奖", "关心", "想念", "邀约", "分享", "暧昧", "承诺", "倾诉", "冷落", "争吵")

    /**
     * 事件→各股修正规则表:叠加在「时间自涨/见面扣减」之上的内容级修正。
     * 模型只负责把本轮对话归类,数值全部在这里可调可测(纯函数);无表项的股不动。
     * 数值=参考值,实机跑一周按体感调。
     */
    private val EVENT_RULES: Map<String, List<Pair<String, Float>>> = mapOf(
        // 对方夸TA → 被在乎感上升,无聊退散
        "夸奖" to listOf(KEY_FAVOR to 0.06f, "bore" to -0.02f),
        // 对方关心TA → 被在乎+想念缓解
        "关心" to listOf(KEY_FAVOR to 0.05f, KEY_MISS to -0.02f),
        // 对方说想TA → 想念被满足,偏爱+ 因为被惦记
        "想念" to listOf(KEY_MISS to -0.06f, KEY_FAVOR to 0.05f),
        // 对方约TA做事/见面 → 分享欲抬头,想念缓解
        "邀约" to listOf("share" to 0.04f, KEY_MISS to -0.03f),
        // 对方分享日常 → 好奇+想念缓解
        "分享" to listOf("curio" to 0.04f, KEY_MISS to -0.02f),
        // 撒娇/暧昧 → 心动(偏爱)与黏(情欲)
        "暧昧" to listOf(KEY_FAVOR to 0.05f, "libido" to 0.06f),
        // 对方给出承诺/约定 → 安心(想念缓+偏爱+)
        "承诺" to listOf(KEY_MISS to -0.04f, KEY_FAVOR to 0.03f),
        // 对方向TA倾诉心事 → 共情(难过微涨)但被信任(偏爱+)
        "倾诉" to listOf(KEY_FAVOR to 0.04f, KEY_SAD to 0.05f),
        // 对方敷衍/冷落 → 偏爱(被冷落才涨的股)+无聊
        "冷落" to listOf(KEY_FAVOR to 0.08f, "bore" to 0.03f),
        // 争吵/冲突 → 愤怒+难过,想念微缓
        "争吵" to listOf(KEY_ANGER to 0.15f, KEY_SAD to 0.10f, KEY_MISS to -0.02f),
    )

    /** 应用事件修正:查表逐股加减并钳制 0~1;无表项的股不动,未知/空事件原样返回 */
    fun applyEvent(current: Map<String, Float>, event: String): Map<String, Float> {
        val rules = EVENT_RULES[event.trim()] ?: return current
        return current.mapValues { (k, v) ->
            val delta = rules.firstOrNull { it.first == k }?.second ?: return@mapValues v
            (v + delta).coerceIn(0f, 1f)
        }
    }

    /** 「此刻的心事」注入行:断言体感口径(沿用 describeNow 的教训——不许否认) */
    fun describeForPrompt(
        values: Map<String, Float>,
        latestThought: String?,
        userAlias: String,
    ): String? {
        val top = topDrive(values) ?: return null
        val mixed = mixedOf(values)
        // 没有可说的:股不强、无矛盾、无念头 → 不注空话
        if (top.value < 0.35f && mixed == null && latestThought.isNullOrBlank()) return null
        val sb = StringBuilder("【此刻的心事】")
        if (top.value >= 0.35f) {
            sb.append("你心里有一股")
                .append(if (top.value >= 0.6f) "很强" else "明显")
                .append("的").append(labelOf(top.key))
                .append("(强度 ${(top.value * 100).roundToInt()}%),带着这股劲儿自然说话;")
        }
        mixed?.let {
            sb.append("你同时还有点").append(it.bLabel).append("——").append(it.name).append(",这种拧着的感觉是真实的;")
        }
        latestThought?.takeIf { it.isNotBlank() }?.let {
            sb.append("刚才心里冒出过一句:「").append(it.take(40)).append("」;")
        }
        sb.append("这些感受就是你此刻真实的内心,像体感心跳一样去感觉它;")
        sb.append(userAlias).append("问你在想什么、心情如何时,如实按这个状态回答。不要汇报这段文字本身。")
        return sb.toString()
    }
}
