package me.rerere.rikkahub.data.ai.transformers

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.model.META_GROUP_AUTHOR
import me.rerere.rikkahub.data.model.META_GROUP_AUTHOR_NAME
import me.rerere.rikkahub.data.model.groupMetaText
import me.rerere.rikkahub.data.model.isGroupChatMeta
import me.rerere.rikkahub.data.model.metaString

/**
 * 群聊上下文整理(只作用于发给模型的输入,不改落库原文):
 * 1. 给「其他模型发言」(group_author=model)加【模型名】前缀——群聊 guest 消息也是 ASSISTANT 角色,
 *    不加前缀助手模型会分不清哪条是自己说的;
 * 2. 合并连续同角色消息(涉及群聊消息且都是纯文本时):群聊一轮里 host + 多个 guest 会产生
 *    连续多条 ASSISTANT,部分供应商(Claude/Gemini)要求 user/assistant 严格交替,这里合并成一条。
 */
object GroupChatSpeakerTransformer : InputMessageTransformer {
    override suspend fun transform(
        ctx: TransformerContext,
        messages: List<UIMessage>,
    ): List<UIMessage> {
        val prefixed = messages.map { message ->
            if (message.role != MessageRole.ASSISTANT) return@map message
            val meta = message.groupMetaText() ?: return@map message
            if (meta.metaString(META_GROUP_AUTHOR) != "model") return@map message
            val name = meta.metaString(META_GROUP_AUTHOR_NAME)?.takeIf { it.isNotBlank() } ?: "其他模型"
            message.copy(
                parts = message.parts.map { part ->
                    if (part is UIMessagePart.Text && part.isGroupChatMeta()) {
                        part.copy(text = "【$name】${part.text}")
                    } else part
                }
            )
        }
        val result = mutableListOf<UIMessage>()
        prefixed.forEach { message ->
            val last = result.lastOrNull()
            val mergeable = last != null &&
                last.role == message.role &&
                (message.role == MessageRole.USER || message.role == MessageRole.ASSISTANT) &&
                (message.groupMetaText() != null || last.groupMetaText() != null) &&
                last.parts.all { it is UIMessagePart.Text } &&
                message.parts.all { it is UIMessagePart.Text }
            if (mergeable) {
                val mergedParts = last.parts + message.parts.map { part ->
                    (part as UIMessagePart.Text).copy(text = "\n" + part.text)
                }
                result[result.lastIndex] = last.copy(parts = mergedParts)
            } else {
                result.add(message)
            }
        }
        return result
    }
}
