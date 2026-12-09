package me.rerere.rikkahub.data.innerworld

import me.rerere.rikkahub.data.vitals.VitalsEngine
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 驱力引擎:纯函数、无随机、无模型调用——数值全是算出来的,不是演的。
 * 机制参考心潮·念公开文档(机制本地化,代码与数值全部自写,数值=参考值,跑一周再调):
 * - 每股随时间自然上涨,静默越久涨得越快(分档加速);
 * - 聊天这一「见面」只满足**这轮真正被满足的股**(想她/牵挂/分享/无聊等小幅扣减),
 *   不再把 11 股一起扣光——这是 r388 前「永远全是 0」的根因;
 * - 偏爱被冷落才涨(静默 2h 内不动,静默越久涨越快);
 * - 难过/愤怒只在效价为负时涨,舒服时向 0 半衰回归;长时间无人说话会攒一点难过;
 * - 两股相反的劲儿同时偏高 → 矛盾(调频盘指针抖);
 * - 行为层(自主活动/主动找你)只读这里的值,阈值与解压表也在这里定义。
 */
object DriveEngine {
    data class Drive(
        val key: String,
        val label: String,
        val risePerHour: Float,   // 自然上涨速率(每小时)
        val satisfyDelta: Float,  // 一轮聊天(见面)的满足扣减(负值;仅 ROUND_SATISFY_KEYS 生效)
    )

    // 原版 11 股词表(用户拍板);key 用于数据行,改名不影响引擎
    // 涨幅分两类(r441 定):
    //  - 时间驱动(闲着就涨、聊了回落):想她/偏爱/分享欲/好奇/牵挂/无聊/情欲,risePerHour 即速率;
    //  - 内容驱动(只该由事件涨):野心/反思/难过/愤怒,risePerHour=0(难过/愤怒另有 valence 门控),
    //    不被喂就按 settle 里的半衰慢慢淡。以前这四股也挂了个"自然涨",慢到永远看不见,
    //    看起来就像"11 股涨幅不均衡",实际是通道缺失。
    val DRIVES = listOf(
        Drive("miss", "想她", 0.025f, -0.04f),
        Drive("favor", "偏爱", 0.010f, -0.02f),
        Drive("share", "分享欲", 0.020f, -0.03f),
        Drive("curio", "好奇", 0.015f, -0.02f),
        Drive("care", "牵挂", 0.015f, -0.03f),
        Drive("ambition", "野心", 0f, 0f),
        Drive("reflect", "反思", 0f, 0f),
        Drive("bore", "无聊", 0.030f, -0.05f),
        Drive("libido", "情欲", 0.004f, -0.01f),
        Drive("sad", "难过", 0.003f, 0f),
        Drive("anger", "愤怒", 0.001f, 0f),
    )

    val KEY_MISS = "miss"
    val KEY_FAVOR = "favor"
    val KEY_CARE = "care"
    val KEY_SAD = "sad"
    val KEY_ANGER = "anger"
    val KEY_BORE = "bore"
    val KEY_CURIO = "curio"
    val KEY_REFLECT = "reflect"
    val KEY_LIBIDO = "libido"
    val KEY_AMBITION = "ambition"

    /** 一轮普通聊天真正能缓解的股:野心/反思/难过/愤怒不被「聊两句」直接抹平 */
    val ROUND_SATISFY_KEYS = setOf(KEY_MISS, KEY_FAVOR, "share", KEY_CURIO, KEY_CARE, KEY_BORE, KEY_LIBIDO)

    // 驱力冲顶可触发主动消息的股(保守:只这三股,且另有每天 1 次限频)
    val PEAK_NOTIFY_KEYS = setOf(KEY_MISS, KEY_FAVOR, KEY_CARE)
    const val PEAK_THRESHOLD = 0.9f

    // ---- 自主活动(第二档行为):劲攒到一定程度,TA 自己去做件小事 ----
    const val ACT_THRESHOLD = 0.5f
    const val ACT_IDLE_HOURS = 3.0

    /** 能驱动自主活动的股(聊天/偏爱/野心不在此列:它们要么靠主动找你,要么靠聊天) */
    val ACT_DRIVE_KEYS = setOf(KEY_BORE, KEY_CURIO, KEY_REFLECT, KEY_CARE, KEY_LIBIDO, KEY_SAD)

    val ACTIVITY_KEYS = listOf("read", "garden", "pet", "diary")

    fun activityLabel(key: String): String = when (key) {
        "read" -> "看书"
        "garden" -> "打理花园"
        "pet" -> "照顾宠物"
        "diary" -> "写日记"
        else -> key
    }

    /**
     * 活动→解压表:做完这件事本身把对应的劲降下来(闭环,避免无限醒)。
     * 数值按 r388 方案表;实机跑一周按体感调。
     */
    private val ACTIVITY_RELIEF: Map<String, Map<String, Float>> = mapOf(
        "read" to mapOf(KEY_BORE to -0.20f, KEY_CURIO to -0.15f),
        "garden" to mapOf(KEY_CARE to -0.12f, KEY_BORE to -0.10f),
        "pet" to mapOf(KEY_CARE to -0.10f, KEY_LIBIDO to -0.05f, KEY_BORE to -0.10f),
        "diary" to mapOf(KEY_REFLECT to -0.12f, KEY_SAD to -0.08f, KEY_BORE to -0.05f),
    )

    fun reliefOf(activity: String): Map<String, Float> = ACTIVITY_RELIEF[activity] ?: emptyMap()

    /** 当前所有过线的活动股,按强度降序(给行为层依次尝试,避免最强股暂时无活动可做时直接摆烂) */
    fun actDrives(values: Map<String, Float>): List<TopDrive> =
        DRIVES.asSequence()
            .filter { it.key in ACT_DRIVE_KEYS }
            .mapNotNull { d -> values[d.key]?.let { TopDrive(d.key, it) } }
            .filter { it.value >= ACT_THRESHOLD }
            .sortedByDescending { it.value }
            .toList()

    /** 当前最强活动股;低于阈值返回 null */
    fun topActDrive(values: Map<String, Float>): TopDrive? = actDrives(values).firstOrNull()

    /**
     * 按最强股给候选活动(顺序即偏好)。可用性过滤由调用方做:
     * 看书需要共读开关+有书;花园/宠物/日记需要 worldEnabled;日记始终可由内心念头兜底。
     */
    fun activityCandidates(topKey: String): List<String> = when (topKey) {
        KEY_CURIO, KEY_REFLECT -> listOf("read", "diary", "garden", "pet")
        KEY_CARE -> listOf("pet", "garden", "diary", "read")
        KEY_LIBIDO -> listOf("pet", "garden", "read", "diary")
        KEY_SAD -> listOf("diary", "read", "garden", "pet")
        KEY_BORE -> listOf("garden", "pet", "read", "diary")
        else -> emptyList()
    }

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

    /**
     * 时间结算:距 updatedAt 的时长里按各自规则上涨/回归(不写库,调用方负责落回)。
     * 静默分档:1h 后无聊加速、3h 后牵挂加速、8h 后想她加速、24h 后开始攒一点难过。
     */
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
                // 难过:难受才涨;舒服时向 0 半衰(3h);静默超过一天缓慢攒一点
                d.key == KEY_SAD -> {
                    val base = if (valence < -0.15f) cur + d.risePerHour * hours
                    else cur * 0.5.pow(hours / 3.0)
                    val lonely = if (idleHours > 24.0) 0.002 * hours else 0.0
                    base + lonely
                }
                // 愤怒:强负效价才涨;否则向 0 半衰(2h)
                d.key == KEY_ANGER -> {
                    if (valence < -0.25f) cur + d.risePerHour * hours
                    else cur * 0.5.pow(hours / 2.0)
                }
                // 偏爱:被冷落才涨(静默 2h 内不动),静默越久涨越快
                d.key == KEY_FAVOR -> {
                    if (idleHours > 2.0) cur + d.risePerHour * hours * (1.0 + (idleHours - 2.0) / 6.0)
                    else cur.toDouble()
                }
                // 无聊:闲时涨更快(1h 后 ×1.5,3h 后 ×2)
                d.key == KEY_BORE -> {
                    val factor = when {
                        idleHours > 3.0 -> 2.0
                        idleHours > 1.0 -> 1.5
                        else -> 1.0
                    }
                    cur + d.risePerHour * factor * hours
                }
                // 牵挂:静默 3h 后加速
                d.key == KEY_CARE -> {
                    val factor = if (idleHours > 3.0) 1.5 else 1.0
                    cur + d.risePerHour * factor * hours
                }
                // 想她:静默 8h 后加速
                d.key == KEY_MISS -> {
                    val factor = if (idleHours > 8.0) 1.5 else 1.0
                    cur + d.risePerHour * factor * hours
                }
                // 野心/反思:内容驱动(被认可 / 做错事被指出才涨),不喂就慢慢淡(12h 半衰)。
                // 以前给过 0.005/h 的"自然涨",200 小时才满格——实际等于永不涨,纯属假的均衡。
                d.key == KEY_AMBITION || d.key == KEY_REFLECT -> cur * 0.5.pow(hours / 12.0)
                else -> cur + d.risePerHour * hours
            }
            d.key to nv.coerceIn(0.0, 1.0).toFloat()
        }
    }

    /**
     * 一轮聊天(见面):只扣这轮真正被满足的股(ROUND_SATISFY_KEYS),幅度远小于 r388 前;
     * 聊得开心(效价>0.2)时难过/愤怒额外减半;野心/反思不被普通聊天抹平。
     *
     * @param depth 这轮聊得有多"实" 0..1,默认 1(没有内容信号时的保守值)。
     *   以前是「说一句『哦』和聊一小时扣一样多」,这是「驱力只看频率」的另一半原因。
     *   现在由评价器的目标相关性(gr)给:对方敷衍 → 满足打折;认真聊 → 才真解渴。
     *   下限 0.25,保证再敷衍的见面也不至于完全不满足(否则一天刷 20 句「哦」会把人晾爆)。
     */
    fun applyRound(current: Map<String, Float>, valence: Float, depth: Float = 1f): Map<String, Float> {
        val k = 0.25f + 0.75f * depth.coerceIn(0f, 1f)
        return DRIVES.associate { d ->
            val cur = (current[d.key] ?: 0f).coerceIn(0f, 1f)
            var nv = if (d.key in ROUND_SATISFY_KEYS) (cur + d.satisfyDelta * k).coerceIn(0f, 1f) else cur
            if (valence > 0.2f && (d.key == KEY_SAD || d.key == KEY_ANGER)) nv *= 0.5f
            nv = nv.coerceIn(0f, 1f)
            d.key to nv
        }
    }

    /**
     * 应用一组已算好的增量(关键词/事件/情绪/解压共用);逐股钳制 0~1。
     *
     * r441 软增益:正向增量乘 √(1−value) —— 越接近满格越难涨。
     * 起因是数值变动档案里的实测:偏爱常年 98–100、反思 100,一次情绪 +0.9 就弹回顶,
     * 于是「每轮都在涨」的观感成立但永远看不出变化,还让 PEAK_THRESHOLD 0.9 的主动消息常年成立。
     * 现在 0.99 处增益只剩 10%,配合满足扣减就能回到中间带;负向增量(满足/解压)不受影响。
     */
    fun applyDeltas(current: Map<String, Float>, deltas: Map<String, Float>): Map<String, Float> {
        if (deltas.isEmpty()) return current
        return current.mapValues { (k, v) ->
            val delta = deltas[k] ?: return@mapValues v
            val gained = if (delta > 0f) delta * sqrt((1f - v).coerceIn(0f, 1f)) else delta
            (v + gained).coerceIn(0f, 1f)
        }
    }

    /** 活动解压:把 ACTIVITY_RELIEF 叠加到当前值并钳制 */
    fun applyActivityRelief(current: Map<String, Float>, activity: String): Map<String, Float> =
        applyDeltas(current, reliefOf(activity))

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
            pair == setOf(KEY_CURIO, KEY_SAD) -> Mixed(k1, k2, "好奇又担心")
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
                KEY_FAVOR, KEY_LIBIDO -> "心动"
                "share", KEY_CURIO -> "开心"
                "ambition" -> "期待"
                KEY_REFLECT, KEY_BORE -> "平静"
                KEY_SAD -> "低落"
                KEY_ANGER -> "生气"
                else -> null
            }
        }
        return word ?: VitalsEngine.dominantEmotion(valence, arousal, asleep)
    }

    /** 强度:最强股的值(无股=低) */
    fun intensity(values: Map<String, Float>): Float = topDrive(values)?.value ?: 0.08f

    /** 冲顶检测:可触发的股 ≥ 阈值(主动找你) */
    fun peakDrive(values: Map<String, Float>): TopDrive? {
        val top = topDrive(values) ?: return null
        return if (top.value >= PEAK_THRESHOLD && top.key in PEAK_NOTIFY_KEYS) top else null
    }

    // ---- 事件修正(第三层):模型只分类,数值全在规则表 ----

    /** 事件标签词表(分析器 prompt 供选;模型最多输出两个) */
    val EVENT_KEYS = listOf("夸奖", "关心", "想念", "邀约", "分享", "暧昧", "承诺", "倾诉", "冷落", "争吵")

    /** 事件识别置信度门槛:低于它一律不应用(宁可漏判不误判) */
    const val MIN_EVENT_CONF = 0.6f

    /**
     * 事件→各股修正规则表:叠加在「时间自涨/见面扣减」之上的内容级修正。
     * 模型只负责把本轮对话归类,数值全部在这里可调可测(纯函数);无表项的股不动。
     * 数值=参考值,实机跑一周按体感调。
     */
    private val EVENT_RULES: Map<String, List<Pair<String, Float>>> = mapOf(
        // 对方夸TA → 被在乎感上升,无聊退散;被认可也让"想把事做好"那股抬头(r441 给野心补通道)
        "夸奖" to listOf(KEY_FAVOR to 0.05f, KEY_BORE to -0.02f, KEY_AMBITION to 0.03f),
        // 对方关心TA → 被在乎+想念缓解
        "关心" to listOf(KEY_FAVOR to 0.04f, KEY_MISS to -0.02f),
        // 对方说想TA → 想念被满足,偏爱+ 因为被惦记
        "想念" to listOf(KEY_MISS to -0.06f, KEY_FAVOR to 0.05f),
        // 对方约TA做事/见面 → 分享欲抬头,想念缓解
        "邀约" to listOf("share" to 0.04f, KEY_MISS to -0.03f),
        // 对方分享日常 → 好奇+,分享欲被满足
        "分享" to listOf(KEY_CURIO to 0.04f, "share" to -0.02f),
        // 撒娇/暧昧 → 心动(偏爱)与黏(情欲)
        "暧昧" to listOf(KEY_FAVOR to 0.05f, KEY_LIBIDO to 0.05f),
        // 对方给出承诺/约定 → 安心(想念缓+偏爱+)
        "承诺" to listOf(KEY_MISS to -0.04f, KEY_FAVOR to 0.03f),
        // 对方向TA倾诉心事 → 共情(牵挂/难过)+被信任(偏爱+)
        "倾诉" to listOf(KEY_CARE to 0.04f, KEY_SAD to 0.03f),
        // 对方敷衍/冷落 → 偏爱(被冷落才涨的股)+委屈
        "冷落" to listOf(KEY_FAVOR to 0.08f, KEY_SAD to 0.04f),
        // 争吵/冲突 → 愤怒+难过,想念微缓
        "争吵" to listOf(KEY_ANGER to 0.12f, KEY_SAD to 0.08f, KEY_MISS to -0.02f),
    )

    /** 事件只算增量(不落库),供融合层与测试用;未知标签忽略 */
    fun eventDeltas(events: List<String>, confidence: Float): Map<String, Float> {
        if (events.isEmpty() || confidence <= 0f) return emptyMap()
        val conf = confidence.coerceIn(0f, 1f)
        val out = mutableMapOf<String, Float>()
        events.forEach { event ->
            EVENT_RULES[event.trim()]?.forEach { (key, delta) ->
                out[key] = (out[key] ?: 0f) + delta * conf
            }
        }
        return out
    }

    /** 应用事件修正(单标签兼容入口);实际多标签请用 applyEvents */
    fun applyEvent(current: Map<String, Float>, event: String): Map<String, Float> =
        applyEvents(current, listOf(event), 1f)

    /** 应用事件修正:多标签 × 置信度,逐股钳制 0~1;未知/空事件原样返回 */
    fun applyEvents(current: Map<String, Float>, events: List<String>, confidence: Float): Map<String, Float> =
        applyDeltas(current, eventDeltas(events, confidence))

    // ================= 情绪 → 驱力(2026-12-06 第六批) =================

    /**
     * 把评价器算出来的情绪接进驱力。
     *
     * 之前驱力的「内容」输入只有两条:小模型的 10 个事件标签(还要 conf≥0.6 才认)、
     * 本地关键词(每股融合封顶 0.03)。而情绪引擎里早就有「心疼 0.44」「委屈 0.38」这种带强度的事件,
     * 却完全没接——所以实际体感就是**驱力只看时间过多久、聊得频不频繁**。
     *
     * 数值口径:[EVENT_RULES] 的量级(0.02~0.12)照抄,再乘情绪强度;单轮每股封顶 [EMOTION_CAP]。
     * 仍是**工程值**,依据只是「和已有事件修正同一量级」,不是文献值。
     */
    private val EMOTION_RULES: Map<String, List<Pair<String, Float>>> = mapOf(
        // 心疼对方 → 牵挂被唤起,跟着有点难过
        "COMPASSION" to listOf(KEY_CARE to 0.06f, KEY_SAD to 0.02f),
        "JOY" to listOf(KEY_FAVOR to 0.04f, "share" to -0.02f),
        "ATTRACTION" to listOf(KEY_FAVOR to 0.04f, KEY_LIBIDO to 0.03f),
        // 被安抚 → 想念缓下来
        "SECURITY" to listOf(KEY_MISS to -0.04f, KEY_FAVOR to 0.02f),
        "GRATITUDE" to listOf(KEY_FAVOR to 0.04f, KEY_CARE to 0.02f),
        "ANGER" to listOf(KEY_ANGER to 0.10f, KEY_SAD to 0.03f),
        // 委屈:难过 + 偏爱(被冷落才涨的那股)
        "GRIEVANCE" to listOf(KEY_SAD to 0.05f, KEY_FAVOR to 0.04f),
        // 内疚/羞耻:想自己有没有做错
        "GUILT" to listOf(KEY_REFLECT to 0.06f),
        "SHAME" to listOf(KEY_REFLECT to 0.05f, KEY_FAVOR to 0.02f),
        "SADNESS" to listOf(KEY_SAD to 0.06f, KEY_MISS to 0.02f),
        // 失落:想找人说点什么
        "LOSS" to listOf(KEY_MISS to 0.04f, "share" to 0.03f),
        "ANXIETY" to listOf(KEY_CARE to 0.04f),
        "FEAR" to listOf(KEY_FAVOR to 0.03f, KEY_CARE to 0.02f),
        "ANTICIPATION" to listOf("share" to 0.03f, KEY_CURIO to 0.02f),
        "BOREDOM" to listOf(KEY_BORE to 0.05f),
    )

    /** 单轮每股情绪修正上限(和事件修正同量级,避免一次大情绪把驱力顶满)。r441:0.08→0.05 */
    const val EMOTION_CAP = 0.05f

    /** @param emotions (情绪类别名, 强度 0..1) —— 直接用 AffectEngine.Emotion 的 category.name */
    fun emotionDeltas(emotions: List<Pair<String, Float>>): Map<String, Float> {
        if (emotions.isEmpty()) return emptyMap()
        val out = mutableMapOf<String, Float>()
        emotions.forEach { (category, intensity) ->
            val i = intensity.coerceIn(0f, 1f)
            if (i <= 0f) return@forEach
            EMOTION_RULES[category]?.forEach { (key, delta) ->
                out[key] = (out[key] ?: 0f) + delta * i
            }
        }
        return out.mapValues { (_, v) -> v.coerceIn(-EMOTION_CAP, EMOTION_CAP) }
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
