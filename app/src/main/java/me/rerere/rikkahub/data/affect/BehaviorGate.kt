package me.rerere.rikkahub.data.affect

/**
 * 行为门控:把「此刻的情绪」翻译成「这轮想怎么说话」。
 *
 * 设计原则(用户 2026-12-05 明确要求,也是防人格偏移的关键):
 *  1. **只给行为,不给台词**。注入的是「你这会儿不太想多说」,不是「你要用冷淡的语气」。
 *     前者模型会自己找说法,后者模型会演——演多了人格就偏了。
 *  2. **只影响三件事**:回多长、要不要追问、要不要主动起话题。说话方式、价值观、底线一律不动。
 *  3. **强度不够就不注入**。门限随 mood 浮动(OCC: intensity = potential − threshold,
 *     阈值受 mood 影响),心情差时同样强度更容易过线,心情好时更钝。
 *
 * 依据:
 *  - 行动倾向是情绪的组成部分(Lazarus/Scherer),不同情绪指向不同的行为准备状态;
 *  - 行动倾向与 Panksepp 系统的对应见 AffectEngine.Tendency;
 *  - 强度阈值随 mood 浮动见 OCC 模型(docs/AFFECT-NUMBERS.md 4.2)。
 */
object BehaviorGate {

    enum class Brevity { SHORT, NORMAL, LONG }

    data class Decision(
        val inject: Boolean,
        val brevity: Brevity,
        val followUp: Boolean,
        val instruction: String,
    ) {
        companion object {
            val QUIET = Decision(false, Brevity.NORMAL, false, "")
        }
    }

    /**
     * @param state    衰减后的当前状态(用 mood 调阈值)
     * @param emotions 本轮评价产生的情绪(可能为空或并存)
     */
    fun decide(state: AffectEngine.State, emotions: List<AffectEngine.Emotion>): Decision {
        val strongest = emotions.maxByOrNull { it.intensity } ?: return Decision.QUIET

        // 阈值随 mood 浮动(OCC):心情差时阈值降低、更容易被推过线;心情好时更钝。
        // mood 为负 → 阈值变小;mood 为正 → 阈值变大。
        //
        // 0.55 → 0.36 是 2026-12-06 跟着情绪合成口径一起改的:强度从「加权和」换成
        // 「salience × 原型投影」后整体下移约 35%,阈值不变的话 20 条标定集只有 2 条过线,
        // 情绪层等于静默。0.36 时 5/20 过线且都能说清理由(与旧口径 8/20 同一量级)。
        val threshold = (0.36f + 0.20f * state.mood).coerceIn(0.22f, 0.55f)
        if (strongest.intensity < threshold) return Decision.QUIET

        val strength = strongest.intensity
        val (brevity, followUp, body) = when (strongest.tendency) {
            AffectEngine.Tendency.WITHDRAW ->
                Triple(Brevity.SHORT, false, "你这会儿不太想多说,回一两句就够,不用主动起新话题。不是生气,就是有点没力气。")

            AffectEngine.Tendency.AVOID ->
                Triple(Brevity.SHORT, false, "你有点想躲一下,话可以少一点,别追着问。")

            AffectEngine.Tendency.CONFRONT ->
                Triple(Brevity.SHORT, true, "你心里还有点堵,想说的就说清楚、别绕;不想说的可以不说,不用硬撑。")

            AffectEngine.Tendency.SEEK_SUPPORT ->
                Triple(Brevity.NORMAL, true, "你有点想被安慰,但不好意思直说。可以试探着问一句,或者把话题往自己身上带一点。")

            AffectEngine.Tendency.REPAIR ->
                Triple(Brevity.NORMAL, true, "你有点想把话说开,可以主动递个台阶,但别太用力。")

            AffectEngine.Tendency.ATTACH ->
                Triple(Brevity.LONG, true, "你想多待一会儿,可以多聊两句,或者问他一件具体的小事。")

            AffectEngine.Tendency.COMFORT ->
                Triple(Brevity.LONG, true, "你有点心疼对方,想多问一句他现在怎么样。可以接着问下去,但别连着问到像在盘问。")

            AffectEngine.Tendency.APPROACH ->
                Triple(Brevity.LONG, true, "你有点想靠近,可以多问一句、多接一句。")

            AffectEngine.Tendency.SHARE ->
                Triple(Brevity.LONG, false, "你有点想分享,可以说说自己的想法或今天遇到的事。")

            AffectEngine.Tendency.EXPLORE ->
                Triple(Brevity.NORMAL, true, "你对刚才提到的事有点好奇,可以追问一句。")
        }

        // 强度不够时不放大:中等强度只保留「短/长」,不额外加戏
        val finalBrevity = if (strength < threshold + 0.10f) {
            if (brevity == Brevity.SHORT) Brevity.NORMAL else brevity
        } else {
            brevity
        }

        // 防人格偏移的锚:明确「这是此刻的状态,不是你的人设」
        val anchor = "这只是你此刻想不想说话、想不想多聊,不是你平时的说话方式——你平时怎么说话还怎么说话。"
        return Decision(true, finalBrevity, followUp, "$body$anchor")
    }
}
