package me.rerere.rikkahub.data.innerworld

/**
 * 对话关键词识别(本地、纯函数、零成本):
 * 只收**高精度**的词,且映射到「对 TA 的影响」而不是话题本身——
 * 例如「想你」= 被惦记(偏爱↑、想她↓),不是让想她↑。
 *
 * precision-first:拿不准的模糊词一律不收;带否定前缀(不/没/别/未/无)的关键词跳过。
 * 数值只做小幅修正,真正的主体信号来自时间与事件标签;每股融合后上限 0.03。
 */
object DriveLexicon {
    data class Rule(
        val words: List<String>,
        val effects: Map<String, Float>,
        val label: String,
    )

    private val RULES = listOf(
        // 被惦记:对方说想TA/惦记TA → 偏爱↑,想她被满足
        Rule(
            listOf("想你", "想见你", "惦记你", "想我了"),
            mapOf("favor" to 0.04f, "miss" to -0.03f),
            "被惦记",
        ),
        // 被夸/被认可
        Rule(
            listOf("厉害", "好棒", "真棒", "太棒", "可爱", "夸你", "优秀", "需要你", "离不开你"),
            mapOf("favor" to 0.04f),
            "被认可",
        ),
        // 喜欢/爱(比普通夸奖更亲密)
        Rule(
            listOf("喜欢你", "爱你", "最喜欢你"),
            mapOf("favor" to 0.05f, "libido" to 0.02f),
            "被喜欢",
        ),
        // 被关心 → 牵挂被回应,偏爱小幅上升
        Rule(
            listOf("累不累", "辛苦", "早点睡", "注意身体", "照顾好自己", "吃饭了吗", "心疼你", "别太累", "好好休息"),
            mapOf("care" to 0.03f, "favor" to 0.02f),
            "被关心",
        ),
        // 道歉/自我反思 → TA 也会跟着想自己有没有做错
        Rule(
            listOf("对不起", "抱歉", "是我不好", "我错了", "后悔"),
            mapOf("reflect" to 0.04f, "sad" to 0.02f),
            "歉意",
        ),
        // 对方主动分享 → 分享欲被满足,好奇抬头
        Rule(
            listOf("我跟你说", "给你看", "分享", "刚看到", "今天遇到"),
            mapOf("share" to 0.03f, "curio" to 0.02f),
            "分享",
        ),
        // 提问/好奇
        Rule(
            listOf("为什么", "怎么会", "是什么", "好奇"),
            mapOf("curio" to 0.03f),
            "好奇",
        ),
        // 对方难过 → 牵挂↑,TA 也会有点难过
        Rule(
            listOf("难过", "委屈", "想哭", "失落", "不开心", "崩溃", "压力好大", "好累"),
            mapOf("care" to 0.04f, "sad" to 0.02f),
            "对方低落",
        ),
        // 明确指向 TA 的生气/冲突(模糊的「生气」不收,precision-first)
        Rule(
            listOf("生你的气", "讨厌你", "你滚", "别理我", "不想理你", "你烦不烦", "气死我了"),
            mapOf("anger" to 0.05f, "sad" to 0.03f),
            "冲突",
        ),
        // 冷淡/敷衍
        Rule(
            listOf("随便你", "不想聊", "别烦我", "懒得说"),
            mapOf("favor" to 0.03f, "sad" to 0.02f),
            "被冷落",
        ),
        // 亲密/黏
        Rule(
            listOf("抱抱", "亲亲", "贴贴", "抱你", "亲你", "想抱"),
            mapOf("libido" to 0.03f, "favor" to 0.03f),
            "亲密",
        ),
        // 约定/承诺 → 安心
        Rule(
            listOf("答应你", "说好了", "约好", "等你回来", "见一面", "一起去"),
            mapOf("miss" to -0.02f, "favor" to 0.03f, "share" to 0.02f),
            "约定",
        ),
        // 被认可做成了事 → 野心抬头(r441:野心原先没有任何内容通道,只能靠 200h 假自然涨)
        Rule(
            listOf("升职", "面试", "答辩", "业绩", "论文", "项目"),
            mapOf("ambition" to 0.03f),
            "事业进展",
        ),
        // 被指出错(r441:反思原先只有"道歉"一条通道,自己没错时永远不动)
        Rule(
            listOf("你错了", "是你不对", "你怎么这样"),
            mapOf("reflect" to 0.03f, "sad" to 0.02f),
            "被指出错",
        ),
    )

    private val NEGATIONS = listOf("不", "没", "别", "未", "无", "才不", "并不")

    /** 融合后每股上限(关键词只做小幅补充)。r441:0.03→0.02,配合 applyDeltas 软增益 */
    const val FUSED_CAP = 0.02f

    /** 打招呼式极短回复(嗯/哦/好)的上限:TA 等一句正经回应等不到 → 无聊抬头 */
    const val SHORT_REPLY_BORE = 0.02f

    /** TA 自己回复里的关键词权重(防自激) */
    const val REPLY_WEIGHT = 0.3f

    data class Fused(
        val deltas: Map<String, Float>,
        val evidence: String,
    )

    /** 原始关键词增量(未与模型融合),供测试与调试 */
    fun signalsOf(text: String): Map<String, Float> {
        if (text.isBlank()) return emptyMap()
        val acc = mutableMapOf<String, Float>()
        RULES.forEach { rule ->
            rule.words.forEach { word ->
                var index = text.indexOf(word)
                while (index >= 0) {
                    if (!negated(text, index)) {
                        rule.effects.forEach { (key, delta) ->
                            acc[key] = (acc[key] ?: 0f) + delta
                        }
                    }
                    index = text.indexOf(word, index + word.length)
                }
            }
        }
        if (acc.isEmpty()) return emptyMap()
        return acc.mapValues { (_, v) -> v.coerceIn(-FUSED_CAP, FUSED_CAP) }
    }

    /** 融合后单股总上限(事件+关键词合起来,一股一轮不许超过 5 分)。r441:0.08→0.05 */
    const val FUSED_PER_KEY_CAP = 0.05f

    /**
     * 融合:模型事件优先,关键词只补模型没覆盖的股,且整体封顶 [FUSED_CAP]。
     * 置信度不足([DriveEngine.MIN_EVENT_CONF])时事件全部忽略,只允许关键词的微调。
     */
    fun fuse(
        userText: String,
        replyText: String,
        modelEvents: List<String>,
        confidence: Float,
    ): Fused {
        val confOk = confidence >= DriveEngine.MIN_EVENT_CONF
        val eventDeltas = if (confOk) DriveEngine.eventDeltas(modelEvents, confidence) else emptyMap()
        val kwUser = signalsOf(userText)
        val kwReply = signalsOf(replyText).mapValues { it.value * REPLY_WEIGHT }
        val keywords = (kwUser.keys + kwReply.keys).associateWith { key ->
            (kwUser[key] ?: 0f) + (kwReply[key] ?: 0f)
        }
        val out = mutableMapOf<String, Float>()
        eventDeltas.forEach { (k, v) -> out[k] = (out[k] ?: 0f) + v }
        keywords.forEach { (k, v) ->
            if (k !in eventDeltas) {
                out[k] = (out[k] ?: 0f) + v.coerceIn(-FUSED_CAP, FUSED_CAP)
            }
        }
        // 极短回复(嗯/哦/好…):一个规则都不命中时也给无聊抬头——这是"等一句正经回应"的信号,
        // 比给「嗯」配关键词更稳(避免子串误伤长文本)。
        if (userText.trim().length <= 2) {
            out["bore"] = (out["bore"] ?: 0f) + SHORT_REPLY_BORE
        }
        val clamped = out.mapValues { (_, v) -> v.coerceIn(-FUSED_PER_KEY_CAP, FUSED_PER_KEY_CAP) }
        val parts = mutableListOf<String>()
        if (eventDeltas.isNotEmpty()) {
            parts += "ev=${modelEvents.joinToString("/")}(conf=${"%.2f".format(confidence)})"
        }
        if (keywords.isNotEmpty()) {
            parts += "kw=" + keywords.entries.joinToString(",") { "${it.key}${if (it.value >= 0) "+" else ""}${"%.2f".format(it.value)}" }
        }
        if (userText.trim().length <= 2) parts += "短回复"
        return Fused(deltas = clamped, evidence = parts.joinToString(";"))
    }

    /** 关键词前 3 个字内出现否定词 → 视为否定,跳过 */
    private fun negated(text: String, wordStart: Int): Boolean {
        val from = (wordStart - 3).coerceAtLeast(0)
        val prefix = text.substring(from, wordStart)
        return NEGATIONS.any { prefix.contains(it) }
    }
}
