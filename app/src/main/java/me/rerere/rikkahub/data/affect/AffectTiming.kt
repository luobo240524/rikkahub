package me.rerere.rikkahub.data.affect

/**
 * 「回得快慢」:情绪对回复速度的影响。
 *
 * 做法很克制——只在下行情绪强的时候**加一点点延迟**(最多 3.5 秒),制造「愣了一下才回」的体感;
 * 上行情绪不加延迟(回得快本来就自然,模型也没法比网络更快)。
 *
 * 依据:行动倾向的差异在情绪文献里是明确的(回避/退缩 vs 接近),但「回避 = 慢多少秒」没有
 * 任何实证数值——这里是纯工程取值(无依据·待定),台账见 docs/AFFECT-NUMBERS.md 十一。
 * 硬上限保证不会把回复拖到用户以为卡住。
 */
object AffectTiming {

    /** 最长延迟(毫秒):再久就像断网了 */
    const val MAX_DELAY_MS = 3_500L

    // 各类倾向的延迟参数(无依据):base + perIntensity × intensity
    private const val AVOID_BASE_MS = 800f
    private const val AVOID_PER_INTENSITY_MS = 2_600f
    private const val CONFRONT_BASE_MS = 500f
    private const val CONFRONT_PER_INTENSITY_MS = 1_500f

    /**
     * 本轮该等多久再开始回。只看最强情绪:
     *  - 回避(不安/害怕)→ 明显慢一点
     *  - 退缩(难过/失落/羞耻)→ 同样慢
     *  - 对抗(生气)→ 稍慢一点点
     *  - 其余 → 0(不干预)
     * 强度低于 0.3 的情绪不拖时间(那种程度不该被看出来)。
     */
    fun delayFor(emotions: List<AffectEngine.Emotion>): Long {
        val strongest = emotions.maxByOrNull { it.intensity } ?: return 0L
        if (strongest.intensity < 0.30f) return 0L
        val i = strongest.intensity.coerceIn(0f, 1f)
        val raw = when (strongest.tendency) {
            AffectEngine.Tendency.AVOID, AffectEngine.Tendency.WITHDRAW ->
                AVOID_BASE_MS + AVOID_PER_INTENSITY_MS * i

            AffectEngine.Tendency.CONFRONT ->
                CONFRONT_BASE_MS + CONFRONT_PER_INTENSITY_MS * i

            else -> 0f
        }
        return raw.toLong().coerceIn(0L, MAX_DELAY_MS)
    }
}
