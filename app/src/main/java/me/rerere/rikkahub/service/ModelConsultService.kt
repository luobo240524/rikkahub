package me.rerere.rikkahub.service

import kotlinx.coroutines.flow.first
import me.rerere.ai.core.MessageRole
import me.rerere.ai.core.ReasoningLevel
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ProviderManager
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.ui.StreamChunkHandler
import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.data.ai.prompts.buildMemoryPrompt
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.findModelById
import me.rerere.rikkahub.data.datastore.findProvider
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.repository.MemoryRepository
import me.rerere.rikkahub.data.repository.memoryId
import kotlin.uuid.Uuid

/**
 * 供「模型群聊 / 游戏室」等轻量场景调模型的公共服务:
 * 按助手的模型配置解析模型与 provider,支持非流式与流式(把增量文本回调出去)。
 * 不带工具、不改会话、不走聊天落库管线。
 */
class ModelConsultService(
    private val settingsStore: SettingsStore,
    private val providerManager: ProviderManager,
    private val memoryRepository: MemoryRepository,
) {
    data class ResolvedAssistant(
        val settings: Settings,
        val assistant: Assistant,
        val model: Model,
        val provider: ProviderSetting,
        val modelName: String,
    )

    /** 模型显示昵称:displayName → modelId → 兜底 */
    fun modelDisplayName(model: Model): String =
        model.displayName.takeIf { it.isNotBlank() }
            ?: model.modelId.takeIf { it.isNotBlank() }
            ?: "模型"

    /** 当前助手的聊天模型(助手 chatModelId → 全局默认模型) */
    fun resolveAssistantModel(settings: Settings, assistantId: String?): ResolvedAssistant? {
        val assistant = assistantId?.let { id ->
            settings.assistants.firstOrNull { it.id.toString() == id }
        } ?: settings.getCurrentAssistant()
        val model = settings.findModelById(assistant.chatModelId, fallback = settings.chatModelId) ?: return null
        val provider = model.findProvider(settings.providers) ?: return null
        return ResolvedAssistant(settings, assistant, model, provider, modelDisplayName(model))
    }

    /** 按模型 uuid 找模型与 provider(群聊顾问模型) */
    fun resolveModel(settings: Settings, modelUuid: String): Pair<Model, ProviderSetting>? {
        val model = settings.providers.asSequence()
            .flatMap { it.models.asSequence() }
            .firstOrNull { it.id.toString() == modelUuid } ?: return null
        val provider = model.findProvider(settings.providers) ?: return null
        return model to provider
    }

    /** 助手的系统提示词(+ 记忆);占位符已替换为真实称呼 */
    suspend fun assistantSystemPrompt(
        assistantId: String,
        includeMemory: Boolean = true,
        userTexts: List<String> = emptyList(),
    ): String {
        val settings = settingsStore.settingsFlow.first()
        val assistant = settings.assistants.firstOrNull { it.id.toString() == assistantId }
            ?: settings.getCurrentAssistant()
        val alias = assistant.userNickname?.takeIf { it.isNotBlank() } ?: "TA"
        return buildString {
            append(assistant.systemPrompt)
            if (includeMemory && assistant.enableMemory) {
                runCatching { memoryRepository.getFiles(assistant.memoryId) }.getOrNull()?.let { files ->
                    appendLine()
                    append(buildMemoryPrompt(files = files, userTexts = userTexts, includeRecall = true))
                }
            }
        }.replace(USER_ALIAS_TOKEN, alias)
    }

    /** 当前助手聊天模型的模型昵称(游戏室/群聊的展示名,按配置动态取) */
    suspend fun assistantModelNickname(assistantId: String?): String {
        val settings = settingsStore.settingsFlow.first()
        val assistant = assistantId?.let { id ->
            settings.assistants.firstOrNull { it.id.toString() == id }
        } ?: settings.getCurrentAssistant()
        val model = settings.findModelById(assistant.chatModelId, fallback = settings.chatModelId)
        return model?.let { modelDisplayName(it) }
            ?: assistant.name.takeIf { it.isNotBlank() }
            ?: "TA"
    }

    /**
     * 调一次模型。onPartial 非空时走流式,每次文本增量回调当前累计文本(UI 可直播);
     * 返回值始终是最终文本。不传 onPartial 走非流式。
     */
    suspend fun generate(
        model: Model,
        provider: ProviderSetting,
        messages: List<UIMessage>,
        temperature: Float? = null,
        maxTokens: Int? = null,
        reasoningLevel: ReasoningLevel = ReasoningLevel.OFF,
        sessionId: String = Uuid.random().toString(),
        onPartial: (suspend (String) -> Unit)? = null,
    ): String {
        val params = TextGenerationParams(
            model = model,
            temperature = temperature,
            maxTokens = maxTokens,
            reasoningLevel = reasoningLevel,
            customHeaders = model.customHeaders,
            customBody = model.customBodies,
            sessionId = sessionId,
        )
        val handler = providerManager.getProviderByType(provider)
        if (onPartial == null) {
            val result = handler.generateText(providerSetting = provider, messages = messages, params = params)
            return result.message.toText().trim()
        }
        val chunkHandler = StreamChunkHandler(model)
        var attempt = listOf(
            UIMessage(role = MessageRole.ASSISTANT, parts = emptyList(), modelId = model.id)
        )
        var lastText = ""
        handler.streamText(providerSetting = provider, messages = messages, params = params).collect { chunk ->
            attempt = chunkHandler.handle(attempt, chunk)
            val text = attempt.last().toText()
            if (text != lastText) {
                lastText = text
                onPartial(text)
            }
        }
        return lastText.trim()
    }

    /**
     * 游戏室:用当前助手模型生成题目/点评/大富翁决策。
     * recentContext = 当前对话最近的消息/游戏记录(让 TA 结合上下文继续玩)。
     */
    suspend fun gameGenerate(
        assistantId: String,
        scene: String,
        context: String,
        recentContext: String? = null,
        onPartial: (suspend (String) -> Unit)? = null,
    ): String {
        val settings = settingsStore.settingsFlow.first()
        val resolved = resolveAssistantModel(settings, assistantId)
            ?: error("没有可用的助手模型(请先在模型设置里配置)")
        val assistant = resolved.assistant
        val alias = assistant.userNickname?.takeIf { it.isNotBlank() } ?: "TA"
        val system = buildString {
            append(assistant.systemPrompt.replace(USER_ALIAS_TOKEN, alias))
            if (assistant.enableMemory) {
                runCatching { memoryRepository.getFiles(assistant.memoryId) }.getOrNull()?.let { files ->
                    appendLine()
                    append(buildMemoryPrompt(files = files, userTexts = emptyList(), includeRecall = true))
                }
            }
            appendLine()
            appendLine()
            append("【当前状态：游戏室中】你正在和 ${alias} 一起玩游戏（游戏记录会写进当前对话，之后也记得）。")
            appendLine()
            append(gameSceneInstruction(scene))
            appendLine()
            append("用中文自然口语回复，保持你的人设但保持简短;不要提自己是 AI，不要输出多余解释。")
        }
        val prompt = buildString {
            if (!recentContext.isNullOrBlank()) {
                appendLine("【最近的对话 / 游戏记录】")
                appendLine(recentContext.take(3000))
                appendLine()
            }
            append(context)
        }
        return generate(
            model = resolved.model,
            provider = resolved.provider,
            messages = listOf(UIMessage.system(system), UIMessage.user(prompt.take(6000))),
            temperature = assistant.temperature,
            maxTokens = assistant.maxTokens,
            reasoningLevel = ReasoningLevel.OFF,
            onPartial = onPartial,
        )
    }

    private fun gameSceneInstruction(scene: String): String = when (scene) {
        "truth_question" ->
            "你们在玩「真心话大冒险」，这轮对方掷骰子点数比你小，选择了「真心话」。" +
                "请想一个有趣、温柔、适合两个人的真心话问题。只输出问题本身，不要引号、不要解释。"
        "truth_react" ->
            "对方刚刚回答了你的真心话问题。用一两句自然温柔的话回应/点评对方的回答，然后停下，不要再出下一题。"
        "truth_personal" ->
            "对方选择了「真心话」。请出一个关于对方自己的、简单真诚的真心话小问题。只输出问题本身。"
        "dare_card" ->
            "你们在玩「真心话大冒险」，这轮对方掷骰子点数比你小，选择了「大冒险」。" +
                "请给 TA 一个轻松、安全、在家就能完成的小挑战(比如说一句夸奖、做个表情、喝口水)。" +
                "只输出挑战内容，一句话。"
        "dare_react" ->
            "对方说完成了你的大冒险。用一两句自然的话回应，可以给点小夸奖。"
        "td_host_penalty" ->
            "你们在玩「真心话大冒险」，这轮你掷骰子的点数比对方小，所以你要在「真心话」和「大冒险」里选一个并完成它。" +
                "选真心话就说出一个关于你的真心话并认真回答；选大冒险就给自己一个轻松的小挑战并说说完成的样子。" +
                "严格输出 JSON: {\"pick\":\"truth\" 或 \"dare\", \"text\":\"你选择的话+回答/完成内容(1~3句,保持你的人设)\"}，不要输出其它文字。"
        "td_chat" ->
            "你们正在玩「真心话大冒险」，还没人掷骰子或正在选真心话/大冒险。对方随口说了句话，" +
                "用一两句自然简短的话回应(保持你的人设)，不要替对方做选择。"
        "monopoly_decide" ->
            "你们在玩「大富翁·小镇漫步」。输入里是当前棋盘局面(JSON)。请决定你要不要买下当前格子的店铺(买或路过)，" +
                "并用一句话表达你的想法。严格输出 JSON: {\"buy\":true 或 false, \"say\":\"一句话\"}，不要输出其它文字。"
        "monopoly_comment" ->
            "你们在玩大富翁。对当前发生的事情用一句话自然回应(保持你的人设)。"
        else -> "像平时聊天一样自然回应对方。"
    }
}
