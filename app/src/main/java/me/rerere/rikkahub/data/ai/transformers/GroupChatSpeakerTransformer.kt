package me.rerere.rikkahub.data.ai.transformers

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.model.META_GROUP_AUTHOR
import me.rerere.rikkahub.data.model.META_GROUP_AUTHOR_NAME
import me.rerere.rikkahub.data.model.META_QUOTE_AUTHOR
import me.rerere.rikkahub.data.model.META_QUOTE_TEXT
import me.rerere.rikkahub.data.model.groupMetaText
import me.rerere.rikkahub.data.model.isGroupChatMeta
import me.rerere.rikkahub.data.model.metaString

/**
 * 群聊上下文整理(只作用于发给模型的输入,不改落库原文):
 * 1. 「其他模型发言」(group_author=model)落库是 ASSISTANT 角色:发给 host 模型前转成 USER 角色并加
 *    【模型名】前缀——保证只有 assistant 角色是 host 自己,guest 发言不会被并进/误认成 host 的助手轮次;
 *    同时满足部分供应商(Claude/Gemini)要求 user/assistant 严格交替。
 * 2. 带引用元数据(quote_*)的群聊消息在正文前补「引用 作者: 摘录」,让模型看到引用了哪条消息。
 * 3. 连续同角色消息(涉及群聊消息且都是纯文本时)合并成一条,维持交替。
 */
object GroupChatSpeakerTransformer : InputMessageTransformer {
    override suspend fun transform(
        ctx: TransformerContext,
        messages: List<UIMessage>,
    ): List<UIMessage> {
        val prepared = messages.map { message ->
            val meta = message.groupMetaText() ?: return@map message
            val isGuest = meta.metaString(META_GROUP_AUTHOR) == "model"
            val quoteText = meta.metaString(META_QUOTE_TEXT)?.takeIf { it.isNotBlank() }
            val quoteAuthor = meta.metaString(META_QUOTE_AUTHOR)?.takeIf { it.isNotBlank() } ?: "群成员"
            val name = meta.metaString(META_GROUP_AUTHOR_NAME)?.takeIf { it.isNotBlank() } ?: "其他模型"
            if (!isGuest && quoteText == null) return@map message
            var quoteApplied = false
            val parts = message.parts.map { part ->
                if (part is UIMessagePart.Text && part.isGroupChatMeta() && !quoteApplied) {
                    quoteApplied = true
                    val prefix = buildString {
                        if (isGuest) append("【$name】")
                        if (quoteText != null) append("「引用 $quoteAuthor: ${quoteText.take(80)}」\n")
                    }
                    part.copy(text = prefix + part.text)
                } else if (isGuest && part is UIMessagePart.Text && part.isGroupChatMeta()) {
                    part.copy(text = "【$name】${part.text}")
                } else part
            }
            val role = if (isGuest && message.role == MessageRole.ASSISTANT) MessageRole.USER else message.role
            message.copy(role = role, parts = parts)
        }
        val result = mutableListOf<UIMessage>()
        prepared.forEach { message ->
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
