package me.rerere.rikkahub.data.ai.transformers

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.vitals.VitalsTagParser
import me.rerere.rikkahub.service.VitalsFallbackAnalyzer
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

/**
 * 剥掉模型回复里的 `<vitals>{...}</vitals>` 自评标签,并触发本轮的心声/驱力分析。
 *
 * **数值不再从这里来**(2026-12-06 第五批):早先这套协议是「模型自报效价/唤醒/情绪名」,
 * 和后来加的评价器(AppraisalService → 13 维 → 原型匹配 → affect_*)各算一套,同一件事两个数。
 * 现在数值只有评价器一个源,这里只剩两件事:
 *  1. **剥标签**——偶尔有模型自己吐(用户提示词里写了),不能让 TA 看到;
 *  2. **触发心声**——每轮让快速小模型写一句「心声」和「念头」,落 inner_thoughts + 驱力信号。
 *     这部分是文字,评价器给不了(它只输出 13 个数字,不许用情绪词)。
 *
 * 协议字段:v=效价 a=唤醒 emo=情绪名 cause=起因 w=强度 neg=否定 / iv=心声 th=念头 ev=事件标签 conf=置信。
 * 解析逻辑在 VitalsTagParser(与小模型兜底分析共享)。
 */
object VitalsReportTransformer : OutputMessageTransformer, KoinComponent {

    private fun transformParts(message: UIMessage): UIMessage {
        var changed = false
        val newParts = message.parts.map { part ->
            when {
                // 流式期间每个 chunk 都会走到这里:先用廉价 contains 预筛,命中才跑正则
                part is UIMessagePart.Text && part.text.contains("<vitals", ignoreCase = true) -> {
                    changed = true
                    part.copy(text = VitalsTagParser.stripTag(part.text))
                }
                // 有的模型把自评吐进思考里(原生 reasoning part),一样剥,思考面板里也不显示
                part is UIMessagePart.Reasoning && part.reasoning.contains("<vitals", ignoreCase = true) -> {
                    changed = true
                    part.copy(reasoning = VitalsTagParser.stripTag(part.reasoning))
                }
                else -> part
            }
        }
        return if (changed) message.copy(parts = newParts) else message
    }

    override suspend fun visualTransform(
        ctx: TransformerContext,
        messages: List<UIMessage>,
    ): List<UIMessage> {
        return messages.map { message ->
            if (message.role == MessageRole.ASSISTANT) transformParts(message) else message
        }
    }

    override suspend fun onGenerationFinish(
        ctx: TransformerContext,
        messages: List<UIMessage>,
    ): List<UIMessage> {
        // 自主活动轮/静默后台轮:输出被抑制,不能拿这轮去改驱力或产心声;长文模式整组收纳
        if (ctx.silentRound || ctx.assistant.isLongFormMode) return messages
        // 快速小模型每轮都跑:心声/念头每轮都产(评价器只管数值,不管 TA 此刻在想什么)
        if (ctx.assistant.innerWorldEnabled) {
            runCatching {
                val last = messages.lastOrNull { it.role == MessageRole.ASSISTANT }
                val userText = messages.lastOrNull { it.role == MessageRole.USER }?.toText().orEmpty()
                val replyText = last?.toText().orEmpty()
                get<VitalsFallbackAnalyzer>().analyzeFallback(
                    subject = ctx.assistant.id.toString(),
                    assistantName = ctx.assistant.name,
                    userAlias = ctx.assistant.userNickname?.takeIf { it.isNotBlank() } ?: "TA",
                    userText = userText,
                    replyText = replyText,
                    innerWorldEnabled = true,
                    conversationId = ctx.conversationId,
                    replyId = last?.id,
                )
            }
        }
        return messages.map { message ->
            if (message.role == MessageRole.ASSISTANT) transformParts(message) else message
        }
    }
}
