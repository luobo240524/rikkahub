package me.rerere.rikkahub.ui.pages.chat

import android.app.Application
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.rerere.ai.core.MessageRole
import me.rerere.ai.provider.Model
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.ai.ui.isEmptyInputMessage
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.findModelById
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.data.datastore.getCurrentChatModel
import me.rerere.rikkahub.data.files.FilesManager
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.MessageNode
import me.rerere.rikkahub.data.model.NodeFavoriteTarget
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.data.repository.FavoriteRepository
import me.rerere.rikkahub.service.ChatError
import me.rerere.rikkahub.service.ChatService
import me.rerere.rikkahub.ui.hooks.writeStringPreference
import me.rerere.rikkahub.ui.hooks.ChatInputState
import me.rerere.rikkahub.utils.UiState
import me.rerere.rikkahub.utils.UpdateChecker
import java.util.Locale
import kotlin.uuid.Uuid

private const val TAG = "ChatVM"

// 与渲染端 THINKING_REGEX(Markdown.kt)同语义:<think> 到闭合标签或文本结尾,非贪婪;
// 老消息/导入对话的思考可能以 <think> 形式存在 Text part 里(UI 画成思考卡片,但会作为
// 正文原样回传给模型),「清空思考」时与 Reasoning part 一并移除,避免看得见的思考清不掉
private val THINK_IN_TEXT_REGEX = Regex("<think>([\\s\\S]*?)(?:</think>|$)", RegexOption.DOT_MATCHES_ALL)

class ChatVM(
    id: String,
    private val context: Application,
    private val settingsStore: SettingsStore,
    private val conversationRepo: ConversationRepository,
    private val chatService: ChatService,
    val updateChecker: UpdateChecker,
    private val filesManager: FilesManager,
    private val favoriteRepository: FavoriteRepository,
) : ViewModel() {
    private val _conversationId: Uuid = Uuid.parse(id)
    val conversation: StateFlow<Conversation> = chatService.getConversationFlow(_conversationId)
    var chatListInitialized by mutableStateOf(false) // 聊天列表是否已经滚动到底部

    // 聊天输入状态 - 保存在 ViewModel 中避免 TransactionTooLargeException
    val inputState = ChatInputState()

    val voiceSession = VoiceSessionController(viewModelScope, context::getString) {
        chatService.enqueueVoiceMessage(_conversationId, it)
    }

    // 异步任务 (从ChatService获取，响应式)
    val conversationJob: StateFlow<Job?> =
        chatService
            .getGenerationJobStateFlow(_conversationId)
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val processingStatus: StateFlow<String?> =
        chatService
            .getProcessingStatusFlow(_conversationId)

    val conversationJobs = chatService
        .getConversationJobs()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    init {
        // 添加对话引用
        chatService.addConversationReference(_conversationId)

        // 初始化对话
        viewModelScope.launch {
            chatService.initializeConversation(_conversationId)
        }

        // 记住对话ID, 方便下次启动恢复
        context.writeStringPreference("lastConversationId", _conversationId.toString())
    }

    override fun onCleared() {
        voiceSession.stop()
        super.onCleared()
        // 移除对话引用
        chatService.removeConversationReference(_conversationId)
    }

    // 用户设置
    val settings: StateFlow<Settings> =
        settingsStore.settingsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, Settings.dummy())

    // 网络搜索(对话级覆盖优先, 否则跟随助手)
    val enableWebSearch = combine(
        chatService.getConversationFlow(_conversationId),
        settings,
    ) { conv, settings ->
        conv.webSearchOverride ?: settings.getCurrentAssistant().enableWebSearch
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // 当前模型(对话级覆盖优先, 否则跟随助手)
    val currentChatModel = combine(
        chatService.getConversationFlow(_conversationId),
        settings,
    ) { conv, settings ->
        val resolved = conv.chatModelIdOverride?.let { settings.findModelById(it) }
            ?: settings.getCurrentChatModel()
        android.util.Log.i("ModelBind", "currentChatModel recompute: override=${conv.chatModelIdOverride} resolved=${resolved?.id}")
        resolved
    }.stateIn(viewModelScope, SharingStarted.Lazily, null)


    // 错误状态
    val errors: StateFlow<List<ChatError>> = chatService.errors

    fun dismissError(id: Uuid) = chatService.dismissError(id)

    fun clearAllErrors() = chatService.clearAllErrors()

    val messageQueue = chatService.getMessageQueueFlow(_conversationId)

    fun removeQueuedMessage(id: Uuid) = chatService.removeQueuedMessage(_conversationId, id)

    fun beginEditQueuedMessage(id: Uuid) = chatService.beginEditQueuedMessage(_conversationId, id)

    fun finishEditQueuedMessage(id: Uuid, parts: List<UIMessagePart>?) =
        chatService.finishEditQueuedMessage(_conversationId, id, parts)

    fun resumeMessageQueue() = chatService.resumeMessageQueue(_conversationId)

    // 生成完成
    val generationDoneFlow: SharedFlow<Uuid> = chatService.generationDoneFlow

    // MCP管理器
    val mcpManager = chatService.mcpManager

    // 更新设置
    fun updateSettings(newSettings: Settings): Job {
        return viewModelScope.launch {
            val oldSettings = settings.value
            // 检查用户头像是否有变化，如果有则删除旧头像
            checkUserAvatarDelete(oldSettings, newSettings)
            settingsStore.update(newSettings)
        }
    }

    // 检查用户头像删除
    private fun checkUserAvatarDelete(oldSettings: Settings, newSettings: Settings) {
        val oldAvatar = oldSettings.displaySetting.userAvatar
        val newAvatar = newSettings.displaySetting.userAvatar

        if (oldAvatar is Avatar.Image && oldAvatar != newAvatar) {
            filesManager.deleteChatFiles(listOf(oldAvatar.url.toUri()))
        }
    }

    // 设置聊天模型
    fun setChatModel(assistant: Assistant, model: Model) {
        // 模型绑定对话：只改当前对话的覆盖，不再影响助手的全部对话（持久化）
        android.util.Log.i("ModelBind", "setChatModel: conv=$_conversationId model=${model.id} oldAssistantModel=${assistant.chatModelId}")
        viewModelScope.launch {
            chatService.updateConversationOverride(_conversationId) { it.copy(chatModelIdOverride = model.id) }
        }
    }

    // 手动结束当前对话的一局游戏（游戏记录卡「结束游戏」按钮）
    fun endGameRoom(gameId: String) {
        viewModelScope.launch {
            chatService.endGameRoom(_conversationId, gameId)
        }
    }

    fun setWebSearchOverride(enabled: Boolean) {
        viewModelScope.launch {
            chatService.updateConversationOverride(_conversationId) { it.copy(webSearchOverride = enabled) }
        }
    }

    // Update checker
    val updateState = settingsStore.settingsFlow
        .map { settings ->
            !settings.init &&
                settings.displaySetting.updateCheckDisabledUntilEpochMillis <= System.currentTimeMillis()
        }
        .distinctUntilChanged()
        .flatMapLatest { enabled ->
            if (enabled) updateChecker.updateState else flowOf(UiState.Loading)
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
            UiState.Loading,
        )

    /**
     * 处理消息发送
     *
     * @param content 消息内容
     * @param answer 是否触发消息生成，如果为false，则仅添加消息到消息列表中
     */
    fun handleMessageSend(content: List<UIMessagePart>,answer: Boolean = true) {
        if (content.isEmptyInputMessage()) return

        chatService.sendMessage(_conversationId, content, answer)
    }

    fun handleMessageEdit(parts: List<UIMessagePart>, messageId: Uuid) {
        if (parts.isEmptyInputMessage()) return
        viewModelScope.launch {
            chatService.editMessage(_conversationId, messageId, parts)
        }
    }

    fun handleCompressContext(additionalPrompt: String, targetTokens: Int, keepRecentMessages: Int): Job {
        return viewModelScope.launch {
            chatService.compressConversation(
                _conversationId,
                conversation.value,
                additionalPrompt,
                targetTokens,
                keepRecentMessages
            ).onFailure {
                chatService.addError(it, title = context.getString(R.string.error_title_compress_conversation))
            }
        }
    }

    suspend fun forkMessage(message: UIMessage): Conversation {
        return chatService.forkConversationAtMessage(_conversationId, message.id)
    }

    fun deleteMessage(message: UIMessage) {
        viewModelScope.launch {
            chatService.deleteMessage(_conversationId, message)
        }
    }

    fun showDeleteBlockedWhileGeneratingError() {
        chatService.addError(
            error = IllegalStateException("请先停止生成再删除消息"),
            conversationId = _conversationId,
            title = context.getString(R.string.error_title_operation)
        )
    }

    fun regenerateAtMessage(
        message: UIMessage,
        regenerateAssistantMsg: Boolean = true
    ) {
        chatService.regenerateAtMessage(_conversationId, message, regenerateAssistantMsg)
    }

    fun handleToolApproval(
        toolCallId: String,
        approved: Boolean,
        reason: String = ""
    ) {
        chatService.handleToolApproval(_conversationId, toolCallId, approved, reason)
    }

    fun handleToolAnswer(
        toolCallId: String,
        answer: String,
    ) {
        chatService.handleToolApproval(_conversationId, toolCallId, approved = true, answer = answer)
    }

    fun stopGeneration() {
        viewModelScope.launch {
            // 兜底：中断流程任何异常不得炸到未捕获层（曾导致闪退）
            runCatching { chatService.stopGeneration(_conversationId) }
        }
    }

    /** TA 在聊天里发起游戏邀请卡(之后助手用 game_room_accept/decline 回应) */
    fun sendGameInvite(kind: String) {
        chatService.sendGameInvite(_conversationId, kind)
    }

    fun saveConversationAsync() {
        viewModelScope.launch {
            chatService.saveConversation(_conversationId, conversation.value)
        }
    }

    fun updateTitle(title: String) {
        viewModelScope.launch {
            val updatedConversation = conversation.value.copy(title = title)
            chatService.saveConversation(_conversationId, updatedConversation)
        }
    }

    fun deleteConversation(conversation: Conversation): Job =
        viewModelScope.launch {
            conversationRepo.deleteConversation(conversation)
        }

    fun updatePinnedStatus(conversation: Conversation) {
        viewModelScope.launch {
            chatService.toggleConversationPinned(conversation.id)
        }
    }

/**
 * r329/r331/r333:一次性清理【本会话】助手消息的思考内容(手动触发,清完即止,无常驻逻辑)。
 * 背景:r315~326 思考链静默化把含机制关键词的思考句子整句删除并落库,而工具调用消息的
 * reasoning_content 是无条件回传的(不受「历史思考回传」开关门控,智谱 thinking 校验),
 * 碎片思考每轮回灌模型,模型强上下文模仿到不写思考。
 *
 * 思考在本 App 有两种存储形态,清理两种都覆盖:
 * 1. Reasoning part(标准形态,流式转换落库)
 * 2. 正文 Text 里的 <think>...</think>(老消息/导入对话/部分模型:渲染层 Markdown.kt
 *    用 THINKING_REGEX 把它画成思考卡片,但会作为正文原样回传给模型——同样污染上下文)
 *
 * 只清当前会话、只改消息数据;「历史思考回传」等设置与回传链路不动——
 * 清理后新产生的思考照常落库,之后开回传即可正常复用。
 *
 * @param toolCallsOnly true=只清带已执行工具调用的助手消息(与无条件回传通道精确对齐);
 *                      false=清所有助手消息的思考(含纯文本消息)
 * @return 清理的助手消息条数(0 = 没有需要清理的)
 */
suspend fun cleanConversationReasoning(toolCallsOnly: Boolean): Int {
    val conversation = conversation.value
    var cleaned = 0
    val cleanedNodes = conversation.messageNodes.map { node ->
        node.copy(messages = node.messages.map { msg ->
            if (msg.role != MessageRole.ASSISTANT) return@map msg
            // 与回传行为精确对齐:只有 isExecuted 的 Tool 才构成工具组、才触发无条件回传
            if (toolCallsOnly && msg.parts.none { it is UIMessagePart.Tool && it.isExecuted }) {
                return@map msg
            }
            val hasReasoning = msg.parts.any { it is UIMessagePart.Reasoning && it.reasoning.isNotBlank() }
            val hasThinkInText = msg.parts.any {
                it is UIMessagePart.Text && THINK_IN_TEXT_REGEX.containsMatchIn(it.text)
            }
            if (!hasReasoning && !hasThinkInText) return@map msg
            cleaned++
            msg.copy(parts = msg.parts.mapNotNull { part ->
                when {
                    part is UIMessagePart.Reasoning -> null
                    part is UIMessagePart.Text && THINK_IN_TEXT_REGEX.containsMatchIn(part.text) -> {
                        part.copy(text = THINK_IN_TEXT_REGEX.replace(part.text, "").trim())
                    }
                    else -> part
                }
            })
        })
    }
    if (cleaned > 0) {
        chatService.saveConversation(conversation.id, conversation.copy(messageNodes = cleanedNodes))
    }
    return cleaned
}

    fun moveConversationToAssistant(conversation: Conversation, targetAssistantId: Uuid) {
        viewModelScope.launch {
            chatService.moveConversationToAssistant(conversation.id, targetAssistantId)
            if (conversation.id == _conversationId) {
                settingsStore.updateAssistant(targetAssistantId)
            }
        }
    }

    fun translateMessage(message: UIMessage, targetLanguage: Locale) {
        chatService.translateMessage(_conversationId, message, targetLanguage)
    }

    fun generateTitle(conversation: Conversation, force: Boolean = false) {
        viewModelScope.launch {
            val conversationFull = conversationRepo.getConversationById(conversation.id) ?: return@launch
            chatService.generateTitle(_conversationId, conversationFull, force)
        }
    }

    fun generateSuggestion(conversation: Conversation) {
        viewModelScope.launch {
            chatService.generateSuggestion(_conversationId, conversation)
        }
    }

    fun clearTranslationField(messageId: Uuid) {
        chatService.clearTranslationField(_conversationId, messageId)
    }

    /** r496:用户确认/忽略待确认唤醒（结果由 ChatService 落盘并写隐藏备注告知助手） */
    fun confirmWakeProposal(proposalId: String) {
        viewModelScope.launch { chatService.confirmWakeProposal(proposalId) }
    }

    fun ignoreWakeProposal(proposalId: String) {
        viewModelScope.launch { chatService.ignoreWakeProposal(proposalId) }
    }

    fun confirmWakeProposals(proposalIds: List<String>) {
        viewModelScope.launch {
            proposalIds.forEach { chatService.confirmWakeProposal(it) }
        }
    }

    fun ignoreWakeProposals(proposalIds: List<String>) {
        viewModelScope.launch {
            proposalIds.forEach { chatService.ignoreWakeProposal(it) }
        }
    }

    fun updateConversation(newConversation: Conversation) {
        chatService.updateConversationState(_conversationId) {
            newConversation
        }
    }

    fun toggleMessageFavorite(node: MessageNode) {
        viewModelScope.launch {
            val currentlyFavorited = favoriteRepository.isNodeFavorited(_conversationId, node.id)
            if (currentlyFavorited) {
                favoriteRepository.removeNodeFavorite(_conversationId, node.id)
            } else {
                favoriteRepository.addNodeFavorite(
                    NodeFavoriteTarget(
                        conversationId = _conversationId,
                        conversationTitle = conversation.value.title,
                        nodeId = node.id,
                        node = node
                    )
                )
            }

            chatService.updateConversationState(_conversationId) { currentConversation ->
                currentConversation.copy(
                    messageNodes = currentConversation.messageNodes.map { existingNode ->
                        if (existingNode.id == node.id) {
                            existingNode.copy(isFavorite = !currentlyFavorited)
                        } else {
                            existingNode
                        }
                    }
                )
            }
        }
    }

}
