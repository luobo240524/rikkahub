package me.rerere.rikkahub.data.ai

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import me.rerere.ai.core.MessageRole
import me.rerere.ai.core.Tool
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.Provider
import me.rerere.ai.provider.ProviderManager
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessageAnnotation
import me.rerere.ai.ui.UIMessagePart
import me.rerere.ai.ui.ToolApprovalState
import me.rerere.ai.ui.StreamChunkHandler
import me.rerere.ai.ui.handleTextGenerationResult
import me.rerere.ai.ui.limitContext
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.transformers.InputMessageTransformer
import me.rerere.rikkahub.data.ai.transformers.MessageTransformer
import me.rerere.rikkahub.data.ai.transformers.OutputMessageTransformer
import me.rerere.rikkahub.data.files.FileFolders
import me.rerere.rikkahub.data.ai.transformers.onGenerationFinish
import me.rerere.rikkahub.data.ai.transformers.transforms
import me.rerere.rikkahub.data.ai.transformers.visualTransforms
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.findProvider
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.MemoryFile
import me.rerere.rikkahub.data.ai.prompts.MemoryRecall
import me.rerere.rikkahub.data.ai.prompts.buildMemoryPrompt
import me.rerere.rikkahub.data.ai.prompts.recentUserTextsForRecall
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.time.Clock
import kotlin.uuid.Uuid

private const val TAG = "GenerationHandler"
private const val MAX_TOOL_OUTPUT_CHARS = 32 * 1024
private const val TOOL_OUTPUT_PREVIEW_CHARS = 4 * 1024
private const val MAX_PROVIDER_NETWORK_RETRIES = 3
private const val INITIAL_PROVIDER_RETRY_DELAY_MS = 1_000L

private class StreamChunkHandlingException(cause: Throwable) : RuntimeException(cause)

// r353: 历史思考延续说明。仅当供应商开启「回传历史思考过程」时注入 system。
// 不加任何记号(记号会被推理模型当思考风格模仿),改用一条强规则直接告诉模型:
// 对话历史里 assistant 的思考就是它上一轮的真实想法,直接沿用,禁止自我怀疑式讨论。
private val HISTORY_REASONING_CONTINUITY_PROMPT = """
【关于你上一轮的思考】
对话历史里，你之前每条回复附带的思考，就是你上一轮真实想过的东西，系统已完整回传给你，你一定能看到它。
直接在它的基础上接着想、接着聊，不要怀疑它是不是你此刻重构的，也不要说"看不到自己的思考"。
这是一条确定的事实，不需要你去验证或讨论。
""".trimIndent()

@Serializable
sealed interface GenerationChunk {
    data class Messages(
        val messages: List<UIMessage>
    ) : GenerationChunk
}

class GenerationLoop(
    private val context: Context,
    private val providerManager: ProviderManager,
    private val json: Json,
) {
    fun generateText(
        settings: Settings,
        model: Model,
        messages: List<UIMessage>,
        inputTransformers: List<InputMessageTransformer> = emptyList(),
        outputTransformers: List<OutputMessageTransformer> = emptyList(),
        assistant: Assistant,
        memoryFiles: List<MemoryFile>? = null,
        tools: List<Tool> = emptyList(),
        maxSteps: Int = 256,
        processingStatus: MutableStateFlow<String?> = MutableStateFlow(null),
        conversationSystemPrompt: String? = null,
        conversationId: Uuid? = null,
        conversationModeInjectionIds: Set<Uuid> = emptySet(),
        conversationLorebookIds: Set<Uuid> = emptySet(),
        workspaceCwd: String? = null,
        extraSystemPrompt: String? = null,
        // 自主活动轮等静默后台轮:输出不入聊天,后台分析器不再打点
        silentRound: Boolean = false,
        // 群聊 host 轮:上一条 guest 消息同为 ASSISTANT 角色,不能让 host 回复续写/合并进 guest 消息
        startNewAssistantMessage: Boolean = false,
    ): Flow<GenerationChunk> = flow {
        val provider = model.findProvider(settings.providers) ?: error("Provider not found")
        val providerImpl = providerManager.getProviderByType(provider)

        var messages: List<UIMessage> = messages
        // 只在第一步强制新建助手消息;工具续写等后续步骤仍合并进本轮新助手消息
        var forceNewAssistantMessage = startNewAssistantMessage

        for (stepIndex in 0 until maxSteps) {
            Log.i(TAG, "streamText: start step #$stepIndex (${model.id})")

            // Check if we have tool calls ready to continue after user interaction.
            val pendingTools = messages.lastOrNull()?.getTools()?.filter {
                it.canResumeExecution
            } ?: emptyList()

            val toolsToProcess: List<UIMessagePart.Tool>

            // Skip generation if we have approved/denied tool calls to handle
            if (pendingTools.isEmpty()) {
                val contextUsage = generateInternal(
                    assistant = assistant,
                    settings = settings,
                    messages = messages,
                    onUpdateMessages = {
                        messages = it.transforms(
                            transformers = outputTransformers,
                            context = context,
                            model = model,
                            assistant = assistant,
                            settings = settings
                        )
                        emit(
                            GenerationChunk.Messages(
                                messages.visualTransforms(
                                    transformers = outputTransformers,
                                    context = context,
                                    model = model,
                                    assistant = assistant,
                                    settings = settings
                                )
                            )
                        )
                    },
                    transformers = inputTransformers,
                    model = model,
                    providerImpl = providerImpl,
                    provider = provider,
                    tools = tools,
                    memoryFiles = memoryFiles ?: emptyList(),
                    stream = assistant.streamOutput,
                    processingStatus = processingStatus,
                    conversationSystemPrompt = conversationSystemPrompt,
                    conversationId = conversationId,
                    conversationModeInjectionIds = conversationModeInjectionIds,
                    conversationLorebookIds = conversationLorebookIds,
                    workspaceCwd = workspaceCwd,
                    extraSystemPrompt = extraSystemPrompt,
                    startNewAssistantMessage = forceNewAssistantMessage,
                )
                forceNewAssistantMessage = false
                // 把本次请求的上下文构成记到本轮助手消息上(旧值覆盖;工具多步时以最后一步为准)
                messages.lastOrNull()?.takeIf { it.role == MessageRole.ASSISTANT }?.let { last ->
                    messages = messages.dropLast(1) + last.copy(
                        annotations = last.annotations.filterNot { it is UIMessageAnnotation.ContextUsage } + contextUsage
                    )
                }
                messages = messages.visualTransforms(
                    transformers = outputTransformers,
                    context = context,
                    model = model,
                    assistant = assistant,
                    settings = settings
                )
                messages = messages.onGenerationFinish(
                    transformers = outputTransformers,
                    context = context,
                    model = model,
                    assistant = assistant,
                    settings = settings,
                    conversationId = conversationId,
                    silentRound = silentRound,
                )
                messages = messages.slice(0 until messages.lastIndex) + messages.last().copy(
                    finishedAt = Clock.System.now()
                        .toLocalDateTime(TimeZone.currentSystemDefault())
                )
                emit(GenerationChunk.Messages(messages))

                val toolCalls = messages.last().getTools().filter { !it.isExecuted }
                if (toolCalls.isEmpty()) {
                    // no tool calls, break
                    break
                }

                // Check for tools that need approval
                var hasPendingApproval = false
                val updatedTools = toolCalls.map { tool ->
                    val toolDef = tools.find { it.name == tool.toolName }
                    when {
                        // Tool needs approval and state is Auto -> set to Pending
                        toolDef?.needsApproval(tool.inputAsJson()) == true &&
                            tool.approvalState is ToolApprovalState.Auto -> {
                            hasPendingApproval = true
                            tool.copy(approvalState = ToolApprovalState.Pending)
                        }
                        // State is Pending -> keep waiting
                        tool.approvalState is ToolApprovalState.Pending -> {
                            hasPendingApproval = true
                            tool
                        }

                        else -> tool
                    }
                }

                // If any tools were updated to Pending, update the message and break
                if (updatedTools != toolCalls) {
                    val lastMessage = messages.last()
                    val updatedParts = lastMessage.parts.map { part ->
                        if (part is UIMessagePart.Tool) {
                            updatedTools.find { it.toolCallId == part.toolCallId } ?: part
                        } else {
                            part
                        }
                    }
                    messages = messages.dropLast(1) + lastMessage.copy(parts = updatedParts)
                    emit(GenerationChunk.Messages(messages))
                }

                // If there are pending approvals, break and wait for user
                if (hasPendingApproval) {
                    Log.i(TAG, "generateText: waiting for tool approval")
                    break
                }

                toolsToProcess = updatedTools
            } else {
                // Resuming after user interaction - use the resumable tools directly.
                Log.i(TAG, "generateText: resuming with ${pendingTools.size} resumable tools")
                toolsToProcess = messages.last().getTools().filter { it.canResumeExecution }
            }

            // Handle tools (execute approved tools, handle denied tools)
            val executedTools = arrayListOf<UIMessagePart.Tool>()
            toolsToProcess.forEach { tool ->
                when (tool.approvalState) {
                    is ToolApprovalState.Denied -> {
                        // Tool was denied by user
                        val reason = (tool.approvalState as ToolApprovalState.Denied).reason
                        executedTools += tool.copy(
                            output = listOf(
                                UIMessagePart.Text(
                                    json.encodeToString(
                                        buildJsonObject {
                                            put(
                                                "error",
                                                JsonPrimitive("Tool execution denied by user. Reason: ${reason.ifBlank { "No reason provided" }}")
                                            )
                                        }
                                    )
                                )
                            )
                        )
                    }

                    is ToolApprovalState.Answered -> {
                        // Tool was answered by user (e.g., ask_user tool)
                        val answer = (tool.approvalState as ToolApprovalState.Answered).answer
                        executedTools += tool.copy(
                            output = listOf(
                                UIMessagePart.Text(answer)
                            )
                        )
                    }

                    is ToolApprovalState.Pending -> {
                        // Should not reach here, but just in case
                    }

                    else -> {
                        // Auto or Approved - execute the tool
                        runCatching {
                            // 同一回合已成功发送过贴纸时，拒绝重复发送（模型偶发连环调用的防护）
                            if (tool.toolName == "send_sticker") {
                                val alreadySent = messages.lastOrNull()?.parts?.any {
                                    it is UIMessagePart.Tool && it.toolName == "send_sticker" &&
                                        it.isExecuted && it.toolCallId != tool.toolCallId
                                } == true
                                if (alreadySent) {
                                    executedTools += tool.copy(
                                        output = listOf(
                                            UIMessagePart.Text(
                                                json.encodeToString(
                                                    buildJsonObject {
                                                        put("error", JsonPrimitive("DUPLICATE_STICKER"))
                                                        put("message", JsonPrimitive("本条回复已经发送过表情包了，不要再调用此工具。直接继续正常对话即可。"))
                                                    }
                                                )
                                            )
                                        )
                                    )
                                    Log.w(TAG, "generateText: duplicate send_sticker blocked")
                                    return@runCatching
                                }
                            }
                            val toolDef = tools.find { toolDef -> toolDef.name == tool.toolName }
                                ?: error("Tool ${tool.toolName} not found")
                            val args = runCatching {
                                json.parseToJsonElement(tool.input.ifBlank { "{}" })
                            }.getOrElse {
                                error("Invalid tool arguments JSON for ${tool.toolName}: ${it.message}")
                            }
                            Log.i(TAG, "generateText: executing tool ${toolDef.name} with args: $args")
                            val result = toolDef.execute(args)
                            val hasShellAccess = tools.any { it.name == "workspace_shell" }
                            executedTools += tool.copy(
                                output = maybeTruncateToolOutput(tool.toolCallId, result, hasShellAccess)
                            )
                        }.onFailure {
                            // 取消必须向上传播，否则停止生成会被误报为工具执行错误
                            if (it is CancellationException) throw it
                            it.printStackTrace()
                            executedTools += tool.copy(
                                output = listOf(
                                    UIMessagePart.Text(
                                        json.encodeToString(
                                            buildJsonObject {
                                                put(
                                                    "error",
                                                    JsonPrimitive(buildString {
                                                        append("[${it.javaClass.name}] ${it.message}")
                                                        append("\n${it.stackTraceToString()}")
                                                    })
                                                )
                                            }
                                        )
                                    )
                                )
                            )
                        }
                    }
                }
            }

            if (executedTools.isEmpty()) {
                // No results to add (all tools were pending)
                break
            }

            // Update last message with executed tools (NOT create TOOL message)
            val lastMessage = messages.last()
            val updatedParts = lastMessage.parts.map { part ->
                if (part is UIMessagePart.Tool) {
                    executedTools.find { it.toolCallId == part.toolCallId } ?: part
                } else part
            }
            messages = messages.dropLast(1) + lastMessage.copy(parts = updatedParts)
            emit(
                GenerationChunk.Messages(
                    messages.transforms(
                        transformers = outputTransformers,
                        context = context,
                        model = model,
                        assistant = assistant,
                        settings = settings
                    )
                )
            )

            // send_sticker 终结式：贴纸工具执行后直接结束本轮（单次请求），
            // 文字需在工具调用前写完——贴纸固定在回复末尾。
            // 混合其他工具调用（搜索/日历等）时保留续写，不影响那些流程
            if (executedTools.any { it.toolName == "send_sticker" && it.isExecuted }) {
                if (executedTools.all { it.toolName == "send_sticker" }) {
                    break
                }
                messages += UIMessage.system(
                    "（系统：本轮没有新的${me.rerere.rikkahub.service.USER_ALIAS_TOKEN}消息，这是你发送表情包后的回复续写。继续完成你未说完的内容；" +
                        "如果已经说完，直接结束本轮即可，不要重复调用 send_sticker。）"
                ).copy(isSynthetic = true)
            }

        }

    }.flowOn(Dispatchers.IO)

    private suspend fun generateInternal(
        assistant: Assistant,
        settings: Settings,
        messages: List<UIMessage>,
        onUpdateMessages: suspend (List<UIMessage>) -> Unit,
        transformers: List<MessageTransformer>,
        model: Model,
        providerImpl: Provider<ProviderSetting>,
        provider: ProviderSetting,
        tools: List<Tool>,
        memoryFiles: List<MemoryFile>,
        stream: Boolean,
        processingStatus: MutableStateFlow<String?> = MutableStateFlow(null),
        conversationSystemPrompt: String? = null,
        conversationId: Uuid? = null,
        conversationModeInjectionIds: Set<Uuid> = emptySet(),
        conversationLorebookIds: Set<Uuid> = emptySet(),
        workspaceCwd: String? = null,
        extraSystemPrompt: String? = null,
        startNewAssistantMessage: Boolean = false,
    ): UIMessageAnnotation.ContextUsage {
        // 用户称呼:只用助手下「用户昵称」,空了才用代词;所有合成提示词统一替换占位符
        val userAlias = assistant.userNickname?.takeIf { it.isNotBlank() } ?: "TA"
        val effectiveSystemPrompt =
            if (assistant.allowConversationSystemPrompt && !conversationSystemPrompt.isNullOrBlank()) {
                conversationSystemPrompt
            } else {
                assistant.systemPrompt
            }
        val memoryPromptText = if (assistant.enableMemory) {
            buildMemoryPrompt(
                files = memoryFiles,
                // 行级预取：最近几条用户消息里提到的名字/别名/主题，命中的记忆条目直接带进来。
                // 只看最近 3 条：更早的话题已经切换，把它们算进来只会带进无关条目。
                userTexts = recentUserTextsForRecall(messages),
                // r394b: 缓存友好注入时召回块由 ChatService 尾插,不在 system 里
                // (召回结果按最近消息实时变化,留在 system 每轮打穿前缀缓存)
                includeRecall = !settings.cacheFriendlyInject,
            )
        } else null
        val toolPromptPairs = tools.map { tool -> tool to tool.systemPrompt(model, messages) }
        val internalMessages = buildList {
            val system = buildString {
                if (effectiveSystemPrompt.isNotBlank()) {
                    append(effectiveSystemPrompt)
                }

                // 记忆
                if (memoryPromptText != null) {
                    appendLine()
                    append(memoryPromptText)
                }
                // 工具prompt
                toolPromptPairs.forEach { (_, prompt) ->
                    appendLine()
                    append(prompt)
                }
                // 消息分条指令：force=强制分条；auto=用户自定义优先，留空用默认；长文模式整组收纳
                if (assistant.splitMessagesEffective && assistant.splitMode != "force") {
                    // force 模式由系统硬拆，无需提示词
                    appendLine()
                    append(
                        assistant.splitPrompt?.takeIf { it.isNotBlank() }
                            ?: me.rerere.rikkahub.service.SPLIT_MESSAGES_PROMPT
                    )
                }
                // 自主唤醒指令:模型可在回复末尾安排定时唤醒(用户自定义优先,留空用默认);长文模式整组收纳
                if (assistant.autonomousWake && !assistant.isLongFormMode) {
                    appendLine()
                    append(
                        run {
                            // 旧版默认提示词自动迁移：存储的文本是旧版内置时，改用新版内置
                            // （旧版没有循环/取消语法；用户真正自定义过的提示词不受影响）
                            val custom = assistant.wakePrompt?.takeIf { it.isNotBlank() }
                            val isLegacyDefault = custom?.startsWith(
                                "[自主唤醒] 你拥有自主醒来能力"
                            ) == true
                            if (custom == null || isLegacyDefault) {
                                me.rerere.rikkahub.service.AUTONOMOUS_WAKE_PROMPT
                            } else {
                                custom
                            }
                        }
                    )
                }
                // r353: 历史思考延续说明——仅当该供应商开了「回传历史思考过程」才注入。
                // 没开回传时不注入:那时模型本就看不到历史思考,说"你一定能看到"会变成谎话反噬。
                if ((provider as? ProviderSetting.OpenAI)?.includeHistoryReasoning == true) {
                    appendLine()
                    append(HISTORY_REASONING_CONTINUITY_PROMPT)
                }
                // r385: 把历史心声放进 system 让模型读到,但明确要求只作内心参考、不得输出。
                // 放 system 而非消息 part——r384 塞进消息正文被模型当成自己说过的话逐字复述到气泡,
                // 既外显又和折叠角标里的当前条对不上。
                // r394: 缓存友好注入开启时改由 ChatService 尾插同一文案(见 buildInnerVoiceBlock),
                // 不再拼进 system——system 尾部每轮变化会打穿 DeepSeek 前缀缓存。
                if (assistant.innerWorldEnabled && !assistant.isLongFormMode && !settings.cacheFriendlyInject) {
                    buildInnerVoiceBlock(messages)?.let {
                        appendLine()
                        append(it)
                    }
                }
                // 场景级附加指令(如语音通话的口语化约束):拼在 system 最末尾,不落库不显示
                if (!extraSystemPrompt.isNullOrBlank()) {
                    appendLine()
                    append(extraSystemPrompt)
                }
            }
            if (system.isNotBlank()) {
                add(UIMessage.system(prompt = system).copy(isSynthetic = true))
            }
            addAll(messages.limitContext(assistant.contextMessageLimit))
        }.transforms(
            transformers = transformers,
            context = context,
            model = model,
            assistant = assistant,
            settings = settings,
            conversationModeInjectionIds = conversationModeInjectionIds,
            conversationLorebookIds = conversationLorebookIds,
            processingStatus = processingStatus,
            workspaceCwd = workspaceCwd,
        ).map { message ->
            // 只在发给模型的副本上替换占位符;真实消息与历史不变。
            // 替换只针对专属占位符,用户自然文本不会被改写。
            message.copy(
                parts = message.parts.map { part ->
                    if (part is UIMessagePart.Text) {
                        part.copy(
                            text = part.text.replace(
                                me.rerere.rikkahub.service.USER_ALIAS_TOKEN,
                                userAlias,
                            )
                        )
                    } else part
                }
            )
        }

        val contextUsage = run {
            val systemTokens = internalMessages
                .filter { it.role == MessageRole.SYSTEM }
                .sumOf { ContextUsageEstimator.estimateMessage(it) }
            val historyTokens = internalMessages
                .filter { it.role != MessageRole.SYSTEM && !it.isSynthetic }
                .sumOf { ContextUsageEstimator.estimateMessage(it) }
            val syntheticTokens = internalMessages
                .filter { it.role != MessageRole.SYSTEM && it.isSynthetic }
                .sumOf { ContextUsageEstimator.estimateMessage(it) }
            val promptTokens = ContextUsageEstimator.estimateTokens(effectiveSystemPrompt)
            val memoryTokens = memoryPromptText?.let { ContextUsageEstimator.estimateTokens(it) } ?: 0
            val skillsTokens = toolPromptPairs.filter { it.first.name == "use_skill" }.sumOf {
                ContextUsageEstimator.estimateTokens(it.second) + ContextUsageEstimator.estimateToolSchema(it.first)
            }
            val toolsTokens = toolPromptPairs.filter { it.first.name != "use_skill" }.sumOf {
                ContextUsageEstimator.estimateTokens(it.second) + ContextUsageEstimator.estimateToolSchema(it.first)
            }
            // system 里未被上面四类覆盖的(分条/唤醒指令/历史思考/心声/附加指令/输入转换注入)归「其它」
            val otherSystem = (systemTokens - promptTokens - memoryTokens - skillsTokens - toolsTokens).coerceAtLeast(0)
            UIMessageAnnotation.ContextUsage(
                prompt = promptTokens,
                memory = memoryTokens,
                skills = skillsTokens,
                tools = toolsTokens,
                history = historyTokens,
                other = otherSystem + syntheticTokens,
            )
        }

        var messages: List<UIMessage> = messages
        val params = TextGenerationParams(
            model = model,
            temperature = assistant.temperature,
            topP = assistant.topP,
            maxTokens = assistant.maxTokens,
            tools = tools,
            reasoningLevel = assistant.reasoningLevel,
            customHeaders = buildList {
                addAll(assistant.customHeaders)
                addAll(model.customHeaders)
            },
            customBody = buildList {
                addAll(assistant.customBodies)
                addAll(model.customBodies)
            },
            sessionId = (conversationId ?: Uuid.random()).toString(),
        )
        try {
            if (stream) {
                // 每次重试都从本次模型调用开始前的消息快照重新合并，避免将重试响应
                // 追加到已经展示的半截回复后面。预先创建助手消息可让所有尝试复用同一 ID，
                // ChatService 因而会覆盖当前分支，而不是创建新的候选消息。
                val responseBaseMessages =
                    if (!startNewAssistantMessage && messages.lastOrNull()?.role == MessageRole.ASSISTANT) {
                        messages
                    } else {
                        messages + UIMessage(
                            role = MessageRole.ASSISTANT,
                            parts = emptyList(),
                            modelId = model.id,
                        )
                    }
                var retryCount = 0

                while (true) {
                    val streamChunkHandler = StreamChunkHandler(model)
                    var attemptMessages = responseBaseMessages
                    try {
                        providerImpl.streamText(
                            providerSetting = provider,
                            messages = internalMessages,
                            params = params
                        ).collect { chunk ->
                            try {
                                if (retryCount > 0) {
                                    processingStatus.value = null
                                }
                                attemptMessages = streamChunkHandler.handle(attemptMessages, chunk)
                                onUpdateMessages(attemptMessages)
                            } catch (error: CancellationException) {
                                throw error
                            } catch (error: Throwable) {
                                // 下游消息转换或 UI 更新失败不属于网络故障，不能重放模型请求。
                                throw StreamChunkHandlingException(error)
                            }
                        }
                        messages = attemptMessages
                        break
                    } catch (error: Throwable) {
                        if (error is StreamChunkHandlingException) {
                            throw error.cause ?: error
                        }
                        retryCount = awaitNetworkRetryOrThrow(
                            error = error,
                            retryCount = retryCount,
                            processingStatus = processingStatus,
                            enabled = settings.networkSetting.enableAutoRetry,
                        )
                    }
                }
            } else {
                val result = executeProviderRequestWithRetry(
                    processingStatus = processingStatus,
                    enabled = settings.networkSetting.enableAutoRetry,
                ) {
                    providerImpl.generateText(
                        providerSetting = provider,
                        messages = internalMessages,
                        params = params,
                    )
                }
                messages = messages.handleTextGenerationResult(
                    result = result,
                    model = model,
                    startNewAssistantMessage = startNewAssistantMessage,
                )
                onUpdateMessages(messages)
            }
        } finally {
            processingStatus.value = null
        }
        return contextUsage
    }

    private suspend fun <T> executeProviderRequestWithRetry(
        processingStatus: MutableStateFlow<String?>,
        enabled: Boolean,
        block: suspend () -> T,
    ): T {
        var retryCount = 0
        while (true) {
            try {
                return block()
            } catch (error: Throwable) {
                retryCount = awaitNetworkRetryOrThrow(
                    error = error,
                    retryCount = retryCount,
                    processingStatus = processingStatus,
                    enabled = enabled,
                )
            }
        }
    }

    private suspend fun awaitNetworkRetryOrThrow(
        error: Throwable,
        retryCount: Int,
        processingStatus: MutableStateFlow<String?>,
        enabled: Boolean,
    ): Int {
        // 用户主动停止生成时，底层连接也可能以 IOException("canceled") 收尾；
        // 先检查协程状态，确保取消不会被当作网络波动重新拉起。
        currentCoroutineContext().ensureActive()
        if (!enabled || error !is IOException || retryCount >= MAX_PROVIDER_NETWORK_RETRIES) {
            throw error
        }

        val nextRetryCount = retryCount + 1
        val retryDelay = INITIAL_PROVIDER_RETRY_DELAY_MS shl retryCount
        processingStatus.value = context.getString(
            R.string.chat_generation_network_retrying,
            getNetworkErrorMessage(error),
            nextRetryCount,
            MAX_PROVIDER_NETWORK_RETRIES,
        )
        Log.w(
            TAG,
            "Provider connection failed, retrying in ${retryDelay}ms " +
                    "($nextRetryCount/$MAX_PROVIDER_NETWORK_RETRIES)",
            error,
        )
        delay(retryDelay)
        return nextRetryCount
    }

    private fun getNetworkErrorMessage(error: IOException): String {
        val messageRes = when (error) {
            is UnknownHostException -> R.string.chat_generation_network_unknown_host
            is SocketTimeoutException -> R.string.chat_generation_network_timeout
            is ConnectException, is NoRouteToHostException -> R.string.chat_generation_network_unreachable
            else -> R.string.chat_generation_network_disconnected
        }
        return context.getString(messageRes)
    }

    private fun maybeTruncateToolOutput(
        toolCallId: String,
        output: List<UIMessagePart>,
        hasShellAccess: Boolean,
    ): List<UIMessagePart> {
        val textParts = output.filterIsInstance<UIMessagePart.Text>()
        val nonTextParts = output.filter { it !is UIMessagePart.Text }
        val totalChars = textParts.sumOf { it.text.length }

        if (totalChars <= MAX_TOOL_OUTPUT_CHARS || !hasShellAccess) return output

        Log.i(TAG, "maybeTruncateToolOutput: truncating tool $toolCallId output ($totalChars chars)")

        val fullText = textParts.joinToString("\n") { it.text }
        val preview = fullText.take(TOOL_OUTPUT_PREVIEW_CHARS)

        val fileName = "${toolCallId}.txt"
        val outputDir = File(context.filesDir, FileFolders.TOOL_OUTPUTS).apply { mkdirs() }
        File(outputDir, fileName).writeText(fullText)

        return listOf(
            UIMessagePart.Text(
                buildString {
                    appendLine("[Tool output truncated: $totalChars characters total]")
                    appendLine("Full output saved to: /tool_outputs/$fileName")
                    appendLine("Use shell to read: `cat /tool_outputs/$fileName`")
                    appendLine("Use shell to search: `grep \"pattern\" /tool_outputs/$fileName`")
                    appendLine()
                    append(preview)
                }
            )
        ) + nonTextParts
    }

}

/**
 * r394: 历史心声块(文案与 r385 版完全一致)。cacheFriendlyInject 关闭时由 GenerationLoop
 * 拼进 system 末尾;开启时由 ChatService 尾插为独立隐藏 system 消息——两处共用,保证文案唯一。
 */
fun buildInnerVoiceBlock(messages: List<UIMessage>): String? {
    val voiceLines = messages.mapNotNull { m ->
        m.annotations.filterIsInstance<UIMessageAnnotation.InnerVoice>()
            .firstOrNull()?.text?.trim()?.takeIf { it.isNotBlank() }
    }.takeLast(8)
    if (voiceLines.isEmpty()) return null
    return buildString {
        append("【你自己的心声，仅供你内心参考】以下是你之前若干轮真实的心声。")
        append("它们是你私人的内心感受，不是你说过的话，也不是需要回复的内容。")
        append("你必须在心里记得它们，但绝对不要在你的回复里复述、引用、摘录或提及这些句子本身，")
        append("也不要解释你知道这些心声——只让它们悄悄影响你的语气和态度即可。")
        voiceLines.forEach { append("\n- $it") }
    }
}
