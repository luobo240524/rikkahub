package me.rerere.rikkahub.data.affect

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow

/**
 * 情感-动机引擎:纯函数、无随机、无模型调用。数值全部可追溯到「某个事件的某项评价」。
 *
 * 设计依据(与 docs/AFFECT-DESIGN 对应,理论出处见注释):
 *  - 三层状态:核心情感(尖峰,分钟级) / 心境 mood(小时级) / 气质基线(周-月,只读)。
 *    依据:情绪必须有对象、心境可以无对象(SEP「Emotion」objectless affective states);
 *    Sentipolis 的 dual-speed emotion dynamics + emotion-memory coupling(arXiv 2601.18027)。
 *  - 情绪是评价的产物,不是标签:Lazarus 把情绪定义为「评价 + 行动倾向 + 生理变化 + 主观感受」
 *    (SEP 引 Lazarus 1991a:819);Scherer CPM 的每个检查都是为了确定行动倾向(Moors & Scherer 2013)。
 *  - 类别只是给人看的投影:基本情绪论缺少「身体签名」证据(Ortony & Turner 1990; Barrett 2006),
 *    所以真状态是连续 PAD,离散类别由规则合成、允许并存与冲突。
 *  - 驱力:行动倾向对齐 Panksepp 的初级情感系统(SEEKING/CARE/PANIC-GRIEF/PLAY/LUST/RAGE/FEAR),
 *    情绪与驱力不是两套系统——「the primary motivational system is the affective system」(Tomkins)。
 *
 * 为什么数值用软饱和:直接 clamp 会在边界堆积,情绪长期钉在 1.0/-1.0 就不再有分辨力;
 * 越接近边界推进越少,也符合「已经很开心了,再好事也加不了多少」。
 */
object AffectEngine {

    // ---- 时间常数(分钟)。与 tools/sim_affect.py 一致,改一处必须改另一处 ----
    const val AROUSAL_TAU_MIN = 75.0        // 唤醒回落
    const val BASE_AROUSAL = 0.12f          // 静息唤醒(人醒着就有底噪,不为 0)
    const val VALENCE_HALF_LIFE_MIN = 150.0 // 情绪尖峰 2.5h 半衰
    const val MOOD_HALF_LIFE_MIN = 480.0    // 心境 8h 半衰
    const val DOMINANCE_HALF_LIFE_MIN = 300.0

    /** 三层情感状态。baseline 由气质/关系层写入,这里只读。 */
    data class State(
        val valence: Float = 0f,     // 核心效价 -1..1
        val arousal: Float = BASE_AROUSAL,
        val dominance: Float = 0f,   // 支配感 -1..1
        val mood: Float = 0f,        // 心境 -1..1(慢变量,无对象)
        val baseline: Float = 0f,    // 气质基线(周-月)
        val updatedAtMs: Long = 0L,
    )

    /** 行动倾向:情绪「想干什么」。对齐 Panksepp 系统,供行为层消费。 */
    enum class Tendency(val label: String, val system: String) {
        EXPLORE("探索", "SEEKING"),
        SHARE("分享", "PLAY"),
        APPROACH("接近", "LUST"),
        ATTACH("依附", "CARE"),
        COMFORT("照料", "CARE"),
        SEEK_SUPPORT("求助", "PANIC"),
        CONFRONT("对抗", "RAGE"),
        AVOID("回避", "FEAR"),
        WITHDRAW("退缩", "PANIC"),
        REPAIR("修复", "CARE"),
    }

    /** 情绪类别:人工可读的投影,不是状态的本质。 */
    enum class Category(val label: String) {
        JOY("喜悦"),
        ANTICIPATION("期待"),
        ATTRACTION("心动"),
        SECURITY("安心"),
        GRATITUDE("感激"),
        ANGER("生气"),
        GRIEVANCE("委屈"),
        GUILT("内疚"),
        SHAME("羞耻"),
        SADNESS("难过"),
        LOSS("失落"),
        ANXIETY("不安"),
        FEAR("害怕"),
        COMPASSION("心疼"),
        BOREDOM("无聊"),
    }

    data class Emotion(
        val category: Category,
        val intensity: Float,   // 0..1
        val tendency: Tendency,
    )

    data class Result(
        val state: State,
        val emotions: List<Emotion>,
    ) {
        val strongest: Emotion? get() = emotions.maxByOrNull { it.intensity }
    }

    /**
     * 时间衰减。情绪尖峰向心境回归,心境向气质基线回归,唤醒向静息基线回落。
     * 支配感单独半衰(慢变轴:被夸的自信几小时后才散一半)。
     */
    fun decay(state: State, nowMs: Long): State {
        val dtMin = (nowMs - state.updatedAtMs) / 60_000.0
        if (dtMin <= 0.0) return state

        val arousalD = BASE_AROUSAL.toDouble() +
            (state.arousal.toDouble() - BASE_AROUSAL) * exp(-dtMin / AROUSAL_TAU_MIN)

        val moodD = state.mood.toDouble()
        val moodNextD = state.baseline.toDouble() +
            (moodD - state.baseline) * 0.5.pow(dtMin / MOOD_HALF_LIFE_MIN)
        // 效价向「已经衰减过的心境」回归,而不是向旧心境——否则慢一拍、追不到基线
        val valenceD = moodNextD + (state.valence.toDouble() - moodNextD) * 0.5.pow(dtMin / VALENCE_HALF_LIFE_MIN)

        val dominanceD = state.dominance.toDouble() * 0.5.pow(dtMin / DOMINANCE_HALF_LIFE_MIN)

        return state.copy(
            valence = valenceD.coerceIn(-1.0, 1.0).toFloat(),
            arousal = arousalD.coerceIn(0.0, 1.0).toFloat(),
            mood = moodNextD.coerceIn(-1.0, 1.0).toFloat(),
            dominance = dominanceD.coerceIn(-1.0, 1.0).toFloat(),
            updatedAtMs = nowMs,
        )
    }

    /**
     * 施加一次评价:先按时间结算,再叠加这次事件的增量,最后合成情绪。
     * 返回的新状态已写入 nowMs,调用方直接落库即可。
     */
    fun appraise(state: State, ap: Appraisal, nowMs: Long): Result {
        val s = decay(state, nowMs)
        val relevance = ap.goalRelevance.coerceIn(0f, 1f)
        // 显著性门限:和目标几乎无关的事不该推动状态。
        // 用平滑过渡(0.15 以下压到 0、0.40 以上保持原值),避免阈值处跳变。
        val t = ((relevance - 0.15f) / 0.25f).coerceIn(0f, 1f)
        val r = relevance * (t * t * (3f - 2f * t))

        // 效价:目标促进 55% + 内在愉悦 25% + 期望偏差 20%
        val dv = r * (0.55f * ap.goalConduciveness +
            0.25f * ap.pleasantness +
            0.20f * ap.expectationDiscrepancy)

        // 唤醒:紧迫(越不可控越强)+ 情绪强度 + 新颖性
        val urgencyBoost = ap.urgency * (0.6f + 0.4f * (1f - ap.controllability))
        val da = r * (0.40f * urgencyBoost +
            0.25f * min(1f, abs(dv) * 3f) +
            0.15f * ap.novelty)

        // 支配感:可控 + 有资源 + 自我提升 - 规范违背。
        // 用目标一致性强度做门控——日常闲聊不该持续抬高掌控感。
        val significance = 0.25f + 0.75f * min(1f, abs(ap.goalConduciveness))
        val normPenalty = 0.25f * maxOf(0f, -ap.normConsistency)
        val dd = r * significance * (
            0.25f * ap.controllability +
                0.18f * ap.power +
                0.10f * ap.selfInvolvement * sign(ap.goalConduciveness) -
                normPenalty
            )

        val next = s.copy(
            valence = saturate(s.valence, dv),
            arousal = saturate(s.arousal, da),
            dominance = (s.dominance + dd).coerceIn(-0.9f, 0.9f),
            // 心境只吸收事件的一部分(情绪是快变量,心境是慢变量)
            mood = (s.mood + dv * 0.22f).coerceIn(-1f, 1f),
            updatedAtMs = nowMs,
        )

        return Result(next, emotionsOf(ap, next))
    }

    // ---------------- 原型匹配(2026-12-06 起替换 if 条件匹配) ----------------

    /** 比较空间里的维度。s01 = 把 0..1 的维度映射到 -1..1(0.5 变 0,即中性)。 */
    private enum class Dim { NV, PL, ED, GC, UR, OP, CA, CT, PW, NC, SI, OF }

    private const val DIM_COUNT = 12
    private const val TOP_N = 3            // 一次事件最多并存几种情绪
    private const val EMOTION_FLOOR = 0.08f // 低于这个强度不值得记一笔,免得事件表里全是噪声

    /**
     * 一条情绪原型:每个维度一个目标值 + 一个「这项参不参与判断」的权重。
     * 权重 0 = Scherer 表里的「开放」(多种评价结果都能产生该情绪),**不是「目标是 0」**。
     *
     * gateDim 是「必要条件维度」:该维度的有向值 v(−1..1)按 (gateBase + (1−gateBase)·v) 乘到强度上。
     * 只有「心疼」用它——事在不在对方身上直接决定这份心疼成不成立;评价器没给 of(0.5)时
     * 不能默认成立。用连续系数而不是 if,of 越低系数越小,不会在阈值处跳变。
     */
    private class Proto(
        val category: Category,
        val tendency: Tendency,
        val gateDim: Dim? = null,
        val gateBase: Float = 0.5f,
    ) {
        val targets = FloatArray(DIM_COUNT)
        val weights = FloatArray(DIM_COUNT)

        fun set(dim: Dim, target: Float, weight: Float) {
            targets[dim.ordinal] = target
            weights[dim.ordinal] = weight
        }
    }

    private fun proto(
        category: Category,
        tendency: Tendency,
        gateDim: Dim? = null,
        gateBase: Float = 0.5f,
        block: Proto.() -> Unit,
    ) = Proto(category, tendency, gateDim, gateBase).apply(block)

    /**
     * 情绪原型表。目标值是把 Scherer(1986/1988)「情绪 × SEC 维度」模式表里的
     * 高/低/极低/外部/内部量化到 -1..1(见 docs/AFFECT-NUMBERS.md 4.1);
     * 权重按该格是「明确预测」还是「开放」。
     *
     * 这是**方向有据、数值无依据**——文献只给方向,不给数值。好处是每条原型可单独审:
     * 改一条只影响这一种情绪,不会像旧 if 分支那样动一个阈值就串到别的情绪上。
     * 数值标定见 tools/proto_affect.py(20 条人工标注消息,期望命中 20/20)。
     */
    private val PROTOTYPES: List<Proto> = listOf(
        // ---- 正性 ----
        proto(Category.JOY, Tendency.SHARE) {
            set(Dim.PL, 0.6f, 0.9f)    // 不愉悦度低
            set(Dim.GC, 0.6f, 1.0f)    // 目标阻碍极低 → 促进高
            set(Dim.CT, 0.3f, 0.4f)    // 应对能力中
            set(Dim.UR, -0.3f, 0.3f)
        },
        proto(Category.ANTICIPATION, Tendency.EXPLORE) {
            set(Dim.GC, 0.5f, 0.8f)
            set(Dim.OP, -0.4f, 0.8f)   // 结果还没定(EMA:hope = desirability>0 且 likelihood<1)
            set(Dim.UR, 0.3f, 0.6f)
            set(Dim.NV, 0.3f, 0.5f)
            set(Dim.PL, 0.2f, 0.4f)
        },
        proto(Category.ATTRACTION, Tendency.APPROACH) {
            set(Dim.SI, 0.5f, 0.9f)    // 涉及自我价值
            set(Dim.PL, 0.5f, 0.7f)
            set(Dim.NV, 0.4f, 0.6f)
            set(Dim.GC, 0.4f, 0.5f)
            set(Dim.UR, 0.4f, 0.5f)
        },
        proto(Category.SECURITY, Tendency.ATTACH) {
            set(Dim.UR, -0.6f, 0.8f)   // 不急
            set(Dim.GC, 0.4f, 0.7f)
            set(Dim.PL, 0.4f, 0.6f)
            set(Dim.NV, -0.4f, 0.5f)   // 熟悉、无新事
            set(Dim.CT, 0.3f, 0.4f)
        },
        proto(Category.GRATITUDE, Tendency.ATTACH) {
            set(Dim.PL, 0.6f, 0.8f)
            set(Dim.SI, 0.4f, 0.7f)
            set(Dim.CT, -0.2f, 0.3f)
            set(Dim.GC, 0.3f, 0.5f)
        },
        // ---- 负性 ----
        proto(Category.ANGER, Tendency.CONFRONT) {
            set(Dim.GC, -0.6f, 1.0f)   // 目标阻碍高
            set(Dim.CA, -0.6f, 0.9f)   // 外部归因
            set(Dim.NC, -0.5f, 0.7f)   // 不道德性高
            set(Dim.CT, 0.4f, 0.7f)    // 应对能力高
            set(Dim.PW, 0.4f, 0.7f)
            set(Dim.UR, 0.5f, 0.6f)
            set(Dim.SI, 0.3f, 0.3f)
        },
        proto(Category.GRIEVANCE, Tendency.SEEK_SUPPORT) {
            set(Dim.GC, -0.6f, 1.0f)
            set(Dim.CA, -0.5f, 0.8f)   // 也是外部归因,但…
            set(Dim.CT, -0.5f, 0.7f)   // …我改变不了
            set(Dim.PW, -0.5f, 0.7f)
            set(Dim.SI, 0.5f, 0.8f)
            set(Dim.NC, 0.2f, 0.5f)    // 我没做错
            set(Dim.PL, -0.5f, 0.5f)
            set(Dim.OF, -0.3f, 0.6f)   // 委屈是「我被亏待」,事在我这边
        },
        proto(Category.GUILT, Tendency.REPAIR) {
            set(Dim.CA, 0.7f, 1.0f)    // 内部归因
            set(Dim.NC, -0.7f, 1.0f)   // 不道德性极高
            set(Dim.GC, -0.4f, 0.7f)
            set(Dim.SI, 0.5f, 0.7f)
            set(Dim.OF, -0.4f, 0.5f)   // 后果在我
            set(Dim.PL, -0.4f, 0.4f)
        },
        proto(Category.SHAME, Tendency.WITHDRAW) {
            set(Dim.CA, 0.7f, 0.9f)
            set(Dim.NC, -0.8f, 1.0f)
            set(Dim.SI, 0.7f, 1.0f)    // 自我一致性极低 → 自我价值被牵动
            set(Dim.PW, -0.6f, 0.8f)
            set(Dim.OF, -0.5f, 0.6f)
            set(Dim.PL, -0.5f, 0.5f)
            set(Dim.CT, -0.3f, 0.5f)
        },
        proto(Category.SADNESS, Tendency.WITHDRAW) {
            set(Dim.GC, -0.6f, 1.0f)
            set(Dim.PL, -0.6f, 0.7f)
            set(Dim.OP, 0.5f, 0.7f)    // 已经是事实(EMA:sadness = desirability<0 且 likelihood=1)
            set(Dim.CT, -0.5f, 0.7f)
            set(Dim.PW, -0.4f, 0.6f)
            set(Dim.SI, 0.4f, 0.5f)
            set(Dim.OF, -0.3f, 0.6f)   // 主要是我自己的丧失
            set(Dim.UR, -0.3f, 0.4f)
        },
        proto(Category.LOSS, Tendency.WITHDRAW) {
            set(Dim.GC, -0.7f, 1.0f)
            set(Dim.PL, -0.7f, 0.8f)
            set(Dim.OP, 0.6f, 0.8f)    // 已成事实、没有转圜余地
            set(Dim.CT, -0.6f, 0.8f)
            set(Dim.PW, -0.5f, 0.7f)
            set(Dim.SI, 0.7f, 0.9f)
            set(Dim.UR, -0.4f, 0.4f)
        },
        proto(Category.ANXIETY, Tendency.AVOID) {
            set(Dim.OP, -0.7f, 1.0f)   // 结果不确定(EMA:fear 需要 likelihood<1)
            set(Dim.GC, -0.4f, 0.8f)
            set(Dim.CT, -0.5f, 0.8f)
            set(Dim.PW, -0.4f, 0.7f)
            set(Dim.UR, 0.4f, 0.7f)
            set(Dim.NV, 0.3f, 0.4f)
        },
        proto(Category.FEAR, Tendency.AVOID) {
            set(Dim.UR, 0.8f, 1.0f)    // 迫在眉睫
            set(Dim.CT, -0.7f, 0.9f)
            set(Dim.PW, -0.6f, 0.8f)
            set(Dim.GC, -0.6f, 0.8f)
            set(Dim.NV, 0.6f, 0.7f)
            set(Dim.CA, -0.6f, 0.7f)   // 威胁来自外部
            set(Dim.OP, -0.4f, 0.5f)
        },
        proto(Category.COMPASSION, Tendency.COMFORT, gateDim = Dim.OF) {
            set(Dim.OF, 0.7f, 1.0f)    // 事在对方身上(OCC:pity = 对他人不利的后果)
            set(Dim.PL, -0.7f, 1.0f)   // 对方在受苦
            set(Dim.GC, -0.4f, 0.7f)
            set(Dim.CT, -0.4f, 0.6f)
            set(Dim.PW, -0.3f, 0.5f)
            set(Dim.SI, 0.4f, 0.6f)
        },
    )

    /** 评价 → 比较向量(顺序必须与 Dim 一致)。 */
    private fun vector(ap: Appraisal): FloatArray = floatArrayOf(
        s01(ap.novelty),
        ap.pleasantness,
        ap.expectationDiscrepancy,
        ap.goalConduciveness,
        s01(ap.urgency),
        s01(ap.outcomeProbability),
        ap.causalAttribution,
        s01(ap.controllability),
        s01(ap.power),
        ap.normConsistency,
        s01(ap.selfInvolvement),
        s01(ap.otherFocus),
    )

    private fun s01(x: Float): Float = (2f * x - 1f).coerceIn(-1f, 1f)

    /**
     * 加权投影:Σ w·(v·t) / Σ w·|t|。同向加分、反向扣分。
     *
     * 为什么不是余弦:余弦把评价向量的长度除掉,稀疏原型上会饱和——实测 20 条消息的
     * top-3 相似度全在 0.9 以上,连「分手」都被判成害怕/委屈,完全没有分辨力。
     * 反向扣分也是必须的:不扣的话,「滚」这种外部归因的怒骂会仅凭「规范被违背」
     * 给「内疚」攒出 0.51,仅次于生气。实测对照表见 tools/proto_affect.py。
     */
    private fun projection(vec: FloatArray, p: Proto): Float {
        var num = 0f
        var den = 0f
        for (i in 0 until DIM_COUNT) {
            val w = p.weights[i]
            if (w == 0f) continue
            num += w * vec[i] * p.targets[i]
            den += w * abs(p.targets[i])
        }
        return if (den <= 0f) 0f else num / den
    }

    /** 这件事对我有多重:相关 + 目标受影响的幅度 + 紧迫。权重沿用旧版(无依据,30 天仿真校准过)。 */
    private fun salience(ap: Appraisal): Float =
        (0.30f * ap.goalRelevance + 0.40f * abs(ap.goalConduciveness) + 0.30f * ap.urgency)
            .coerceIn(0f, 1f)

    /**
     * 规则合成情绪:所有原型同时算分,**同时有强度**,取 top-3,允许并存与冲突。
     *
     * 旧做法是 if 条件匹配,命中一个输出一个——用户 2026-12-06 指出「人本来就是很多种情绪」。
     * 现在一次事件可以同时是「难过 + 失落 + 委屈」,强度连续,不再非黑即白。
     */
    fun emotionsOf(ap: Appraisal, state: State): List<Emotion> {
        // 和目标几乎无关的事不推动情绪;新鲜度也低就是无聊(这一条定义在「低相关」上,不用原型)
        if (ap.goalRelevance < 0.25f) {
            return if (ap.novelty < 0.20f) {
                listOf(Emotion(Category.BOREDOM, 0.35f, Tendency.EXPLORE))
            } else {
                emptyList()
            }
        }

        val vec = vector(ap)
        val sal = salience(ap)
        return PROTOTYPES
            .map {
                var score = projection(vec, it).coerceIn(0f, 1f)
                it.gateDim?.let { dim ->
                    val gated = it.gateBase + (1f - it.gateBase) * vec[dim.ordinal]
                    score *= gated.coerceIn(0f, 1f)
                }
                it to sal * score
            }
            .sortedByDescending { it.second }
            .take(TOP_N)
            .filter { it.second >= EMOTION_FLOOR }
            .map { (p, intensity) -> Emotion(p.category, intensity, p.tendency) }
    }

    /** 软饱和:越接近边界,同样的事件推进越少(留 15% 最小步长,避免永远推不动) */
    private fun saturate(cur: Float, delta: Float): Float {
        // 单次事件幅度封顶:再大的事也不该一次把状态推到 ±1(那就没有分辨率了)
        val d = delta.coerceIn(-0.85f, 0.85f)
        val room = (1f - abs(cur)).coerceAtLeast(0.15f)
        return (cur + d * room).coerceIn(-1f, 1f)
    }

    private fun sign(x: Float): Float = when {
        x > 0f -> 1f
        x < 0f -> -1f
        else -> 0f
    }

    /**
     * 该类情绪「活多久」(分钟)——情绪事件的存活截止时间。
     *
     * 依据:Verduyn & Lavrijsen (2014) 实测的 27 种情绪持续时间(docs/AFFECT-NUMBERS.md 二)。
     * 原文只测了 sadness/anger/fear/shame/guilt 等具体情绪,本表其余类别按最接近的实测值近似,
     * 属于**映射近似,不是原文对应**——注释里逐条标了依据,改之前先看台账。
     */
    fun durationMinutes(category: Category): Long = when (category) {
        Category.SADNESS -> 120L * 60      // 悲伤 120 小时(实测)
        Category.LOSS -> 120L * 60         // 失落/丧失:原文无此类别,按悲伤同类近似
        Category.GRIEVANCE -> 4L * 60      // 委屈:原文无此类别,取「接近悲伤但短」的工程值
        Category.GUILT -> 210L             // 内疚 3.5 小时(实测)
        Category.SHAME -> 30L              // 羞耻 0.5 小时(实测)
        Category.ANGER -> 120L             // 生气 2 小时(实测)
        Category.ANXIETY -> 120L           // 不安:原文「焦虑长于害怕」,取 2 小时
        Category.FEAR -> 42L               // 害怕 0.7 小时(实测)
        Category.COMPASSION -> 78L         // 同情 1.3 小时(实测;「心疼」按同情近似)
        Category.BOREDOM -> 120L           // 无聊 2 小时(实测)
        Category.JOY -> 120L               // 喜悦:原文未单列,取生气同量级
        Category.ANTICIPATION -> 120L      // 期待:原文无,按喜悦近似
        Category.ATTRACTION -> 150L        // 心动:按「感动 2.5 小时」近似
        Category.SECURITY -> 150L          // 安心:按「感动」近似
        Category.GRATITUDE -> 150L         // 感激:原文未单列,按「感动 2.5 小时」近似
    }
}
