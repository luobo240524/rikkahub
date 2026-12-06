package me.rerere.rikkahub.data.affect

import kotlin.math.abs
import kotlin.math.pow

/**
 * 关系账本引擎:把「这一轮发生了什么情绪」折算成信任/亲密/亏欠的缓慢变化。
 *
 * 为什么单独一层:情绪是快变量(分钟到小时),关系是慢变量(周-月)。同一次吵架会让
 * valence 掉一大截,但信任只掉一点点——如果两者用同一套衰减,关系就会跟着心情天天大起大落。
 * 依据:Rusbult 投资模型把 relationship satisfaction 与 commitment 分开建模,慢变量不该被单次事件打满。
 *
 * 三本账的行为含义(只影响「愿不愿意主动/说多近」,不碰语气与人设):
 *  - trust 高 → 敢主动聊自己、不怕说错;低 → 不主动起话题、不探私事
 *  - intimacy 高 → 愿意说此刻的感受;低 → 保持一点距离
 *  - debt 高 → 想找机会回馈(主动关心/做点什么)
 *
 * 数值说明:半衰期与每次事件的增量全是**工程值(无依据·待定)**,台账见 docs/AFFECT-NUMBERS.md 十一。
 * 唯一有方向依据的是「信任破坏比建立快」(Slovic 1993 的 trust asymmetry)。
 */
object RelationshipEngine {

    /** 三本账的当前值。慢变量,读写都走 settle 再落库。 */
    data class State(
        val trust: Float = BASELINE_TRUST,       // 0..1
        val intimacy: Float = BASELINE_INTIMACY, // 0..1
        val debt: Float = 0f,                    // 0..1
        val updatedAtMs: Long = 0L,
    )

    // 初始值与回退基线:陌生人→熟人之间(无依据)
    const val BASELINE_TRUST = 0.35f
    const val BASELINE_INTIMACY = 0.20f

    // 半衰期(天):信任最慢、亲密居中、亏欠最快(无依据)
    const val TRUST_HALF_LIFE_DAYS = 60.0
    const val INTIMACY_HALF_LIFE_DAYS = 30.0
    const val DEBT_HALF_LIFE_DAYS = 7.0

    // 单次事件增量(无依据)。信任负向是正向的 2 倍:毁得比建得快(方向有据)
    private const val TRUST_UP = 0.030f
    private const val TRUST_DOWN = 0.060f
    private const val INTIMACY_UP = 0.025f
    private const val INTIMACY_DOWN = 0.010f
    private const val DEBT_UP = 0.050f

    // 单轮封顶:一轮最多也只能动这么多,别让一次长回复把关系打满(无依据)
    private const val MAX_DELTA = 0.05f

    private const val DAY_MS = 24L * 3_600_000L

    /**
     * 时间衰减:三本账分别向各自基线回归,亏欠向 0。
     * 衰减用「向基线回归」而不是「向 0」:信任不会因为久不联系就变成仇人,
     * 亲密会回到陌生水平的底,亏欠过期自然消掉。
     */
    fun settle(state: State, nowMs: Long): State {
        val dtDays = ((nowMs - state.updatedAtMs).coerceAtLeast(0L)) / DAY_MS.toDouble()
        if (dtDays <= 0.0) return state
        fun toward(v: Float, base: Float, halfLifeDays: Double): Float {
            val d = base.toDouble() + (v - base) * 0.5.pow(dtDays / halfLifeDays)
            return d.coerceIn(0.0, 1.0).toFloat()
        }

        return state.copy(
            trust = toward(state.trust, BASELINE_TRUST, TRUST_HALF_LIFE_DAYS),
            intimacy = toward(state.intimacy, BASELINE_INTIMACY, INTIMACY_HALF_LIFE_DAYS),
            debt = toward(state.debt, 0f, DEBT_HALF_LIFE_DAYS),
            updatedAtMs = nowMs,
        )
    }

    /**
     * 用本轮的情绪更新关系账本。emotions 是 AffectEngine 合成的 top-3(可能为空)。
     * 不做「只看最强一个」:一轮里同时冒出心疼和委屈时,关系本来就该两头都动一点。
     */
    fun apply(
        previous: State,
        emotions: List<AffectEngine.Emotion>,
        nowMs: Long,
    ): State {
        val s = settle(previous, nowMs)
        if (emotions.isEmpty()) return s

        var trustUp = 0f
        var trustDown = 0f
        var intimacyUp = 0f
        var intimacyDown = 0f
        var debtUp = 0f
        for (e in emotions) {
            val i = e.intensity.coerceIn(0f, 1f)
            when (e.category) {
                AffectEngine.Category.GRATITUDE -> {
                    trustUp += i
                    intimacyUp += i * 0.6f
                    debtUp += i // 受了照顾 → 欠着(互惠规范)
                }

                AffectEngine.Category.SECURITY -> {
                    trustUp += i * 0.6f
                    intimacyUp += i * 0.8f
                }

                AffectEngine.Category.JOY, AffectEngine.Category.ANTICIPATION -> {
                    trustUp += i * 0.3f
                    intimacyUp += i * 0.5f
                }

                AffectEngine.Category.ATTRACTION -> {
                    // 心动加亲密,不直接加信任(喜欢 ≠ 可靠)
                    intimacyUp += i
                }

                AffectEngine.Category.COMPASSION -> {
                    // 心疼对方:关系账本上的亲近,不是信任
                    intimacyUp += i * 0.5f
                }

                AffectEngine.Category.GRIEVANCE, AffectEngine.Category.ANGER -> {
                    trustDown += i
                    intimacyDown += i * 0.4f
                }

                AffectEngine.Category.FEAR, AffectEngine.Category.ANXIETY -> {
                    // 被吓到/不安:减一点信任,但幅度小(可能只是误会)
                    trustDown += i * 0.4f
                }

                AffectEngine.Category.SADNESS, AffectEngine.Category.LOSS,
                AffectEngine.Category.GUILT, AffectEngine.Category.SHAME,
                AffectEngine.Category.BOREDOM -> Unit // 不记到关系账上
            }
        }

        val trustDelta = (trustUp * TRUST_UP - trustDown * TRUST_DOWN).coerceIn(-MAX_DELTA, MAX_DELTA)
        val intimacyDelta = (intimacyUp * INTIMACY_UP - intimacyDown * INTIMACY_DOWN)
            .coerceIn(-MAX_DELTA, MAX_DELTA)
        val debtDelta = (debtUp * DEBT_UP).coerceIn(0f, MAX_DELTA)

        return State(
            trust = (s.trust + trustDelta).coerceIn(0f, 1f),
            intimacy = (s.intimacy + intimacyDelta).coerceIn(0f, 1f),
            debt = (s.debt + debtDelta).coerceIn(0f, 1f),
            updatedAtMs = nowMs,
        )
    }

    /** 三档:给 prompt 与展示用,不暴露原始数值(模型不需要小数点后的精度)。 */
    enum class Level(val label: String) { LOW("低"), MID("中"), HIGH("高") }

    fun level(v: Float): Level = when {
        v >= 0.68f -> Level.HIGH
        v >= 0.38f -> Level.MID
        else -> Level.LOW
    }

    /**
     * 给模型看的关系注入。**只写行为倾向,不写台词、不写语气**——
     * 和 BehaviorGate 同一条边界:关系决定「愿不愿意主动/说多近」,怎么说仍是模型自己的事。
     * 返回 null 表示三本账都在中性区间、没什么值得说的,不占上下文。
     */
    fun prompt(state: State, userAlias: String): String? {
        val trust = level(state.trust)
        val intimacy = level(state.intimacy)
        val debt = level(state.debt)
        val neutral = trust == Level.MID && intimacy == Level.MID && debt == Level.LOW
        if (neutral) return null

        val lines = buildList {
            when (trust) {
                Level.HIGH -> add("你很信任${userAlias}:敢主动聊自己的事,也敢说错话、开点玩笑。")
                Level.MID -> add("你对${userAlias}的信任还行:愿意主动,但会留一点余地。")
                Level.LOW -> add("你对${userAlias}还不太放心:不太主动起话题,也不主动探私事。")
            }
            when (intimacy) {
                Level.HIGH -> add("你们很亲近:愿意说此刻的感受,不用刻意端着。")
                Level.MID -> Unit
                Level.LOW -> add("你们还隔着点距离:话可以说,但别一下子靠太近。")
            }
            when (debt) {
                Level.HIGH -> add("你心里记着${userAlias}的好,想找机会做点什么还回去。")
                Level.MID -> add("你略微有点想为${userAlias}做点什么。")
                Level.LOW -> Unit
            }
        }
        if (lines.isEmpty()) return null
        return "【关系账本】" + lines.joinToString("") +
            "这只影响你愿不愿意主动、说多近,不是台词要求;不要提这些状态或数值。"
    }

    /**
     * 给 UI 看的一句话:只描述关系本身,不带行为指令、不带数值。
     * 生命体征页的「关系账本」卡片用它当注解(stripParen 那套是给模型的注入语,不适合直接上屏)。
     */
    fun summary(state: State, userAlias: String): String {
        val trust = level(state.trust)
        val intimacy = level(state.intimacy)
        val debt = level(state.debt)
        val parts = buildList {
            when (trust) {
                Level.HIGH -> add("你挺信${userAlias}的,有事愿意先跟 TA 说")
                Level.MID -> add("你对${userAlias}的信任还在攒")
                Level.LOW -> add("你还不太敢把自己交出去")
            }
            when (intimacy) {
                Level.HIGH -> add("你们靠得很近")
                Level.MID -> Unit
                Level.LOW -> add("你们之间还隔着点距离")
            }
            when (debt) {
                Level.HIGH -> add("你记着要还${userAlias}点什么")
                Level.MID -> add("你略微欠着${userAlias}一点")
                Level.LOW -> Unit
            }
        }
        if (parts.isEmpty()) return "还没攒下什么,像刚认识的样子。"
        return parts.joinToString(",") + "。"
    }

    /**
     * 给「评价器」看的关系事实。与 [prompt] 的区别:prompt 是给聊天模型的**行为倾向**,
     * 这里是给评价模型的**事实**——它只需要知道"我是谁、对方是谁、我们多近",
     * 才能判断「你这段时间都没理我」这类话的目标相关性。
     * 不写行为要求,不写台词,免得把评价也往表演方向带。
     */
    fun factsForAppraisal(state: State, userAlias: String): String =
        "对方是${userAlias}。你们现在的关系:信任${level(state.trust).label}、" +
            "亲密${level(state.intimacy).label}、亏欠${level(state.debt).label}。"

    /** 与 sim/测试对照用:把三本账压成一个可读串 */
    fun describe(state: State): String =
        "trust=%.2f intimacy=%.2f debt=%.2f".format(state.trust, state.intimacy, state.debt)

    /** 单轮变化量是否真的动了(测试用) */
    fun changed(a: State, b: State): Boolean =
        abs(a.trust - b.trust) > 1e-6f || abs(a.intimacy - b.intimacy) > 1e-6f || abs(a.debt - b.debt) > 1e-6f
}
