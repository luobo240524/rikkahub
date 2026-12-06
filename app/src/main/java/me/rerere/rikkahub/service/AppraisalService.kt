package me.rerere.rikkahub.service

import kotlinx.coroutines.flow.first
import me.rerere.ai.core.ReasoningLevel
import me.rerere.ai.provider.ProviderManager
import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.data.affect.Appraisal
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.findModelById
import me.rerere.rikkahub.data.datastore.findProvider
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.common.android.Logging
import kotlin.uuid.Uuid

/**
 * 评价器:让模型判断「刚刚发生的事对 TA 意味着什么」,而不是判断「TA 是什么情绪」。
 *
 * 为什么这么设计(docs/AFFECT-NUMBERS.md 一、四):
 *  - 让模型说「我很难过」是内省,不稳定、不可审计;让它判断「这事跟我相关 0.8、阻碍目标 0.6、
 *    我控制不了」是事实判断,可复现、可解释。情绪由 AffectEngine 按规则合成。
 *  - 用主模型(assistant.chatModelId)而不是快速小模型:评价是结构化判断,小模型容易给中庸分,
 *    把整个系统的分辨力拉平。成本可接受,延迟靠调用方并行预取消化。
 *
 * 失败一律返回 null,由调用方降级为「不注入」——宁可这轮不体现情绪,也不塞假数据。
 */
class AppraisalService(
    private val settingsStore: SettingsStore,
    private val providerManager: ProviderManager,
) {
    companion object {
        private const val TAG = "Appraisal"
        private const val USER_MAX = 600
        private const val CONTEXT_MAX = 6
    }

    /**
     * @param assistant 当前助手(取它的聊天模型)
     * @param userText  本轮用户消息原文
     * @param recent    最近几轮对话的简短摘要行(越靠后越新)
     */
    suspend fun evaluate(
        assistant: Assistant,
        userText: String,
        recent: List<String>,
    ): Appraisal? = runCatching {
        val settings = settingsStore.settingsFlow.first()
        val model = settings.findModelById(assistant.chatModelId) ?: return@runCatching null
        val provider = model.findProvider(settings.providers) ?: return@runCatching null
        val handler = providerManager.getProviderByType(provider)

        val prompt = buildString {
            append(Appraisal.FRAME_PROMPT)
            append(Appraisal.SCHEMA_PROMPT)
            if (recent.isNotEmpty()) {
                append("\n\n【最近几轮】\n")
                recent.takeLast(CONTEXT_MAX).forEach { append(it).append('\n') }
            }
            append("\n【刚刚发生的事】\n")
            append(userText.trim().take(USER_MAX))
        }

        val result = handler.generateText(
            providerSetting = provider,
            messages = listOf(UIMessage.user(prompt)),
            params = backgroundTextGenerationParams(
                model = model,
                conversationId = Uuid.random(), // 一次性调用,仅用于请求追踪
                reasoningLevel = ReasoningLevel.OFF,
            ),
        )
        val raw = result.message.toText()
        Appraisal.parse(raw).also { parsed ->
            if (parsed == null) Logging.log(TAG, "parse failed, raw(head)=${raw.take(160)}")
        }
    }.getOrNull()
}
