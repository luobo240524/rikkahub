package me.rerere.rikkahub.service

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import me.rerere.ai.core.ReasoningLevel
import me.rerere.ai.provider.ProviderManager
import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.data.affect.Appraisal
import me.rerere.rikkahub.data.affect.RelationshipEngine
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
    private val affectRecorder: AffectRecorder,
) {
    companion object {
        private const val TAG = "Appraisal"
        private const val USER_MAX = 600
        private const val CONTEXT_MAX = 6
        private const val PERSONA_MAX = 240
    }

    /**
     * @param assistant 当前助手(取它的聊天模型,并作为「我是谁」的背景)
     * @param userText  本轮用户消息原文
     * @param recent    最近几轮对话的简短摘要行(越靠后越新)
     * @param userAlias 用户称呼
     */
    suspend fun evaluate(
        assistant: Assistant,
        userText: String,
        recent: List<String>,
        userAlias: String = "TA",
        // 会话级模型覆盖(Conversation.chatModelIdOverride):评价必须和主链路用同一个模型
        modelIdOverride: Uuid? = null,
    ): Appraisal? = runCatching {
        val settings = settingsStore.settingsFlow.first()
        // 模型解析要和主链路同优先级:会话覆盖 → 助手指定 → 全局默认。
        // 这里原先只取 assistant.chatModelId,而它默认是 null(=「用全局默认模型」),
        // findModelById(null) 直接返回 null → 评价器每次都静默 return null,
        // 页面上永远看不到情绪事件(r432 真机验证时发现,2026-12-08 修)。
        val model = settings.findModelById(
            uuid = modelIdOverride ?: assistant.chatModelId,
            fallback = settings.chatModelId,
        )
        if (model == null) {
            Logging.log(
                TAG,
                "skip: 没有可用模型(override=$modelIdOverride, assistant=${assistant.chatModelId}, " +
                    "global=${settings.chatModelId})",
            )
            return@runCatching null
        }
        val provider = model.findProvider(settings.providers) ?: run {
            Logging.log(TAG, "skip: 模型 ${model.id} 找不到 provider")
            return@runCatching null
        }
        val handler = providerManager.getProviderByType(provider)

        val prompt = buildString {
            append(Appraisal.FRAME_PROMPT)
            append(backgroundOf(assistant, userAlias))
            append('\n')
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

    /**
     * 「我是谁、对方是谁、我们多近」。原先评价器只有一句「这件事对这个人意味着什么」,
     * 模型不知道说话的是谁、也不知道两边什么关系,于是默认站在说话人一边打分的可能性更大,
     * 而且同一句「今天好累」对恋人和对同事会被打出同样的目标相关性。
     *
     * 实测依据(2026-12-06,tools/live_validate.py E 臂,30 条):
     * 只加视角框架(C 臂)gr 均值 0.69、非无聊强度 p75 0.32;再加上人设+关系后 gr 0.74、
     * p75 0.35,「我忘了你生日」从「难过 0.16/内疚 0.10」变成「难过 0.28/失落 0.28」。
     *
     * 人设只取 systemPrompt 开头 [PERSONA_MAX] 字:角色卡的人设几乎都写在前几行,
     * 整段塞进来会带进工具说明/格式要求等噪声,还翻倍 token。
     */
    private suspend fun backgroundOf(assistant: Assistant, userAlias: String): String {
        val persona = assistant.systemPrompt
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(PERSONA_MAX)
        val relationship = withContext(Dispatchers.IO) {
            affectRecorder.loadRelationship(assistant.id.toString(), System.currentTimeMillis())
        }
        return buildString {
            append("你是「").append(assistant.name.ifBlank { "助手" }).append("」。")
            if (persona.isNotBlank()) append(persona).append(' ')
            append(RelationshipEngine.factsForAppraisal(relationship, userAlias))
        }
    }
}
