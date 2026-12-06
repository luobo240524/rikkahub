package me.rerere.rikkahub.data.affect

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.floatOrNull

/**
 * 评价(appraisal):模型只判断「这件事对我意味着什么」,不判断「我是什么情绪」。
 *
 * 依据:Scherer 的 SEC(Stimulus Evaluation Checks, Component Process Model)四类检查,
 * 裁剪为 12 维;另加 1 维「事件主体」(of),否则「心疼」与「难过」在评价上无法区分——
 * OCC 的 pity 定义就是「对他人不利的后果」,对自已与对他人是两条不同的情绪线。
 * CPM 的关键主张是——每个评价检查的目的都是确定行动倾向(Moors & Scherer 2013),
 * 情绪类别由系统按规则合成,不交给模型自报。
 *
 * 为什么要这么拆:让模型说「我现在很难过」是内省,不稳定也不可审计;
 * 让它判断「这事跟我相关 0.8、阻碍目标 0.6、我控制不了」是事实判断,可复现、可解释。
 *
 * 取值范围(与 AffectEngine 的公式一致):
 *  - 0..1   程度量:目标相关性/新颖性/紧迫性/确定性/可控性/资源/自我卷入/事件主体
 *  - -1..1  有方向的量:愉悦度/期望偏差/目标促进/归因/规范一致性
 */
data class Appraisal(
    val goalRelevance: Float = 0f,          // gr 目标相关性 0..1
    val novelty: Float = 0f,                // nv 新颖性 0..1
    val pleasantness: Float = 0f,           // pl 内在愉悦度 -1..1
    val expectationDiscrepancy: Float = 0f, // ed 期望偏差 -1..1(比预期差为负)
    val goalConduciveness: Float = 0f,      // gc 目标促进 -1..1
    val urgency: Float = 0f,                // ur 紧迫性 0..1
    val outcomeProbability: Float = 0.5f,   // op 结果确定性 0..1
    val causalAttribution: Float = 0f,      // ca 归因 -1 他人/外部 .. +1 自己
    val controllability: Float = 0.5f,      // ct 可控性 0..1
    val power: Float = 0.5f,                // pw 资源/能力 0..1
    val normConsistency: Float = 0f,        // nc 规范一致性 -1 违背 .. +1 符合
    val selfInvolvement: Float = 0f,        // si 自我卷入 0..1
    val otherFocus: Float = 0.5f,           // of 事件主体/受影响者 0 我 .. 1 对方
) {
    /**
     * 这次情绪冲谁。由 `of`(事件主体:0=我 .. 1=对方)推:
     * 事主要落在对方身上 → 冲着你;落在自己身上 → 冲着自己;居中 → 不标。
     * 以前事件表的 target 写死 "user",于是「我做了一件蠢事」也被标成「冲着你」。
     */
    val targetOf: String
        get() = when {
            otherFocus >= 0.6f -> "user"
            otherFocus <= 0.4f -> "self"
            else -> ""
        }

    /** 原始分落库用(审计:任何一次情绪变化都能倒查是哪几个维度导致的) */
    fun toJson(): String = buildString {
        append('{')
        append("\"gr\":").append(goalRelevance).append(',')
        append("\"nv\":").append(novelty).append(',')
        append("\"pl\":").append(pleasantness).append(',')
        append("\"ed\":").append(expectationDiscrepancy).append(',')
        append("\"gc\":").append(goalConduciveness).append(',')
        append("\"ur\":").append(urgency).append(',')
        append("\"op\":").append(outcomeProbability).append(',')
        append("\"ca\":").append(causalAttribution).append(',')
        append("\"ct\":").append(controllability).append(',')
        append("\"pw\":").append(power).append(',')
        append("\"nc\":").append(normConsistency).append(',')
        append("\"si\":").append(selfInvolvement).append(',')
        append("\"of\":").append(otherFocus)
        append('}')
    }

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        /** 12 维的英文短键(给模型输出用,省 token) */
        private val KEY_ALIASES: Map<String, List<String>> = mapOf(
            "gr" to listOf("gr", "goal_relevance", "goalRelevance", "目标相关性"),
            "nv" to listOf("nv", "novelty", "新颖性"),
            "pl" to listOf("pl", "pleasantness", "愉悦度", "内在愉悦度"),
            "ed" to listOf("ed", "expectation_discrepancy", "expectationDiscrepancy", "期望偏差"),
            "gc" to listOf("gc", "goal_conduciveness", "goalConduciveness", "目标促进", "目标一致性"),
            "ur" to listOf("ur", "urgency", "紧迫性"),
            "op" to listOf("op", "outcome_probability", "outcomeProbability", "结果确定性"),
            "ca" to listOf("ca", "causal_attribution", "causalAttribution", "归因"),
            "ct" to listOf("ct", "controllability", "可控性"),
            "pw" to listOf("pw", "power", "资源", "能力"),
            "nc" to listOf("nc", "norm_consistency", "normConsistency", "规范一致性"),
            "si" to listOf("si", "self_involvement", "selfInvolvement", "自我卷入"),
            "of" to listOf("of", "other_focus", "otherFocus", "事件主体", "对象"),
        )

        /**
         * 解析评价 JSON。宽松:允许 ```json 围栏、前后夹杂解释文字、中英文键混用。
         * 解析不出「目标相关性」就返回 null(说明这不是一份有效评价,宁可不更新状态)。
         */
        fun parse(raw: String): Appraisal? {
            val text = raw
                .replace("```json", " ")
                .replace("```", " ")
                .let { s ->
                    val start = s.indexOf('{')
                    val end = s.lastIndexOf('}')
                    if (start >= 0 && end > start) s.substring(start, end + 1) else s
                }
            val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null

            fun num(key: String): Float? {
                val aliases = KEY_ALIASES[key] ?: return null
                for (a in aliases) {
                    val v = runCatching { obj[a]?.jsonPrimitive?.floatOrNull }.getOrNull()
                    if (v != null) return v
                }
                return null
            }

            val relevance = num("gr") ?: return null
            return Appraisal(
                goalRelevance = relevance.coerceIn(0f, 1f),
                novelty = (num("nv") ?: 0f).coerceIn(0f, 1f),
                pleasantness = (num("pl") ?: 0f).coerceIn(-1f, 1f),
                expectationDiscrepancy = (num("ed") ?: 0f).coerceIn(-1f, 1f),
                goalConduciveness = (num("gc") ?: 0f).coerceIn(-1f, 1f),
                urgency = (num("ur") ?: 0f).coerceIn(0f, 1f),
                outcomeProbability = (num("op") ?: 0.5f).coerceIn(0f, 1f),
                causalAttribution = (num("ca") ?: 0f).coerceIn(-1f, 1f),
                controllability = (num("ct") ?: 0.5f).coerceIn(0f, 1f),
                power = (num("pw") ?: 0.5f).coerceIn(0f, 1f),
                normConsistency = (num("nc") ?: 0f).coerceIn(-1f, 1f),
                selfInvolvement = (num("si") ?: 0f).coerceIn(0f, 1f),
                otherFocus = (num("of") ?: 0.5f).coerceIn(0f, 1f),
            )
        }

        /**
         * 视角框架。实测依据(2026-12-06,tools/live_validate.py,四臂各 30 条真实模型评价):
         * 不加这句时模型默认站在**说话人(用户)**一边——「我讨厌你」「滚」被判成「生气」,
         * 「我忘了你生日」被判成「内疚」,那是用户的情绪,不是助手的。加一句「这句话是对方说的」后,
         * 「我讨厌你」→ 生气(仍偏用户侧)但「我妈生病了」→ 心疼 0.46 排第一、
         * 「我朋友出了车祸」→ 心疼 0.49,命中率从 20/30 升到 23/30。
         * 更强的人称改写(把提示词里所有「ta/这个人」换成「你」)实测反而更差(18/30),
         * 所以只加这一句,不动 SCHEMA_PROMPT 正文。
         */
        val FRAME_PROMPT: String = "你和对方正在聊天。下面这句话是对方刚刚说的。\n\n"

        /**
         * 给评价模型的系统指令。刻意不给任何情绪词——
         * 一旦给了,模型会顺着写情绪,后面的数值就成了表演的注脚。
         */
        val SCHEMA_PROMPT: String = """
你只做一件事:判断「刚刚发生的事」对这个人意味着什么。不要判断 ta 是什么情绪,不要使用情绪形容词。

输出一个 JSON 对象,键和取值如下(针对这一个事件,不是长期性格):
{"gr":0,"nv":0,"pl":0,"ed":0,"gc":0,"ur":0,"op":0.5,"ca":0,"ct":0.5,"pw":0.5,"nc":0,"si":0,"of":0.5}

- gr 目标相关性 0~1:这事和 ta 在意的东西有多相关;无关写 0
- nv 新颖性 0~1:多出乎意料、多新鲜
- pl 内在愉悦度 -1~1:这事本身让人舒服还是不舒服(只看当下感受,不看后果)
- ed 期望偏差 -1~1:比 ta 预期的差还是好
- gc 目标促进 -1~1:对 ta 想要的是推动还是阻碍
- ur 紧迫性 0~1:需要马上回应吗
- op 结果确定性 0~1:结果有多明确;还说不准就写低
- ca 归因 -1~1:-1 完全是对方或外部造成的,+1 完全是自己造成的
- ct 可控性 0~1:ta 能改变或应对吗
- pw 资源 0~1:ta 有余力、有能力处理吗
- nc 规范一致性 -1~1:符合 ta 的标准和价值观吗;违背写负
- si 自我卷入 0~1:涉及 ta 的自尊、在意的点吗
- of 事件主体 0~1:这件事主要落在谁身上;关于 ta 自己写低,关于对方(对方在受苦、对方的事)写高

没把握的维度按上面示例的默认值给。只输出这个 JSON,前后不要任何文字。
        """.trimIndent()
    }
}
