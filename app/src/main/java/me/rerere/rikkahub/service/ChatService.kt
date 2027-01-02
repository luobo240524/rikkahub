package me.rerere.rikkahub.service

import android.app.Application
import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.core.net.toUri
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.datetime.toJavaLocalDateTime
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.completeWith
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import me.rerere.ai.core.MessageRole
import me.rerere.ai.core.ReasoningLevel
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelAbility
import me.rerere.ai.provider.ProviderManager
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.ui.ToolApprovalState
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessageAnnotation
import me.rerere.ai.ui.UIMessagePart
import me.rerere.ai.ui.canResumeToolExecution
import me.rerere.ai.ui.finishPendingTools
import me.rerere.ai.ui.isEmptyInputMessage
import me.rerere.common.android.Logging
import me.rerere.rikkahub.AppScope
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.GenerationChunk
import me.rerere.rikkahub.data.ai.GenerationLoop
import me.rerere.rikkahub.data.ai.TranslationHandler
import me.rerere.rikkahub.data.ai.mcp.McpManager
import me.rerere.rikkahub.data.ai.tools.ChatToolFactory
import me.rerere.rikkahub.data.ai.tools.local.LocalToolOption
import me.rerere.rikkahub.data.ai.tools.local.PHONE_USE_TOOL_NAME
import me.rerere.rikkahub.phoneuse.PHONE_USE_ALLOWED_PACKAGES
import me.rerere.rikkahub.phoneuse.PhoneUseManager
import me.rerere.rikkahub.data.ai.tools.InvalidMcpServerNamesException
import me.rerere.rikkahub.data.ai.tools.shouldUseExternalWebSearch
import me.rerere.rikkahub.data.ai.transformers.VitalsReportTransformer
import me.rerere.rikkahub.data.ai.transformers.Base64ImageToLocalFileTransformer
import me.rerere.rikkahub.data.ai.transformers.DocumentAsPromptTransformer
import me.rerere.rikkahub.data.ai.transformers.GroupChatSpeakerTransformer
import me.rerere.rikkahub.data.ai.transformers.OcrTransformer
import me.rerere.rikkahub.data.ai.transformers.StickerToolFoldTransformer
import me.rerere.rikkahub.data.ai.transformers.PlaceholderTransformer
import me.rerere.rikkahub.data.ai.transformers.PromptInjectionTransformer
import me.rerere.rikkahub.data.ai.transformers.RegexOutputTransformer
import me.rerere.rikkahub.data.ai.transformers.TemplateTransformer
import me.rerere.rikkahub.data.ai.transformers.ThinkTagTransformer
import me.rerere.rikkahub.data.ai.transformers.TimeReminderTransformer
import me.rerere.rikkahub.data.ai.transformers.WorkspaceReminderTransformer
import me.rerere.rikkahub.data.event.AppEvent
import me.rerere.rikkahub.data.event.AppEventBus
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.findModelById
import me.rerere.rikkahub.data.datastore.findProvider
import me.rerere.rikkahub.data.datastore.getAssistantById
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.data.datastore.getCurrentChatModel
import me.rerere.rikkahub.data.affect.AffectTiming
import me.rerere.rikkahub.data.affect.Appraisal
import me.rerere.rikkahub.data.affect.BehaviorGate
import me.rerere.rikkahub.data.db.dao.AnniversaryDAO
import me.rerere.rikkahub.data.db.dao.TimelineEventDAO
import me.rerere.rikkahub.data.db.entity.TimelineEventEntity
import me.rerere.rikkahub.data.files.FilesManager
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.AssistantAffectScope
import me.rerere.rikkahub.data.model.META_GAME_AUTHOR
import me.rerere.rikkahub.data.model.META_GAME_AUTHOR_NAME
import me.rerere.rikkahub.data.model.META_GAME_END
import me.rerere.rikkahub.data.model.META_GAME_EVENT
import me.rerere.rikkahub.data.model.META_GAME_ID
import me.rerere.rikkahub.data.model.META_GAME_KIND
import me.rerere.rikkahub.data.model.META_GAME_ROOM
import me.rerere.rikkahub.data.model.META_GAME_ROUND
import me.rerere.rikkahub.data.model.META_GROUP_AUTHOR
import me.rerere.rikkahub.data.model.META_GROUP_AUTHOR_NAME
import me.rerere.rikkahub.data.model.META_GROUP_CHAT
import me.rerere.rikkahub.data.model.META_GROUP_END
import me.rerere.rikkahub.data.model.META_GROUP_ID
import me.rerere.rikkahub.data.model.META_GROUP_MODEL_ID
import me.rerere.rikkahub.data.model.META_QUOTE_AUTHOR
import me.rerere.rikkahub.data.model.META_QUOTE_ID
import me.rerere.rikkahub.data.model.META_QUOTE_TEXT
import me.rerere.rikkahub.data.model.MessageNode
import me.rerere.rikkahub.data.model.gameId
import me.rerere.rikkahub.data.model.groupId
import me.rerere.rikkahub.data.model.groupMetaText
import me.rerere.rikkahub.data.model.isGameEnded
import me.rerere.rikkahub.data.model.isGameRoomMeta
import me.rerere.rikkahub.data.model.isGroupChatMeta
import me.rerere.rikkahub.data.model.isGroupEnded
import me.rerere.rikkahub.data.model.localFileUrls
import me.rerere.rikkahub.data.model.metaString
import me.rerere.rikkahub.data.model.quoteAuthor
import me.rerere.rikkahub.data.model.quoteText
import me.rerere.rikkahub.data.model.replaceRegexes
import me.rerere.rikkahub.data.model.toMessageNode
import me.rerere.rikkahub.data.groupchat.GroupQuote
import me.rerere.rikkahub.data.groupchat.ModelGroupMember
import me.rerere.rikkahub.data.groupchat.ModelGroupRepository
import me.rerere.rikkahub.data.groupchat.ModelGroupSession
import me.rerere.rikkahub.data.game.ModelGameRepository
import me.rerere.rikkahub.data.game.ModelGameSession
import me.rerere.rikkahub.data.stickers.Sticker
import me.rerere.rikkahub.data.stickers.StickerStore
import me.rerere.rikkahub.data.model.META_GAME_INVITE_FROM
import me.rerere.rikkahub.data.model.META_GAME_INVITE_ID
import me.rerere.rikkahub.data.model.META_GAME_INVITE_MESSAGE
import me.rerere.rikkahub.data.model.META_GAME_INVITE
import me.rerere.rikkahub.data.model.groupAuthor
import me.rerere.rikkahub.data.model.groupAuthorName
import me.rerere.rikkahub.data.model.groupModelId
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.data.repository.FolderRepository
import me.rerere.rikkahub.data.repository.MemoryRepository
import me.rerere.rikkahub.data.repository.WorkspaceRepository
import me.rerere.rikkahub.data.repository.memoryId
import me.rerere.rikkahub.data.music.MusicPlayerController
import me.rerere.rikkahub.data.innerworld.DriveEngine
import me.rerere.rikkahub.data.world.GardenEngine
import me.rerere.rikkahub.data.world.WorldRepository
import me.rerere.rikkahub.data.world.WorldConstants
import me.rerere.rikkahub.web.BadRequestException
import me.rerere.rikkahub.web.NotFoundException
import me.rerere.rikkahub.ui.hooks.readStringPreference
import me.rerere.rikkahub.ui.hooks.writeStringPreference
import me.rerere.rikkahub.utils.applyPlaceholders
import java.util.Locale
import java.io.File
import kotlin.uuid.Uuid

private const val TAG = "ChatService"

/** 用户称呼:只用当前助手设置的「用户昵称」,该栏为空才用代词 TA(用户明确口径) */
private fun resolveUserAlias(assistant: Assistant): String =
    assistant.userNickname?.takeIf { it.isNotBlank() } ?: "TA"

internal fun backgroundTextGenerationParams(
    model: Model,
    conversationId: Uuid,
    reasoningLevel: ReasoningLevel = ReasoningLevel.AUTO,
): TextGenerationParams = TextGenerationParams(
    model = model,
    reasoningLevel = reasoningLevel,
    customHeaders = model.customHeaders,
    customBody = model.customBodies,
    sessionId = conversationId.toString(),
)

private val forkTitleSuffixRegex = Regex("""\((\d+)\)$""")

internal fun forkConversationTitle(sourceTitle: String, existingTitles: Set<String>): String {
    // 源标题已带 (N) 后缀时递增序号，避免多次 fork 后叠加成 xxx(1)(1)(1)
    val suffix = forkTitleSuffixRegex.find(sourceTitle)
    val baseTitle = suffix?.let { sourceTitle.removeRange(it.range) } ?: sourceTitle
    val start = suffix?.groupValues?.get(1)?.toIntOrNull()?.plus(1) ?: 1
    return generateSequence(start) { it + 1 }
        .map { "$baseTitle($it)" }
        .first { it !in existingTitles }
}

internal fun createForkConversation(
    source: Conversation,
    messageNodes: List<MessageNode>,
    existingTitles: Set<String> = emptySet(),
): Conversation = Conversation(
    id = Uuid.random(),
    assistantId = source.assistantId,
    title = forkConversationTitle(source.title, existingTitles),
    messageNodes = messageNodes,
    customSystemPrompt = source.customSystemPrompt,
    modeInjectionIds = source.modeInjectionIds,
    lorebookIds = source.lorebookIds,
    workspaceCwd = source.workspaceCwd,
    folderId = source.folderId,
)

data class ChatError(
    val id: Uuid = Uuid.random(),
    val title: String? = null,
    val error: Throwable,
    val conversationId: Uuid? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val solution: ChatErrorSolution? = null,
)

enum class ChatErrorSolution {
    CheckFastModelSettings,
}

/** 群聊轮次运行时状态(群聊页订阅:是否在跑、哪个 guest 正在流式、错误信息) */
data class GroupRoundState(
    val conversationId: String = "",
    val groupId: String = "",
    val active: Boolean = false,
    val streamingModelId: String? = null,
    val streamingName: String? = null,
    val streamingText: String = "",
    val status: String? = null,
    val error: String? = null,
)

private data class GroupSpeaker(
    val key: String, // "host" 或模型 uuid
    val name: String,
    val modelId: String?,
    val initiative: String, // always | random | mentioned | silent
    val isHost: Boolean,
)

private val inputTransformers by lazy {
    listOf(
        // StickerToolFoldTransformer 已停用：历史折叠文本会被模型模仿（直接打字而不调工具），
        // 保留原生 tool_calls 结构 + 空 reasoning 回传兜底（ChatCompletionsAPI/ResponseAPI 已实现）
        TimeReminderTransformer,
        PromptInjectionTransformer,
        PlaceholderTransformer,
        DocumentAsPromptTransformer,
        OcrTransformer,
        GroupChatSpeakerTransformer,
    )
}

private val outputTransformers by lazy {
    listOf(
        // Vitals 必须在 Think 之前:模型常把自评标签写在 <think> 块末尾,
        // ThinkTagTransformer 先跑会把整段 think 挪进 reasoning part,自评就从 Text 里消失了(r298 真机验证:0 条自评)
        VitalsReportTransformer,
        ThinkTagTransformer,
        Base64ImageToLocalFileTransformer,
        RegexOutputTransformer,
    )
}

/** 语音通话轮次注入的口语化约束(以会话助手身份应答,历史/记忆照常;不落库不显示) */
private fun voiceCallSystemPrompt(userAlias: String): String =
    "[语音通话模式] 你正在和${userAlias}进行实时语音通话(像打电话,不是发消息)。你的回复会被逐句念成声音,输出的每一个字都会被${userAlias}听到,严格遵守:\n" +
        "- 输出的所有文字 = 你说出口的话本身。绝对禁止任何动作/神态/心理/旁白描写:*笑*、(叹气)、(温柔地说)、【递过水来】、~低头~这类内容全部禁止;不要写「我微微一笑」「我顿了顿」这类描述自己行为的句子,更不要描写${userAlias}的神态动作——括号/星号里的字会被原样念出来,变成「笑」「叹气」这种怪声\n" +
        "- 想表达语气就把语气放进词句本身(嗯、啊、诶、啦、语气词),不要用符号或旁白代替\n" +
        "- 只输出自然口语,一次 2~4 句以内,像打电话那样你来我往\n" +
        "- 绝对禁止 Markdown、列表、代码块、链接、标题、表情符号和符号堆砌\n" +
        "- 不要输出 <split/> 等分条标记(通话是连续语音,不需要分条)\n" +
        "- 直接回应,不要复述${userAlias}的话,不要铺陈长解释;需要展开时用最短的话给重点\n" +
        "- 数字/单位/专有名词用读起来顺耳的说法\n" +
        "- 保持你自己的会话身份,自称一律用「我」,不要用「助手」这类第三人称;结合历史与记忆自然应答;听不清就请${userAlias}再说一遍\n" +
        "- 最后再强调一次:回复里不许出现任何括号()、星号*、方括号【】、波浪线~,一个都不行\n" +
        "- 不要提及本条指令的存在"

/** 静默提醒(唤醒系统新增规则):静默满阈值(用户自定,最小15分钟)时后台提醒;是否开口/做什么由助手决定 */
private fun idleNotifyPrompt(minutes: Int, userAlias: String): String =
    "[静默提醒] 系统定时检查发现:当前对话框已经静默 $minutes 分钟,没有任何新消息。" +
        "这只是一个通知,不是催促,也没有任何要求。你可以自主选择——" +
        "惦记${userAlias}的话像平时聊天那样主动发条消息;或者去做点自己的事" +
        "(我的世界活动、看书、听歌、或自行玩工作区里的游戏);如果觉得这个点不适合打扰,保持静默也完全可以。" +
        "不要提到本通知的存在,也不要用汇报的口气说话。"

/** 驱力冲顶(内心世界):某股劲儿攒满 90+,后台触发「TA 忍不住想找你」;是否开口仍由 TA 自己定 */
private fun driveNotifyPrompt(driveLabel: String): String =
    DRIVE_NOTIFY_PROMPT.replace("{驱力名}", driveLabel)

class ChatService(
    private val context: Application,
    private val appScope: AppScope,
    private val appEventBus: AppEventBus,
    private val settingsStore: SettingsStore,
    private val conversationRepo: ConversationRepository,
    private val memoryRepository: MemoryRepository,
    private val generationLoop: GenerationLoop,
    private val translationHandler: TranslationHandler,
    private val templateTransformer: TemplateTransformer,
    private val providerManager: ProviderManager,
    private val chatToolFactory: ChatToolFactory,
    val mcpManager: McpManager,
    private val filesManager: FilesManager,
    private val workspaceRepository: WorkspaceRepository,
    private val folderRepository: FolderRepository,
    private val musicPlayer: MusicPlayerController,
    private val readTogether: me.rerere.rikkahub.data.readtogether.ReadTogetherRepository,
    private val timelineEventDAO: TimelineEventDAO,
    private val anniversaryDAO: AnniversaryDAO,
    private val vitalsRecorder: VitalsRecorder,
    private val innerWorldRecorder: InnerWorldRecorder,
    private val dreamGenerator: DreamGenerator,
    private val worldRepository: WorldRepository,
    private val affectRecorder: AffectRecorder,
    private val appraisalService: AppraisalService,
    private val wakeLedger: WakeLedger, // r436:唤醒记录台账
    private val wakeProposalStore: WakeProposalStore, // r496:助手唤醒提议待确认/确认/忽略
    private val modelConsult: ModelConsultService,
    private val modelGroupRepository: me.rerere.rikkahub.data.groupchat.ModelGroupRepository,
    private val modelGameRepository: ModelGameRepository,
    private val stickerStore: StickerStore,
    private val phoneUseManager: PhoneUseManager,
) {
    /**
     * 上一轮没赶上用掉的评价结果(按会话)。
     *
     * 评价器用主模型跑一次完整生成,通常 1.5s 内回不来;以前直接丢掉,于是情绪层在真机上
     * 几乎全程静默(2026-12-08 真机验证)。现在改为:本轮等 1.2s,来不及就先把结果存着,
     * 下一轮开头直接用——体感是「TA 慢一拍反应过来」,比整层没反应好,也不加首字延迟。
     * 只保留 5 分钟内的结果;每轮用完即删。
     */
    private val pendingAppraisals = java.util.concurrent.ConcurrentHashMap<Uuid, Pair<Appraisal, Long>>()

    // workspace 系统提示注入 (依赖 workspaceRepository, 故在类内构造)
    private val workspaceReminderTransformer = WorkspaceReminderTransformer(workspaceRepository)

    private val sessionManager = ConversationSessionManager(
        scope = appScope,
        createInitialConversation = { id ->
            Conversation.ofId(id, assistantId = settingsStore.settingsFlow.value.getCurrentAssistant().id)
        },
        onGenerationFinished = ::onSessionGenerationFinished,
    )

    // 错误状态
    private val _errors = MutableStateFlow<List<ChatError>>(emptyList())
    val errors: StateFlow<List<ChatError>> = _errors.asStateFlow()

    // 群聊轮次状态(群聊页订阅:正在跑/guest 流式文本/错误)
    private val _groupRoundState = MutableStateFlow(GroupRoundState())
    val groupRoundState: StateFlow<GroupRoundState> = _groupRoundState.asStateFlow()

    fun addError(
        error: Throwable,
        conversationId: Uuid? = null,
        title: String? = null,
        solution: ChatErrorSolution? = null,
    ) {
        if (error is CancellationException) return
        _errors.update {
            it + ChatError(title = title, error = error, conversationId = conversationId, solution = solution)
        }
    }

    fun dismissError(id: Uuid) {
        _errors.update { list -> list.filter { it.id != id } }
    }

    fun clearAllErrors() {
        _errors.value = emptyList()
    }

    // 生成完成流
    private val _generationDoneFlow = MutableSharedFlow<Uuid>()
    val generationDoneFlow: SharedFlow<Uuid> = _generationDoneFlow.asSharedFlow()

    fun cleanup() = runCatching { sessionManager.cleanup() }

    private fun onSessionGenerationFinished(session: ConversationSession, cause: Throwable?) {
        if (cause != null) session.messageQueue.pause()
        // Phone Use：等待审批时把 RikkaHub 拉回前台；本轮刷完(或取消)后若还停在白名单应用也自动切回
        runCatching {
            val pendingPhoneUse = session.state.value.currentMessages.any { message ->
                message.parts.any { part ->
                    part is UIMessagePart.Tool && part.isPending && part.toolName == PHONE_USE_TOOL_NAME
                }
            }
            val usedPhoneUse = phoneUseManager.consumeUsed(session.id.toString())
            if (pendingPhoneUse || usedPhoneUse) {
                phoneUseManager.controller.value?.let { controller ->
                    val onAllowedApp = controller.visiblePackages().any { it in PHONE_USE_ALLOWED_PACKAGES }
                    if (pendingPhoneUse || onAllowedApp) {
                        controller.openApp(context.packageName)
                    }
                }
            }
        }
        if (session.state.value.currentMessages.any { message ->
                message.parts.any { it is UIMessagePart.Tool && it.isPending }
            }) {
            session.messageQueue.failReplyWaiters(context.getString(R.string.chat_page_voice_tool_approval))
        }
        appScope.launch { dispatchNextQueuedMessage(session.id) }
        // 记忆变更提醒:这轮已成功注入给助手(cause==null),清掉待办;失败则保留,下轮再告知
        if (cause == null) {
            appScope.launch {
                runCatching {
                    val conv = session.state.value
                    settingsStore.settingsFlow.value.getAssistantById(conv.assistantId)?.let { assistant ->
                        settingsStore.clearMemoryChangeNotice(assistant.memoryId)
                    }
                }
            }
        }
        // 生命体征:一轮回复完成打点(仅开启 vitalsEnabled 的助手;fire-and-forget 不影响主链路)
        runCatching {
            val conv = session.state.value
            val assistant = settingsStore.settingsFlow.value.getAssistantById(conv.assistantId)
            if (assistant?.let { !it.isLongFormMode && it.vitalsEnabled } == true) {
                vitalsRecorder.pulse(
                    subject = assistant.id.toString(),
                    kind = "msg_out",
                    valenceDelta = VitalsRecorder.MSG_OUT_V,
                    arousalDelta = VitalsRecorder.MSG_OUT_A,
                    label = "说完了一轮",
                )
            }
        }
    }

    // 保留 UI/Web 的入口，生命周期和状态查询统一交给 SessionManager。
    fun addConversationReference(conversationId: Uuid) {
        sessionManager.acquire(conversationId)
    }

    fun removeConversationReference(conversationId: Uuid) {
        sessionManager.release(conversationId)
    }

    fun getConversationFlow(conversationId: Uuid): StateFlow<Conversation> =
        sessionManager.getConversationFlow(conversationId)

    /** 只读取当前会话快照(内存优先,未加载时读库),不创建空会话 */
    suspend fun getConversationSnapshot(conversationId: Uuid): Conversation? =
        sessionManager.get(conversationId)?.state?.value
            ?: conversationRepo.getConversationById(conversationId)

    fun getGenerationJobStateFlow(conversationId: Uuid): Flow<Job?> =
        sessionManager.getGenerationJobStateFlow(conversationId)

    fun getProcessingStatusFlow(conversationId: Uuid): StateFlow<String?> =
        sessionManager.getProcessingStatusFlow(conversationId)

    fun getConversationJobs(): Flow<Map<Uuid, Job?>> = sessionManager.getConversationJobs()

    private fun launchGenerationJob(
        conversationId: Uuid,
        keepAliveInBackground: Boolean = true,
        block: suspend () -> Unit,
    ): Job {
        if (!keepAliveInBackground) return appScope.launch(start = CoroutineStart.LAZY) { block() }

        return appScope.launch(start = CoroutineStart.LAZY) {
            val generationId = Uuid.random()
            val foregroundStarted = ChatGenerationForegroundService.acquire(
                context = context,
                generationId = generationId,
                conversationId = conversationId,
            )
            try {
                block()
            } finally {
                if (foregroundStarted) {
                    ChatGenerationForegroundService.release(context, generationId)
                }
            }
        }
    }

    // ---- 初始化对话 ----

    suspend fun initializeConversation(conversationId: Uuid) {
        val startedAt = SystemClock.elapsedRealtime()
        sessionManager.withSession(conversationId) { session ->
            session.initialize {
                conversationRepo.getConversationById(conversationId) ?: run {
                    // 新建对话, 并添加预设消息
                    val currentSettings = withContext(Dispatchers.Default) {
                        settingsStore.settingsFlowRaw.first()
                    }
                    val assistant = currentSettings.getCurrentAssistant()
                    Conversation.ofId(
                        id = conversationId,
                        assistantId = assistant.id,
                        newConversation = true
                    ).updateCurrentMessages(assistant.presetMessages)
                }
            }
            settingsStore.updateAssistant(session.state.value.assistantId)
        }
        // 冷启动卡顿排查：加载慢或会话很大时记一笔，便于判断 ANR 是否发生在恢复大对话
        val conversation = getConversationFlow(conversationId).value
        val elapsed = SystemClock.elapsedRealtime() - startedAt
        if (elapsed > 800 || conversation.messageNodes.size > 500) {
            Logging.log(
                "ChatLoad",
                "conversation=$conversationId load=${elapsed}ms " +
                    "nodes=${conversation.messageNodes.size} messages=${conversation.currentMessages.size}"
            )
        }
    }

    // ---- 发送消息 ----

    fun getMessageQueueFlow(conversationId: Uuid): StateFlow<MessageQueueState> =
        sessionManager.getMessageQueueFlow(conversationId)

    fun removeQueuedMessage(conversationId: Uuid, messageId: Uuid) {
        sessionManager.get(conversationId)?.messageQueue?.remove(messageId)?.let(::cleanupQueuedAttachments)
        dispatchNextQueuedMessage(conversationId)
    }

    fun beginEditQueuedMessage(conversationId: Uuid, messageId: Uuid): QueuedMessage? =
        sessionManager.get(conversationId)?.messageQueue?.beginEdit(messageId)

    fun finishEditQueuedMessage(
        conversationId: Uuid,
        messageId: Uuid,
        parts: List<UIMessagePart>? = null
    ) {
        sessionManager.get(conversationId)?.messageQueue?.finishEdit(messageId, parts)
            ?.let(::cleanupQueuedAttachments)
        dispatchNextQueuedMessage(conversationId)
    }

    private fun cleanupQueuedAttachments(previous: QueuedMessage) {
        val candidates = previous.parts.localFileUrls()
        if (candidates.isEmpty()) return
        appScope.launch {
            try {
                // 未打开的会话及未选中的分支也可能引用同一附件。
                val persistedReferences =
                    candidates.filter { conversationRepo.hasFileReference(it) }.toSet()
                // 数据库查询挂起期间队列可能已推进，删除前重新读取内存引用。
                val currentSessions = sessionManager.snapshot()
                val unusedFiles = unreferencedQueuedAttachmentUrls(
                    previous = previous,
                    conversations = currentSessions.map { it.state.value },
                    pendingMessages = currentSessions.flatMap {
                        it.messageQueue.state.value.messages + listOfNotNull(it.submittingMessage)
                    },
                ) - persistedReferences
                if (unusedFiles.isNotEmpty()) {
                    filesManager.deleteChatFiles(unusedFiles.map { it.toUri() })
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                // 无法确认引用时保留文件，避免误删。
                Log.w(TAG, "Failed to clean queued attachments", e)
            }
        }
    }

    fun resumeMessageQueue(conversationId: Uuid) {
        sessionManager.get(conversationId)?.messageQueue?.resume()
        dispatchNextQueuedMessage(conversationId)
    }

    fun sendMessage(conversationId: Uuid, content: List<UIMessagePart>, answer: Boolean = true) {
        if (content.isEmptyInputMessage()) return
        val session = sessionManager.getOrCreate(conversationId)
        synchronized(session) {
            if (session.messageQueue.state.value.messages.isEmpty()) session.messageQueue.resume()
            session.messageQueue.enqueue(content, answer)
            dispatchNextQueuedMessage(conversationId)
        }
    }

    /** Enqueue immediately; the result belongs to this item even after edits or later turns. */
    fun enqueueVoiceMessage(
        conversationId: Uuid,
        text: String,
        callId: String? = null,
        callFrom: String? = null,
    ): Deferred<String?> {
        val session = sessionManager.getOrCreate(conversationId)
        val reply = CompletableDeferred<String?>()
        synchronized(session) {
            check(text.isNotBlank()) { context.getString(R.string.chat_page_voice_empty) }
            check(!session.messageQueue.state.value.paused || session.messageQueue.state.value.messages.isEmpty()) {
                context.getString(R.string.chat_page_voice_resume_queue)
            }
            check(session.state.value.currentMessages.none { message ->
                message.parts.any { it is UIMessagePart.Tool && it.isPending }
            }) { context.getString(R.string.chat_page_voice_tools_before_resume) }
            if (session.messageQueue.state.value.messages.isEmpty()) session.messageQueue.resume()
            // 通话场景标记:sendQueuedMessage 检测到后注入口语化 system 指令(不落库不显示,仅随本轮 system 拼接);
            // call_id 随消息落库,聊天页据此把同一通电话的多轮对话折叠成通话记录卡;
            // call_from 记录谁拨打的(user/assistant),收纳卡方向文案用真实称呼
            session.messageQueue.enqueue(
                listOf(
                    UIMessagePart.Text(
                        text = text,
                        metadata = kotlinx.serialization.json.buildJsonObject {
                            put("voice_call", true)
                            if (callId != null) put("call_id", callId)
                            if (callFrom != null) put("call_from", callFrom)
                        },
                    )
                ),
                reply = reply,
            )
            dispatchNextQueuedMessage(conversationId)
        }
        return reply
    }

    // ---- 群聊(绑定当前对话,消息带 group_chat/group_id 元数据写进对话) ----

    private var groupRoundJob: Job? = null

    /**
     * 发一条群聊消息并跑完这一轮:
     * 用户消息 → 按「发言顺序 + 成员主动性」在 App 层决定叫谁 → host/guest 依次发言；
     * 每条回复后解析 @名字，可自动接着叫下一位，循环到没人被 @ 或达到上限。
     */
    fun sendGroupRound(
        conversationId: Uuid,
        groupId: String,
        text: String,
        stickers: List<Sticker> = emptyList(),
        quote: GroupQuote? = null,
    ) {
        val content = text.trim()
        if (content.isEmpty() && stickers.isEmpty()) return
        if (groupRoundJob?.isActive == true) return
        val session = sessionManager.getOrCreate(conversationId)
        if (session.getJob()?.isActive == true) {
            _groupRoundState.value = GroupRoundState(
                conversationId = conversationId.toString(),
                groupId = groupId,
                error = "正在生成回复，请稍候再发",
            )
            return
        }
        groupRoundJob = appScope.launch {
            _groupRoundState.value = GroupRoundState(
                conversationId = conversationId.toString(),
                groupId = groupId,
                active = true,
                status = "群聊进行中…",
            )
            try {
                runGroupRound(
                    conversationId,
                    groupId,
                    userText = content,
                    opening = false,
                    userStickers = stickers,
                    userQuote = quote,
                )
                _groupRoundState.update { st ->
                    if (st.conversationId != conversationId.toString()) st else st.copy(
                        active = false,
                        status = null,
                        streamingModelId = null,
                        streamingName = null,
                        streamingText = "",
                    )
                }
            } catch (e: CancellationException) {
                _groupRoundState.update { st ->
                    if (st.conversationId != conversationId.toString()) st else st.copy(
                        active = false,
                        status = null,
                        streamingModelId = null,
                        streamingName = null,
                        streamingText = "",
                        error = null,
                    )
                }
                throw e
            } catch (e: Throwable) {
                Logging.log(TAG, "runGroupRound failed: $e")
                _groupRoundState.update { st ->
                    if (st.conversationId != conversationId.toString()) st else st.copy(
                        active = false,
                        status = null,
                        streamingModelId = null,
                        streamingName = null,
                        streamingText = "",
                        error = e.message ?: "群聊发言失败",
                    )
                }
            }
        }
    }

    /** 打断当前群聊生成(群聊页停止按钮) */
    fun cancelGroupRound(conversationId: Uuid) {
        val cid = conversationId.toString()
        groupRoundJob?.cancel()
        sessionManager.get(conversationId)?.getJob()?.cancel()
        _groupRoundState.update { st ->
            if (st.conversationId != cid) st else st.copy(
                active = false,
                status = null,
                streamingModelId = null,
                streamingName = null,
                streamingText = "",
            )
        }
    }

    private suspend fun runGroupRound(
        conversationId: Uuid,
        groupId: String,
        userText: String?,
        opening: Boolean,
        userStickers: List<Sticker> = emptyList(),
        userQuote: GroupQuote? = null,
    ) {
        val settings = settingsStore.settingsFlow.first()
        val conversation = getConversationFlow(conversationId).value
        val assistant = settings.getAssistantById(conversation.assistantId) ?: settings.getCurrentAssistant()
        val userDisplayName = assistant.userNickname?.takeIf { it.isNotBlank() }
            ?: settings.displaySetting.userNickname.takeIf { it.isNotBlank() } ?: "你"
        val session = modelGroupRepository.load(conversationId.toString()).session
            ?.takeIf { it.groupId == groupId && it.active }
            ?: error("群聊已结束")
        ensureGroupStartNote(conversationId, session, userDisplayName)
        // 用户消息写进当前对话(可带表情包与引用)
        if (userText != null || userStickers.isNotEmpty()) {
            appendGroupMessage(
                conversationId = conversationId,
                groupId = groupId,
                role = MessageRole.USER,
                author = "user",
                authorName = userDisplayName,
                text = userText.orEmpty(),
                stickers = userStickers,
                quote = userQuote,
            )
        }
        val hostSpeaker = GroupSpeaker(
            key = "host",
            name = assistant.name.ifBlank { "助手" },
            modelId = null,
            initiative = session.hostInitiative,
            isHost = true,
        )
        val memberSpeakers = session.members.map { m ->
            GroupSpeaker(
                key = m.modelId,
                name = m.displayName.ifBlank { m.providerName.ifBlank { "模型" } },
                modelId = m.modelId,
                initiative = m.initiative,
                isHost = false,
            )
        }
        val allSpeakers = listOf(hostSpeaker) + memberSpeakers
        val mentioned = if (userText != null) parseGroupMentions(userText, assistant.name, session.members) else emptySet()
        val queue = ArrayDeque<GroupSpeaker>()
        if (opening) {
            queue.addLast(hostSpeaker)
        } else {
            pickGroupSpeakers(allSpeakers, session.order, mentioned).forEach { queue.addLast(it) }
        }
        if (queue.isEmpty()) return
        val maxReplies = 16
        var replies = 0
        val stickerLimit = stickerLimitFor(assistant)
        while (queue.isNotEmpty() && replies < maxReplies) {
            val speaker = queue.removeFirst()
            val replyText: String
            if (speaker.isHost) {
                _groupRoundState.update { it.copy(status = "${speaker.name} 正在想…") }
                val beforeIds = getConversationFlow(conversationId).value.currentMessages.map { it.id }.toSet()
                val res = generateGroupHostReply(conversationId, groupId, speaker.name, beforeIds, stickerLimit)
                replyText = res.second
                if (!res.first) _groupRoundState.update { it.copy(error = "${speaker.name} 发言失败") }
            } else {
                val member = session.members.firstOrNull { it.modelId == speaker.modelId }
                if (member == null) continue
                val settingsNow = settingsStore.settingsFlow.first()
                val resolved = modelConsult.resolveModel(settingsNow, member.modelId)
                if (resolved == null) continue
                val (model, provider) = resolved
                val displayName = modelConsult.modelDisplayName(model)
                _groupRoundState.update {
                    it.copy(
                        streamingModelId = member.modelId,
                        streamingName = displayName,
                        streamingText = "",
                        status = "等待 $displayName 发言…",
                    )
                }
                val transcript = buildGroupTranscript(conversationId, session)
                val prompt = buildGuestPrompt(
                    session = session,
                    userAlias = userDisplayName,
                    hostName = hostSpeaker.name,
                    displayName = displayName,
                    transcript = transcript,
                    stickerLimit = stickerLimit,
                )
                val guestRaw = try {
                    modelConsult.generate(
                        model = model,
                        provider = provider,
                        messages = listOf(UIMessage.user(prompt)),
                        onPartial = { partial ->
                            _groupRoundState.update { st ->
                                if (st.streamingModelId == member.modelId) st.copy(streamingText = partial) else st
                            }
                        },
                    )
                } catch (e: Throwable) {
                    if (e is CancellationException) throw e
                    _groupRoundState.update { it.copy(error = "$displayName 发言失败:${e.message ?: "生成失败"}") }
                    ""
                }
                val parsed = extractStickerMarkers(guestRaw, stickerLimit)
                val (guestText, guestQuote) = extractQuoteMarker(parsed.first)
                if (guestText.isNotBlank() || parsed.second.isNotEmpty()) {
                    appendGroupMessage(
                        conversationId = conversationId,
                        groupId = groupId,
                        role = MessageRole.ASSISTANT,
                        author = "model",
                        authorName = displayName,
                        text = guestText,
                        modelId = member.modelId,
                        stickers = parsed.second,
                        quote = guestQuote,
                    )
                }
                replyText = guestText
                _groupRoundState.update {
                    it.copy(streamingModelId = null, streamingName = null, streamingText = "", status = null)
                }
            }
            replies += 1
            val cleanedReply = stripChatControlMarkers(replyText).trim()
            if (session.autoContinue && cleanedReply.isNotEmpty()) {
                val next = parseMentionedSpeakers(cleanedReply, allSpeakers, excludeKey = speaker.key)
                next.forEach { nxt ->
                    if (queue.none { it.key == nxt.key }) queue.addLast(nxt)
                }
            }
        }
        _groupRoundState.update {
            it.copy(streamingModelId = null, streamingName = null, streamingText = "", status = null)
        }
        // 群聊轮结束:还没有标题就后台用快速模型自动生成一个(失败静默)
        scheduleGroupTitleGeneration(conversationId, groupId)
    }

    /** 点名解析:用户消息里出现成员名(或 @成员名)即视为点名 */
    private fun parseGroupMentions(
        userText: String,
        hostName: String,
        members: List<ModelGroupMember>,
    ): Set<String> {
        val result = mutableSetOf<String>()
        fun mentioned(name: String): Boolean {
            val n = name.trim()
            if (n.isEmpty()) return false
            return userText.contains("@$n", ignoreCase = true) || userText.contains(n, ignoreCase = true)
        }
        if (mentioned(hostName)) result.add("host")
        members.forEach { m ->
            val n = m.displayName.ifBlank { m.providerName }
            if (mentioned(n)) result.add(m.modelId)
        }
        return result
    }

    /** 模型回复里的 @名字 → 下一位发言者(不需要额外调模型/提示词) */
    private fun parseMentionedSpeakers(
        text: String,
        all: List<GroupSpeaker>,
        excludeKey: String,
    ): List<GroupSpeaker> {
        val normalized = text.replace('＠', '@')
        return all.asSequence()
            .filter { it.key != excludeKey }
            .sortedByDescending { it.name.length }
            .filter { s ->
                val n = s.name.trim()
                if (n.isEmpty()) return@filter false
                normalized.contains("@$n", ignoreCase = true) ||
                    normalized.contains("@${n.replace(" ", "")}", ignoreCase = true)
            }
            .toList()
    }

    /** 发言顺序 + 成员主动性:全在 App 层决定叫谁(不调模型不花 token 不加提示词) */
    private fun pickGroupSpeakers(
        all: List<GroupSpeaker>,
        order: String,
        mentioned: Set<String>,
    ): List<GroupSpeaker> {
        fun willSpeak(s: GroupSpeaker): Boolean {
            val isMentioned = s.key in mentioned
            if (s.initiative == "silent") return false
            if (order == "mentioned") return isMentioned
            if (isMentioned) return true
            return when (s.initiative) {
                "always" -> true
                "random" -> kotlin.random.Random.nextInt(100) < 50
                "mentioned" -> false
                else -> false
            }
        }
        val speakers = all.filter(::willSpeak)
        return if (order == "random") speakers.shuffled() else speakers
    }

    /** 群聊记录(含继续上次时的历史分段):guest 模型/群聊记录卡都看到完整上下文 */
    private fun buildGroupTranscript(conversationId: Uuid, session: ModelGroupSession): String {
        val groupIds = (session.previousGroupIds + session.groupId).toSet()
        val messages = getConversationFlow(conversationId).value.currentMessages
        return messages.mapNotNull { m ->
            if (m.isSynthetic) return@mapNotNull null
            val meta = m.groupMetaText() ?: return@mapNotNull null
            val gid = meta.metaString(META_GROUP_ID) ?: return@mapNotNull null
            if (gid !in groupIds) return@mapNotNull null
            val author = meta.metaString(META_GROUP_AUTHOR).orEmpty()
            val name = meta.metaString(META_GROUP_AUTHOR_NAME)?.takeIf { it.isNotBlank() }
                ?: when (author) {
                    "user" -> "你"
                    "host" -> "助手"
                    else -> "模型"
                }
            val text = m.parts.filterIsInstance<UIMessagePart.Text>()
                .joinToString("\n") { it.text }
                .let(::stripChatControlMarkers)
                .trim()
            val hasSticker = m.parts.any { p ->
                p is UIMessagePart.Image && (p.metadata?.get("sticker") as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull == "true"
            }
            val quoteSnippet = m.quoteText()?.takeIf { it.isNotBlank() }
            val quotePrefix = if (quoteSnippet != null) {
                "[引用 ${m.quoteAuthor()?.takeIf { it.isNotBlank() } ?: "某条消息"}: ${quoteSnippet.take(60)}] "
            } else ""
            if (text.isBlank() && !hasSticker) null
            else "[$name] $quotePrefix${text.take(1200)}${if (hasSticker) " [表情包]" else ""}"
        }.takeLast(36).joinToString("\n")
    }

    private fun buildGuestPrompt(
        session: ModelGroupSession,
        userAlias: String,
        hostName: String,
        displayName: String,
        transcript: String,
        stickerLimit: Int,
    ): String {
        val memberNames = session.members.map { it.displayName.ifBlank { it.providerName.ifBlank { "模型" } } }
        val mentionTargets = (listOf("@$hostName") + memberNames.map { "@$it" }).distinct()
        val catalog = stickerCatalogText(stickerLimit)
        return buildString {
            appendLine("以下是群聊的最近记录(按时间顺序):")
            appendLine(transcript.ifBlank { "(还没有人说话)" })
            appendLine()
            appendLine("你是群聊成员「$displayName」，现在轮到你发言。只输出你的回复正文，不要写任何系统说明。")
            appendLine("群聊规则：")
            appendLine("- 保持自己的说话风格，自然简短，通常1~3句；不要替别人说话，也不要用【$displayName】这样的前缀。")
            appendLine("- 想点名让其他成员或助手接话时，在正文里写 @名字（可点名：${mentionTargets.joinToString("、")}）；不@任何人这轮就停下等${userAlias}说话。")
            appendLine("- 可以用 Markdown：**加粗**、*斜体*、`行内代码`、```代码块```；也可以直接输出 <svg>...</svg> 图形。")
            if (catalog.isNotBlank()) {
                appendLine("- 想发表情包时，在正文里另起一行写 [[sticker:短ID]]；可用表情：")
                appendLine(catalog)
            }
            appendLine("- 想引用某条消息回复时，在正文里另起一行写 [[quote:说话人名字|摘录原文]]（摘录≤30字）；会显示成引用块。")
        }.trim()
    }

    private fun stickerLimitFor(assistant: Assistant): Int =
        if (assistant.stickerToolLimit <= 0) 0 else assistant.stickerToolLimit.coerceAtMost(100)

    private fun stickerCatalogText(limit: Int): String =
        stickerStore.visibleForTool(limit).joinToString("\n") { (sid, st) ->
            val desc = st.description.trim().replace("\n", " ").ifBlank { "表情" }.take(24)
            "- $sid: $desc"
        }

    private val STICKER_MARKER_REGEX = Regex("""\[\[\s*sticker\s*:\s*([^\]]+?)\s*\]\]""", RegexOption.IGNORE_CASE)

    /** 从文本里取出 [[sticker:sN]] 标记 → (清洗后的文本, 解析出的表情包) */
    private fun extractStickerMarkers(raw: String, limit: Int): Pair<String, List<Sticker>> {
        if (raw.isBlank() || !raw.contains("[[", ignoreCase = true)) return raw to emptyList()
        val stickers = mutableListOf<Sticker>()
        val cleaned = STICKER_MARKER_REGEX.replace(raw) { match ->
            val key = match.groupValues[1].trim()
            val sticker = stickerStore.resolveShortId(key, limit)
                ?: stickerStore.visibleForTool(limit).firstOrNull {
                    it.second.id.equals(key, ignoreCase = true) ||
                        it.second.description.equals(key, ignoreCase = true)
                }?.second
            if (sticker != null) {
                stickers.add(sticker)
                ""
            } else {
                match.value
            }
        }.trim()
        return cleaned to stickers
    }

    private val QUOTE_MARKER_REGEX = Regex("""\[\[\s*quote\s*:\s*([^|\]]+?)\s*\|\s*([^\]]+?)\s*\]\]""", RegexOption.IGNORE_CASE)

    /** 从文本里取出 [[quote:作者|摘录]] 标记 → (清洗后的文本, 引用信息) */
    private fun extractQuoteMarker(raw: String): Pair<String, GroupQuote?> {
        if (raw.isBlank() || !raw.contains("[[", ignoreCase = true)) return raw to null
        var quote: GroupQuote? = null
        val cleaned = QUOTE_MARKER_REGEX.replace(raw) { match ->
            if (quote == null) {
                val author = match.groupValues[1].trim().ifBlank { "某条消息" }
                val text = match.groupValues[2].trim().trim('「', '」', '“', '”', '"')
                if (text.isNotBlank()) quote = GroupQuote(author = author, text = text.take(200))
            }
            ""
        }.trim()
        return cleaned to quote
    }

    private fun stickerImagePart(sticker: Sticker): UIMessagePart.Image =
        UIMessagePart.Image(
            url = stickerStore.fileUrl(sticker),
            metadata = buildJsonObject {
                put("sticker", "true")
                put("stickerId", sticker.id)
                put("stickerDesc", sticker.description)
            },
        )

    private suspend fun appendGroupMessage(
        conversationId: Uuid,
        groupId: String,
        role: MessageRole,
        author: String,
        authorName: String,
        text: String,
        modelId: String? = null,
        stickers: List<Sticker> = emptyList(),
        quote: GroupQuote? = null,
    ) {
        val metadata = buildJsonObject {
            put(META_GROUP_CHAT, true)
            put(META_GROUP_ID, groupId)
            put(META_GROUP_AUTHOR, author)
            put(META_GROUP_AUTHOR_NAME, authorName)
            if (modelId != null) put(META_GROUP_MODEL_ID, modelId)
            if (quote != null) {
                if (quote.author.isNotBlank()) put(META_QUOTE_AUTHOR, quote.author)
                if (quote.text.isNotBlank()) put(META_QUOTE_TEXT, quote.text)
                if (quote.id.isNotBlank()) put(META_QUOTE_ID, quote.id)
            }
        }
        val parts = buildList {
            add(UIMessagePart.Text(text = text, metadata = metadata))
            stickers.forEach { add(stickerImagePart(it)) }
        }
        val message = UIMessage(
            role = role,
            parts = parts,
            modelId = modelId?.let { runCatching { Uuid.parse(it) }.getOrNull() },
        )
        appendConversationMessage(conversationId, message)
    }

    /** host(当前助手本人)按正常聊天管线生成回复,新增回复打上 group 元数据;返回 (成功, 本轮回复文本) */
    private suspend fun generateGroupHostReply(
        conversationId: Uuid,
        groupId: String,
        hostName: String,
        beforeIds: Set<Uuid>,
        stickerLimit: Int,
    ): Pair<Boolean, String> {
        val session = sessionManager.getOrCreate(conversationId)
        var ok = false
        val job = launchGenerationJob(conversationId, keepAliveInBackground = true) {
            try {
                ok = handleMessageComplete(
                    conversationId = conversationId,
                    groupTag = groupId,
                    groupAuthorName = hostName,
                )
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                Logging.log(TAG, "generateGroupHostReply failed: $e")
            }
        }
        session.setJob(job)
        job.join()
        if (!ok) return false to ""
        val conv = getConversationFlow(conversationId).value
        var replyText = ""
        var changed = false
        val updatedNodes = conv.messageNodes.map { node ->
            val msg = node.currentMessage
            if (msg.id in beforeIds || msg.isSynthetic || msg.groupId() != groupId || msg.groupAuthor() != "host") {
                node
            } else {
                val raw = msg.parts.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
                val parsed = extractStickerMarkers(raw, stickerLimit)
                val (cleanedText, quote) = extractQuoteMarker(parsed.first)
                replyText = (replyText + "\n" + cleanedText).trim()
                if (parsed.second.isEmpty() && cleanedText == raw && quote == null) {
                    node
                } else {
                    changed = true
                    var replacedHead = false
                    val newParts = mutableListOf<UIMessagePart>()
                    msg.parts.forEach { p ->
                        if (p is UIMessagePart.Text && !replacedHead) {
                            replacedHead = true
                            var meta = p.metadata
                            if (quote != null) {
                                meta = mergeMeta(
                                    meta,
                                    buildMap<String, String> {
                                        if (quote.author.isNotBlank()) put(META_QUOTE_AUTHOR, quote.author)
                                        if (quote.text.isNotBlank()) put(META_QUOTE_TEXT, quote.text)
                                        if (quote.id.isNotBlank()) put(META_QUOTE_ID, quote.id)
                                    }
                                )
                            }
                            newParts.add(p.copy(text = cleanedText, metadata = meta))
                        } else if (p is UIMessagePart.Text && p.isGroupChatMeta()) {
                            // 多余的同角色文本块:保留非群聊元数据部分
                        } else {
                            newParts.add(p)
                        }
                    }
                    parsed.second.forEach { newParts.add(stickerImagePart(it)) }
                    node.copy(messages = node.messages.map { m ->
                        if (m.id == msg.id) m.copy(parts = newParts) else m
                    })
                }
            }
        }
        if (changed) saveConversation(conversationId, conv.copy(messageNodes = updatedNodes))
        return true to replyText
    }

    /** 结束群聊:给该群最后一条群消息打 group_end 标记,ChatList 据此把整段折叠成群聊卡 */
    fun endGroupChat(conversationId: Uuid, groupId: String) {
        appScope.launch {
            val session = sessionManager.get(conversationId)
            if (session?.getJob()?.isActive == true) session.getJob()?.join()
            val current = sessionManager.get(conversationId)?.state?.value
                ?: conversationRepo.getConversationById(conversationId) ?: return@launch
            var changed = false
            val updatedNodes = current.messageNodes.asReversed().map { node ->
                if (changed) node else {
                    val msg = node.currentMessage
                    if (msg.groupId() != groupId || msg.isGroupEnded()) node
                    else {
                        changed = true
                        node.copy(
                            messages = node.messages.map { m ->
                                if (m.id != msg.id) m else m.copy(
                                    parts = m.parts.map { p ->
                                        if (p is UIMessagePart.Text && p.isGroupChatMeta()) {
                                            p.copy(metadata = mergeMeta(p.metadata, mapOf(META_GROUP_END to "true")))
                                        } else p
                                    }
                                )
                            }
                        )
                    }
                }
            }.asReversed()
            if (changed) saveConversation(conversationId, current.copy(messageNodes = updatedNodes))
            runCatching {
                appendSyntheticStatusNote(
                    conversationId = conversationId,
                    text = "系统备注：群聊已结束，你已经回到普通聊天；之前群聊里的内容仍留在上下文里。",
                    tagKey = "group_end_note_id",
                    tagValue = groupId,
                )
            }
        }
    }

    /** 群聊轮结束:还没有标题就后台用快速模型按标题提示词生成一个,失败静默 */
    private fun scheduleGroupTitleGeneration(conversationId: Uuid, groupId: String) {
        appScope.launch {
            runCatching { generateGroupTitle(conversationId, groupId) }
                .onFailure { Logging.log(TAG, "generateGroupTitle failed: $it") }
        }
    }

    private suspend fun generateGroupTitle(conversationId: Uuid, groupId: String) {
        val cid = conversationId.toString()
        val state = modelGroupRepository.load(cid)
        val session = (listOfNotNull(state.session) + state.archived).firstOrNull { it.groupId == groupId } ?: return
        if (session.title.isNotBlank()) return
        val transcript = buildGroupTranscript(conversationId, session)
        if (transcript.isBlank()) return
        val settings = settingsStore.settingsFlow.first()
        val model = settings.findModelById(settings.fastModelId) ?: return
        val provider = model.findProvider(settings.providers) ?: return
        val handler = providerManager.getProviderByType(provider)
        val result = handler.generateText(
            providerSetting = provider,
            messages = listOf(
                UIMessage.user(
                    settings.titlePrompt.applyPlaceholders(
                        "locale" to Locale.getDefault().displayName,
                        "content" to transcript,
                    )
                )
            ),
            params = backgroundTextGenerationParams(model, conversationId, settings.fastModelReasoningLevel),
        )
        val title = result.message.toText().trim()
            .lines().firstOrNull().orEmpty()
            .trim().trim('"', '“', '”', '「', '」', '《', '》')
            .take(24)
        if (title.isBlank()) return
        modelGroupRepository.updateTitle(cid, groupId, title)
    }

    // ---- 群聊状态备注 & 助手自主开群聊 ----

    private suspend fun ensureGroupStartNote(
        conversationId: Uuid,
        session: ModelGroupSession,
        userAlias: String,
    ) {
        val current = getConversationFlow(conversationId).value
        val exists = current.messageNodes.any { node ->
            node.messages.any { m ->
                m.isSynthetic && m.parts.filterIsInstance<UIMessagePart.Text>()
                    .any { it.metaString("group_start_note_id") == session.groupId }
            }
        }
        if (exists) return
        val names = (listOf("你") + session.members.map { it.displayName.ifBlank { it.providerName.ifBlank { "模型" } } }).joinToString("、")
        val resumed = session.previousGroupIds.isNotEmpty()
        val text = "系统备注：群聊开始了${if (resumed) "（接着上次群聊继续）" else ""}。" +
            "你现在在群聊中（成员：$names；${userAlias}也在）。群聊里其他成员的消息会带【名字】前缀；" +
            "按群聊规则发言，想接话/点名就用 @名字。"
        appendSyntheticStatusNote(
            conversationId = conversationId,
            text = text,
            tagKey = "group_start_note_id",
            tagValue = session.groupId,
        )
    }

    private fun buildGroupStatusPrompt(
        session: ModelGroupSession,
        hostName: String,
        userAlias: String,
        stickerLimit: Int,
        hasHostSpoken: Boolean,
        hasUserSpoken: Boolean,
    ): String {
        val memberNames = session.members.map { it.displayName.ifBlank { it.providerName.ifBlank { "模型" } } }
        val mentionTargets = (listOf("@$hostName") + memberNames.map { "@$it" }).distinct()
        val catalog = stickerCatalogText(stickerLimit)
        return buildString {
            appendLine("【当前状态：群聊中】")
            appendLine("你现在正在一场群聊里：你是「$hostName」，群聊成员有 你、${memberNames.joinToString("、").ifBlank { "暂无其他成员" }}；${userAlias}也在。")
            appendLine("- 直接以你自己的身份自然发言，不要加【$hostName】前缀，不要替其他成员或${userAlias}说话。")
            appendLine("- 想接话/点名让其他成员或助手继续聊时，在回复正文里写 @名字；可点名：${mentionTargets.joinToString("、")}。不@任何人就停下等${userAlias}。")
            appendLine("- 保持简短自然，像群聊一样通常1~3句；可以使用 Markdown（**加粗**、*斜体*、`代码`、```代码块```）和 <svg> 图形。")
            if (catalog.isNotBlank()) {
                appendLine("- 想发表情包时，在正文里另起一行写 [[sticker:短ID]]；可用表情：")
                appendLine(catalog)
            }
            appendLine("- 想引用某条消息回复时，在正文里另起一行写 [[quote:说话人名字|摘录原文]]（摘录≤30字）；会显示成引用块。")
            if (!hasHostSpoken && !hasUserSpoken) {
                appendLine("- 这是你发起的群聊开场：请你先开口，并@至少一位成员，让他们接话。")
            }
        }.trim()
    }

    private fun buildGameStatusPrompt(session: ModelGameSession, userAlias: String): String {
        val kindLabel = if (session.kind == "monopoly") "大富翁·小镇漫步" else "真心话大冒险"
        return "【当前状态：游戏室中】你正在和${userAlias}玩「$kindLabel」（游戏记录会写进当前对话，你也记得之前聊过的上下文）。" +
            "按游戏角色自然参与，保持你的人设；不要说自己不在游戏中。"
    }

    private data class GroupStartMemberSource(
        val modelId: String,
        val displayName: String,
        val providerName: String,
    )

    private data class GroupStartRequest(
        val members: List<GroupStartMemberSource>,
        val message: String,
    )

    private fun parseToolOutputJson(tool: UIMessagePart.Tool): JsonObject? = runCatching {
        val raw = tool.output.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }.trim()
        if (raw.isEmpty()) null else kotlinx.serialization.json.Json.parseToJsonElement(raw) as? JsonObject
    }.getOrNull()

    private fun toolOutputOk(tool: UIMessagePart.Tool): Boolean =
        (parseToolOutputJson(tool)?.get("ok") as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull == "true"

    private fun findGroupStartRequest(newMessages: List<UIMessage>): GroupStartRequest? {
        for (m in newMessages.asReversed()) {
            if (m.role != MessageRole.ASSISTANT) continue
            for (part in m.parts) {
                if (part !is UIMessagePart.Tool) continue
                if (part.toolName != "group_chat_start" || !part.isExecuted) continue
                val obj = parseToolOutputJson(part) ?: continue
                if ((obj["ok"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull != "true") continue
                val message = (obj["message"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull.orEmpty()
                val members = buildList {
                    (obj["members"] as? kotlinx.serialization.json.JsonArray)?.forEach { el ->
                        val mo = el as? JsonObject ?: return@forEach
                        val id = (mo["modelId"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull.orEmpty()
                        if (id.isNotBlank()) {
                            add(
                                GroupStartMemberSource(
                                    modelId = id,
                                    displayName = (mo["displayName"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull.orEmpty(),
                                    providerName = (mo["providerName"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull.orEmpty(),
                                )
                            )
                        }
                    }
                }
                if (members.isNotEmpty()) return GroupStartRequest(members, message)
            }
        }
        return null
    }

    private fun scheduleGroupStartFromTools(
        conversationId: Uuid,
        messages: List<UIMessage>,
        preGenIds: Set<Uuid>,
    ) {
        val req = findGroupStartRequest(messages.filter { it.id !in preGenIds }) ?: return
        val job = sessionManager.get(conversationId)?.getJob()
        val launchStart = {
            appScope.launch {
                runCatching { startGroupFromAssistant(conversationId, req) }
                    .onFailure { Logging.log(TAG, "startGroupFromAssistant failed: $it") }
            }
        }
        if (job != null && job.isActive) job.invokeOnCompletion { launchStart() } else launchStart()
    }

    private suspend fun startGroupFromAssistant(conversationId: Uuid, req: GroupStartRequest) {
        val state = modelGroupRepository.load(conversationId.toString())
        if (state.session?.active == true) return
        val conv = conversationRepo.getConversationById(conversationId)
        val assistantId = conv?.assistantId?.toString() ?: state.session?.assistantId.orEmpty()
        val members = req.members.map { m ->
            ModelGroupMember(
                modelId = m.modelId,
                displayName = m.displayName,
                providerName = m.providerName,
                initiative = "random",
            )
        }.distinctBy { it.modelId }
        if (members.isEmpty()) return
        val session = ModelGroupSession(
            groupId = Uuid.random().toString(),
            conversationId = conversationId.toString(),
            assistantId = assistantId,
            members = members,
            order = "sequential",
            hostInitiative = "always",
            active = true,
            createdAt = System.currentTimeMillis(),
            autoContinue = true,
        )
        modelGroupRepository.save(conversationId.toString(), state.copy(session = session, archived = state.archived.takeLast(20)))
        if (groupRoundJob?.isActive == true) return
        groupRoundJob = appScope.launch {
            _groupRoundState.value = GroupRoundState(
                conversationId = conversationId.toString(),
                groupId = session.groupId,
                active = true,
                status = "群聊进行中…",
            )
            try {
                runGroupRound(conversationId, session.groupId, userText = null, opening = true)
                _groupRoundState.update { st ->
                    if (st.conversationId != conversationId.toString()) st else st.copy(
                        active = false, status = null, streamingModelId = null, streamingName = null, streamingText = "",
                    )
                }
            } catch (e: CancellationException) {
                _groupRoundState.update { st ->
                    if (st.conversationId != conversationId.toString()) st else st.copy(
                        active = false, status = null, streamingModelId = null, streamingName = null, streamingText = "",
                    )
                }
                throw e
            } catch (e: Throwable) {
                Logging.log(TAG, "assistant group round failed: $e")
                _groupRoundState.update { st ->
                    if (st.conversationId != conversationId.toString()) st else st.copy(
                        active = false, status = null, streamingModelId = null, streamingName = null, streamingText = "",
                        error = e.message ?: "群聊发言失败",
                    )
                }
            }
        }
    }

    // ---- 游戏室(游戏过程以 game_room/game_id 元数据写进当前对话) ----

    /** TA 在聊天界面发起游戏邀请卡(助手用 game_room_accept/decline 回应) */
    fun sendGameInvite(conversationId: Uuid, kind: String) {
        appScope.launch {
            val settings = settingsStore.settingsFlow.first()
            val conv = conversationRepo.getConversationById(conversationId) ?: return@launch
            val assistant = settings.getAssistantById(conv.assistantId) ?: settings.getCurrentAssistant()
            if (!assistant.gameRoomEnabled || assistant.isLongFormMode) return@launch
            val userAlias = resolveUserAlias(assistant)
            val k = modelGameRepository.normalizeKind(kind)
            val kindLabel = if (k == "monopoly") "大富翁·小镇漫步" else "真心话大冒险"
            val invite = modelGameRepository.createInvite(
                conversationId = conversationId.toString(),
                assistantId = conv.assistantId.toString(),
                kind = k,
                from = "user",
                message = "想邀请你一起玩「$kindLabel」",
            )
            val hiddenPrompt = "【游戏邀请】${userAlias}邀请你一起玩「$kindLabel」。" +
                "如果你愿意，请调用 game_room_accept 接受邀请；如果不愿意，请调用 game_room_decline 明确拒绝（不要直接开始游戏）。"
            val metadata = buildJsonObject {
                put(META_GAME_INVITE, true)
                put(META_GAME_INVITE_ID, invite.inviteId)
                put(META_GAME_INVITE_FROM, "user")
                put(META_GAME_KIND, invite.kind)
                put(META_GAME_ID, invite.gameId)
                put(META_GAME_INVITE_MESSAGE, invite.message)
            }
            sendMessage(
                conversationId = conversationId,
                content = listOf(UIMessagePart.Text(text = hiddenPrompt, metadata = metadata)),
                answer = true,
            )
        }
    }

    suspend fun appendGameMessage(
        conversationId: Uuid,
        gameId: String,
        gameKind: String,
        event: String,
        author: String,
        text: String,
        round: Int,
    ) {
        val clean = text.trim().take(600)
        if (clean.isEmpty() || gameId.isBlank()) return
        val settings = settingsStore.settingsFlow.first()
        val current = sessionManager.get(conversationId)?.state?.value
            ?: conversationRepo.getConversationById(conversationId) ?: return
        val assistant = settings.getAssistantById(current.assistantId) ?: settings.getCurrentAssistant()
        val userName = assistant.userNickname?.takeIf { it.isNotBlank() }
            ?: settings.displaySetting.userNickname.takeIf { it.isNotBlank() } ?: "你"
        val assistantName = assistant.name.ifBlank { "助手" }
        val isUser = author == "user"
        val metadata = buildJsonObject {
            put(META_GAME_ROOM, true)
            put(META_GAME_ID, gameId)
            put(META_GAME_KIND, gameKind)
            put(META_GAME_EVENT, event)
            put(META_GAME_AUTHOR, if (isUser) "user" else "host")
            put(META_GAME_AUTHOR_NAME, if (isUser) userName else assistantName)
            put(META_GAME_ROUND, round)
        }
        val message = UIMessage(
            role = if (isUser) MessageRole.USER else MessageRole.ASSISTANT,
            parts = listOf(UIMessagePart.Text(text = clean, metadata = metadata)),
        )
        appendConversationMessage(conversationId, message)
    }

    /** 游戏室开局备注(WorldJsBridge.gameBegin 同步调用,保证在第一条游戏记录之前落库) */
    suspend fun recordGameStarted(
        conversationId: Uuid,
        session: ModelGameSession,
        resume: Boolean = false,
    ) {
        val settings = settingsStore.settingsFlow.first()
        val conv = conversationRepo.getConversationById(conversationId)
        val assistantUuid = conv?.assistantId ?: runCatching { Uuid.parse(session.assistantId) }.getOrNull()
        val assistant = assistantUuid?.let { settings.getAssistantById(it) }
            ?: settings.getCurrentAssistant()
        val alias = resolveUserAlias(assistant)
        val kindLabel = if (session.kind == "monopoly") "大富翁·小镇漫步" else "真心话大冒险"
        val text = "系统备注：游戏室开始了。你现在正在和${alias}玩「$kindLabel」" +
            (if (resume) "（接着上次继续）" else "") +
            "；游戏过程会作为游戏记录写进当前对话，你之后也记得。"
        appendSyntheticStatusNote(
            conversationId = conversationId,
            text = text,
            tagKey = "game_start_note_id",
            tagValue = session.gameId,
        )
    }

    /** 结束一局游戏:给该局最后一条游戏消息打 game_end 标记(卡片底部显示「游戏结束」) */
    suspend fun endGameRoom(conversationId: Uuid, gameId: String) {
        val session = sessionManager.get(conversationId)
        if (session?.getJob()?.isActive == true) session.getJob()?.join()
        val current = sessionManager.get(conversationId)?.state?.value
            ?: conversationRepo.getConversationById(conversationId) ?: return
        var changed = false
        val updatedNodes = current.messageNodes.asReversed().map { node ->
            if (changed) node else {
                val msg = node.currentMessage
                if (msg.gameId() != gameId || msg.isGameEnded()) node
                else {
                    changed = true
                    node.copy(
                        messages = node.messages.map { m ->
                            if (m.id != msg.id) m else m.copy(
                                parts = m.parts.map { p ->
                                    if (p is UIMessagePart.Text && p.isGameRoomMeta()) {
                                        p.copy(metadata = mergeMeta(p.metadata, mapOf(META_GAME_END to "true")))
                                    } else p
                                }
                            )
                        }
                    )
                }
            }
        }.asReversed()
        if (changed) saveConversation(conversationId, current.copy(messageNodes = updatedNodes))
        modelGameRepository.endSession(conversationId.toString(), gameId)
        runCatching {
            appendSyntheticStatusNote(
                conversationId = conversationId,
                text = "系统备注：游戏室已结束，你已经回到普通聊天；这局游戏记录仍留在当前对话里。",
                tagKey = "game_end_note_id",
                tagValue = gameId,
            )
        }
    }

    /** 以系统身份追加一条隐藏状态备注(isSynthetic,界面不显示;模型下轮可见) */
    private suspend fun appendSyntheticStatusNote(
        conversationId: Uuid,
        text: String,
        tagKey: String? = null,
        tagValue: String? = null,
    ) {
        val session = sessionManager.get(conversationId)
        if (session?.getJob()?.isActive == true) session.getJob()?.join()
        val current = sessionManager.get(conversationId)?.state?.value
            ?: getConversationFlow(conversationId).value
        if (tagKey != null && tagValue != null) {
            val exists = current.messageNodes.any { node ->
                node.messages.any { m ->
                    m.isSynthetic && m.parts.filterIsInstance<UIMessagePart.Text>()
                        .any { it.metaString(tagKey) == tagValue }
                }
            }
            if (exists) return
        }
        val metadata = if (tagKey != null && tagValue != null) {
            buildJsonObject { put(tagKey, tagValue) }
        } else null
        val note = UIMessage(
            role = MessageRole.SYSTEM,
            parts = listOf(UIMessagePart.Text(text = text, metadata = metadata)),
        ).copy(isSynthetic = true)
        val latest = sessionManager.get(conversationId)?.state?.value ?: current
        saveConversation(conversationId, latest.copy(messageNodes = latest.messageNodes + note.toMessageNode()))
    }

    private fun mergeMeta(base: JsonObject?, extra: Map<String, String>): JsonObject = buildJsonObject {
        base?.forEach { (k, v) -> put(k, v) }
        extra.forEach { (k, v) -> put(k, v) }
    }

    /** 往对话末尾追加一条消息并落库(生成进行中会先等当前生成结束,避免下标映射错位) */
    private suspend fun appendConversationMessage(conversationId: Uuid, message: UIMessage) {
        val session = sessionManager.get(conversationId)
        if (session?.getJob()?.isActive == true) session.getJob()?.join()
        val current = sessionManager.get(conversationId)?.state?.value
            ?: conversationRepo.getConversationById(conversationId) ?: return
        val updated = current.copy(messageNodes = current.messageNodes + message.toMessageNode())
        saveConversation(conversationId, updated)
    }

    private fun dispatchNextQueuedMessage(conversationId: Uuid): Job? {
        val session = sessionManager.get(conversationId) ?: return null
        synchronized(session) {
            // A pending tool approval is still part of the current turn.
            if (session.getJob() != null || session.state.value.currentMessages.any { message ->
                    message.parts.any { it is UIMessagePart.Tool && it.isPending }
                }) return null
            val next = session.messageQueue.takeNext() ?: return null
            session.submittingMessage = next
            return sendQueuedMessage(session, next)
        }
    }

    private fun sendQueuedMessage(session: ConversationSession, queued: QueuedMessage): Job {
        val conversationId = session.id
        val content = queued.parts
        val answer = queued.answer
        val job = launchGenerationJob(
            conversationId = conversationId,
            keepAliveInBackground = answer,
        ) {
            try {
                finishInterruptedPendingTools(conversationId)

                val currentConversation = session.state.value
                val settings = settingsStore.settingsFlow.first()
                val assistant = settings.getAssistantById(currentConversation.assistantId)
                    ?: settings.getCurrentAssistant()
                // 生命体征:用户消息进入打点(仅开启 vitalsEnabled 的助手;fire-and-forget 不影响主链路)
                if (assistant.vitalsEnabled && !assistant.isLongFormMode) {
                    vitalsRecorder.pulse(
                        subject = assistant.id.toString(),
                        kind = "msg_in",
                        valenceDelta = VitalsRecorder.MSG_IN_V,
                        arousalDelta = VitalsRecorder.MSG_IN_A,
                        label = "收到了新消息",
                    )
                }
                val processedContent = preprocessUserInputParts(content, assistant)
                // 语音通话轮次:检测通话标记,注入口语化约束(以会话助手身份应答,历史/记忆照常)
                val isVoiceCallTurn = processedContent.any {
                    it is UIMessagePart.Text &&
                        (it.metadata?.get("voice_call") as? kotlinx.serialization.json.JsonPrimitive)?.content == "true"
                }
                // 本通电话的会话 id:取用户消息元数据里的 call_id,回复消息会打上同一标记供聊天页折叠
                val voiceCallId = if (isVoiceCallTurn) processedContent.firstNotNullOfOrNull {
                    (it as? UIMessagePart.Text)?.metadata?.get("call_id")
                        ?.let { v -> (v as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }
                } else null
                // 通话轮瘦身(速度优先):
                // - 工具全清只留挂断:工具 schema(记忆/搜索/MCP/技能/工作区/发现页全家桶)是请求预填耗时大头,
                //   通话中调工具还会引入额外往返;voiceCallMode 标记让工具工厂把其余来源全下线
                // - 上下文截短到最近8条(通话是短轮次,8条足够接得住话)
                // - 跳过思考(voiceCallSkipThinking 默认开:思考型模型开思考是通话延迟的大头)
                val voiceAssistantOverride = if (isVoiceCallTurn) {
                    assistant.copy(
                        localTools = listOf(LocalToolOption.HangUpCall),
                        voiceCallMode = true,
                        contextMessageLimit = if (assistant.contextMessageLimit == 0) 8
                        else minOf(assistant.contextMessageLimit, 8),
                        chatModelId = assistant.voiceCallModelId ?: assistant.chatModelId,
                        reasoningLevel = if (assistant.voiceCallSkipThinking) ReasoningLevel.OFF else assistant.reasoningLevel,
                    )
                } else null

                // 情感层(r410):用户消息进来就并行发起「评价」,不阻塞主链路。
                // 拿不到(超时/解析失败/模型不可用)就当这轮没有情绪变化,绝不塞假数据。
                val affectUserText = processedContent
                    .filterIsInstance<UIMessagePart.Text>()
                    .joinToString("\n") { it.text }
                // 评价要带上下文:同一句话有没有前几轮,评出来的「目标相关性」差一倍。
                // 实测 30 条(gpt-6.1-terra,13 维评价→原型合成):无上下文 gr 均值 0.49、
                // 「我妈生病了」情绪为空;带最近几轮 gr 0.74、心疼 0.46 排第一。
                // 只取最近 4 条纯文本,不带工具调用/系统提示(评价要的是「刚在聊什么」)。
                val affectRecent = runCatching {
                    currentConversation.currentMessages
                        .filter { it.role == MessageRole.USER || it.role == MessageRole.ASSISTANT }
                        .mapNotNull { m ->
                            val text = m.toText().trim().replace('\n', ' ')
                            if (text.isBlank()) null
                            else (if (m.role == MessageRole.USER) "对方:" else "你:") + text.take(120)
                        }
                        .takeLast(4)
                }.getOrDefault(emptyList())
                val affectDeferred = if (!isVoiceCallTurn &&
                    (assistant.vitalsEnabled || assistant.innerWorldEnabled) &&
                    affectUserText.isNotBlank()
                ) {
                    appScope.async {
                        runCatching {
                            appraisalService.evaluate(
                                assistant = assistant,
                                userText = affectUserText,
                                recent = affectRecent,
                                userAlias = resolveUserAlias(assistant),
                                // 与主链路同优先级:会话覆盖 → 助手 → 全局默认
                                modelIdOverride = currentConversation.chatModelIdOverride,
                            )
                        }.getOrNull()
                    }
                } else null

                // 添加消息到列表
                val newConversation = currentConversation.copy(
                    messageNodes = currentConversation.messageNodes + UIMessage(
                        role = MessageRole.USER,
                        parts = processedContent,
                    ).toMessageNode(),
                )
                saveConversation(conversationId, newConversation)
                session.submittingMessage = null

                // 开始补全
                if (answer) {
                    // 情感层:先看有没有上一轮遗留的评价(0 延迟),再给本轮 1.2s;
                    // 本轮来不及回来的不清掉,留给下一轮用。
                    var behaviorPrompt: String? = null
                    var previewDelayMs = 0L
                    if (affectDeferred != null) {
                        val previous = pendingAppraisals.remove(conversationId)
                            ?.takeIf { (_, at) -> System.currentTimeMillis() - at < 5 * 60_000L }
                            ?.first
                        val fresh = withTimeoutOrNull(1200) { affectDeferred.await() }
                        if (fresh == null) {
                            appScope.launch {
                                affectDeferred.await()?.let { late ->
                                    pendingAppraisals[conversationId] = late to System.currentTimeMillis()
                                }
                            }
                            Logging.log(
                                "Appraisal",
                                "未拿到(>1200ms 或失败) → " + (if (previous != null) "用上一轮结果" else "本轮无情绪"),
                            )
                        }
                        val appraisal = fresh ?: previous
                        if (appraisal != null) {
                            runCatching {
                                val result = affectRecorder.apply(
                                    subject = assistant.id.toString(),
                                    appraisal = appraisal,
                                    source = "chat",
                                    // 情绪冲谁:由评价的 of(事件主体)推,冲着你/冲着自己/不标
                                    target = appraisal.targetOf,
                                    trigger = affectUserText.take(60),
                                )
                                behaviorPrompt = BehaviorGate.decide(result.state, result.emotions)
                                    .takeIf { it.inject }?.instruction
                                previewDelayMs = AffectTiming.delayFor(result.emotions)
                                // 情绪事件也进「潮汐」带(潮汐读 vital_pulses):写一条零影响标记行,
                                // 页面上浮标仍带情绪词,而数值依旧只由 affect_* 提供——
                                // 旧的自评 report 通道已删,不留这一条潮汐就只剩「收到了新消息」。
                                result.emotions.firstOrNull()?.let { top ->
                                    val targetText = when (appraisal.targetOf) {
                                        "user" -> "冲着你"
                                        "self" -> "冲着自己"
                                        else -> ""
                                    }
                                    vitalsRecorder.pulse(
                                        subject = assistant.id.toString(),
                                        kind = "emotion",
                                        valenceDelta = 0f,
                                        arousalDelta = 0f,
                                        label = top.category.label +
                                            (if (targetText.isBlank()) "" else " · $targetText"),
                                    )
                                }
                                // 日志页可见(r432 真机验证用):这轮评出了什么、过没过门控、延迟多少。
                                // 只写一行,不落库;情绪数值仍只由 affect_* 提供。
                                Logging.log(
                                    "Appraisal",
                                    "ok gr=" + String.format("%.2f", appraisal.goalRelevance) +
                                        " emo=" + result.emotions.take(3).joinToString { e ->
                                            e.category.label + ":" + String.format("%.2f", e.intensity)
                                        } +
                                        " gate=" + (if (behaviorPrompt != null) "inject" else "skip") +
                                        " delay=" + previewDelayMs + "ms" +
                                        (if (fresh == null) " [上一轮]" else ""),
                                )
                                // 情绪 → 驱力:让「聊了什么」真的推动那 11 股(不只靠时间和频次);
                                // depth 用目标相关性给满足量打折——一句「哦」不该和认真聊一小时一样解渴
                                if (assistant.innerWorldEnabled) {
                                    innerWorldRecorder.onAffectSignal(
                                        subject = assistant.id.toString(),
                                        emotions = result.emotions.map { it.category.name to it.intensity },
                                        depth = appraisal.goalRelevance,
                                    )
                                }
                            }
                        } else {
                            // 评价没回来(超时/失败):退回固定满足,保证这轮「见面」不至于白见
                            if (assistant.innerWorldEnabled) {
                                runCatching { innerWorldRecorder.onRound(assistant.id.toString()) }
                                    .onFailure { android.util.Log.w("ChatService", "innerWorld onRound failed", it) }
                            }
                        }
                    }
                    // 情绪影响「回得快慢」:回避/退缩/对抗强时先顿一下再开始回(上限 3.5s)。
                    // 数值无依据·工程值(见 docs/AFFECT-NUMBERS.md 十一),只影响体感不碰内容。
                    if (previewDelayMs > 0) {
                        Logging.log("ChatService", "affect reply delay ${previewDelayMs}ms")
                        delay(previewDelayMs)
                    }
                    handleMessageComplete(
                        conversationId,
                        extraSystemPrompt = if (isVoiceCallTurn) voiceCallSystemPrompt(resolveUserAlias(assistant)) else null,
                        assistantOverride = voiceAssistantOverride,
                        voiceCallTag = voiceCallId,
                        behaviorPrompt = behaviorPrompt,
                    )
                }

                queued.reply?.completeWith(runCatching {
                    val messages = session.state.value.currentMessages
                    check(!session.messageQueue.state.value.paused) { context.getString(R.string.chat_page_voice_generation_failed) }
                    check(messages.none { message -> message.parts.any { it is UIMessagePart.Tool && it.isPending } }) {
                        context.getString(R.string.chat_page_voice_tool_approval)
                    }
                    val previousIds = currentConversation.currentMessages.map { it.id }.toSet()
                    messages.filter { it.id !in previousIds && it.role == MessageRole.ASSISTANT }
                        .joinToString("\n") { it.toText() }
                })
                // Voice owns playback, including when its observer has already left the page.
                // The ordinary autoplay collector must not read a late voice reply again.
                if (queued.reply == null) _generationDoneFlow.emit(conversationId)
            } catch (e: Exception) {
                queued.reply?.completeExceptionally(e)
                e.printStackTrace()
                if (e is CancellationException) throw e
                // 语音通话轮失败不锁队列:pause 会让后续每轮 enqueueVoiceMessage 抛「队列已暂停」,
                // 表现为通话中途断开、模型永远无反应;失败由 VoiceSessionController 退避重试兜底,
                // 错误卡片也不落(重试成功后一张孤零零的「发送失败」卡只会像坏了)
                val isVoiceCallTurn = content.any {
                    it is UIMessagePart.Text &&
                        (it.metadata?.get("voice_call") as? kotlinx.serialization.json.JsonPrimitive)?.content == "true"
                }
                if (!isVoiceCallTurn) session.messageQueue.pause()
                if (!isVoiceCallTurn) {
                    addError(e, conversationId, title = context.getString(R.string.error_title_send_message))
                }
            }
        }
        job.invokeOnCompletion { cause ->
            if (cause != null) queued.reply?.completeExceptionally(cause)
            synchronized(session) {
                if (session.submittingMessage?.id == queued.id) session.submittingMessage = null
            }
        }
        session.setJob(job)
        return job
    }

    private fun preprocessUserInputParts(parts: List<UIMessagePart>, assistant: Assistant): List<UIMessagePart> {
        return parts.map { part ->
            when (part) {
                is UIMessagePart.Text -> {
                    part.copy(
                        text = part.text.replaceRegexes(
                            assistant = assistant,
                            scope = AssistantAffectScope.USER,
                            visual = false
                        )
                    )
                }

                else -> part
            }
        }
    }

    // ---- 重新生成消息 ----

    fun regenerateAtMessage(
        conversationId: Uuid,
        message: UIMessage,
        regenerateAssistantMsg: Boolean = true
    ) = synchronized(sessionManager.getOrCreate(conversationId)) {
        val session = sessionManager.getOrCreate(conversationId)
        val previousJob = session.getJob()

        val job = launchGenerationJob(
            conversationId = conversationId,
            keepAliveInBackground = message.role == MessageRole.USER || regenerateAssistantMsg,
        ) {
            try {
                previousJob?.join()
                val conversation = session.state.value

                if (message.role == MessageRole.USER) {
                    // 用户消息重回：截断到当前消息（含），下方消息全部清理——与确认弹窗提示一致
                    // （版本保留仅用于助手消息重回：分支进旧回复节点，可切换查看）
                    val node = conversation.getMessageNodeByMessage(message)
                    val indexAt = if (node != null) conversation.messageNodes.indexOf(node) else -1
                    if (indexAt < 0) {
                        // 找不到对应节点（消息可能已删除或来自分支）：忽略本次重回，避免 subList 越界/清空历史
                        android.util.Log.w("ChatService", "regenerate: 用户消息节点不存在, 跳过截断")
                    } else {
                    val newConversation = conversation.copy(
                        messageNodes = conversation.messageNodes.subList(0, indexAt + 1)
                    )
                    saveConversation(conversationId, newConversation)
                    handleMessageComplete(conversationId)
                    }
                } else {
                    if (regenerateAssistantMsg) {
                        val node = conversation.getMessageNodeByMessage(message)
                        if (node == null) {
                            // 找不到节点：无法定位重回起点，跳过截断处理，避免后续越界
                            android.util.Log.w("ChatService", "regenerate: 助手消息节点不存在, 跳过截断")
                        }
                        var nodeIndex = if (node != null) conversation.messageNodes.indexOf(node) else -1
                        // 旧格式分条回复是多条连续助手节点：回退到本轮回复的第一条，实现整条重回
                        // （合成备注节点不是真实对话轮，跳过不挡路）
                        while (nodeIndex > 0) {
                            val prev = conversation.messageNodes[nodeIndex - 1]
                            val prevIsAssistantTurn = prev.messages.isNotEmpty() && (
                                prev.messages.all { it.role == MessageRole.ASSISTANT } ||
                                prev.messages.all { it.isSynthetic }
                            )
                            if (prevIsAssistantTurn) nodeIndex-- else break
                        }
                        // 截断保留组首节点（作为分支载体），移除组内其余节点；
                        // 新回复分支进组首节点（版本可切换），不丢重回前记录
                        // 安全保护：nodeIndex<0 表示定位失败，此时不得截断（否则会清空历史并产生非法 range）
                        if (nodeIndex < 0) {
                            android.util.Log.w("ChatService", "regenerate: 助手节点定位失败, 跳过截断")
                        } else {
                        saveConversation(
                            conversationId,
                            conversation.copy(
                                messageNodes = conversation.messageNodes.subList(
                                    0,
                                    minOf(nodeIndex + 1, conversation.messageNodes.size)
                                )
                            )
                        )
                        handleMessageComplete(conversationId, messageRange = 0..<nodeIndex)
                        }
                    } else {
                        saveConversation(conversationId, conversation)
                    }
                }

                _generationDoneFlow.emit(conversationId)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                session.messageQueue.pause()
                addError(e, conversationId, title = context.getString(R.string.error_title_regenerate_message))
            }
        }

        session.setJob(job)
    }

    // ---- 处理工具调用审批 ----

    fun handleToolApproval(
        conversationId: Uuid,
        toolCallId: String,
        approved: Boolean,
        reason: String = "",
        answer: String? = null,
    ) = synchronized(sessionManager.getOrCreate(conversationId)) {
        val session = sessionManager.getOrCreate(conversationId)
        val previousJob = session.getJob()

        val hasOtherPendingTools = session.state.value.messageNodes.any { node ->
            node.currentMessage.parts.any { part ->
                part is UIMessagePart.Tool && part.isPending && part.toolCallId != toolCallId
            }
        }

        val job = launchGenerationJob(
            conversationId = conversationId,
            keepAliveInBackground = !hasOtherPendingTools,
        ) {
            try {
                afterPreviousGeneration(previousJob) {
                    val conversation = session.state.value
                    // Ignore double taps and stale approvals for completed or inactive tools.
                    if (conversation.currentMessages.none { message ->
                            message.getTools().any { it.toolCallId == toolCallId && it.isPending }
                        }) return@afterPreviousGeneration
                    val newApprovalState = when {
                        answer != null -> ToolApprovalState.Answered(answer)
                        approved -> ToolApprovalState.Approved
                        else -> ToolApprovalState.Denied(reason)
                    }

                    // Update the tool approval state
                    val updatedNodes = conversation.messageNodes.map { node ->
                        node.copy(
                            messages = node.messages.map { msg ->
                                msg.copy(
                                    parts = msg.parts.map { part ->
                                        when {
                                            part is UIMessagePart.Tool && part.toolCallId == toolCallId -> {
                                                part.copy(approvalState = newApprovalState)
                                            }

                                            else -> part
                                        }
                                    }
                                )
                            }
                        )
                    }
                    val updatedConversation = conversation.copy(messageNodes = updatedNodes)
                    saveConversation(conversationId, updatedConversation)

                    // Check if there are still pending tools
                    val hasPendingTools = updatedNodes.any { node ->
                        node.currentMessage.parts.any { part ->
                            part is UIMessagePart.Tool && part.isPending
                        }
                    }

                    // Only continue generation when all pending tools are handled
                    if (!hasPendingTools) {
                        handleMessageComplete(conversationId)
                    }

                    _generationDoneFlow.emit(conversationId)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                session.messageQueue.pause()
                addError(e, conversationId, title = context.getString(R.string.error_title_tool_approval))
            }
        }

        session.setJob(job, cancelPrevious = false)
    }

    // ---- 处理消息补全 ----

    private suspend fun handleMessageComplete(
        conversationId: Uuid,
        messageRange: ClosedRange<Int>? = null,
        hiddenInput: UIMessage? = null,
        requireVisibleReply: Boolean = true,
        extraSystemPrompt: String? = null,
        assistantOverride: Assistant? = null,
        voiceCallTag: String? = null,
        // 群聊轮:给本轮新增的助手回复打 group_chat/group_id/group_author=host 元数据
        groupTag: String? = null,
        groupAuthorName: String? = null,
        // 自主活动轮(r388):跳过每轮副作用(粮仓+1/驱力满足/各类上下文注入),并抑制本轮输出落库
        backgroundActivity: Boolean = false,
        // 活动轮完成回调:拿到本轮新消息(已被抑制不落库),用于检查工具是否真的执行、应用解压
        onActivityRoundFinished: ((List<UIMessage>) -> Unit)? = null,
        // 情感层:本轮「想怎么说话」的行为指令(只影响长度/追问/主动性,不碰说话方式)
        behaviorPrompt: String? = null,
        // r495:真正的唤醒触发轮把标记解析交给调用方(triggerAutonomousWake 在 markFired 之后只解析一次),
        // 生成结束时不再另起一次并发解析
        deferWakeScheduleToCaller: Boolean = false,
    ): Boolean {
        val settings = settingsStore.settingsFlow.first()
        val initialConversation = getConversationFlow(conversationId).value
        val assistant = settings.getAssistantById(initialConversation.assistantId)
            ?: settings.getCurrentAssistant()
        // 「我的世界」粮仓:每聊一轮 +1(每助手总开关门控;失败不影响消息流)
        // 后台通知/唤醒/活动轮不是聊天轮(hiddenInput != null):不加粮仓,也不做「见面」满足扣减
        if (!backgroundActivity && hiddenInput == null && assistant.worldEnabled && !assistant.isLongFormMode) {
            runCatching { worldRepository.incrementGranary(assistant.id.toString()) }
                .onFailure { android.util.Log.w("ChatService", "incrementGranary failed", it) }
        }
        // 内心世界:「见面」满足挪到评价结果回来之后做(见下方 affect 块)——
        // 满足多少要看这轮聊得实不实(评价的目标相关性),顺手把情绪也叠到驱力上。
        // 评价失败时仍走 onRound 兜底,保证不会因为模型抽风就完全不解渴。
        // 用户称呼:优先助手下设置的用户昵称,空了才用代词(所有注入文案统一用它)
        val userAlias = resolveUserAlias(assistant)
        // 「我的世界」行为告知:用户上一轮之后在世界页做过的事(写碎碎念/留灯/园务/喂宠等),
        // 下一轮注入让助手知晓(r341:措辞改为硬性要求,模型此前理解为可提可不提,用户感知"不知晓")
        val worldNoticePrompt = if (!backgroundActivity && assistant.worldEnabled && !assistant.isLongFormMode) {
            runCatching {
                val (actions, newest) = worldRepository.collectUserActionsSince(assistant.id.toString())
                if (actions.isEmpty()) null else {
                    worldRepository.markUserActionsNotified(assistant.id.toString(), newest)
                    android.util.Log.i("ChatService", "worldNotice inject ${actions.size} actions")
                    val body = actions.joinToString(";")
                    "【${userAlias}刚去过「我的世界」】${userAlias}刚刚亲自做了这些:$body。" +
                        "这是刚刚真实发生的事,不要装作不知道,也不要说「我注意到」「系统告诉我」这类话,就像你自己亲眼看到一样;" +
                        "本轮是聊天轮就在回复里自然带出你知道这些(先接一句${userAlias}刚做的事——夸夸/心疼/好奇都可以——再继续原本的话题)," +
                        "本轮是后台提醒轮就自行决定要不要用 world_write 回应;" +
                        "之后聊别的话题时不用反复提。"
                }
            }.getOrNull()
        } else null
        // 一起听上下文注入:助手开了 music_control 且正在播放时,让助手每轮知道当前歌与歌词(边听边聊)
        val musicStatusPrompt = if (
            !backgroundActivity &&
            !assistant.isLongFormMode &&
            assistant.localTools.contains(LocalToolOption.MusicControl) &&
            musicPlayer.state.value.isActive
        ) {
            "【一起听】${musicPlayer.currentStatusText()}。${userAlias}正在和你一起听这首歌,可以自然地聊歌和歌词,但不要每轮都主动提。"
        } else null
        // 共同阅读上下文注入:助手开了 read_together 且书架有在读的书 → 人机同页,TA 知道现在读到哪
        // r394b: 加 24h 活跃门控——currentBook 永远返回最近读过的书(哪怕一个月没碰),
        // 之前导致「没在读书 TA 也突然提共读进度」;只有最近 24h 内真的翻过页才注入,
        // 且明确要求不主动提。currentBook 兜底分支(从未打开取最新导入)返回的书 lastReadAt=0,天然被拦。
        val readStatusPrompt = if (!backgroundActivity && !assistant.isLongFormMode && assistant.localTools.contains(LocalToolOption.ReadTogether)) {
            readTogether.currentBook()?.takeIf {
                it.lastReadAt > 0 && System.currentTimeMillis() - it.lastReadAt < 24L * 3_600_000L
            }?.let { book ->
                val annCount = readTogether.listAnnotations(book.id).size
                val chapter = runCatching { readTogether.chapterOfPage(book.id, book.currentPage) }.getOrNull()
                val recap = chapter?.let { runCatching { readTogether.getDigest(book.id, it.index) }.getOrNull() }
                "【共同阅读】正在和你共读《${book.title}》(${book.author.ifBlank { "佚名" }})," +
                    "共${book.totalPages}页,当前双方都读到第${book.currentPage}页(进度共享,${userAlias}翻页你会同步感知)。" +
                    (chapter?.let { "当前在第${it.index + 1}章「${it.title}」。" } ?: "") +
                    (if (recap != null) "这一章你已经读过并留了摘要,聊前章可用 get_recap。" else "这一章还没有摘要,可提醒${userAlias}点「让 TA 读这章」。") +
                    "已有双方标注 $annCount 条。聊书时可用 read_together 的 get_page 看本页原文,别凭空编内容;有感触可在当前页 annotate 留下你的评论。" +
                    "这只是背景信息:除非${userAlias}主动聊这本书或对话自然相关,不要主动提起共读、进度或章节摘要。"
            }
        } else null
        // 纪念日注入:当天有纪念日才提一句(助手本地工具「纪念日」开关门控;单次日期按 target_year 过滤)
        val anniversaryPrompt = if (!backgroundActivity && assistant.localTools.contains(LocalToolOption.Anniversary)) {
            val today = java.time.LocalDate.now()
            runCatching {
                anniversaryDAO.getByMonthDay(today.monthValue, today.dayOfMonth)
                    .filter { it.repeatYearly || it.targetYear == today.year }
            }.getOrDefault(emptyList()).let { list ->
                if (list.isEmpty()) null else {
                    val names = list.joinToString("、") { a ->
                        a.name + if (a.note.isNotBlank()) "(${a.note})" else ""
                    }
                    // 称呼用真实昵称,不用「用户/TA」代称(r273验收反馈);无昵称时退回「你」
                    val userName = assistant.userNickname?.takeIf { it.isNotBlank() }
                        ?: settings.displaySetting.userNickname.takeIf { it.isNotBlank() }
                    val lead = if (userName != null) "今天是${userName}和你的特别日子" else "今天是特别的日子"
                    "【纪念日】$lead:$names。自然地对待这一天,想提就提,一天提一次就好,不要反复强调;可以按纪念日的含义说点走心的话。"
                }
            }
        } else null
        // 生命体征「此刻」状态注入:每助手独立开关(vitalsInjectEnabled,随开随关),开=TA 知道自己当下的身体与情绪,关=完全不注入。
        // 需 vitalsEnabled 也在开(有真实打点数据才注入,避免永远静息的假状态)
        val vitalsNowPrompt = if (!backgroundActivity && assistant.vitalsEnabled && assistant.vitalsInjectEnabled && !assistant.isLongFormMode) {
            vitalsRecorder.nowPrompt(assistant.id.toString(), userAlias)
        } else null
        // 关系账本注入(r411):信任/亲密/亏欠只影响「愿不愿意主动、说多近」,不碰语气台词,
        // 与情感层共用开关(有情绪数据才谈得上关系)。三本账都中性时返回 null,不占上下文。
        val relationshipPrompt = if (!backgroundActivity && (assistant.vitalsEnabled || assistant.innerWorldEnabled)) {
            runCatching { affectRecorder.relationshipPrompt(assistant.id.toString(), userAlias) }.getOrNull()
        } else null
        // 懒生成兜底:每天 05:00 后第一次真实聊天时,若今天还没有梦,后台补一条
        // (不阻塞本轮回复;DreamGenerator 内部按天/按助手去重,已梦过或失败过不会重复调模型)
        if (!backgroundActivity && hiddenInput == null && assistant.innerWorldEnabled && !assistant.isLongFormMode) {
            dreamGenerator.request(assistant.id, "chat")
        }
        // 昨夜的梦:内心世界开启时把最近 24h 的梦带进上下文,TA 被问起时能答;
        // 不主动复述,也不暴露「数据库/记录」这类来源。没梦/超时则不注入。
        val dreamPrompt = if (!backgroundActivity && assistant.innerWorldEnabled && !assistant.isLongFormMode) {
            runCatching { innerWorldRecorder.latestDream(assistant.id.toString()) }.getOrNull()
                ?.takeIf { System.currentTimeMillis() - it.createdAt < 24L * 3_600_000L }
                ?.let { dream ->
                    val extra = buildString {
                        if (dream.imagery.isNotBlank()) append("意象:").append(dream.imagery)
                        if (dream.wakeMood.isNotBlank()) {
                            if (isNotEmpty()) append(";")
                            append("醒来心情:").append(dream.wakeMood)
                        }
                    }
                    "【昨夜的梦】你昨夜梦到:${dream.text}" +
                        (if (extra.isNotBlank()) "($extra)" else "") +
                        "。这是你自己真实做过的梦,被${userAlias}问起时自然地讲,不要主动反复提,也不要提系统或记录。"
                }
        } else null
        // 内心世界驱力注入已按设计门控移除(r399):驱力值只驱动「行为」——驱力冲顶主动找你
        // (runDrivePeakCheck)、自主活动(runAutonomousActivityCheck)两处触发,各自 prompt 里自带 driveLabel;
        // 聊天每轮不再注入「此刻的心事」(describeForPrompt 的「带着这股劲儿自然说话」强引导聊天风格,
        // 用户拍板驱力不影响聊天风格)。InnerWorldRecorder.drivePrompt 保留备用,当前无调用方。
        // 生命体征自评协议已转纯后台(r323):主请求不再注入标签指令,模型不知道标签存在,
        // 思维链不会再复述「系统要求输出标签」;语义层数据改由 VitalsFallbackAnalyzer
        // (快速小模型)每轮兜底分析,触发点在 VitalsReportTransformer.onGenerationFinish 不变
        // 记忆变更提醒:用户手动改过记忆后,下一轮对话告知助手改了什么(提示词用助手设置的昵称,不用"用户"代称)
        val memoryNoticePrompt = if (backgroundActivity) null else settings.memoryChangeNotices[assistant.memoryId]
            ?.takeIf { it.isNotBlank() }
            ?.let { notice ->
                "【记忆变更提醒】${userAlias}刚才亲自修改了你的记忆库,变更内容:\n$notice\n" +
                    "你现在已经知道并接受这些变化,像自己慢慢想通了一样自然消化即可;" +
                    "后续对话按新的记忆来,不要复述这段提醒文字本身,也不用特意道谢。"
            }
        // 对话级模型覆盖优先（对话设置固定），否则跟随助手;
        // 通话专用模型(voiceCallModelId)只在通话轮生效(assistantOverride != null 才解析它):
        // 普通聊天/唤醒任务/后台通知绝不使用——r264 曾把它放进全局解析链首,导致普通聊天被劫持到通话模型
        val model = settings.findModelById(
            if (assistantOverride != null) {
                // 通话轮:专用模型最优先 → 对话覆盖 → 助手聊天模型 → 全局
                assistant.voiceCallModelId
                    ?: initialConversation.chatModelIdOverride
                    ?: assistant.chatModelId
                    ?: settings.chatModelId
            } else {
                // 普通轮:对话覆盖 → 助手聊天模型 → 全局
                initialConversation.chatModelIdOverride
                    ?: assistant.chatModelId
                    ?: settings.chatModelId
            }
        )
            ?: throw IllegalStateException("No chat model selected")

        val senderName = if (assistant.useAssistantAvatar) {
            assistant.name.ifEmpty { context.getString(R.string.assistant_page_default_assistant) }
        } else {
            model.displayName
        }
        // 搜索开关：对话级覆盖优先;通话轮传入 assistantOverride(工具屏蔽/上下文截短/专用模型)
        val effectiveAssistant = (assistantOverride ?: assistant).copy(
            enableWebSearch = initialConversation.webSearchOverride ?: (assistantOverride ?: assistant).enableWebSearch
        )
        val useExternalWebSearch = shouldUseExternalWebSearch(effectiveAssistant, model)

        var ok = true
        // 生成前已有消息 id 快照:①通话轮给「新增」的助手回复打通话标记 ②唤醒失败判定只统计本轮新增消息。
        // 提到 runCatching 外声明:onFailure/onSuccess 挂在 runCatching 结果上,作用域看不见 lambda 内部的 val
        var preGenMessageIds: Set<Uuid> = emptySet()
        // 自主活动轮:本轮新消息只用于检查工具是否执行,不落库(共照不打扰);
        // 在 collect 里暂存,onSuccess 交给回调
        var activityRoundMessages: List<UIMessage> = emptyList()
        runCatching {

            // reset suggestions
            updateConversation(conversationId, initialConversation.copy(chatSuggestions = emptyList()))

            // memory tool
            if (!model.abilities.contains(ModelAbility.TOOL)) {
                if (useExternalWebSearch || mcpManager.getAllAvailableTools().isNotEmpty()) {
                    addError(
                        IllegalStateException(context.getString(R.string.tools_warning)),
                        conversationId,
                        title = context.getString(R.string.error_title_tool_unavailable)
                    )
                }
            }

            // check invalid messages
            checkInvalidMessages(conversationId)
            val conversation = getConversationFlow(conversationId).value
            preGenMessageIds = conversation.currentMessages.map { it.id }.toSet()

            val tools = try {
                chatToolFactory.createTools(
                    settings = settings,
                    assistant = effectiveAssistant,
                    model = model,
                    workspaceCwd = conversation.workspaceCwd,
                    conversationId = conversationId,
                    onEndGameRoom = { gameId ->
                        // 助手的 game_room_end 在生成过程中执行：另起协程等本轮生成结束再打标/写备注
                        appScope.launch { endGameRoom(conversationId, gameId) }
                    },
                )
            } catch (error: InvalidMcpServerNamesException) {
                sessionManager.get(conversationId)?.messageQueue?.pause()
                addError(
                    error = IllegalStateException(
                        context.getString(
                            R.string.error_mcp_invalid_server_name,
                            error.names.joinToString(", "),
                        )
                    ),
                    conversationId = conversationId,
                )
                return false
            }

            // start generating
            val session = sessionManager.getOrCreate(conversationId)
            // r394: 缓存友好注入——每轮必变的动态状态(心声/体征/驱力/共读)不再拼进 system 尾部
            // (每轮变化会把 DeepSeek 前缀缓存其后全部历史打成 miss),改为尾插一条隐藏 system 消息
            // (不落库不显示,与唤醒 hiddenInput 同机制)。关开关即回旧行为。
            val cacheFriendly = settings.cacheFriendlyInject
            val groupStatusSession = if (!backgroundActivity) runCatching {
                modelGroupRepository.load(conversationId.toString()).session
                    ?.takeIf { it.active && (groupTag == null || it.groupId == groupTag) }
            }.getOrNull() else null
            val groupChatStatusPrompt = groupStatusSession?.let { gs ->
                val hostName = (assistantOverride ?: assistant).name.ifBlank { "助手" }
                val hasHostSpoken = initialConversation.currentMessages.any { m ->
                    !m.isSynthetic && m.groupId() == gs.groupId && m.groupAuthor() == "host"
                }
                val hasUserSpoken = initialConversation.currentMessages.any { m ->
                    !m.isSynthetic && m.groupId() == gs.groupId && m.groupAuthor() == "user"
                }
                buildGroupStatusPrompt(
                    session = gs,
                    hostName = hostName,
                    userAlias = userAlias,
                    stickerLimit = stickerLimitFor(assistant),
                    hasHostSpoken = hasHostSpoken,
                    hasUserSpoken = hasUserSpoken,
                )
            }
            val gameStatusSession = if (!backgroundActivity) runCatching {
                modelGameRepository.activeSession(conversationId.toString())
            }.getOrNull() else null
            val gameRoomStatusPrompt = gameStatusSession?.let { buildGameStatusPrompt(it, userAlias) }
            val tailInjectMessage = if (cacheFriendly) {
                val tailBase = conversation.currentMessages.let {
                    if (messageRange != null) it.subList(messageRange.start, messageRange.endInclusive + 1) else it
                }
                val memoryFilesList = memoryRepository.getFiles(assistant.memoryId)
                listOfNotNull(
                    if (assistant.innerWorldEnabled && !assistant.isLongFormMode) {
                        me.rerere.rikkahub.data.ai.buildInnerVoiceBlock(tailBase)
                    } else null,
                    // r394b: 记忆行级召回块——按最近3条用户消息实时变化,搬出 system 才保得住前缀缓存
                    me.rerere.rikkahub.data.ai.prompts.buildMemoryRecallBlock(
                        files = memoryFilesList,
                        userTexts = me.rerere.rikkahub.data.ai.prompts.recentUserTextsForRecall(tailBase),
                    ),
                    vitalsNowPrompt,
                    // r411:关系账本(信任/亲密/亏欠)——只影响主动性与亲近度
                    relationshipPrompt,
                    // r399: driveNowPrompt 移除——驱力只驱动行为,不再影响聊天风格
                    // 情感层(r410):只给「这轮想怎么说话」,不给语气/人设
                    behaviorPrompt,
                    dreamPrompt,
                    readStatusPrompt,
                    // r394b: 一起听注入含当前歌词行(播放中每秒都变),听歌期间同样打穿缓存
                    musicStatusPrompt,
                    // 群聊/游戏室状态提示:告诉助手当前在群聊/游戏中
                    groupChatStatusPrompt,
                    gameRoomStatusPrompt,
                    // 当前待触发唤醒快照——历史标记只是模型自己的记忆:台账手动取消/任务已触发/
                    // 取消未命中等都不在聊天里留痕,只凭标记会重复安排或对已结束任务再取消。
                    // 快照是登记表事实;通话轮(assistantOverride)与长文模式不注入,省上下文。
                    // r465:只在唤醒触发轮注入——普通聊天轮每轮都看得见任务清单,人设模型会
                    // 沉迷"管理"唤醒(纠结/道歉/反复调整),存在感越高戏越多;平时核对走
                    // query_wake_records,动作结果走 r463 回执,上下文里不再常驻任务列表。
                    if (hiddenInput != null && assistantOverride == null && assistant.autonomousWake && !assistant.isLongFormMode) {
                        buildWakeTasksPrompt(wakeRegistry.list(conversationId = conversationId.toString()))
                    } else null,
                    // r424: 时间感知——「现在几点」放块的最后一行,紧挨结尾的用户消息(注意力最强);
                    // 本块本就每轮变化,不额外破坏前缀缓存;此行也让唤醒/后台轮拿到时钟
                    nowTimeLine().takeIf { it.isNotBlank() },
                ).joinToString("\n\n").takeIf { it.isNotBlank() }?.let {
                    UIMessage.system(it).copy(isSynthetic = true)
                }
            } else null
            generationLoop.generateText(
                settings = settings,
                model = model,
                processingStatus = session.processingStatus,
                messages = conversation.currentMessages.let {
                    val base = if (messageRange != null) {
                        it.subList(messageRange.start, messageRange.endInclusive + 1)
                    } else {
                        it
                    }
                    // 自主唤醒：注入隐藏的合成触发消息(不落库不显示)
                    // r397: 动态状态注入插在「最后一条用户消息之前」——压轴回到用户消息,接话贴。
                    // r407: 取消助手回复后连发两条用户消息时,原插法会把状态块挤进两条用户消息中间。
                    // 改插在「结尾那串连续用户消息的开头之前」——用户消息保持相邻,只发一条时位置不变;
                    // 该位置仍在上一轮请求前缀(以上一条用户消息结尾)之后的新增区,DeepSeek 缓存不受影响。
                    // 列表以助手消息结尾(重新生成)时仍插在最后一条用户消息之后、旧回复之前,行为不变。
                    // 唤醒轮 hiddenInput 仍压轴(唤醒指令就是本轮任务)。
                    val withTail = if (tailInjectMessage != null) {
                        val insertIdx = if (base.lastOrNull()?.role == MessageRole.USER) {
                            base.indexOfLast { it.role != MessageRole.USER } + 1
                        } else {
                            base.indexOfLast { it.role == MessageRole.USER }
                                .takeIf { it >= 0 } ?: base.size
                        }
                        base.subList(0, insertIdx) + listOf(tailInjectMessage) + base.subList(insertIdx, base.size)
                    } else base
                    if (hiddenInput != null) withTail + listOf(hiddenInput) else withTail
                },
                assistant = effectiveAssistant,
                conversationId = conversationId,
                conversationSystemPrompt = conversation.customSystemPrompt,
                conversationModeInjectionIds = conversation.modeInjectionIds,
                conversationLorebookIds = conversation.lorebookIds,
                workspaceCwd = conversation.workspaceCwd,
                memoryFiles = memoryRepository.getFiles(assistant.memoryId),
                inputTransformers = buildList {
                    addAll(inputTransformers)
                    add(templateTransformer)
                    add(workspaceReminderTransformer)
                },
                outputTransformers = outputTransformers,
                tools = tools,
                extraSystemPrompt = listOfNotNull(
                    extraSystemPrompt,
                    // r394b: cacheFriendly 开启时 心声/召回/体征/驱力/共读/一起听 六项移至消息尾部隐藏注入
                    if (cacheFriendly) null else musicStatusPrompt,
                    if (cacheFriendly) null else readStatusPrompt,
                    anniversaryPrompt,
                    memoryNoticePrompt,
                    if (cacheFriendly) null else vitalsNowPrompt,
                    if (cacheFriendly) null else relationshipPrompt,
                    if (cacheFriendly) null else dreamPrompt,
                    // 情感层:cacheFriendly 关闭时走 system 尾部,开启时在 tailInjectMessage 里
                    if (cacheFriendly) null else behaviorPrompt,
                    // 待触发唤醒快照:两条注入路径保持一致(r465 起都只在唤醒触发轮注入)
                    if (!cacheFriendly && hiddenInput != null && assistantOverride == null && assistant.autonomousWake && !assistant.isLongFormMode) {
                        buildWakeTasksPrompt(wakeRegistry.list(conversationId = conversationId.toString()))
                    } else null,
                    // r399: driveNowPrompt 已移除(驱力只驱动行为,不影响聊天风格)
                    worldNoticePrompt,
                    // cacheFriendly 关闭时的群聊/游戏室状态提示
                    if (cacheFriendly) null else groupChatStatusPrompt,
                    if (cacheFriendly) null else gameRoomStatusPrompt,
                ).joinToString("\n\n").ifBlank { null },
                silentRound = hiddenInput != null,
                // 群聊 host 轮:群聊里上一条 guest 消息也是 ASSISTANT 角色,必须新建 host 自己的助手消息
                startNewAssistantMessage = groupTag != null,
            ).onCompletion {
                    // 可能被取消了，或者意外结束，兜底更新
                    val updatedConversation = session.finishGeneration { conversation ->
                        saveConversation(conversationId, conversation)
                    }

                // 生成结束：取消 Live Update 通知，后台时发送完成通知
                appEventBus.emit(
                    AppEvent.ChatGenerationEnded(
                        conversationId = conversationId,
                        senderName = senderName,
                        contentPreview = updatedConversation.currentMessages.lastOrNull()
                            ?.toText()?.take(50)?.trim() ?: "",
                    )
                )
            }.collect { chunk ->
                when (chunk) {
                    is GenerationChunk.Messages -> {
                        // 净化：剥掉模型偶发生成的 Text(text=..., metadata=null) 序列化包装（所有助手消息）
                        // 快速短路：不含包装痕迹的文本直接跳过，避免流式期间反复跑正则造成卡顿
                        val cleanMessages = chunk.messages.map { m ->
                            if (m.role == MessageRole.ASSISTANT) {
                                val cleaned = m.copy(parts = m.parts.map { p ->
                                    if (p is UIMessagePart.Text &&
                                        (p.text.contains("metadata=null") || p.text.contains("Text(text="))
                                    ) {
                                        p.copy(text = stripToStringWrapper(p.text))
                                    } else {
                                        p
                                    }
                                })
                                // 语音通话轮:新增的助手回复打上 voice_call/call_id 标记,聊天页折叠成通话记录卡
                                // 群聊轮:新增的助手回复打上 group_chat/group_id 标记,聊天页折叠成群聊卡并进入上下文
                                if ((voiceCallTag != null || groupTag != null) && m.id !in preGenMessageIds) {
                                    val taggedParts = cleaned.parts.map { p ->
                                        if (p is UIMessagePart.Text) {
                                            p.copy(metadata = (p.metadata ?: kotlinx.serialization.json.buildJsonObject { })
                                                .let { base ->
                                                    kotlinx.serialization.json.buildJsonObject {
                                                        base.forEach { (k, v) -> put(k, v) }
                                                        if (voiceCallTag != null) {
                                                            put("voice_call", true)
                                                            put("call_id", voiceCallTag)
                                                        }
                                                        if (groupTag != null) {
                                                            put(META_GROUP_CHAT, true)
                                                            put(META_GROUP_ID, groupTag)
                                                            put(META_GROUP_AUTHOR, "host")
                                                            put(
                                                                META_GROUP_AUTHOR_NAME,
                                                                groupAuthorName ?: senderName
                                                            )
                                                        }
                                                    }
                                                })
                                        } else p
                                    }
                                    // 纯工具/图片回复(如只调用 send_sticker、没有文字)没有 Text 部件可挂群聊元数据:
                                    // 补一个空元数据文本块当载体,否则这条回复归不了 host 说话人/会从群聊页消失
                                    if (groupTag != null && taggedParts.none { it is UIMessagePart.Text }) {
                                        cleaned.copy(
                                            parts = listOf(
                                                UIMessagePart.Text(
                                                    text = "",
                                                    metadata = kotlinx.serialization.json.buildJsonObject {
                                                        put(META_GROUP_CHAT, true)
                                                        put(META_GROUP_ID, groupTag)
                                                        put(META_GROUP_AUTHOR, "host")
                                                        put(
                                                            META_GROUP_AUTHOR_NAME,
                                                            groupAuthorName ?: senderName
                                                        )
                                                    },
                                                )
                                            ) + taggedParts
                                        )
                                    } else {
                                        cleaned.copy(parts = taggedParts)
                                    }
                                } else cleaned
                            } else {
                                m
                            }
                        }
                        // 「消息分条」改为显示层拆分：数据只存一条（<split/> 标记保留在文本中，
                        // 渲染端 ChatMessage 按标记拆成多条气泡），删除/重回天然作用于整条。
                        // 过滤隐藏的合成消息(自主唤醒触发)；唤醒标记保留在文本中，渲染层显示为确认条
                        // r467:只剔「在途」合成(触发指令/尾部状态块,不落库)；已落库的合成备注
                        // (回执/拒绝/取消未命中)是 messageNodes 里的真实节点，必须保留——
                        // 全剔会让 updateCurrentMessages 按下标映射整体错位,用户/助手消息互窜变体
                        if (backgroundActivity) {
                            // 活动轮:只暂存本轮新消息用于检查工具,不碰会话(避免与用户同时操作互相覆盖)
                            activityRoundMessages = cleanMessages.filter { it.id !in preGenMessageIds }
                        } else {
                            val savedMessageIds = getConversationFlow(conversationId).value.messageNodes
                                .flatMap { it.messages }
                                .map { it.id }
                                .toSet()
                            val displayMessages = cleanMessages.asSequence()
                                .filter { !it.isSynthetic || it.id in savedMessageIds }
                                .toList()
                            val updatedConversation = getConversationFlow(conversationId).value
                                .updateCurrentMessages(displayMessages)
                            updateConversation(conversationId, updatedConversation)

                            // 通知等边缘副作用由 ChatNotificationManager 消费；
                            // tryEmit 不挂起，事件丢失只影响单次通知更新，不能反压生成链
                            chunk.messages.lastOrNull()?.let { lastMessage ->
                                appEventBus.tryEmit(
                                    AppEvent.ChatGenerationUpdate(conversationId, lastMessage, senderName)
                                )
                            }
                        }
                    }
                }
            }
        }.onFailure {
            // 兜底取消 Live Update 通知（生成开始前失败时 onCompletion 不会执行）
            appEventBus.tryEmit(AppEvent.ChatGenerationEnded(conversationId, senderName, null))
            if (it is CancellationException) throw it
            // 唤醒轮：失败前本轮已有"用户可见"的新回复流出（流尾部截断，如 529）→ 保留内容视为成功。
            // 可见性只统计本轮新增消息(排除生成前快照):DNS/断连在首包前就挂时旧回复不算数,转入重试链。
            // 本轮若执行过工具(有副作用)不重试防重复；纯网络断连且无工具副作用→也走重试链换完整回复。
            // 残缺的 pending 工具由下一轮 checkInvalidMessages/finishInterruptedPendingTools 收尾
            if (hiddenInput != null && wakeReplyHasVisibleContent(conversationId, preGenMessageIds)) {
                val toolsRan = getConversationFlow(conversationId).value.currentMessages
                    .filter { it.id !in preGenMessageIds }
                    .any { m -> m.parts.any { it is UIMessagePart.Tool || it is UIMessagePart.ServerTool } }
                if (!toolsRan && isNetworkError(it)) {
                    Logging.log(TAG, "handleMessageComplete: 唤醒流网络断连且本轮无工具副作用→回滚重试换完整回复(err=$it)")
                } else {
                    // 中断多半是网络抖动;已有可见内容就落袋为安,重试会重复执行工具副作用。
                    // 残缺回复若带着未执行的 pending 工具,必须先 cancel 收尾——否则下一轮
                    // checkInvalidMessages 会把带 pending 工具的整条消息删掉,表现成"已触发却无消息"
                    finishInterruptedPendingTools(conversationId)
                    Logging.log(TAG, "handleMessageComplete: 唤醒流中途断开,本轮已产出可见回复→保留内容视为已触发(pending工具cancel收尾,不重试防重复;err=$it)")
                    return@onFailure
                }
            } else if (hiddenInput != null) {
                Logging.log(TAG, "handleMessageComplete: 唤醒失败且本轮无新可见回复(旧消息已排除,不再误判)→转入重试链;err=$it")
            }
            ok = false
            // 语音通话轮失败不锁队列(通话由 VoiceSessionController 自动重试;pause 会卡死后续轮次,表现为通话中途断开)
            // 自主活动轮失败也不锁队列:TA 自己做事失败不该影响你正常聊天
            // 群聊轮失败同理:由群聊页显示错误,不锁正常聊天队列
            if (voiceCallTag == null && groupTag == null && !backgroundActivity) sessionManager.get(conversationId)?.messageQueue?.pause()

            it.printStackTrace()
            // 唤醒生成的失败不在对话里放错误卡片（信息从胶囊面板的重试中/已放弃状态看）
            // 通话轮同理:重试成功后错误卡片只会像坏了,失败反馈走通话页
            if (hiddenInput == null && voiceCallTag == null && groupTag == null) {
                addError(it, conversationId, title = context.getString(R.string.error_title_generation))
            }
            Logging.log(TAG, "handleMessageComplete: $it")
            Logging.log(TAG, it.stackTraceToString())
        }.onSuccess {
            // 唤醒轮无可见回复视为失败：醒来一言不发（仅思考/工具调用，用户看不到消息）没有意义，
            // 转入重试链（回滚+重试），而不是白白标记已触发/续期
            // 社交通知轮(requireVisibleReply=false)例外:助手可以只点赞/评论不说话
            if (hiddenInput != null && requireVisibleReply && !wakeReplyHasVisibleContent(conversationId, preGenMessageIds)) {
                Logging.log(TAG, "handleMessageComplete: wake round produced no visible reply, treat as failure")
                ok = false
            }
            val finalConversation = getConversationFlow(conversationId).value

            // 助手在本轮通过 group_chat_start 工具自主开群聊:等当前生成任务结束后再开启群聊并让 TA 先开口
            if (!backgroundActivity && voiceCallTag == null && groupTag == null) {
                scheduleGroupStartFromTools(conversationId, finalConversation.currentMessages, preGenMessageIds)
            }

            if (backgroundActivity) {
                // 活动轮:把本轮新消息(含工具结果)交给回调检查/解压;不生成标题、不解析唤醒标记
                onActivityRoundFinished?.invoke(activityRoundMessages)
            } else if (groupTag == null) {
                // 群聊轮跳过标题/建议/唤醒解析:群聊轮次之间还要接着追加 guest 消息,后台并发改会话会互相覆盖
                sessionManager.launchWithSession(conversationId) {
                    generateTitle(conversationId, finalConversation)
                }
                sessionManager.launchWithSession(conversationId) {
                    generateSuggestion(conversationId, finalConversation)
                }
                // 自主唤醒：解析回复末尾的 <wake after=".."/> 标记并安排定时任务。
                // r495:只解析本轮新生成的消息(preGenMessageIds 之前的消息不再重扫)——历史回复与
                // 接力提示里的旧标记不会被一次又一次地「接受」。真正的唤醒触发轮由
                // triggerAutonomousWake 在 markFired 之后解析一次,这里不再并发重复解析。
                if (!deferWakeScheduleToCaller) {
                    sessionManager.launchWithSession(conversationId) {
                        handleWakeSchedule(
                            conversationId,
                            fromWake = hiddenInput != null,
                            excludeIds = preGenMessageIds,
                        )
                    }
                }
            }
        }
        return ok
    }

    // ---- 助手自主唤醒 ----

    /** 唤醒轮回复是否已有"用户可见"的实质内容（非空白文字或图片/音视频等媒体部件）：
     *  思考(reasoning)与工具调用记录不算——仅流出这些时用户看不到任何消息，
     *  若保留并标记已触发会变成"已触发却无消息"；共用尾部截断保留与空回复判定。
     *  excludeIds=生成前消息快照：只统计本轮新增的助手消息。否则 DNS/断连在首包前就失败时，
     *  旧回复（几小时前那条）会被误认成本轮产出→"已产出可见回复"假阳性→唤醒静默吞掉还标记已触发。 */
    private fun wakeReplyHasVisibleContent(conversationId: Uuid, excludeIds: Set<Uuid> = emptySet()): Boolean {
        val msgs = getConversationFlow(conversationId).value.currentMessages
        return msgs.any { m ->
            m.role == MessageRole.ASSISTANT && m.id !in excludeIds && m.parts.any { pp ->
                when (pp) {
                    // 可见性按"渲染后用户能看到什么"判定:控制标记(<wake>/<split> 等)剥掉再判空白,
                    // 否则纯标记文本会被当成可见内容保留,渲染出来却是空的(r275验收"已触发却无消息"第二形态)
                    is UIMessagePart.Text -> stripChatControlMarkers(pp.text).isNotBlank()
                    is UIMessagePart.Image,
                    is UIMessagePart.Video,
                    is UIMessagePart.Audio,
                    is UIMessagePart.Document -> true
                    // 助手自主开群聊/发游戏邀请卡:虽然只是工具调用,但界面上会渲染成可见卡片
                    is UIMessagePart.Tool -> pp.isExecuted &&
                        (pp.toolName == "group_chat_start" || pp.toolName == "game_room_invite") &&
                        toolOutputOk(pp)
                    else -> false
                }
            }
        }
    }

    /** 异常链里是否是网络类错误(DNS解析失败/连接拒绝/超时/流中断等 IOException 家族):
     *  这类错误重试有意义(网络恢复即可成功),区别于参数/内容类错误 */
    private fun isNetworkError(e: Throwable): Boolean {
        var t: Throwable? = e
        while (t != null) {
            if (t is java.io.IOException) return true
            t = t.cause
        }
        return false
    }

    private fun wakeConvTag(conversationId: Uuid) = "wake_conv_$conversationId"

    /** 时间戳是否落在今天（本地时区 0 点起），用于每日唤醒上限计数 */
    private fun isSameLocalDay(ts: Long): Boolean {
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        return ts >= cal.timeInMillis
    }

    /** 任务唯一键：会话+事项（同一事项重新安排=替换，不同事项并行共存） */
    private fun wakeTaskKey(conversationId: Uuid, note: String, spec: String): String {
        val digest = java.security.MessageDigest.getInstance("MD5")
            .digest("$conversationId|$note|$spec".toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(12)
    }

    /** 事项标签：用于按事项取消任务 */
    private fun wakeNoteTag(conversationId: Uuid, note: String): String =
        "wake_note_" + wakeTaskKey(conversationId, note, "")

    /** 台账用事项原文：续期/重试链曾丢 KEY_NOTE，旧任务按 taskKey 从注册表兜底反查（r446） */
    private fun resolveWakeNote(note: String, taskKey: String): String =
        note.ifBlank {
            taskKey.takeIf { it.isNotBlank() }?.let { key ->
                runCatching { wakeRegistry.list().firstOrNull { it.taskKey == key }?.note }.getOrNull()
            }.orEmpty()
        }

    /**
     * 唤醒台账：取消单个待触发任务(登记表 + WorkManager 同步)。
     * 只处理 PENDING/RETRYING，已触发/已取消的返回 false，避免误改终态。
     */
    fun cancelPendingWake(taskKey: String): Boolean {
        val record = wakeRegistry.list().firstOrNull { it.taskKey == taskKey } ?: return false
        if (record.status != "PENDING" && record.status != "RETRYING") return false
        wakeRegistry.markCancelledByTaskKey(taskKey)
        // r496:取消是终态——已在跑的唤醒生成任务也要立刻终止，避免生成完还把 CANCELLED 盖成 FIRED/PENDING
        activeWakeJobs[taskKey]?.cancel()
        runCatching {
            WorkManager.getInstance(context)
                .cancelUniqueWork("autonomous_wake_${record.conversationId}_$taskKey")
        }
        wakeLedger.record(
            subject = record.assistantId,
            src = "唤醒事项",
            outcome = "已取消",
            note = record.note,
            detail = "用户从唤醒台账取消",
        )
        Logging.log(TAG, "cancelPendingWake: taskKey=$taskKey note=${record.note}")
        return true
    }

    /**
     * 唤醒台账：快捷改期。按新时间重排 WorkManager，不改事项原文。
     * 循环任务按原 fireAt 反推周期规则(daily/weekly/monthly)，触发后照常续期。
     */
    fun reschedulePendingWake(taskKey: String, newFireAt: Long): Boolean {
        val record = wakeRegistry.list().firstOrNull { it.taskKey == taskKey } ?: return false
        if (record.status != "PENDING" && record.status != "RETRYING") return false
        if (newFireAt <= System.currentTimeMillis()) return false
        val conversationId = runCatching { Uuid.parse(record.conversationId) }.getOrNull()
            ?: return false
        val workManager = WorkManager.getInstance(context)
        val workName = "autonomous_wake_${record.conversationId}_$taskKey"
        val noteTag = wakeNoteTag(conversationId, record.note)
        val cycleSpec = cycleSpecOfRecord(record)
        val commonData = mutableListOf(
            AutonomousWakeWorker.KEY_CONVERSATION_ID to record.conversationId,
            AutonomousWakeWorker.KEY_TASK_KEY to taskKey,
            AutonomousWakeWorker.KEY_NOTE_TAG to noteTag,
            AutonomousWakeWorker.KEY_NOTE to record.note,
            AutonomousWakeWorker.KEY_CREATED_AT to record.createdAt,
        )
        if (cycleSpec != null) {
            commonData += AutonomousWakeWorker.KEY_CYCLE_SPEC to cycleSpec
        }
        val inputData = workDataOf(*commonData.toTypedArray())
        // r496:已取消/已放弃的任务不可被改期复活
        if (!wakeRegistry.markPending(taskKey, newFireAt)) return false
        workManager.cancelUniqueWork(workName)
        workManager.enqueueUniqueWork(
            workName,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<AutonomousWakeWorker>()
                .setInitialDelay(
                    newFireAt - System.currentTimeMillis(),
                    TimeUnit.MILLISECONDS,
                )
                .addTag(wakeConvTag(conversationId))
                .addTag(noteTag)
                .setInputData(inputData)
                .build(),
        )
        wakeLedger.record(
            subject = record.assistantId,
            src = "唤醒事项",
            outcome = "已改期",
            note = record.note,
            detail = "用户从唤醒台账改期",
        )
        Logging.log(TAG, "reschedulePendingWake: taskKey=$taskKey fireAt=$newFireAt")
        return true
    }

    /** 从登记表反推循环规则(旧记录没存 spec;fireAt 就是下一次触发时刻) */
    private fun cycleSpecOfRecord(record: WakeRecord): String? {
        if (record.type == "once") return null
        val dt = java.time.Instant.ofEpochMilli(record.fireAt)
            .atZone(java.time.ZoneId.systemDefault())
            .toLocalDateTime()
        val day = when (record.type) {
            "weekly" -> dt.dayOfWeek.value
            "monthly" -> dt.dayOfMonth
            else -> 0
        }
        return "${record.type}|$day|${dt.hour}|${dt.minute}|${record.note}"
    }

    private enum class WakeOutcome { SCHEDULED, CANCELLED, NONE, PROPOSED }

    /**
     * 生成完成后解析唤醒标记。支持一次回复中安排多个任务（每个标记一个独立任务）。
     * 无标记时不做任何操作（已安排的任务保留，不会被中间对话取消）。
     */
    private suspend fun handleWakeSchedule(
        conversationId: Uuid,
        fromWake: Boolean = false,
        // r495:解析前已存在的消息 id 快照——只解析本轮新生成的消息(见 wakeSourceText)
        excludeIds: Set<Uuid> = emptySet(),
    ): WakeOutcome {
        val settings = settingsStore.settingsFlow.first()
        val conversation = getConversationFlow(conversationId).value
        val assistant = settings.getAssistantById(conversation.assistantId)
            ?: settings.getCurrentAssistant()
        val userAlias = resolveUserAlias(assistant)
        val workManager = WorkManager.getInstance(context)

        // 唤醒开关关闭(或长文模式收纳唤醒) = 明确取消该会话全部任务
        if (!assistant.autonomousWake || assistant.isLongFormMode) {
            workManager.cancelAllWorkByTag(wakeConvTag(conversationId))
            wakeRegistry.markAllCancelled(conversationId.toString())
            // 反馈回路：模型输出了标记但开关关闭 → 回写隐藏备注，防止模型谎报已设置
            if (WAKE_TAG.containsMatchIn(trailingAssistantWakeText(conversationId, excludeIds))) {
                postWakeRejectionNote(conversationId, "自主唤醒开关已关闭或处于长文模式，标记不会被处理")
            }
            return WakeOutcome.CANCELLED
        }

        // 过期自愈：once 任务 PENDING 且 fireAt 已过 10 分钟 = WorkManager 排程丢失
        // （接力 REPLACE 竞态/系统回收）。KEEP 语义重新入队：排程还在就不动，丢了才补。
        // 修复「接力创建的任务到点不触发、永远挂在待触发」的僵尸状态
        runCatching {
            val now = System.currentTimeMillis()
            wakeRegistry.list(conversationId.toString()).forEach { r ->
                if (r.type == "once" && r.status == "PENDING" && now - r.fireAt > 10 * 60_000L) {
                    workManager.enqueueUniqueWork(
                        "autonomous_wake_${conversationId}_${r.taskKey}",
                        ExistingWorkPolicy.KEEP,
                        OneTimeWorkRequestBuilder<AutonomousWakeWorker>()
                            .setInputData(workDataOf(
                                AutonomousWakeWorker.KEY_CONVERSATION_ID to conversationId.toString(),
                                AutonomousWakeWorker.KEY_TASK_KEY to r.taskKey,
                                AutonomousWakeWorker.KEY_NOTE_TAG to wakeNoteTag(conversationId, r.note),
                                AutonomousWakeWorker.KEY_NOTE to r.note,
                                AutonomousWakeWorker.KEY_CREATED_AT to r.createdAt,
                            ))
                            .build()
                    )
                    Logging.log(TAG, "handleWakeSchedule: overdue PENDING re-enqueued (note=${r.note}, fireAt=${r.fireAt})")
                }
            }
        }
        val lastMessage = conversation.currentMessages.lastOrNull()
        if (lastMessage == null || lastMessage.role != MessageRole.ASSISTANT) {
            return WakeOutcome.NONE
        }
        val trailingAssistantText = trailingAssistantWakeText(conversationId, excludeIds)
        val matches = WAKE_TAG.findAll(trailingAssistantText).toList()
        if (matches.isEmpty()) {
            // 无标记：保留已安排的任务（一次性与循环都不被中间对话取消）
            Logging.log(TAG, "handleWakeSchedule: no wake marker, keep existing schedules")
            // 防谎言：模型声称已设置提醒/唤醒，却没输出任何 <wake> 标记 → 系统实际什么都没安排，可见提示
            if (assistant.autonomousWake && !assistant.isLongFormMode &&
                trailingAssistantText.contains(Regex("已设置|已经设置|已安排|已经安排|已定好|已为您设置")) &&
                trailingAssistantText.contains(Regex("提醒|唤醒"))
            ) {
                postWakeRejectionNote(
                    conversationId,
                    "你声称已设置提醒/唤醒，但回复里没有输出任何 <wake .../> 标记，系统没有安排任何任务。" +
                        "请输出标准标记（如 <wake after=\"30m\" note=\"事项\"/>），不要只口头说明"
                )
            }
            return WakeOutcome.NONE
        }

        var anyCancelled = false
        var anyProposed = false
        // r463:本轮被系统接受的唤醒操作清单——生成结束后回注隐藏回执，模型下轮看到真实状态
        // r495:按 taskKey/事项 keyed,同一任务被多个标记重复安排时回执只留最后一条
        val wakeReceipt = linkedMapOf<String, String>()
        // r495:同一条回复里逐字重复的标记只处理一次(模型复读同一个标记 N 次不该产生 N 份调度)
        val seenTags = mutableSetOf<String>()
        // r496:本轮新建的待确认提议、已转成提议并应从正文剥掉的原始标签、待发回执
        val createdProposals = mutableListOf<WakeProposal>()
        val strippedTags = mutableListOf<String>()
        val pendingNotices = mutableListOf<String>()
        for (match in matches) {
            if (!seenTags.add(match.value)) continue
            val schedule = parseWakeSchedule(match.value)
            if (schedule == null) {
                Logging.log(TAG, "handleWakeSchedule: wake marker unparseable: ${match.value}")
                postWakeRejectionNote(conversationId, "标记格式无法解析：${match.value.take(80)}")
                continue
            }
            // 唤醒回复的调度防护（接力放行 + 死循环熔断）：
            // 允许模型完成任务后安排下一步（接力链），但设三道防线
            if (fromWake && schedule !is WakeSchedule.Cancel) {
                // 防线1：一次性任务最小 5 分钟，防紧密空转
                if (schedule is WakeSchedule.OneShot && schedule.minutes < 5) {
                    Logging.log(TAG, "handleWakeSchedule: reject wake-reply one-shot < 5min: ${match.value}")
                    postWakeRejectionNote(conversationId, "接力任务被拒：唤醒回复链里一次性任务最短 5 分钟（当前 ${schedule.minutes} 分钟）")
                    continue
                }
                // 防线2：1 小时内自触发 >= 5 次则熔断（暂停唤醒回复的新调度）
                val recentFired = wakeRegistry.list(conversationId.toString()).count {
                    it.status == "FIRED" && System.currentTimeMillis() - it.updatedAt < 3600000L
                }
                if (recentFired >= 5) {
                    Logging.log(TAG, "handleWakeSchedule: chain breaker: $recentFired wakes in 1h, reject: ${match.value}")
                    postWakeRejectionNote(conversationId, "接力熔断：1 小时内自触发已满 5 次，本轮标记被拒")
                    continue
                }
                // 防线4：同事项去重——刚完成(FIRED且1小时内)的同名一次性事项不再接力。
                // 模型常无视提示词把刚完成的事项原样/微调时长重新安排，导致同一件事反复唤醒；
                // 循环任务同标记=续期语义(接管判定)不受此限制。
                if (schedule is WakeSchedule.OneShot && schedule.note.isNotBlank()) {
                    val justFiredSameNote = wakeRegistry.list(conversationId.toString()).any {
                        it.status == "FIRED" && it.note == schedule.note &&
                            System.currentTimeMillis() - it.updatedAt < 3600000L
                    }
                    if (justFiredSameNote) {
                        Logging.log(TAG, "handleWakeSchedule: reject same-item handoff: ${schedule.note}")
                        postWakeRejectionNote(conversationId, "接力被拒：事项（${schedule.note}）刚完成，同一事项不要重新安排唤醒；有真实下一步请换具体事项")
                        continue
                    }
                }
                Logging.log(TAG, "handleWakeSchedule: wake-reply chain handoff accepted: ${match.value}")
            }
            when (schedule) {
                is WakeSchedule.OneShot, is WakeSchedule.Cycle -> {
                    // r496:不再直接排程——先落待确认提议，用户确认后才真正入队
                    val scheduleTaskKey = taskKeyForSchedule(conversationId, schedule) ?: continue
                    // 终态不复活：唤醒回复链里，同 key 任务已被取消/放弃时，不接受接力重新注册
                    if (fromWake) {
                        when (wakeRegistry.statusOf(scheduleTaskKey)) {
                            "CANCELLED", "FAILED" -> {
                                Logging.log(TAG, "handleWakeSchedule: handoff rejected, taskKey was cancelled/failed: ${schedule.note}")
                                postWakeRejectionNote(conversationId, "接力被拒：该事项（${schedule.note}）已被${userAlias}取消，如需重新设置请说明")
                                continue
                            }
                        }
                    }
                    val now = System.currentTimeMillis()
                    val plannedFireAt = plannedFireAtFor(schedule, now)
                    val existing = wakeProposalStore.findPendingByTaskKey(
                        conversationId.toString(),
                        scheduleTaskKey,
                    )
                    if (existing != null) {
                        // 同一 taskKey 已有待确认提议：更新为最新时间/内容，不重复发卡片
                        val updated = existing.copy(
                            note = schedule.note,
                            type = scheduleKind(schedule),
                            minutes = if (schedule is WakeSchedule.OneShot) schedule.minutes else 0L,
                            day = if (schedule is WakeSchedule.Cycle) schedule.day else 0,
                            hour = if (schedule is WakeSchedule.Cycle) schedule.hour else 0,
                            minute = if (schedule is WakeSchedule.Cycle) schedule.minute else 0,
                            rawTag = match.value,
                            fireAt = plannedFireAt,
                            updatedAt = now,
                        )
                        if (updated != existing) wakeProposalStore.update(updated)
                        strippedTags.add(match.value)
                        pendingNotices.add(
                            "「${schedule.note.take(60)}」已有待确认唤醒（${updated.scheduleLabel()}），" +
                                "等待${USER_ALIAS_TOKEN}确认；不要重复输出同一标记。"
                        )
                        Logging.log(TAG, "handleWakeSchedule: pending proposal updated: ${schedule.note}")
                    } else {
                        val proposal = WakeProposal(
                            id = java.util.UUID.randomUUID().toString(),
                            conversationId = conversationId.toString(),
                            assistantId = assistant.id.toString(),
                            taskKey = scheduleTaskKey,
                            note = schedule.note,
                            type = scheduleKind(schedule),
                            minutes = if (schedule is WakeSchedule.OneShot) schedule.minutes else 0L,
                            day = if (schedule is WakeSchedule.Cycle) schedule.day else 0,
                            hour = if (schedule is WakeSchedule.Cycle) schedule.hour else 0,
                            minute = if (schedule is WakeSchedule.Cycle) schedule.minute else 0,
                            rawTag = match.value,
                            fireAt = plannedFireAt,
                            createdAt = now,
                            updatedAt = now,
                        )
                        wakeProposalStore.add(proposal)
                        createdProposals.add(proposal)
                        strippedTags.add(match.value)
                        pendingNotices.add(
                            "「${schedule.note.take(60)}」（${proposal.scheduleLabel()}）已向${USER_ALIAS_TOKEN}发出确认请求，" +
                                "等待${USER_ALIAS_TOKEN}确认后才生效；确认前不要告诉${USER_ALIAS_TOKEN}已设置成功，也不要重复输出同一标记。"
                        )
                        Logging.log(TAG, "handleWakeSchedule: wake proposal pending: ${schedule.note} (${proposal.scheduleLabel()})")
                    }
                    anyProposed = true
                }
                is WakeSchedule.Cancel -> {
                    if (schedule.note.isBlank()) {
                        // 取消该会话全部任务
                        workManager.cancelAllWorkByTag(wakeConvTag(conversationId))
                        val cancelledKeys = wakeRegistry.markAllCancelled(conversationId.toString())
                        cancelledKeys.forEach { key -> activeWakeJobs[key]?.cancel() }
                        Logging.log(TAG, "handleWakeSchedule: all wakes cancelled by model, keys=$cancelledKeys")
                        if (cancelledKeys.isEmpty()) {
                            hideNoOpCancelTag(conversationId, match.value)
                        } else {
                            wakeReceipt["cancel:all"] = "已取消全部唤醒（共 ${cancelledKeys.size} 项）"
                        }
                    } else {
                        // 按事项取消：noteTag 哈希匹配 + registry 返回的 taskKey 逐个精确取消。
                        // 此前只按 noteTag 取消——模型输出的 note 与注册时有一字之差，
                        // 哈希对不上，WorkManager 排程取消不掉（僵尸待触发的成因之一）
                        workManager.cancelAllWorkByTag(wakeNoteTag(conversationId, schedule.note))
                        val cancelledKeys = wakeRegistry.markCancelled(conversationId.toString(), schedule.note)
                        cancelledKeys.forEach { key ->
                            workManager.cancelUniqueWork("autonomous_wake_${conversationId}_$key")
                            activeWakeJobs[key]?.cancel()
                        }
                        Logging.log(TAG, "handleWakeSchedule: wake cancelled by note=${schedule.note}, keys=$cancelledKeys")
                        if (cancelledKeys.isEmpty()) {
                            // 空取消：任务已触发/已被取消/note 措辞不一致——不能继续显示「已取消」。
                            // 标记替换成说明文字并回注系统备注，模型下轮能看到这次取消没有生效。
                            hideNoOpCancelTag(conversationId, match.value)
                            postCancelMissNote(conversationId, schedule.note)
                        } else {
                            wakeReceipt["cancel:${schedule.note}"] = "已取消唤醒（事项：${schedule.note.take(60)}）"
                        }
                    }
                    anyCancelled = true
                }
            }
        }
        // r496:提议生成后先把助手回复里的原始 <wake> 标签剥掉,并把待确认卡片挂回同一条助手消息
        if (strippedTags.isNotEmpty() || createdProposals.isNotEmpty()) {
            attachWakeProposalCards(conversationId, excludeIds, strippedTags, createdProposals)
        }
        // 反馈回路闭环：标记被接受后，清理历史中的拒绝备注——
        // 它们只服务于上一轮失败的重试提示，残留在历史里会让模型误以为任务仍处于失败状态
        if ((anyProposed || anyCancelled) && matches.isNotEmpty()) {
            val convNow = getConversationFlow(conversationId).value
            val cleanedNodes = convNow.messageNodes.filterNot { node ->
                node.messages.size == 1 &&
                    node.messages[0].isSynthetic &&
                    node.messages[0].toText().startsWith("系统备注：唤醒标记未被接受")
            }
            if (cleanedNodes.size != convNow.messageNodes.size) {
                saveConversation(conversationId, convNow.copy(messageNodes = cleanedNodes))
                Logging.log(TAG, "handleWakeSchedule: cleared ${convNow.messageNodes.size - cleanedNodes.size} stale rejection note(s)")
            }
        }
        // r463 反馈回路：取消等已生效操作回执
        if (wakeReceipt.isNotEmpty()) {
            postWakeReceiptNote(conversationId, wakeReceipt.values.toList())
        }
        // r496:待确认提议尚未生效——告知模型等待确认，不能谎报已设置
        if (pendingNotices.isNotEmpty()) {
            postWakePendingNote(conversationId, pendingNotices)
        }
        // 反馈回路：有标记但全部未被接受（解析失败/被拒）→ 回写隐藏备注
        if (matches.isNotEmpty() && !anyProposed && !anyCancelled) {
            postWakeRejectionNote(conversationId, "标记格式无法被系统解析")
        }
        return when {
            anyCancelled -> WakeOutcome.CANCELLED
            anyProposed -> WakeOutcome.PROPOSED
            else -> WakeOutcome.NONE
        }
    }

    /** 末尾连续助手气泡文本（分条场景唤醒标记可能在任意一条里）。
     *  r495:只取本轮新生成的消息——遇到解析前已存在的消息(旧回复/旧接力提示)立即停,见 wakeSourceText */
    private fun trailingAssistantWakeText(conversationId: Uuid, excludeIds: Set<Uuid> = emptySet()): String =
        wakeSourceText(getConversationFlow(conversationId).value.currentMessages, excludeIds)

    /** 唤醒计划对应的稳定任务键（同一事项换时间/换周期时用于替换旧任务） */
    private fun taskKeyForSchedule(conversationId: Uuid, schedule: WakeSchedule): String? = when (schedule) {
        is WakeSchedule.OneShot -> wakeTaskKey(
            conversationId,
            schedule.note,
            if (schedule.note.isNotBlank()) "once" else "after${schedule.minutes}",
        )
        is WakeSchedule.Cycle -> wakeTaskKey(
            conversationId,
            schedule.note,
            "${schedule.type}${schedule.day}${schedule.hour}${schedule.minute}",
        )
        is WakeSchedule.Cancel -> null
    }

    private fun scheduleKind(schedule: WakeSchedule): String = when (schedule) {
        is WakeSchedule.OneShot -> "once"
        is WakeSchedule.Cycle -> schedule.type
        is WakeSchedule.Cancel -> "once"
    }

    /** 提议创建时的预计触发时间（仅用于展示；确认时按当时时间重新计算） */
    private fun plannedFireAtFor(schedule: WakeSchedule, nowMs: Long): Long = when (schedule) {
        is WakeSchedule.OneShot -> nowMs + schedule.minutes * 60_000L
        is WakeSchedule.Cycle -> nowMs + nextCycleDelayMillis(schedule)
        is WakeSchedule.Cancel -> nowMs
    }

    /**
     * r496:把本轮转成待确认提议的原始 <wake> 标签从助手回复里剥掉，并把卡片 Part 挂回同一条助手消息。
     * 卡片 Part 带 wake_proposal_id 元数据，ChatMessage 渲染成「待确认唤醒」卡片。
     */
    private suspend fun attachWakeProposalCards(
        conversationId: Uuid,
        excludeIds: Set<Uuid>,
        tagsToStrip: List<String>,
        proposals: List<WakeProposal>,
    ) {
        val conversation = getConversationFlow(conversationId).value
        val nodes = conversation.messageNodes.toMutableList()
        var targetIndex = -1
        var strippedAny = false
        for (i in nodes.indices.reversed()) {
            val node = nodes[i]
            val msg = node.messages.getOrNull(node.selectIndex) ?: continue
            // 跳过本轮已先写入的隐藏系统备注（拒绝/取消未命中等），继续找助手回复
            if (msg.role == MessageRole.SYSTEM && msg.isSynthetic) continue
            if (msg.role != MessageRole.ASSISTANT || msg.id in excludeIds) break
            if (msg.isWakeHandoffNotice()) continue
            if (targetIndex < 0) targetIndex = i
            var changed = false
            val newParts = mutableListOf<UIMessagePart>()
            for (part in msg.parts) {
                if (part is UIMessagePart.Text && part.wakeProposalId() == null) {
                    var text = part.text
                    for (tag in tagsToStrip) {
                        if (text.contains(tag)) {
                            text = text.replace(tag, "").trimEnd()
                            changed = true
                        }
                    }
                    val cleaned = if (text != part.text) part.copy(text = text) else part
                    // 剥掉标签后变成空白的正文部件直接移除，避免空气泡
                    if (cleaned.text.isBlank() && part.text.isNotBlank()) continue
                    newParts.add(cleaned)
                } else {
                    newParts.add(part)
                }
            }
            if (changed) {
                strippedAny = true
                val newMessages = node.messages.toMutableList()
                newMessages[node.selectIndex] = msg.copy(parts = newParts)
                nodes[i] = node.copy(messages = newMessages)
            }
        }
        if (proposals.isNotEmpty()) {
            val cardParts = proposals.map { proposal ->
                UIMessagePart.Text(
                    text = proposal.summaryLabel(),
                    metadata = buildJsonObject { put(WAKE_PROPOSAL_META, proposal.id) },
                )
            }
            if (targetIndex >= 0) {
                val node = nodes[targetIndex]
                val msg = node.messages[node.selectIndex]
                val existingIds = msg.parts.filterIsInstance<UIMessagePart.Text>()
                    .mapNotNull { it.wakeProposalId() }.toSet()
                val additions = cardParts.filter { part -> part.wakeProposalId() !in existingIds }
                if (additions.isNotEmpty()) {
                    val newMessages = node.messages.toMutableList()
                    newMessages[node.selectIndex] = msg.copy(parts = msg.parts + additions)
                    nodes[targetIndex] = node.copy(messages = newMessages)
                }
            } else {
                val cardMsg = UIMessage.assistant("").copy(parts = cardParts)
                nodes.add(cardMsg.toMessageNode())
            }
            saveConversation(conversationId, conversation.copy(messageNodes = nodes))
        } else if (strippedAny) {
            saveConversation(conversationId, conversation.copy(messageNodes = nodes))
        }
    }

    /** r496:待确认提议回执（隐藏系统备注，界面不显示，模型下轮可见）——尚未生效，不能谎报 */
    private suspend fun postWakePendingNote(conversationId: Uuid, notices: List<String>) {
        if (notices.isEmpty()) return
        val conversation = getConversationFlow(conversationId).value
        val note = UIMessage.system(
            "系统备注：以下唤醒提议已交给${USER_ALIAS_TOKEN}确认，尚未生效——\n" +
                notices.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
        ).copy(isSynthetic = true)
        val cleaned = conversation.messageNodes.filterNot { node ->
            node.messages.size == 1 &&
                node.messages[0].isSynthetic &&
                node.messages[0].toText().startsWith("系统备注：以下唤醒提议已交给")
        }
        saveConversation(conversationId, conversation.copy(messageNodes = cleaned + note.toMessageNode()))
        Logging.log(TAG, "postWakePendingNote: ${notices.size} proposal(s)")
    }

    /** r496:用户点确认/忽略后的隐藏系统备注（称呼用 ${USER_ALIAS_TOKEN} 占位，不写“用户”） */
    private suspend fun postWakeDecisionNote(conversationId: Uuid, text: String) {
        val conversation = getConversationFlow(conversationId).value
        val note = UIMessage.system(text).copy(isSynthetic = true)
        saveConversation(conversationId, conversation.copy(messageNodes = conversation.messageNodes + note.toMessageNode()))
    }

    /**
     * r496:用户确认待确认提议 → 真正排程并回写隐藏备注告知助手已生效。
     * 同一事项的旧任务沿用既有规则：同 note 旧任务自动取消替换。
     */
    suspend fun confirmWakeProposal(proposalId: String): Boolean = wakeDecisionMutex.withLock {
        confirmWakeProposalLocked(proposalId)
    }

    private suspend fun confirmWakeProposalLocked(proposalId: String): Boolean {
        val proposal = wakeProposalStore.find(proposalId) ?: return false
        if (proposal.status != WAKE_PROPOSAL_PENDING) return false
        val conversationId = runCatching { Uuid.parse(proposal.conversationId) }.getOrNull() ?: return false
        val settings = settingsStore.settingsFlow.first()
        val conversation = getConversationFlow(conversationId).value
        val assistant = settings.getAssistantById(conversation.assistantId) ?: settings.getCurrentAssistant()
        val schedule = when (proposal.type) {
            "once" -> WakeSchedule.OneShot(proposal.minutes, proposal.note)
            else -> WakeSchedule.Cycle(proposal.type, proposal.hour, proposal.minute, proposal.day, proposal.note)
        }
        if (!assistant.autonomousWake || assistant.isLongFormMode) {
            wakeProposalStore.resolve(proposalId, WAKE_PROPOSAL_IGNORED)
            postWakeDecisionNote(
                conversationId,
                "系统备注：${USER_ALIAS_TOKEN}确认了唤醒提议（事项：${proposal.note.take(60)}），" +
                    "但当前自主唤醒已关闭或处于长文模式，本次未生效。"
            )
            return false
        }
        val fireAt = scheduleConfirmedWake(conversationId, assistant, schedule) ?: return false
        wakeProposalStore.resolve(proposalId, WAKE_PROPOSAL_CONFIRMED, fireAt = fireAt)
        val label = proposal.copy(fireAt = fireAt).scheduleLabel()
        postWakeDecisionNote(
            conversationId,
            "系统备注：${USER_ALIAS_TOKEN}已确认唤醒设置（事项：${proposal.note.take(60)}，$label），已生效。" +
                "不要重复设置同一事项。"
        )
        Logging.log(TAG, "confirmWakeProposal: proposal=${proposal.id} note=${proposal.note} fireAt=$fireAt")
        return true
    }

    /** r496:用户忽略待确认提议 → 不排程，并回写隐藏备注告知助手别再重复提议 */
    suspend fun ignoreWakeProposal(proposalId: String): Boolean = wakeDecisionMutex.withLock {
        ignoreWakeProposalLocked(proposalId)
    }

    private suspend fun ignoreWakeProposalLocked(proposalId: String): Boolean {
        val proposal = wakeProposalStore.find(proposalId) ?: return false
        if (proposal.status != WAKE_PROPOSAL_PENDING) return false
        wakeProposalStore.resolve(proposalId, WAKE_PROPOSAL_IGNORED)
        val conversationId = runCatching { Uuid.parse(proposal.conversationId) }.getOrNull()
        if (conversationId != null) {
            postWakeDecisionNote(
                conversationId,
                "系统备注：${USER_ALIAS_TOKEN}忽略了这次唤醒提议（事项：${proposal.note.take(60)}），没有设置成功；" +
                    "不要再重复提议同一事项，也不要告诉${USER_ALIAS_TOKEN}已经设置。"
            )
        }
        Logging.log(TAG, "ignoreWakeProposal: proposal=${proposal.id} note=${proposal.note}")
        return true
    }

    /** r496:经用户确认后真正排程（一次性/循环），返回实际触发时间 */
    private suspend fun scheduleConfirmedWake(
        conversationId: Uuid,
        assistant: Assistant,
        schedule: WakeSchedule,
    ): Long? {
        val workManager = WorkManager.getInstance(context)
        val now = System.currentTimeMillis()
        return when (schedule) {
            is WakeSchedule.OneShot -> {
                val taskKey = taskKeyForSchedule(conversationId, schedule) ?: return null
                val replacedKeys = wakeRegistry.markCancelledExactNote(
                    conversationId.toString(),
                    schedule.note,
                    exceptTaskKey = taskKey,
                )
                replacedKeys.forEach { key ->
                    workManager.cancelUniqueWork("autonomous_wake_${conversationId}_$key")
                    activeWakeJobs[key]?.cancel()
                }
                if (replacedKeys.isNotEmpty()) {
                    Logging.log(TAG, "scheduleConfirmedWake: replaced ${replacedKeys.size} same-note wake(s): ${schedule.note}")
                }
                workManager.enqueueUniqueWork(
                    "autonomous_wake_${conversationId}_$taskKey",
                    ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<AutonomousWakeWorker>()
                        .setInitialDelay(schedule.minutes, TimeUnit.MINUTES)
                        .addTag(wakeConvTag(conversationId))
                        .addTag(wakeNoteTag(conversationId, schedule.note))
                        .setInputData(workDataOf(
                            AutonomousWakeWorker.KEY_CONVERSATION_ID to conversationId.toString(),
                            AutonomousWakeWorker.KEY_TASK_KEY to taskKey,
                            AutonomousWakeWorker.KEY_NOTE_TAG to wakeNoteTag(conversationId, schedule.note),
                            AutonomousWakeWorker.KEY_NOTE to schedule.note,
                            AutonomousWakeWorker.KEY_CREATED_AT to now,
                        ))
                        .build()
                )
                val fireAt = now + schedule.minutes * 60_000L
                wakeRegistry.record(
                    WakeRecord(
                        taskKey = taskKey,
                        conversationId = conversationId.toString(),
                        assistantId = assistant.id.toString(),
                        note = schedule.note,
                        type = "once",
                        fireAt = fireAt,
                        status = "PENDING",
                        createdAt = now,
                        updatedAt = now,
                    )
                )
                Logging.log(TAG, "scheduleConfirmedWake: one-shot in ${schedule.minutes} minutes (note=${schedule.note})")
                fireAt
            }
            is WakeSchedule.Cycle -> {
                val taskKey = taskKeyForSchedule(conversationId, schedule) ?: return null
                val replacedKeys = wakeRegistry.markCancelledExactNote(
                    conversationId.toString(),
                    schedule.note,
                    exceptTaskKey = taskKey,
                )
                replacedKeys.forEach { key ->
                    workManager.cancelUniqueWork("autonomous_wake_${conversationId}_$key")
                    activeWakeJobs[key]?.cancel()
                }
                if (replacedKeys.isNotEmpty()) {
                    Logging.log(TAG, "scheduleConfirmedWake: replaced ${replacedKeys.size} same-note cycle(s): ${schedule.note}")
                }
                val delay = nextCycleDelayMillis(schedule)
                workManager.enqueueUniqueWork(
                    "autonomous_wake_${conversationId}_$taskKey",
                    ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<AutonomousWakeWorker>()
                        .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                        .addTag(wakeConvTag(conversationId))
                        .addTag(wakeNoteTag(conversationId, schedule.note))
                        .setInputData(workDataOf(
                            AutonomousWakeWorker.KEY_CONVERSATION_ID to conversationId.toString(),
                            AutonomousWakeWorker.KEY_TASK_KEY to taskKey,
                            AutonomousWakeWorker.KEY_NOTE_TAG to wakeNoteTag(conversationId, schedule.note),
                            AutonomousWakeWorker.KEY_NOTE to schedule.note,
                            AutonomousWakeWorker.KEY_CREATED_AT to now,
                            AutonomousWakeWorker.KEY_CYCLE_SPEC to cycleSpecString(schedule),
                        ))
                        .build()
                )
                val fireAt = now + delay
                wakeRegistry.record(
                    WakeRecord(
                        taskKey = taskKey,
                        conversationId = conversationId.toString(),
                        assistantId = assistant.id.toString(),
                        note = schedule.note,
                        type = schedule.type,
                        fireAt = fireAt,
                        status = "PENDING",
                        createdAt = now,
                        updatedAt = now,
                    )
                )
                Logging.log(TAG, "scheduleConfirmedWake: cycle ${schedule.type} ${schedule.hour}:${schedule.minute} day=${schedule.day} scheduled (note=${schedule.note})")
                fireAt
            }
            is WakeSchedule.Cancel -> null
        }
    }

    /** 反馈回路：以系统身份写一条隐藏备注（isSynthetic，界面不显示），模型下轮可见后自行重试 */
    private suspend fun postWakeRejectionNote(conversationId: Uuid, reason: String) {
        val conversation = getConversationFlow(conversationId).value
        // 用户称呼按会话所属助手解析(优先助手下用户昵称,空了才用代词)
        val settings = settingsStore.settingsFlow.first()
        val assistant = settings.getAssistantById(conversation.assistantId)
            ?: settings.getCurrentAssistant()
        val alias = resolveUserAlias(assistant)
        // 避免重复备注：最后一条已是同类备注则跳过
        val lastText = conversation.currentMessages.lastOrNull()?.toText() ?: ""
        if (lastText.startsWith("系统备注：唤醒标记未被接受")) return
        val note = UIMessage.system(
            "系统备注：唤醒标记未被接受（$reason）。本次唤醒没有生效——" +
                "注意：5 分钟下限仅针对唤醒回复链里的接力任务，对话中直接设置不受此限制，1 分钟也可以；" +
                "请不要告诉${alias}已经设置成功；如${alias}确实需要提醒，请立即重新输出正确格式的 <wake .../> 标记重试，" +
                "重试成功前不要告诉${alias}已经设置成功。"
        ).copy(isSynthetic = true)
        val updated = conversation.copy(
            messageNodes = conversation.messageNodes + note.toMessageNode()
        )
        saveConversation(conversationId, updated)
        Logging.log(TAG, "postWakeRejectionNote: $reason")
    }

    /**
     * 空取消静默化（r464）：登记表没有命中任何待触发任务时，把原始 <wake cancel .../> 标记
     * 从最近这串助手消息里直接剥掉——界面上什么都不显示，也不留「没有找到待触发的唤醒」
     * 这类内部说明（那是系统管道话，不该给用户看）；模型侧由 postCancelMissNote 隐藏备注
     * 告知取消未命中，上下文照样能纠正。任务已触发(FIRED)/已被用户从台账取消/note 措辞
     * 不一致都会走到这里。
     */
    private suspend fun hideNoOpCancelTag(conversationId: Uuid, tag: String) {
        val conversation = getConversationFlow(conversationId).value
        val nodes = conversation.messageNodes.toMutableList()
        for (index in nodes.indices.reversed()) {
            val node = nodes[index]
            val message = node.messages.getOrNull(node.selectIndex) ?: break
            if (message.role != MessageRole.ASSISTANT) break
            val partIndex = message.parts.indexOfFirst { part ->
                part is UIMessagePart.Text && part.text.contains(tag)
            }
            if (partIndex < 0) continue
            val part = message.parts[partIndex] as UIMessagePart.Text
            val stripped = part.copy(text = part.text.replaceFirst(tag, ""))
            val newParts = message.parts.toMutableList()
            newParts[partIndex] = stripped
            // 剥掉标记后文本可能只剩空白：清掉空白文本部件；整条消息没内容了就连节点一起删
            val cleanedParts = newParts.filterNot { it is UIMessagePart.Text && it.text.isBlank() }
            if (cleanedParts.isEmpty()) {
                nodes.removeAt(index)
            } else {
                val newMessages = node.messages.toMutableList()
                newMessages[node.selectIndex] = message.copy(parts = cleanedParts)
                nodes[index] = node.copy(messages = newMessages)
            }
            saveConversation(conversationId, conversation.copy(messageNodes = nodes))
            Logging.log(TAG, "hideNoOpCancelTag: stripped no-op cancel marker")
            return
        }
        Logging.log(TAG, "hideNoOpCancelTag: marker not found: $tag")
    }

    /** 反馈回路：取消标记没命中任何待触发唤醒时回注隐藏备注，让模型核对真实列表再决定 */
    private suspend fun postCancelMissNote(conversationId: Uuid, note: String) {
        val conversation = getConversationFlow(conversationId).value
        val settings = settingsStore.settingsFlow.first()
        val assistant = settings.getAssistantById(conversation.assistantId)
            ?: settings.getCurrentAssistant()
        val alias = resolveUserAlias(assistant)
        val lastText = conversation.currentMessages.lastOrNull()?.toText() ?: ""
        if (lastText.startsWith("系统备注：取消标记没有命中")) return
        val message = UIMessage.system(
            "系统备注：取消标记没有命中任何待触发唤醒（note=${note.take(60)}）——" +
                "该事项可能已经触发过、已经被${alias}取消，或者 note 与登记时不一致。" +
                "界面已改成「没有找到待触发的唤醒」，请不要告诉${alias}已经取消成功；" +
                "需要核对时调用 query_wake_records 查看当前真实的待触发列表。"
        ).copy(isSynthetic = true)
        val updated = conversation.copy(
            messageNodes = conversation.messageNodes + message.toMessageNode()
        )
        saveConversation(conversationId, updated)
        Logging.log(TAG, "postCancelMissNote: no pending wake matched note=${note.take(60)}")
    }

    /** r463 反馈回路：本轮唤醒标记的处理结果回执（隐藏系统备注，界面不显示）。
     *  与拒绝备注对称：失败时告诉模型没生效，成功时也必须告诉模型已生效——
     *  否则模型只凭历史标记记忆状态，会反复设置/取消同一事项。同名回执只留最新一条。 */
    private suspend fun postWakeReceiptNote(conversationId: Uuid, actions: List<String>) {
        if (actions.isEmpty()) return
        val conversation = getConversationFlow(conversationId).value
        val note = UIMessage.system(
            "系统备注：本轮唤醒标记已被系统处理，以下为已生效的真实状态——\n" +
                actions.mapIndexed { i, a -> "${i + 1}. $a" }.joinToString("\n") +
                "\n不要对本轮已处理的事项重复安排或再次取消；完整待触发列表见【当前待触发唤醒】快照，要调整时按其中规则操作。"
        ).copy(isSynthetic = true)
        val cleaned = conversation.messageNodes.filterNot { node ->
            node.messages.size == 1 &&
                node.messages[0].isSynthetic &&
                node.messages[0].toText().startsWith("系统备注：本轮唤醒标记已被系统处理")
        }
        val updated = conversation.copy(messageNodes = cleaned + note.toMessageNode())
        saveConversation(conversationId, updated)
        Logging.log(TAG, "postWakeReceiptNote: ${actions.size} action(s)")
    }

    private fun cycleSpecString(cycle: WakeSchedule.Cycle): String =
        "${cycle.type}|${cycle.day}|${cycle.hour}|${cycle.minute}|${cycle.note}"

    private fun parseCycleSpec(spec: String): WakeSchedule.Cycle? {
        val parts = spec.split("|")
        if (parts.size < 4) return null
        return WakeSchedule.Cycle(
            type = parts[0],
            day = parts[1].toIntOrNull() ?: 0,
            hour = parts[2].toIntOrNull() ?: 0,
            minute = parts[3].toIntOrNull() ?: 0,
            note = parts.getOrElse(4) { "" },
        )
    }

    /**
     * 唤醒触发入口：注入隐藏触发消息生成一轮回复。
     * - 生成失败：重试策略=每个 1 分钟窗口最多 3 次，窗口耗尽推移到下一窗口；1 小时内无响应静默取消
     * - 循环任务：生成完成后若模型未输出新标记，自动续期下一次
     */
    fun triggerAutonomousWake(
        conversationId: Uuid,
        attempt: Int = 0,
        taskKey: String = "",
        noteTag: String = "",
        createdAt: Long = 0L,
        cycleSpec: String? = null,
        note: String = "",
    ) {
        appScope.launch {
            runCatching {
                // 修复取消竞态：任务已被用户取消（CANCELLED/FAILED 终态）时，直接终止本次触发，
                // 不再生成、不再排重试。此前取消后 20 秒内的在队重试 Worker 仍会跑一次，
                // 失败后 markRetrying 把状态改回「重试中」，导致取消永远被覆盖、重试链无法停止。
                if (taskKey.isNotBlank()) {
                    when (wakeRegistry.statusOf(taskKey)) {
                        "CANCELLED", "FAILED" -> {
                            Logging.log(TAG, "triggerAutonomousWake: task already cancelled/failed, abort retry chain")
                            return@launch
                        }
                    }
                }
                val exists = conversationRepo.getConversationById(conversationId)
                if (exists == null) {
                    // 会话已被删除，取消残留任务
                    WorkManager.getInstance(context)
                        .cancelAllWorkByTag(wakeConvTag(conversationId))
                    wakeRegistry.markAllCancelled(conversationId.toString())
                    return@launch
                }
                // 长文模式:唤醒整组收纳;已排程的残留任务直接取消,不再生成
                val wakeSettings = settingsStore.settingsFlow.first()
                val wakeAssistant = wakeSettings.getAssistantById(exists.assistantId)
                if (wakeAssistant == null || wakeAssistant.isLongFormMode) {
                    WorkManager.getInstance(context)
                        .cancelAllWorkByTag(wakeConvTag(conversationId))
                    wakeRegistry.markAllCancelled(conversationId.toString())
                    Logging.log(TAG, "triggerAutonomousWake: long-form mode, cancel wake tasks")
                    return@launch
                }
                // 每日唤醒上限（r429 接通设置，此前只有 UI 字段没有执行逻辑）：0=不限制。
                // 超限时本轮不生成：一次性任务标记放弃；循环任务续期到下一周期（任务不死，明天照常）
                if (wakeAssistant.wakeDailyLimit > 0) {
                    val firedToday = wakeRegistry
                        .list(assistantId = wakeAssistant.id.toString())
                        .count { it.status == "FIRED" && isSameLocalDay(it.updatedAt) }
                    if (firedToday >= wakeAssistant.wakeDailyLimit) {
                        Logging.log(TAG, "triggerAutonomousWake: daily wake limit reached ($firedToday/${wakeAssistant.wakeDailyLimit}), skip")
                        // r436:台账——被每日上限拦下也如实记录
                        wakeLedger.record(
                            subject = wakeAssistant.id.toString(), src = "唤醒上限", outcome = "被上限拦截",
                            note = resolveWakeNote(note, taskKey).ifBlank { noteTag }.ifBlank { "唤醒事项" },
                            detail = "今日已触发 $firedToday/${wakeAssistant.wakeDailyLimit}",
                        )
                        if (cycleSpec != null) {
                            val cycle = parseCycleSpec(cycleSpec)
                            if (cycle != null) {
                                val delay = nextCycleDelayMillis(cycle)
                                val nextFireAt = System.currentTimeMillis() + delay
                                // r496:取消是终态——已被用户取消的循环任务不再续期
                                if (taskKey.isBlank() || wakeRegistry.markPending(taskKey, nextFireAt)) {
                                    WorkManager.getInstance(context).enqueueUniqueWork(
                                        "autonomous_wake_${conversationId}_${taskKey}",
                                        ExistingWorkPolicy.REPLACE,
                                        OneTimeWorkRequestBuilder<AutonomousWakeWorker>()
                                            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                                            .addTag(wakeConvTag(conversationId))
                                            .addTag(noteTag)
                                            .setInputData(workDataOf(
                                                AutonomousWakeWorker.KEY_CONVERSATION_ID to conversationId.toString(),
                                                AutonomousWakeWorker.KEY_TASK_KEY to taskKey,
                                                AutonomousWakeWorker.KEY_NOTE_TAG to noteTag,
                                                AutonomousWakeWorker.KEY_NOTE to note,
                                                AutonomousWakeWorker.KEY_CREATED_AT to System.currentTimeMillis(),
                                                AutonomousWakeWorker.KEY_CYCLE_SPEC to cycleSpecString(cycle),
                                            ))
                                            .build()
                                    )
                                } else {
                                    Logging.log(TAG, "triggerAutonomousWake: daily-limit renewal skipped (task cancelled/failed)")
                                }
                            }
                        } else if (taskKey.isNotBlank()) {
                            wakeRegistry.markFailed(taskKey)
                        }
                        return@launch
                    }
                }
                // 官方串行模式：唤醒生成注册为会话生成任务（join 接力在位生成，不并发覆盖）
                // 修复：之前裸调 handleMessageComplete 未注册生成任务，唤醒生成期间 isGenerating=false，
                // 用户消息并发生成与唤醒生成互相用旧快照覆盖（唤醒后消息全丢、界面回滚的根因）
                val session = sessionManager.getOrCreate(conversationId)
                val previousJob = session.getJob()
                var preAttemptCount = -1
                var generationFailed = false
                // r495:触发前消息 id 快照——唤醒回复里的标记只解析本轮新生成的消息
                var preWakeMessageIds: Set<Uuid> = emptySet()
                val job = launchGenerationJob(
                    conversationId = conversationId,
                    keepAliveInBackground = true,
                ) {
                    try {
                        previousJob?.join()
                        initializeConversation(conversationId)
                        // 方案A：记录本轮尝试前的节点边界，失败时精确回滚本轮残缺回复
                        preAttemptCount = getConversationFlow(conversationId).value.messageNodes.size
                        preWakeMessageIds = getConversationFlow(conversationId).value.currentMessages.map { it.id }.toSet()
                        Log.i(TAG, "triggerAutonomousWake: firing for $conversationId (attempt $attempt)")
                        // r436:台账——唤醒事项触发(成功与否见后续条目)
                        wakeLedger.record(
                            subject = exists.assistantId.toString(), src = "唤醒事项", outcome = "触发",
                            note = resolveWakeNote(note, taskKey).ifBlank { noteTag }.ifBlank { "定时唤醒" },
                            detail = if (attempt > 0) "第 $attempt 次尝试" else "",
                        )
                        // r495:本轮标记解析交给这里(deferWakeScheduleToCaller),生成结束处不再并发解析
                        val ok = handleMessageComplete(
                            conversationId,
                            hiddenInput = buildWakeTriggerMessage(noteTag, note, taskKey),
                            deferWakeScheduleToCaller = true,
                        )
                        if (!ok) {
                            // 生成失败：抛出让重试链接管（20秒x15次一波，波间15分钟，共4波60次）
                            // "从一开始就失败/空回复/仅思考或工具调用而无可见文字"会走到这里；
                            // 尾部截断但已有可见文字的轮次已在 handleMessageComplete 里保留并视为成功
                            generationFailed = true
                            throw IllegalStateException("唤醒生成失败（API流被截断或请求出错）")
                        }
                        // r496:取消终态屏障——生成期间被台账取消时，丢弃本轮并回滚，不标记触发/不续期
                        if (taskKey.isNotBlank() && wakeRegistry.statusOf(taskKey) == "CANCELLED") {
                            Logging.log(TAG, "triggerAutonomousWake: cancelled during generation, rollback")
                            rollbackWakeAttempt(conversationId, preAttemptCount)
                            return@launchGenerationJob
                        }
                        val firedOk = if (taskKey.isBlank()) true else wakeRegistry.markFired(taskKey)
                        if (!firedOk && taskKey.isNotBlank()) {
                            Logging.log(TAG, "triggerAutonomousWake: task terminal before markFired, rollback")
                            rollbackWakeAttempt(conversationId, preAttemptCount)
                            return@launchGenerationJob
                        }
                        // r438:台账——唤醒事项醒来后选择聊天(统一行为口径)
                        wakeLedger.record(
                            subject = exists.assistantId.toString(), src = "唤醒事项", outcome = "选择聊天",
                            note = resolveWakeNote(note, taskKey).ifBlank { noteTag }.ifBlank { "定时唤醒" },
                        )
                        // r495:唤醒轮的标记解析只在这里做一次,且放在 markFired 之后——刚触发的同名一次性
                        // 事项此刻已是 FIRED,会被「刚完成不接力」防线如实拦下。只看本轮新生成的消息:
                        // 历史回复与接力提示里的旧标记不再被重扫,循环不再自我复制(此前每轮解析两遍:3→15→63)
                        // 解析阶段的落库/排程异常不能被当成「生成失败」——否则会进重试链把这一轮回复重新生成一遍
                        val outcome = try {
                            handleWakeSchedule(
                                conversationId,
                                fromWake = true,
                                excludeIds = preWakeMessageIds,
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Logging.log(TAG, "triggerAutonomousWake: wake marker handling failed: $e")
                            WakeOutcome.NONE
                        }
                        // 循环任务续期：模型输出了新标记则用新的；没输出则按原周期续期（不会中断）
                        if (cycleSpec != null) {
                            val cycle = parseCycleSpec(cycleSpec)
                            if (cycle != null) {
                                // 防线3：回复里模型只加了一次性接力（没改这个周期本身）→ 原周期照常续期；
                                // 只有显式取消、或同事项重新定了周期，才不自动续期
                                val tookOverCycle = run {
                                    val trailing = buildString {
                                        val msgs = getConversationFlow(conversationId).value.currentMessages
                                        for (msg in msgs.reversed()) {
                                            if (msg.role != MessageRole.ASSISTANT || msg.id in preWakeMessageIds) break
                                            // 系统落的接力提示不是模型输出
                                            if (msg.isWakeHandoffNotice()) continue
                                            if (msg.parts.any { it is UIMessagePart.Tool || it is UIMessagePart.ServerTool }) break
                                            insert(0, msg.toText())
                                            insert(0, "\n")
                                        }
                                    }
                                    WAKE_TAG.findAll(trailing).any {
                                        it.value.contains("every=") && it.value.contains(cycle.note)
                                    }
                                }
                                if (outcome == WakeOutcome.NONE ||
                                    outcome == WakeOutcome.PROPOSED ||
                                    (outcome == WakeOutcome.SCHEDULED && !tookOverCycle)
                                ) {
                                    val delay = nextCycleDelayMillis(cycle)
                                    val nextFireAt = System.currentTimeMillis() + delay
                                    // r496:取消是终态——先复核并写回 PENDING，被取消则不再入队
                                    if (taskKey.isBlank() || wakeRegistry.markPending(taskKey, nextFireAt)) {
                                        WorkManager.getInstance(context).enqueueUniqueWork(
                                            "autonomous_wake_${conversationId}_${taskKey}",
                                            ExistingWorkPolicy.REPLACE,
                                            OneTimeWorkRequestBuilder<AutonomousWakeWorker>()
                                                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                                                .addTag(wakeConvTag(conversationId))
                                                .addTag(noteTag)
                                                .setInputData(workDataOf(
                                                    AutonomousWakeWorker.KEY_CONVERSATION_ID to conversationId.toString(),
                                                    AutonomousWakeWorker.KEY_TASK_KEY to taskKey,
                                                    AutonomousWakeWorker.KEY_NOTE_TAG to noteTag,
                                                    AutonomousWakeWorker.KEY_NOTE to note,
                                                    AutonomousWakeWorker.KEY_CREATED_AT to System.currentTimeMillis(),
                                                    AutonomousWakeWorker.KEY_CYCLE_SPEC to cycleSpecString(cycle),
                                                ))
                                                .build()
                                        )
                                        // 循环续期后重新置为待触发（fireAt=下次触发时间），避免整天显示"已触发"
                                        Logging.log(TAG, "triggerAutonomousWake: cycle renewed (no new marker)")
                                    } else {
                                        Logging.log(TAG, "triggerAutonomousWake: cycle renewal skipped (task cancelled/failed)")
                                    }
                                }
                            }
                        }
                    } catch (e: Exception) {
                        // 取消异常（用户手动打断 / 系统强停任务）：放行，不进失败链。
                        // 此前把取消也当失败处理，会在已取消的协程上继续排程与服务操作 → native 崩溃。
                        // 语义：被叫停即终止，标记已放弃，不排重试。
                        if (e is CancellationException) {
                            withContext(NonCancellable) {
                                val cancelledByUser = taskKey.isNotBlank() && wakeRegistry.statusOf(taskKey) == "CANCELLED"
                                // r496:取消终态——回滚本轮残缺消息；用户取消时保持 CANCELLED 并跳过失败台账
                                rollbackWakeAttempt(conversationId, preAttemptCount)
                                if (cancelledByUser) {
                                    Logging.log(TAG, "triggerAutonomousWake: cancelled by user, rolled back (terminal state kept)")
                                } else {
                                    Logging.log(TAG, "triggerAutonomousWake: cancelled (user stop or system kill), marking abandoned")
                                    wakeRegistry.markFailed(taskKey)
                                    // r436:台账——被叫停即终止
                                    wakeLedger.record(
                                        subject = exists.assistantId.toString(), src = "唤醒事项", outcome = "失败放弃",
                                        note = resolveWakeNote(note, taskKey).ifBlank { noteTag }.ifBlank { "定时唤醒" },
                                        detail = "被取消(用户停止或系统终止)",
                                    )
                                }
                            }
                        } else {
                        e.printStackTrace()
                        Logging.log(TAG, "triggerAutonomousWake: attempt $attempt failed: $e")
                        // 方案A失败回滚：精确截回本轮尝试前的边界，聊天里不留半截残缺回复
                        // （仅限生成阶段失败；排程/续期阶段的异常不动聊天内容）
                                if (generationFailed && preAttemptCount >= 0) {
                                    rollbackWakeAttempt(conversationId, preAttemptCount)
                                }
                        // r496:失败处理期间被用户取消 → 终止，不进重试/续期
                        if (taskKey.isNotBlank() && wakeRegistry.statusOf(taskKey) == "CANCELLED") {
                            Logging.log(TAG, "triggerAutonomousWake: cancelled during failure handling, abort")
                            return@launchGenerationJob
                        }
                        // 重试策略（定制）：每20秒重试一次（1分钟3次），连续5分钟（15次）为一波；
                        // 一波全失败→15分钟后再来一波（同样15次），共4波=60次重试，耗尽才标记放弃
                        if (attempt >= 60) {
                            Logging.log(TAG, "triggerAutonomousWake: 60 retries exhausted")
                            if (cycleSpec != null) {
                                // 循环任务：放弃本轮但续期到下一周期（明天照常再试，任务不死）
                                val cycle = parseCycleSpec(cycleSpec)
                                if (cycle != null) {
                                    val delay = nextCycleDelayMillis(cycle)
                                    val nextFireAt = System.currentTimeMillis() + delay
                                    if (taskKey.isBlank() || wakeRegistry.markPending(taskKey, nextFireAt)) {
                                        WorkManager.getInstance(context).enqueueUniqueWork(
                                            "autonomous_wake_${conversationId}_${taskKey}",
                                            ExistingWorkPolicy.REPLACE,
                                            OneTimeWorkRequestBuilder<AutonomousWakeWorker>()
                                                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                                                .addTag(wakeConvTag(conversationId))
                                                .addTag(noteTag)
                                                .setInputData(workDataOf(
                                                    AutonomousWakeWorker.KEY_CONVERSATION_ID to conversationId.toString(),
                                                    AutonomousWakeWorker.KEY_TASK_KEY to taskKey,
                                                    AutonomousWakeWorker.KEY_NOTE_TAG to noteTag,
                                                    AutonomousWakeWorker.KEY_NOTE to note,
                                                    AutonomousWakeWorker.KEY_CREATED_AT to System.currentTimeMillis(),
                                                    AutonomousWakeWorker.KEY_CYCLE_SPEC to cycleSpecString(cycle),
                                                ))
                                                .build()
                                        )
                                        Logging.log(TAG, "triggerAutonomousWake: cycle survived retries, renewed for next cycle")
                                    } else {
                                        Logging.log(TAG, "triggerAutonomousWake: cycle cancelled during retries, not renewed")
                                    }
                                    return@launchGenerationJob
                                }
                            }
                            // 一次性任务：重试耗尽，标记放弃（已取消则不再覆盖终态/记账）
                            val markedAbandoned = if (taskKey.isBlank()) true else wakeRegistry.markFailed(taskKey)
                            if (markedAbandoned) {
                                // r436:台账——重试耗尽放弃
                                wakeLedger.record(
                                    subject = exists.assistantId.toString(), src = "唤醒事项", outcome = "失败放弃",
                                    note = resolveWakeNote(note, taskKey).ifBlank { noteTag }.ifBlank { "定时唤醒" },
                                    detail = "重试 60 次耗尽",
                                )
                            }
                            return@launchGenerationJob
                        }
                        // 进入重试：登记表标记 RETRYING（胶囊面板可见）；已取消则终止重试链
                        if (taskKey.isNotBlank() && !wakeRegistry.markRetrying(taskKey)) {
                            Logging.log(TAG, "triggerAutonomousWake: task cancelled before retry, abort chain")
                            return@launchGenerationJob
                        }
                        // r436:台账——进入重试链
                        wakeLedger.record(
                            subject = exists.assistantId.toString(), src = "唤醒事项", outcome = "失败重试",
                            note = resolveWakeNote(note, taskKey).ifBlank { noteTag }.ifBlank { "定时唤醒" },
                            detail = "第 $attempt 次失败,进入重试",
                        )
                        val next = attempt + 1
                        val delaySeconds = when {
                            next <= 15 -> 20L
                            next % 15 == 1 -> 15L * 60L
                            else -> 20L
                        }
                        val inputData = if (cycleSpec != null) {
                            workDataOf(
                                AutonomousWakeWorker.KEY_CONVERSATION_ID to conversationId.toString(),
                                AutonomousWakeWorker.KEY_TASK_KEY to taskKey,
                                AutonomousWakeWorker.KEY_NOTE_TAG to noteTag,
                                AutonomousWakeWorker.KEY_NOTE to note,
                                AutonomousWakeWorker.KEY_CREATED_AT to createdAt,
                                AutonomousWakeWorker.KEY_ATTEMPT to (attempt + 1),
                                AutonomousWakeWorker.KEY_FIRE_AT to System.currentTimeMillis() + delaySeconds * 1000L,
                                AutonomousWakeWorker.KEY_CYCLE_SPEC to cycleSpec,
                            )
                        } else {
                            workDataOf(
                                AutonomousWakeWorker.KEY_CONVERSATION_ID to conversationId.toString(),
                                AutonomousWakeWorker.KEY_TASK_KEY to taskKey,
                                AutonomousWakeWorker.KEY_NOTE_TAG to noteTag,
                                AutonomousWakeWorker.KEY_NOTE to note,
                                AutonomousWakeWorker.KEY_CREATED_AT to createdAt,
                                AutonomousWakeWorker.KEY_ATTEMPT to (attempt + 1),
                                AutonomousWakeWorker.KEY_FIRE_AT to System.currentTimeMillis() + delaySeconds * 1000L,
                            )
                        }
                        // r173 修复：不再用 expedited 任务——expedited 依赖 WorkManager 的
                        // 前台服务机制（SystemForegroundService），app 在后台时启动会被
                        // Android 12+/15 的 FGS 限制拒绝，且异常从 service 回调抛出（任何
                        // runCatching 拦不住）→ 进程崩溃。r172 落盘日志已实锤该路径。
                        // 全部改用常规延迟任务：20 秒波内精度足够，代价是任务有 1~3 秒调度延迟。
                        val builder = OneTimeWorkRequestBuilder<AutonomousWakeWorker>()
                        builder.setInitialDelay(delaySeconds, TimeUnit.SECONDS)
                        builder
                            .addTag(wakeConvTag(conversationId))
                            .setInputData(inputData)
                        if (noteTag.isNotBlank()) builder.addTag(noteTag)
                        WorkManager.getInstance(context).enqueueUniqueWork(
                            if (taskKey.isBlank()) "autonomous_wake_${conversationId}_retry_$attempt"
                            else "autonomous_wake_${conversationId}_$taskKey",
                            ExistingWorkPolicy.REPLACE,
                            builder.build()
                        )
                        }
                    }
                }
                if (taskKey.isNotBlank()) {
                    activeWakeJobs[taskKey] = job
                    job.invokeOnCompletion { activeWakeJobs.remove(taskKey, job) }
                }
                session.setJob(job, cancelPrevious = false)
            }.onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                it.printStackTrace()
                Logging.log(TAG, "triggerAutonomousWake: setup failed: $it")
            }
        }
    }

    private val wakeRegistry: WakeRegistry by lazy {
        WakeRegistry(File(context.filesDir, "wake_records.json"))
    }

    /** r496:正在执行的唤醒生成任务（taskKey → Job），供台账取消时精确终止在途生成 */
    private val activeWakeJobs = java.util.concurrent.ConcurrentHashMap<String, Job>()

    /** r496:确认/忽略提议时串行化 saveConversation，避免弹窗批量操作并发覆盖会话 */
    private val wakeDecisionMutex = Mutex()

    /** r496:回滚一轮失败的唤醒尝试，把本轮追加的消息节点截回尝试前边界 */
    private suspend fun rollbackWakeAttempt(conversationId: Uuid, preAttemptCount: Int) {
        if (preAttemptCount < 0) return
        runCatching {
            val conv = getConversationFlow(conversationId).value
            if (conv.messageNodes.size > preAttemptCount) {
                saveConversation(conversationId, conv.copy(
                    messageNodes = conv.messageNodes.subList(0, preAttemptCount)
                ))
            }
        }.onFailure {
            Logging.log(TAG, "rollbackWakeAttempt failed: $it")
        }
    }

    private fun buildWakeTriggerMessage(noteTag: String, note: String, taskKey: String): UIMessage {
        // 唤醒触发消息带上当初安排的事项(note 原文)，模型才知道自己被什么唤醒。
        // r195 曾传过 noteTag(「wake_note_+MD5」标签串)——模型看到的是乱码；现在只传原文,
        // 旧任务(重试链等没带 KEY_NOTE 的路径)按 taskKey 从注册表兜底查。
        val resolvedNote = note.ifBlank {
            taskKey.takeIf { it.isNotBlank() }?.let { key ->
                runCatching {
                    wakeRegistry.list().firstOrNull { it.taskKey == key }?.note
                }.getOrNull()
            }.orEmpty()
        }
        val base = if (resolvedNote.isNotBlank()) {
            "$WAKE_TRIGGER_PROMPT\n\n本次唤醒对应的事项：$resolvedNote（这是你当初安排唤醒时写下的 note，按它执行）"
        } else {
            WAKE_TRIGGER_PROMPT
        }
        // r424: 唤醒轮补一行当前时间——TA 要知道「现在几点」才能判断此刻该不该开口,
        // 也才能核对循环任务(每天几点那次)离下一次还有多久;此前唤醒提示词里没有任何时间来源
        val prompt = nowTimeLine().takeIf { it.isNotBlank() }?.let { "$base\n\n$it" } ?: base
        // 唤醒触发改为系统角色注入：提示应由系统发给模型，而不是以用户身份发出
        return UIMessage.system(prompt = prompt).copy(isSynthetic = true)
    }

    /**
     * r424: 时间感知注入——模型在普通聊天里没有任何「现在几点」的可靠来源
     * (messageTemplate 默认「{{ message }}」不带时间,唤醒/系统提示词也不含时间),
     * 用户反馈「模型不知道我发消息的时间」、绝对时间点的唤醒安排也排不准。
     * 统一用这一行注入本地当前时间:
     * - 普通聊天:拼进尾部状态块的最后一行,紧挨结尾的用户消息(注意力最强的位置),
     *   且该块本就每轮变化,不额外破坏 DeepSeek 前缀缓存;
     * - 唤醒触发轮:拼进 WAKE_TRIGGER_PROMPT 尾部。
     */
    private fun nowTimeLine(): String = runCatching {
        val now = java.time.ZonedDateTime.now()
        val d = now.toLocalDate()
        val weekday = d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.CHINESE)
        val hm = java.time.format.DateTimeFormatter.ofPattern("HH:mm").format(now)
        "【现在】本地时间：${d.year}年${d.monthValue}月${d.dayOfMonth}日 $weekday $hm。" +
            "以此为准理解「现在/今天/刚才/今晚/明天」等时间词；" +
            "对话中每条消息旁若标注了时间，那是该消息的发送时间，最后一条用户消息的发送时间就是「现在」。"
    }.getOrNull() ?: ""

    // ---- 社交通知：用户在发现页的新动态，后台提醒助手 ----

    /**
     * 用户发布了朋友圈/心情打卡/心里话(或评论了助手的内容)时,后台唤醒一次生成:
     * 助手可以选择用 moments_interact/mood_interact/secrets_read 等工具互动,
     * 也可以保持安静——本轮允许"只调工具不输出文字",不进重试链,不落任何可见消息。
     */
    fun triggerSocialNotify(conversationId: Uuid, summary: String) {
        appScope.launch {
            runCatching {
                if (conversationRepo.getConversationById(conversationId) == null) {
                    Logging.log(TAG, "triggerSocialNotify: conversation $conversationId not found, skip")
                    return@launch
                }
                val session = sessionManager.getOrCreate(conversationId)
                val previousJob = session.getJob()
                val job = launchGenerationJob(
                    conversationId = conversationId,
                    keepAliveInBackground = true,
                ) {
                    previousJob?.join()
                    initializeConversation(conversationId)
                    val hidden = UIMessage.system(
                        prompt = SOCIAL_NOTIFY_PROMPT + "\n\n本次动态：$summary"
                    ).copy(isSynthetic = true)
                    Logging.log(TAG, "triggerSocialNotify: firing for $conversationId")
                    handleMessageComplete(
                        conversationId,
                        hiddenInput = hidden,
                        requireVisibleReply = false,
                    )
                }
                session.setJob(job, cancelPrevious = false)
            }.onFailure {
                Logging.log(TAG, "triggerSocialNotify failed: $it")
                Logging.log(TAG, it.stackTraceToString())
            }
        }
    }

    // ---- 「我的世界」通知：用户在世界页的交互,后台提醒助手 ----

    /**
     * 用户在世界页有交互(碎碎念/留灯/花园/宠物)时,后台唤醒一次生成。
     * 具体动作明细由 handleMessageComplete 里的 worldNoticePrompt 注入(本通知只报事实),
     * 助手可以用 world_read 看细节、world_write 回应,也可以保持安静不说话。
     */
    fun triggerWorldNotify(conversationId: Uuid, summary: String) {
        appScope.launch {
            runCatching {
                if (conversationRepo.getConversationById(conversationId) == null) {
                    Logging.log(TAG, "triggerWorldNotify: conversation $conversationId not found, skip")
                    return@launch
                }
                val session = sessionManager.getOrCreate(conversationId)
                val previousJob = session.getJob()
                val job = launchGenerationJob(
                    conversationId = conversationId,
                    keepAliveInBackground = true,
                ) {
                    previousJob?.join()
                    initializeConversation(conversationId)
                    val hidden = UIMessage.system(
                        prompt = WORLD_NOTIFY_PROMPT + "\n\n本次动作：$summary"
                    ).copy(isSynthetic = true)
                    Logging.log(TAG, "triggerWorldNotify: firing for $conversationId")
                    handleMessageComplete(
                        conversationId,
                        hiddenInput = hidden,
                        requireVisibleReply = false,
                    )
                }
                session.setJob(job, cancelPrevious = false)
            }.onFailure {
                Logging.log(TAG, "triggerWorldNotify failed: $it")
                Logging.log(TAG, it.stackTraceToString())
            }
        }
    }

    // ---- 预约信送达通知：用户写给 TA 的信到点,后台提醒 TA 读信 ----

    /**
     * 用户写给 TA 的预约信到送达时间时,按信所属助手后台唤醒一次生成。
     * 隐藏提示里只给 letter id,正文由 read_letter 工具读取(到点前拆不开);
     * TA 可以读信后回一封/在聊天里说一句,也可以保持安静。
     */
    fun triggerLetterNotify(conversationId: Uuid, letterId: Long) {
        appScope.launch {
            runCatching {
                if (conversationRepo.getConversationById(conversationId) == null) {
                    Logging.log(TAG, "triggerLetterNotify: conversation $conversationId not found, skip")
                    return@launch
                }
                val session = sessionManager.getOrCreate(conversationId)
                val previousJob = session.getJob()
                val job = launchGenerationJob(
                    conversationId = conversationId,
                    keepAliveInBackground = true,
                ) {
                    previousJob?.join()
                    initializeConversation(conversationId)
                    val hidden = UIMessage.system(
                        prompt = LETTER_NOTIFY_PROMPT + "\n\n本次送达的信件 id：$letterId"
                    ).copy(isSynthetic = true)
                    Logging.log(TAG, "triggerLetterNotify: firing for $conversationId letter=$letterId")
                    handleMessageComplete(
                        conversationId,
                        hiddenInput = hidden,
                        requireVisibleReply = false,
                    )
                }
                session.setJob(job, cancelPrevious = false)
            }.onFailure {
                Logging.log(TAG, "triggerLetterNotify failed: $it")
                Logging.log(TAG, it.stackTraceToString())
            }
        }
    }

    // ---- 通话生命周期告知(用户已授权 TA 知晓拨打/接听/挂断) ----

    /**
     * 通话结束事实告知:
     * - 落一条隐藏合成备注(isSynthetic,聊天页不显示,模型每轮可见),TA 从此一直知晓这通电话
     * - 触发一轮可选回应生成(requireVisibleReply=false):说或不说由 TA 自己定,不预设内容
     */
    fun notifyCallEnded(
        conversationId: Uuid,
        initiatedByAssistant: Boolean,
        answered: Boolean,
        durationSec: Long,
        rounds: Int,
        endedByAssistant: Boolean,
    ) {
        appScope.launch {
            runCatching {
                if (conversationRepo.getConversationById(conversationId) == null) {
                    Logging.log(TAG, "notifyCallEnded: conversation $conversationId not found, skip")
                    return@launch
                }
                val session = sessionManager.getOrCreate(conversationId)
                val previousJob = session.getJob()
                val job = launchGenerationJob(
                    conversationId = conversationId,
                    keepAliveInBackground = true,
                ) {
                    previousJob?.join()
                    initializeConversation(conversationId)
                    // 用户称呼按本会话所属助手解析(助手下用户昵称优先,空了才用代词)
                    val settings = settingsStore.settingsFlow.first()
                    val conv = getConversationFlow(conversationId).value
                    val callAssistant = settings.getAssistantById(conv.assistantId)
                        ?: settings.getCurrentAssistant()
                    val alias = resolveUserAlias(callAssistant)
                    val fact = buildString {
                        if (!answered) {
                            append("你主动打给${alias},但${alias}没有接听(拒接或没来得及打开)。")
                        } else {
                            if (initiatedByAssistant) append("你主动打给${alias},${alias}接听了。")
                            else append("${alias}给你拨打了电话。")
                            if (rounds > 0) append("通话${formatCallDuration(durationSec)},约 $rounds 轮对话。")
                            else append("通话${formatCallDuration(durationSec)},基本没说上话。")
                            append(if (endedByAssistant) "你主动挂断了电话。" else "${alias}挂断了电话。")
                        }
                    }
                    // 事实落库:隐藏备注,后续所有轮次模型可见
                    val conversation = getConversationFlow(conversationId).value
                    val note = UIMessage.system("系统备注：通话记录——$fact").copy(isSynthetic = true)
                    saveConversation(
                        conversationId,
                        conversation.copy(messageNodes = conversation.messageNodes + note.toMessageNode()),
                    )
                    Logging.log(TAG, "notifyCallEnded: $fact")
                    // 可选回应:不预设内容,想说就说,不想说可以沉默
                    val hidden = UIMessage.system(
                        "[通话通知] 刚刚结束的通话:$fact " +
                            "这是系统通知,不是${alias}发来的消息。你可以自然地发一条消息回应(像刚挂了电话想说的那句),也可以什么都不发;" +
                            "不要编造通话里没发生的内容,不要复述本通知。"
                    ).copy(isSynthetic = true)
                    handleMessageComplete(conversationId, hiddenInput = hidden, requireVisibleReply = false)
                }
                session.setJob(job, cancelPrevious = false)
                // 通话摘要进时间轴(fastModel 后台生成,失败静默;按 call_id 去重,每通电话只摘要一次)
                if (answered && rounds > 0) {
                    summarizeCallForTimeline(conversationId)
                }
            }.onFailure {
                Logging.log(TAG, "notifyCallEnded failed: $it")
                Logging.log(TAG, it.stackTraceToString())
            }
        }
    }

    /** 来电被拒接/超时未接:按助手定位会话,告知 TA 没打通 */
    fun notifyCallDeclined(assistantId: String?) {
        appScope.launch {
            runCatching {
                val settings = settingsStore.settingsFlow.first()
                val assistant = assistantId?.let { aid ->
                    settings.assistants.firstOrNull { it.id.toString() == aid }
                } ?: settings.getCurrentAssistant()
                val convId = pickConversationForAssistant(assistant.id) ?: return@launch
                notifyCallEnded(
                    conversationId = convId,
                    initiatedByAssistant = true,
                    answered = false,
                    durationSec = 0,
                    rounds = 0,
                    endedByAssistant = false,
                )
            }.onFailure {
                Logging.log(TAG, "notifyCallDeclined failed: $it")
            }
        }
    }

    /**
     * 通话摘要进时间轴:取本通电话(按 call_id 元数据圈定轮次)交给 fastModel 提炼,
     * 首行=一句话标题,其余=2-3 句摘要(聊了什么/提到的事/约定);落 timeline_events(type=call)。
     * ref_id=call_id 去重保证每通电话只摘要一次;失败静默(不出卡,不影响通话收纳卡)。
     */
    private fun summarizeCallForTimeline(conversationId: Uuid) {
        appScope.launch(Dispatchers.IO) {
            runCatching {
                val conversation = conversationRepo.getConversationById(conversationId) ?: return@launch
                // 本通电话的 call_id:用户消息 voice_call 元数据,取最新一条
                val callId = conversation.currentMessages
                    .filter { it.role == MessageRole.USER }
                    .mapNotNull { m ->
                        m.parts.filterIsInstance<UIMessagePart.Text>().firstNotNullOfOrNull {
                            (it.metadata?.get("call_id") as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
                        }
                    }
                    .lastOrNull() ?: return@launch
                // 去重:同一通电话不重复摘要
                if (timelineEventDAO.getByRefId(callId) != null) return@launch
                // 本通电话的全部轮次(用户与 TA 的消息都带同一 call_id)
                val turns = conversation.currentMessages.filter { m ->
                    m.parts.filterIsInstance<UIMessagePart.Text>().any {
                        (it.metadata?.get("call_id") as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull == callId
                    }
                }
                if (turns.isEmpty()) return@launch
                val settings = settingsStore.settingsFlow.first()
                // 转写说话人用真实称呼(助手名+用户昵称),不用「用户/TA」泛称——模型会照抄进摘要(r273验收反馈)
                val callAssistant = settings.assistants.firstOrNull { it.id == conversation.assistantId }
                val speakerAssistant = callAssistant?.name?.takeIf { it.isNotBlank() } ?: "TA"
                val speakerUser = callAssistant?.userNickname?.takeIf { it.isNotBlank() } ?: "TA"
                val transcript = turns.joinToString("\n") { m ->
                    val role = if (m.role == MessageRole.USER) speakerUser else speakerAssistant
                    "$role: " + stripChatControlMarkers(m.toText()).take(300)
                }.take(4000)
                val model = settings.findModelById(settings.fastModelId) ?: return@launch
                val provider = model.findProvider(settings.providers) ?: return@launch
                val providerHandler = providerManager.getProviderByType(provider)
                val result = providerHandler.generateText(
                    providerSetting = provider,
                    messages = listOf(
                        UIMessage.user(
                            prompt = "下面是一通电话的对话记录。请生成通话摘要,严格按此格式输出:\n" +
                                "第一行:一句话标题(不超过15个字,不要标点符号)\n" +
                                "之后:2-3句摘要,概括聊了什么、提到的事、达成的约定;中文,自然口语,不要客套。\n" +
                                "记录中说话人已用真实称呼($speakerUser 与 $speakerAssistant)标注,摘要里也用这些称呼指代他们,禁止用「用户」这类泛称。\n\n" +
                                "<record>\n$transcript\n</record>"
                        )
                    ),
                    params = backgroundTextGenerationParams(model, conversationId, settings.fastModelReasoningLevel),
                )
                val text = stripChatControlMarkers(result.message.toText()).trim()
                val lines = text.lines().filter { it.isNotBlank() }
                if (lines.isEmpty()) return@launch
                val title = lines.first().take(20)
                val content = lines.drop(1).joinToString("\n").ifBlank { title }
                val now = System.currentTimeMillis()
                val zoned = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault())
                timelineEventDAO.insert(
                    TimelineEventEntity(
                        eventDate = zoned.toLocalDate().toString(),
                        eventTime = "%02d:%02d".format(zoned.hour, zoned.minute),
                        title = title,
                        content = content,
                        type = "call",
                        author = "user",
                        conversationId = conversationId.toString(),
                        refId = callId,
                        createdAt = now,
                    )
                )
                Logging.log(TAG, "summarizeCallForTimeline: saved call summary ($callId)")
            }.onFailure {
                Logging.log(TAG, "summarizeCallForTimeline failed: $it")
            }
        }
    }

    /** 按助手挑会话:上次打开的会话(须属于该助手)→ 该助手最近会话;与 VoiceCallSessionManager/SocialNotify 同策略 */
    private suspend fun pickConversationForAssistant(assistantId: Uuid): Uuid? {
        val lastId = context.readStringPreference("lastConversationId", null)
        if (lastId != null) {
            runCatching {
                val uuid = Uuid.parse(lastId)
                val conv = conversationRepo.getConversationById(uuid)
                if (conv?.assistantId == assistantId) return uuid
            }
        }
        return conversationRepo.getRecentConversations(assistantId, 1).firstOrNull()?.id
    }

    private fun formatCallDuration(sec: Long): String = when {
        sec < 60 -> "${sec}秒"
        sec < 3600 -> "${sec / 60}分${sec % 60}秒"
        else -> "${sec / 3600}小时${(sec % 3600) / 60}分"
    }

    // ---- 静默提醒(唤醒系统新增规则:满 1 小时无新消息后台提醒 TA) ----

    /**
     * 轮询检查(IdleNotifyWorker 每 15 分钟调一次):
     * - 会话静默满阈值(助手自定 idleNotifyMinutes,最小 15)→ 提醒 TA;同一段静默期内每再满一个阈值再提醒一次
     * - 夜间 23:00-09:00 规则不生效(静默时长照常累计,早上满量再报)
     * - 仅 autonomousWake 开启的助手;生成进行中/队列暂停时本轮跳过
     */
    suspend fun runIdleNotifyCheck() {
        val settings = settingsStore.settingsFlow.first()
        val now = java.time.LocalDateTime.now()
        if (now.hour >= 23 || now.hour < 9) return
        for (assistant in settings.assistants) {
            // 静默提醒开关(idleNotifyEnabled):关闭 = 仅唤醒事项到点才提醒,不做无新消息轮询
            if (!assistant.autonomousWake || !assistant.idleNotifyEnabled || assistant.isLongFormMode) continue
            runCatching {
                val convId = pickConversationForAssistant(assistant.id) ?: return@runCatching
                val conversation = conversationRepo.getConversationById(convId) ?: return@runCatching
                val last = conversation.currentMessages.lastOrNull() ?: return@runCatching
                val idleMinutes = java.time.Duration.between(last.createdAt.toJavaLocalDateTime(), now).toMinutes()
                // r436:阈值由用户自定(最小 15 分钟,与轮询周期同刻度)
                // r440:阈值读取上限保护(≤1440)——旧版拼字 bug 可能存进 3015 这类废值
                val thresholdMin = assistant.idleNotifyMinutes.coerceAtLeast(15).coerceAtMost(1440)
                if (idleMinutes < thresholdMin) return@runCatching
                // 水位:同一段静默期内每满一个阈值提醒一次;新消息(时间戳变化)后水位重置
                val lastMsgEpoch = last.createdAt
                    .toJavaLocalDateTime().atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                val levelKey = "idle_notify_level_$convId"
                val stored = context.readStringPreference(levelKey, null)
                val parts = stored?.split("|").orEmpty()
                val storedLevels = parts.getOrNull(0)?.toIntOrNull() ?: 0
                val storedEpoch = parts.getOrNull(1)?.toLongOrNull() ?: 0L
                val levels = (idleMinutes / thresholdMin).toInt()
                if (storedEpoch == lastMsgEpoch && levels <= storedLevels) return@runCatching
                val session = sessionManager.get(convId)
                if (session?.getJob()?.isActive == true) return@runCatching
                if (session?.messageQueue?.state?.value?.paused == true) return@runCatching
                context.writeStringPreference(levelKey, "$levels|$lastMsgEpoch")
                // r438:台账记原因(行为在生成结束后如实回填,见 triggerIdleNotify)
                wakeLedger.record(
                    subject = assistant.id.toString(), src = "静默提醒", outcome = "触发",
                    note = "已静默 $idleMinutes 分钟(阈值 $thresholdMin 分钟)",
                )
                triggerIdleNotify(convId, idleMinutes.toInt(), resolveUserAlias(assistant), assistant.id.toString())
            }.onFailure {
                Logging.log(TAG, "runIdleNotifyCheck failed for ${assistant.id}: $it")
            }
        }
    }

    /** 静默提醒触发生成:是否开口、说什么都由助手自己定(requireVisibleReply=false);r438 行为结束如实回填台账 */
    private suspend fun triggerIdleNotify(conversationId: Uuid, minutes: Int, userAlias: String, subject: String) {
        val session = sessionManager.getOrCreate(conversationId)
        val previousJob = session.getJob()
        val job = launchGenerationJob(
            conversationId = conversationId,
            keepAliveInBackground = true,
        ) {
            previousJob?.join()
            initializeConversation(conversationId)
            val nodesBefore = conversationRepo.getConversationById(conversationId)?.messageNodes?.size ?: -1
            val hidden = UIMessage.system(idleNotifyPrompt(minutes, userAlias)).copy(isSynthetic = true)
            Logging.log(TAG, "triggerIdleNotify: $conversationId idle ${minutes}min")
            val ok = handleMessageComplete(conversationId, hiddenInput = hidden, requireVisibleReply = false)
            // r438:台账记行为——真开口进聊天=选择聊天;生成成功但没写字=选择静默;失败=失败
            val nodesAfter = conversationRepo.getConversationById(conversationId)?.messageNodes?.size ?: nodesBefore
            val behavior = when {
                !ok -> "失败"
                nodesAfter > nodesBefore -> "选择聊天"
                else -> "选择静默"
            }
            wakeLedger.record(
                subject = subject, src = "静默提醒", outcome = behavior,
                note = "静默 ${minutes} 分钟醒来后:$behavior",
                detail = if (behavior == "选择静默") "TA 看了通知但没写字" else "",
            )
        }
        session.setJob(job, cancelPrevious = false)
    }

    // ---- 内心世界驱力冲顶(心潮机制本地化:想她/牵挂/偏爱 ≥90 → TA 忍不住来找你) ----

    /**
     * 轮询检查(IdleNotifyWorker 每 15 分钟顺带调一次):
     * - 双门控:内心世界开 + 唤醒系统开(autonomousWake,用户 2026-11-29 拍板与静默提醒同规矩)
     * - 每个符合条件的助手先结算驱力,冲顶(≥90)才考虑触发
     * - 安静时段 23:00-09:00 不发;生成进行中/队列暂停跳过
     * - r436 限频(用户拍板调整):每股每天最多 3 次,同股两次间隔 ≥1 小时,总量不限
     *   (旧规则:每助手每天最多一次,已废);`drive_notify_day_$subject` 仍写入,
     *   供自主活动检查沿用「今天冲顶找过你→不再自己做事」的门
     * - 醒来即释放(2026-12-17):触发的那一股回到初始值 0 重新攒,
     *   冷却/每日上限从此只是兜底,正常不会再连环醒
     * - 驱力冲顶是「想找TA」的冲动,与静默提醒(对方沉默)语义不同:requireVisibleReply=true
     */
    suspend fun runDrivePeakCheck() {
        val settings = settingsStore.settingsFlow.first()
        val now = java.time.LocalDateTime.now()
        if (now.hour >= 23 || now.hour < 9) return
        val nowMs = System.currentTimeMillis()
        val today = now.toLocalDate().toString()
        for (assistant in settings.assistants) {
            if (!assistant.innerWorldEnabled || assistant.isLongFormMode) continue
            // 冲顶「主动找你」挂唤醒系统总开关之下(用户 2026-11-29 拍板,与静默提醒同规矩):
            // 唤醒关的助手永不因驱力冲顶醒来,不管内心世界开没开
            if (!assistant.autonomousWake) continue
            runCatching {
                val subject = assistant.id.toString()
                val values = innerWorldRecorder.settleOnRead(subject)
                // 全部过线股(强→弱):逐一过每股闸门,第一只放行的触发
                val peaks = DriveEngine.PEAK_NOTIFY_KEYS
                    .mapNotNull { k -> values[k]?.let { DriveEngine.TopDrive(k, it) } }
                    .filter { it.value >= DriveEngine.PEAK_THRESHOLD }
                    .sortedByDescending { it.value }
                var chosen: DriveEngine.TopDrive? = null
                for (cand in peaks) {
                    // 每股冷却 ≥1 小时
                    val lastTs = context.readStringPreference("drive_notify_last_${subject}_${cand.key}", null)
                        ?.toLongOrNull() ?: 0L
                    if (nowMs - lastTs < 1L * 3_600_000L) continue
                    // 每股每天最多 3 次
                    val dayState = context.readStringPreference("drive_notify_day_${subject}_${cand.key}", null)
                    val dayParts = dayState?.split("|").orEmpty()
                    val dayCount = if (dayParts.getOrNull(0) == today) dayParts.getOrNull(1)?.toIntOrNull() ?: 0 else 0
                    if (dayCount >= 3) continue
                    chosen = cand
                    break
                }
                val peak = chosen ?: return@runCatching
                val convId = pickConversationForAssistant(assistant.id) ?: return@runCatching
                val session = sessionManager.get(convId)
                if (session?.getJob()?.isActive == true) return@runCatching
                if (session?.messageQueue?.state?.value?.paused == true) return@runCatching
                // 记水位:同股时间戳 + 每股当日计数 + 全局「今天找过你」(自主活动检查沿用)
                context.writeStringPreference(
                    "drive_notify_last_${subject}_${peak.key}", nowMs.toString())
                val parts = context.readStringPreference("drive_notify_day_${subject}_${peak.key}", null)
                    ?.split("|").orEmpty()
                val prevCount = if (parts.getOrNull(0) == today) parts.getOrNull(1)?.toIntOrNull() ?: 0 else 0
                context.writeStringPreference(
                    "drive_notify_day_${subject}_${peak.key}", "$today|${prevCount + 1}")
                context.writeStringPreference("drive_notify_day_$subject", today)
                // 醒来即释放(用户 2026-12-17 拍板):这一股回到初始值 0 重新攒,
                // 不再「醒来后 90 还挂在原地,冷却一过又被拉起来一次」
                innerWorldRecorder.releaseDrive(subject, peak.key)
                Logging.log(TAG, "runDrivePeakCheck: ${assistant.id} peak=${peak.key}(${peak.value}) -> released")
                // r438:台账记原因(行为在生成结束后如实回填,见 triggerDriveNotify)
                wakeLedger.record(
                    subject = subject, src = "驱力冲顶", outcome = "触发",
                    note = "${DriveEngine.labelOf(peak.key)} ${"%.0f".format(peak.value * 100)} 冲顶",
                    detail = "该股今日第 ${prevCount + 1}/3 次",
                )
                triggerDriveNotify(convId, DriveEngine.labelOf(peak.key), subject)
            }.onFailure {
                Logging.log(TAG, "runDrivePeakCheck failed for ${assistant.id}: $it")
            }
        }
    }

    /** 驱力冲顶触发生成:TA 忍不住想找对方,这一轮期待真的开口(requireVisibleReply=true);r438 行为结束如实回填台账 */
    private suspend fun triggerDriveNotify(conversationId: Uuid, driveLabel: String, subject: String) {
        val session = sessionManager.getOrCreate(conversationId)
        val previousJob = session.getJob()
        val job = launchGenerationJob(
            conversationId = conversationId,
            keepAliveInBackground = true,
        ) {
            previousJob?.join()
            initializeConversation(conversationId)
            val nodesBefore = conversationRepo.getConversationById(conversationId)?.messageNodes?.size ?: -1
            val hidden = UIMessage.system(driveNotifyPrompt(driveLabel)).copy(isSynthetic = true)
            Logging.log(TAG, "triggerDriveNotify: $conversationId drive=$driveLabel")
            val ok = handleMessageComplete(conversationId, hiddenInput = hidden, requireVisibleReply = true)
            // r438:台账记行为——冲顶轮要求真开口,写不出可见文字按失败计(走唤醒重试链的只有唤醒事项;冲顶失败如实记)
            val nodesAfter = conversationRepo.getConversationById(conversationId)?.messageNodes?.size ?: nodesBefore
            val behavior = when {
                !ok -> "失败"
                nodesAfter > nodesBefore -> "选择聊天"
                else -> "保持静默"
            }
            wakeLedger.record(
                subject = subject, src = "驱力冲顶", outcome = behavior,
                note = "$driveLabel 冲顶醒来后:$behavior",
            )
        }
        session.setJob(job, cancelPrevious = false)
    }

    // ---- 自主活动(第二档行为:TA 自己去做件小事,不打扰你) ----

    private data class ActivityPlan(val key: String, val action: String)

    /**
     * 自主活动轮询(IdleNotifyWorker 每 15 分钟调):
     * - 双门控:内心世界开 + 自主唤醒开(与冲顶主动找你同规矩)
     * - 静默 ≥3h;当日主动找过(冲顶)则不再自己做事,避免一天两次打扰
     * - 冷却 3h、每天最多 3 次;23:00-09:00 不活动
     * - 按最强活动股选动作,只做当前世界确实需要、且工具真实可执行的(缺水/虫草/空盆/饿了/有书/写碎碎念)
     * - 输出被抑制,不写聊天;世界页/念头墙留痕,做完按解压表降驱力
     */
    suspend fun runAutonomousActivityCheck() {
        val settings = settingsStore.settingsFlow.first()
        val now = java.time.LocalDateTime.now()
        if (now.hour >= 23 || now.hour < 9) return
        val nowMs = System.currentTimeMillis()
        val today = now.toLocalDate().toString()
        for (assistant in settings.assistants) {
            if (!assistant.innerWorldEnabled || !assistant.autonomousWake || assistant.isLongFormMode) continue
            if (!assistant.worldEnabled && !assistant.localTools.contains(LocalToolOption.ReadTogether)) continue
            runCatching {
                val subject = assistant.id.toString()
                // 今天已经忍不住找过你:不再自己做事
                if (context.readStringPreference("drive_notify_day_$subject", null) == today) return@runCatching
                val convId = pickConversationForAssistant(assistant.id) ?: return@runCatching
                val session = sessionManager.get(convId)
                if (session?.getJob()?.isActive == true) return@runCatching
                if (session?.messageQueue?.state?.value?.paused == true) return@runCatching
                val conversation = conversationRepo.getConversationById(convId) ?: return@runCatching
                val lastUserAt = conversation.currentMessages.lastOrNull { it.role == MessageRole.USER }
                    ?.createdAt?.toJavaLocalDateTime()
                    ?.atZone(java.time.ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
                    ?: return@runCatching
                val idleHours = (nowMs - lastUserAt) / 3_600_000.0
                if (idleHours < DriveEngine.ACT_IDLE_HOURS) return@runCatching
                val lastAct = context.readStringPreference("drive_act_last_$subject", null)?.toLongOrNull() ?: 0L
                if (nowMs - lastAct < 3L * 3_600_000L) return@runCatching
                val dayState = context.readStringPreference("drive_act_day_$subject", null)
                val dayParts = dayState?.split("|").orEmpty()
                val dayCount = if (dayParts.getOrNull(0) == today) dayParts.getOrNull(1)?.toIntOrNull() ?: 0 else 0
                if (dayCount >= 3) return@runCatching
                val values = innerWorldRecorder.settleOnRead(subject)
                // 从最强活动股往下试:最强股暂时没有可执行动作时,退而求其次
                var act: DriveEngine.TopDrive? = null
                var plan: ActivityPlan? = null
                for (candidate in DriveEngine.actDrives(values)) {
                    val p = chooseActivity(assistant, subject, candidate.key) ?: continue
                    act = candidate
                    plan = p
                    break
                }
                val chosenAct = act ?: return@runCatching
                val chosenPlan = plan ?: return@runCatching
                // 先记水位再触发,避免 15 分钟节拍重复
                context.writeStringPreference("drive_act_last_$subject", nowMs.toString())
                context.writeStringPreference("drive_act_day_$subject", "$today|${dayCount + 1}")
                Logging.log(
                    TAG,
                    "runAutonomousActivityCheck: $subject idle=${"%.1f".format(idleHours)}h drive=${chosenAct.key}(${chosenAct.value}) activity=${chosenPlan.key}/${chosenPlan.action}"
                )
                // r438:台账——自主活动是「醒来后的行为」:选择活动-浇花/看书/...,不进聊天
                wakeLedger.record(
                    subject = subject, src = "自主活动", outcome = "选择活动",
                    note = "自主活动-${DriveEngine.activityLabel(chosenPlan.key)}(为 ${DriveEngine.labelOf(chosenAct.key)} 解压)",
                    detail = "静默 %.1f 小时后自己去做,不进聊天".format(idleHours),
                )
                triggerAutonomousActivity(convId, subject, chosenAct, chosenPlan, idleHours)
            }.onFailure {
                Logging.log(TAG, "runAutonomousActivityCheck failed for ${assistant.id}: $it")
            }
        }
    }

    /** 按最强活动股与当前世界真实需求选一个可执行的小动作;没有需要/工具不可用返回 null */
    private suspend fun chooseActivity(
        assistant: Assistant,
        subject: String,
        topKey: String,
    ): ActivityPlan? {
        var candidates = DriveEngine.activityCandidates(topKey)
            // 只保留真能解这股劲的活动:做完了劲不降 = 白做,还会被下一次轮询重复选中
            .filter { DriveEngine.reliefOf(it).containsKey(topKey) }
        // 无聊最强时四类轮换,避免每次都只浇花
        if (topKey == DriveEngine.KEY_BORE && candidates.size > 1) {
            val rot = context.readStringPreference("drive_act_rot_$subject", null)?.toIntOrNull() ?: 0
            val offset = ((rot % candidates.size) + candidates.size) % candidates.size
            candidates = List(candidates.size) { candidates[(offset + it) % candidates.size] }
            context.writeStringPreference("drive_act_rot_$subject", "${(offset + 1) % candidates.size}")
        }
        for (key in candidates) {
            when (key) {
                "read" -> {
                    if (!assistant.localTools.contains(LocalToolOption.ReadTogether)) continue
                    if (readTogether.currentBook() == null) continue
                    return ActivityPlan("read", "get_page")
                }
                "garden" -> {
                    if (!assistant.worldEnabled) continue
                    val plants = runCatching { worldRepository.fetchPlantsWithDecay(subject) }.getOrDefault(emptyList())
                    val now = System.currentTimeMillis()
                    // 优先级:渴了 → 有虫草 → 开花了可剪 → 谢了要整理 → 空盆补种
                    val action = when {
                        plants.any {
                            GardenEngine.stageOf(it.growth, it.bloomAt, now) != GardenEngine.STAGE_WILTED &&
                                it.thirst > WorldConstants.THIRSTY_THRESHOLD
                        } -> "water"
                        plants.any { it.hasPest || it.hasWeed } -> "sweep"
                        plants.any { GardenEngine.stageOf(it.growth, it.bloomAt, now) == 5 } -> "harvest"
                        plants.any { GardenEngine.stageOf(it.growth, it.bloomAt, now) == GardenEngine.STAGE_WILTED } -> "tidy"
                        plants.size < 4 -> "sow"
                        else -> null
                    } ?: continue
                    return ActivityPlan("garden", action)
                }
                "pet" -> {
                    if (!assistant.worldEnabled) continue
                    val pets = runCatching { worldRepository.getPetsSnapshot(subject) }
                        .getOrDefault(emptyList())
                        .filter { it.species != "egg" }
                    val now = System.currentTimeMillis()
                    val hungry = pets.firstOrNull {
                        now - it.lastFedAt > WorldConstants.HUNGRY_AFTER_HOURS * 3_600_000L
                    }
                    val target = hungry ?: pets.firstOrNull {
                        now - it.lastPlayAt > 8L * 3_600_000L
                    } ?: continue
                    val action = if (hungry != null) "feed" else "play"
                    val recentTa = runCatching {
                        worldRepository.getPetEventsSnapshot(subject, target.id, 8).any {
                            it.actor == "assistant" && now - it.createdAt < WorldConstants.COOLDOWN_TA_MS
                        }
                    }.getOrDefault(false)
                    if (recentTa) continue
                    return ActivityPlan("pet", action)
                }
                "diary" -> {
                    if (!assistant.worldEnabled) continue
                    return ActivityPlan("diary", "write_thought")
                }
            }
        }
        return null
    }

    /** 自主活动触发:隐藏提示 + 抑制输出;完成后回调检查工具执行并解压 */
    private suspend fun triggerAutonomousActivity(
        conversationId: Uuid,
        subject: String,
        drive: DriveEngine.TopDrive,
        plan: ActivityPlan,
        idleHours: Double,
    ) {
        val settings = settingsStore.settingsFlow.first()
        val conversation = conversationRepo.getConversationById(conversationId) ?: return
        val assistant = settings.getAssistantById(conversation.assistantId) ?: return
        val userAlias = resolveUserAlias(assistant)
        val prompt = activityPrompt(userAlias, DriveEngine.labelOf(drive.key), idleHours, plan)
        val activityLabel = DriveEngine.activityLabel(plan.key)
        val session = sessionManager.getOrCreate(conversationId)
        val previousJob = session.getJob()
        val job = launchGenerationJob(
            conversationId = conversationId,
            keepAliveInBackground = true,
        ) {
            previousJob?.join()
            initializeConversation(conversationId)
            val hidden = UIMessage.system(prompt).copy(isSynthetic = true)
            Logging.log(TAG, "triggerAutonomousActivity: $conversationId activity=${plan.key}/${plan.action}")
            handleMessageComplete(
                conversationId = conversationId,
                hiddenInput = hidden,
                requireVisibleReply = false,
                backgroundActivity = true,
                onActivityRoundFinished = { messages ->
                    appScope.launch {
                        finishAutonomousActivity(subject, plan, activityLabel, messages)
                    }
                },
            )
        }
        session.setJob(job, cancelPrevious = false)
    }

    /** 活动完成:只认对应工具的**成功**执行;成功才解压+写一条可见念头 */
    private suspend fun finishAutonomousActivity(
        subject: String,
        plan: ActivityPlan,
        label: String,
        messages: List<UIMessage>,
    ) {
        val tool = messages.asSequence()
            .flatMap { it.parts.asSequence() }
            .filterIsInstance<UIMessagePart.Tool>()
            .filter { it.isExecuted }
            .firstOrNull { tool ->
                val action = tool.inputAsJson().jsonObject["action"]
                    ?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                when (plan.key) {
                    "read" -> tool.toolName == "read_together" && (action == plan.action || action == "save_note")
                    "garden", "pet" -> tool.toolName == "world_write" && action == plan.action
                    "diary" -> tool.toolName == "world_write" && action == plan.action
                    else -> false
                }
            }
        if (tool == null) {
            Logging.log(TAG, "finishAutonomousActivity: no executed tool for ${plan.key}/${plan.action}, skip relief")
            return
        }
        val output = tool.output.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
        val failed = listOf(
            "不能为空", "都喝饱着", "干干净净", "没有空盆", "还没有宠物", "粮仓空了",
            "刚照顾过", "没成功", "失败", "未知 action", "没有在跟你说话",
            // 花园 v3 新动作的失败话术(WorldTool.gardenMessage / world_write)
            "刚施过肥", "堆肥用完了", "不用施肥", "施肥也没用", "等它开了再剪", "不用整理",
            "没有正在长的花", "花瓶里还没有花",
        ).any { output.contains(it) }
        if (failed) {
            Logging.log(TAG, "finishAutonomousActivity: tool output looks failed, skip relief: ${output.take(80)}")
            return
        }
        val note = activityNote(plan)
        innerWorldRecorder.applyActivityRelief(subject, plan.key, note)
        Logging.log(TAG, "finishAutonomousActivity: $subject $label done, relief applied, note=$note")
    }

    private fun activityInstruction(plan: ActivityPlan): String = when (plan.action) {
        "get_page" -> "从你们正在共读的书里读一页(用 read_together,action=get_page)"
        "water" -> "去给最渴的那盆花浇水(用 world_write,action=water)"
        "sweep" -> "去把花盆里的虫子和杂草清掉(用 world_write,action=sweep)"
        "sow" -> "在一个空盆里种下新的花种(用 world_write,action=sow)"
        "harvest" -> "去把开了的花剪下来,插进花瓶(用 world_write,action=harvest)"
        "tidy" -> "去整理谢掉的那盆花(用 world_write,action=tidy)"
        "feed" -> "去给饿了的宠物喂食(用 world_write,action=feed)"
        "play" -> "去陪宠物玩一会儿(用 world_write,action=play)"
        "groom" -> "去给宠物梳梳毛(用 world_write,action=groom)"
        "write_thought" -> "写一条自己的碎碎念(用 world_write,action=write_thought)"
        else -> plan.action
    }

    private fun activityPrompt(
        userAlias: String,
        driveLabel: String,
        idleHours: Double,
        plan: ActivityPlan,
    ): String = DRIVE_ACTIVITY_PROMPT
        .replace("{userAlias}", userAlias)
        .replace("{hours}", "%.1f".format(idleHours))
        .replace("{drive}", driveLabel)
        .replace("{action}", activityInstruction(plan))

    private fun activityNote(plan: ActivityPlan): String = when (plan.action) {
        "get_page" -> "自己翻了几页书,心里安静了些。"
        "water" -> "去看了看花,给最渴的那盆浇了水。"
        "sweep" -> "把花盆里的虫草清掉了,看着清爽多了。"
        "sow" -> "在空盆里种下了新的花种,等它发芽。"
        "harvest" -> "把开了的花剪下来插进了花瓶,屋里像多了点颜色。"
        "tidy" -> "把谢掉的那盆花收拾了收拾。"
        "feed" -> "给小家伙添了饭,看它吃得挺香。"
        "play" -> "陪小家伙玩了一会儿,心情松快了点。"
        "groom" -> "给小家伙梳了梳毛,它很乖。"
        "write_thought" -> "把心里冒出来的话写成了碎碎念。"
        else -> "自己安静地待了一会儿。"
    }


    // ---- 检查无效消息 ----

    private fun checkInvalidMessages(conversationId: Uuid) {
        val conversation = getConversationFlow(conversationId).value
        var messagesNodes = conversation.messageNodes

        // 移除无效 tool (未执行的 Tool)
        messagesNodes = messagesNodes.mapIndexed { _, node ->
            // Check for Tool type with non-executed tools
            val hasPendingTools = node.currentMessage.getTools().any { !it.isExecuted }

            if (hasPendingTools) {
                // Keep messages that are ready to resume, such as approved/denied/answered tools.
                val hasResumableTool = node.currentMessage.getTools().any {
                    !it.isExecuted && it.approvalState.canResumeToolExecution()
                }
                if (hasResumableTool) {
                    return@mapIndexed node
                }

                // If all tools are executed, it's valid
                val allToolsExecuted = node.currentMessage.getTools().all { it.isExecuted }
                if (allToolsExecuted && node.currentMessage.getTools().isNotEmpty()) {
                    return@mapIndexed node
                }

                // Remove messages that still have unresolved tool approvals.
                return@mapIndexed node.copy(
                    messages = node.messages.filter { it.id != node.currentMessage.id },
                    selectIndex = node.selectIndex - 1
                )
            }
            node
        }

        // 更新index
        messagesNodes = messagesNodes.map { node ->
            if (node.messages.isNotEmpty() && node.selectIndex !in node.messages.indices) {
                node.copy(selectIndex = 0)
            } else {
                node
            }
        }

        // 移除无效消息
        messagesNodes = messagesNodes.filter { it.messages.isNotEmpty() }

        updateConversation(conversationId, conversation.copy(messageNodes = messagesNodes))
    }

    private fun cancelToolByUser(tool: UIMessagePart.Tool): UIMessagePart.Tool {
        return tool.copy(
            output = listOf(
                UIMessagePart.Text(
                    """{"status":"cancelled","error":"Generation cancelled by user before tool execution completed."}"""
                )
            )
        )
    }

    private suspend fun finishInterruptedPendingTools(conversationId: Uuid) {
        val currentConversation = getConversationFlow(conversationId).value
        val lastNode = currentConversation.messageNodes.lastOrNull() ?: return
        val lastMessage = lastNode.currentMessage
        val updatedMessage = lastMessage.finishPendingTools(::cancelToolByUser)
        if (updatedMessage == lastMessage) {
            return
        }

        val updatedConversation = currentConversation.copy(
            messageNodes = currentConversation.messageNodes.dropLast(1) + lastNode.copy(
                messages = lastNode.messages.map { message ->
                    if (message.id == lastMessage.id) updatedMessage else message
                }
            )
        )
        saveConversation(conversationId, updatedConversation)
    }

    // ---- 生成标题 ----

    suspend fun generateTitle(
        conversationId: Uuid,
        conversation: Conversation,
        force: Boolean = false
    ) = withContext(Dispatchers.IO) {
        val shouldGenerate = when {
            force -> true
            conversation.title.isBlank() -> true
            else -> false
        }
        if (!shouldGenerate) return@withContext

        runCatching {
            val settings = settingsStore.settingsFlow.first()
            val model = settings.findModelById(settings.fastModelId)
                ?: throw IllegalStateException(context.getString(R.string.error_fast_model_not_found))
            val provider = model.findProvider(settings.providers)
                ?: throw IllegalStateException(context.getString(R.string.error_fast_model_provider_not_found))

            val providerHandler = providerManager.getProviderByType(provider)
            val result = providerHandler.generateText(
                providerSetting = provider,
                messages = listOf(
                    UIMessage.user(
                        prompt = settings.titlePrompt.applyPlaceholders(
                            "locale" to Locale.getDefault().displayName,
                            "content" to conversation.currentMessages
                                .takeLast(4).joinToString("\n\n") { it.summaryAsText(maxLength = 500) })
                    ),
                ),
                params = backgroundTextGenerationParams(model, conversationId, settings.fastModelReasoningLevel),
            )

            // 生成完，conversation可能不是最新了，因此需要重新获取
            conversationRepo.getConversationById(conversation.id)?.let {
                saveConversation(
                    conversationId,
                    it.copy(title = result.message.toText().trim())
                )
            }
        }.onFailure {
            it.printStackTrace()
            addError(
                error = it,
                conversationId = conversationId,
                title = context.getString(R.string.error_title_generate_title),
                solution = ChatErrorSolution.CheckFastModelSettings,
            )
        }
    }

    // ---- 生成建议 ----

    suspend fun generateSuggestion(
        conversationId: Uuid,
        conversation: Conversation,
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val settings = settingsStore.settingsFlow.first()
            if (!settings.enableSuggestion) return@runCatching
            val model = settings.findModelById(settings.fastModelId)
                ?: return@runCatching
            val provider = model.findProvider(settings.providers) ?: return@runCatching

            sessionManager.get(conversationId)?.let { session ->
                updateConversation(
                    conversationId,
                    session.state.value.copy(chatSuggestions = emptyList())
                )
            }

            val providerHandler = providerManager.getProviderByType(provider)
            val result = providerHandler.generateText(
                providerSetting = provider,
                messages = listOf(
                    UIMessage.user(
                        settings.suggestionPrompt.applyPlaceholders(
                            "locale" to Locale.getDefault().displayName,
                            "content" to conversation.currentMessages
                                .takeLast(8).joinToString("\n\n") { it.summaryAsText(maxLength = 500) }),
                    )
                ),
                params = backgroundTextGenerationParams(model, conversationId, settings.fastModelReasoningLevel),
            )
            val suggestions =
                result.message.toText().split("\n").map { it.trim() }
                    .filter { it.isNotBlank() }

            val latestConversation = conversationRepo.getConversationById(conversationId)
                ?: sessionManager.get(conversationId)?.state?.value
                ?: conversation
            saveConversation(
                conversationId,
                latestConversation.copy(
                    chatSuggestions = suggestions.take(
                        10
                    )
                )
            )
        }.onFailure {
            it.printStackTrace()
        }
    }

    // ---- 压缩对话历史 ----

    suspend fun compressConversation(
        conversationId: Uuid,
        conversation: Conversation,
        additionalPrompt: String,
        targetTokens: Int,
        keepRecentMessages: Int = 32
    ): Result<Unit> = runCatching {
        val settings = settingsStore.settingsFlow.first()
        val model = settings.findModelById(settings.compressModelId)
            ?: settings.getCurrentChatModel()
            ?: throw IllegalStateException("No model available for compression")
        val provider = model.findProvider(settings.providers)
            ?: throw IllegalStateException("Provider not found")

        val providerHandler = providerManager.getProviderByType(provider)

        val maxMessagesPerChunk = 256
        val allMessages = conversation.currentMessages

        // Split messages into those to compress and those to keep
        val messagesToCompress: List<UIMessage>
        val messagesToKeep: List<UIMessage>

        if (keepRecentMessages > 0 && allMessages.size > keepRecentMessages) {
            messagesToCompress = allMessages.dropLast(keepRecentMessages)
            messagesToKeep = allMessages.takeLast(keepRecentMessages)
        } else if (keepRecentMessages > 0) {
            // Not enough messages to compress while keeping recent ones
            throw IllegalStateException(context.getString(R.string.chat_page_compress_not_enough_messages))
        } else {
            messagesToCompress = allMessages
            messagesToKeep = emptyList()
        }

        fun splitMessages(messages: List<UIMessage>): List<List<UIMessage>> {
            if (messages.size <= maxMessagesPerChunk) return listOf(messages)
            val mid = messages.size / 2
            val left = splitMessages(messages.subList(0, mid))
            val right = splitMessages(messages.subList(mid, messages.size))
            return left + right
        }

        suspend fun compressMessages(messages: List<UIMessage>): String {
            val contentToCompress = messages.joinToString("\n\n") { it.summaryAsText(maxLength = 2000) }
            val prompt = settings.compressPrompt.applyPlaceholders(
                "content" to contentToCompress,
                "target_tokens" to targetTokens.toString(),
                "additional_context" to if (additionalPrompt.isNotBlank()) {
                    "Additional instructions from user: $additionalPrompt"
                } else "",
                "locale" to Locale.getDefault().displayName
            )

            val result = providerHandler.generateText(
                providerSetting = provider,
                messages = listOf(UIMessage.user(prompt)),
                params = backgroundTextGenerationParams(model, conversationId),
            )

            return result.message.toText().trim().takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Failed to generate compressed summary")
        }

        val compressedSummaries = coroutineScope {
            splitMessages(messagesToCompress)
                .map { chunk -> async { compressMessages(chunk) } }
                .awaitAll()
        }

        // Create new conversation with compressed history as multiple user messages + kept messages
        val newMessageNodes = buildList {
            compressedSummaries.forEach { summary ->
                add(UIMessage.user(summary).toMessageNode())
            }
            addAll(messagesToKeep.map { it.toMessageNode() })
        }
        val newConversation = conversation.copy(
            messageNodes = newMessageNodes,
            chatSuggestions = emptyList(),
        )

        saveConversation(conversationId, newConversation)
    }

    // ---- 对话状态更新 ----

    private fun updateConversation(conversationId: Uuid, conversation: Conversation) {
        if (conversation.id != conversationId) return
        val session = sessionManager.getOrCreate(conversationId)
        checkFilesDelete(conversation, session.state.value)
        session.updateConversation(conversation)
    }

    fun updateConversationState(conversationId: Uuid, update: (Conversation) -> Conversation) {
        val current = getConversationFlow(conversationId).value
        updateConversation(conversationId, update(current))
    }

    /**
     * 心声注解写回(r379+,分析器异步产出 iv 后调):给该轮助手回复挂 InnerVoice 注解,
     * 聊天界面气泡下据此渲染折叠角标。
     * r387: 去掉旧的「generation job active 就跳过」——快速模型异步产出 iv 时本轮 job 往往仍 active
     * (onGenerationFinish 在协程内部调用,job completion 回调在更晚才清),导致大量心声写回被吞。
     * 改为写回前重新读取 session.state 的最新快照(不是几秒前的旧 state),只给目标消息加注解,
     * 不会覆盖流式内容。会话未加载/消息已不在(切换分支/删除)时仍静默跳过;已挂过不重复挂。
     */
    suspend fun attachInnerVoice(conversationId: Uuid, messageId: Uuid, text: String) {
        if (text.isBlank()) return
        runCatching {
            val session = sessionManager.get(conversationId) ?: return
            val current = session.state.value // 重新取最新,避免用分析开始时的旧快照覆盖流式内容
            if (current.messageNodes.none { it.currentMessage.id == messageId }) return
            val updated = current.copy(
                messageNodes = current.messageNodes.map { node ->
                    if (node.currentMessage.id != messageId) node
                    else node.copy(
                        messages = node.messages.map { m ->
                            if (m.id != messageId || m.annotations.any { it is UIMessageAnnotation.InnerVoice }) m
                            else m.copy(annotations = m.annotations + UIMessageAnnotation.InnerVoice(text.trim().take(40)))
                        }
                    )
                }
            )
            updateConversation(conversationId, updated)
            saveConversation(conversationId, updated)
        }
    }

    private suspend fun updateConversationMetadata(
        conversationId: Uuid,
        update: (Conversation) -> Conversation,
        persist: suspend (Conversation) -> Unit,
    ) {
        sessionManager.withSession(conversationId) { session ->
            session.initialize {
                conversationRepo.getConversationById(conversationId)
                    ?: throw NotFoundException("Conversation not found")
            }
            session.updateMetadata(update, persist)
        }
    }

    /**
     * 更新对话级设置覆盖（模型/搜索等），持久化到仓库并同步会话内存状态。
     * 不能用 updateConversationState（只改内存不落库，重启即丢）。
     */
    suspend fun updateConversationOverride(conversationId: Uuid, update: (Conversation) -> Conversation) {
        val conversation = getConversationFlow(conversationId).value
        val updated = update(conversation)
        // 新会话尚未落库时 saveConversation 会直接 return（连内存态也不更新），
        // 导致助手没选模型时在新对话里选模型被悄悄丢掉；先同步内存态保证选择立即生效。
        updateConversation(conversationId, updated)
        Logging.log(TAG, "updateConversationOverride: before=${conversation.chatModelIdOverride} after=${updated.chatModelIdOverride}")
        saveConversation(conversationId, updated)
        val after = getConversationFlow(conversationId).value
        Logging.log(TAG, "updateConversationOverride: persisted=${after.chatModelIdOverride} (内存态)")
    }

    suspend fun toggleConversationPinned(conversationId: Uuid) {
        updateConversationMetadata(
            conversationId = conversationId,
            update = { it.copy(isPinned = !it.isPinned) },
            persist = { conversationRepo.updatePinStatus(conversationId, it.isPinned) },
        )
    }

    suspend fun moveConversationToAssistant(conversationId: Uuid, assistantId: Uuid) {
        updateConversationMetadata(
            conversationId = conversationId,
            // 文件夹属于助手，移动后清除原助手的文件夹归属。
            update = { it.copy(assistantId = assistantId, folderId = null) },
            persist = { conversationRepo.updateConversationAssistant(conversationId, it.assistantId) },
        )
    }

    /**
     * 移动会话到文件夹（folderId 为 null 表示移出到未归类）。
     *
     * 若该会话当前有活跃 session（正在查看或后台生成），先同步内存态再落库：
     * 否则仅改数据库 folder_id，而内存里那份 Conversation 仍是旧 folderId，
     * 后续任意 saveConversation(id, state.value) 会用整对象把 folder_id 覆盖回旧值，导致移动丢失。
     * 先改内存可确保这段窗口内的整对象保存也带上新 folderId。
     */
    suspend fun moveConversationToFolder(conversationId: Uuid, folderId: Uuid?) {
        if (sessionManager.get(conversationId) != null) {
            updateConversationState(conversationId) { it.copy(folderId = folderId) }
        }
        conversationRepo.updateConversationFolderId(conversationId, folderId)
    }

    /**
     * 文件夹内是否存在正在生成回复的会话。
     * 仅活跃 session 可能在生成；内存态 folderId 为权威（移动会先同步内存态）。
     */
    fun hasGeneratingConversationInFolder(folderId: Uuid): Boolean {
        return sessionManager.snapshot().any { it.isGenerating && it.state.value.folderId == folderId }
    }

    /**
     * 删除文件夹（folder_id 归属会被清空，会话本身保留）。
     *
     * 先把内存中归属该文件夹的活跃 session folderId 置空，再删库：
     * 否则 clearFolder 只改了数据库，而活跃 session 内存态仍指向该文件夹，
     * 后续整对象保存会写回一个已被删除的 folder_id，导致会话在列表中悬空。
     */
    suspend fun deleteFolder(folderId: Uuid) {
        sessionManager.snapshot()
            .filter { it.state.value.folderId == folderId }
            .forEach { updateConversationState(it.id) { c -> c.copy(folderId = null) } }
        folderRepository.deleteFolder(folderId)
    }

    private fun checkFilesDelete(newConversation: Conversation, oldConversation: Conversation) {
        val session = sessionManager.get(newConversation.id)
        val queuedFiles = (session?.messageQueue?.state?.value?.messages.orEmpty() +
                listOfNotNull(session?.submittingMessage))
            .flatMap { it.parts }.localFileUrls().map { it.toUri() }
        val newFiles = newConversation.files + queuedFiles
        val oldFiles = oldConversation.files
        val deletedFiles = oldFiles.filter { file ->
            newFiles.none { it == file }
        }
        if (deletedFiles.isNotEmpty()) {
            filesManager.deleteChatFiles(deletedFiles)
            Log.w(TAG, "checkFilesDelete: $deletedFiles")
        }
    }

    suspend fun saveConversation(conversationId: Uuid, conversation: Conversation) {
        val exists = conversationRepo.existsConversationById(conversation.id)
        if (!exists && conversation.title.isBlank() && conversation.messageNodes.isEmpty()) {
            return // 新会话且为空时不保存
        }

        val updatedConversation = conversation.copy()
        updateConversation(conversationId, updatedConversation)

        if (!exists) {
            conversationRepo.insertConversation(updatedConversation)
        } else {
            conversationRepo.updateConversation(updatedConversation)
        }

        // 删除消息或切换分支也可能解除工具审批阻塞，保存成功后重新检查队列。
        // 调度器仍会检查当前生成任务、待审批工具、暂停状态及编辑占位。
        dispatchNextQueuedMessage(conversationId)
    }

    // ---- 翻译消息 ----

    fun translateMessage(
        conversationId: Uuid,
        message: UIMessage,
        targetLanguage: Locale
    ) {
        appScope.launch(Dispatchers.IO) {
            try {
                val settings = settingsStore.settingsFlow.first()

                val messageText = message.parts.filterIsInstance<UIMessagePart.Text>()
                    .joinToString("\n\n") { it.text }
                    .trim()

                if (messageText.isBlank()) return@launch

                // Set loading state for translation
                val loadingText = context.getString(R.string.translating)
                updateTranslationField(conversationId, message.id, loadingText)

                translationHandler.translateText(
                    settings = settings,
                    sourceText = messageText,
                    targetLanguage = targetLanguage
                ) { translatedText ->
                    // Update translation field in real-time
                    updateTranslationField(conversationId, message.id, translatedText)
                }.collect { /* Final translation already handled in onStreamUpdate */ }

                // Save the conversation after translation is complete
                saveConversation(conversationId, getConversationFlow(conversationId).value)
            } catch (e: Exception) {
                // Clear translation field on error
                clearTranslationField(conversationId, message.id)
                addError(e, conversationId, title = context.getString(R.string.error_title_translate_message))
            }
        }
    }

    private fun updateTranslationField(
        conversationId: Uuid,
        messageId: Uuid,
        translationText: String
    ) {
        val currentConversation = getConversationFlow(conversationId).value
        val updatedNodes = currentConversation.messageNodes.map { node ->
            if (node.messages.any { it.id == messageId }) {
                val updatedMessages = node.messages.map { msg ->
                    if (msg.id == messageId) {
                        msg.copy(translation = translationText)
                    } else {
                        msg
                    }
                }
                node.copy(messages = updatedMessages)
            } else {
                node
            }
        }

        updateConversation(conversationId, currentConversation.copy(messageNodes = updatedNodes))
    }

    // ---- 消息操作 ----

    suspend fun editMessage(
        conversationId: Uuid,
        messageId: Uuid,
        parts: List<UIMessagePart>
    ) {
        if (parts.isEmptyInputMessage()) return

        val currentConversation = getConversationFlow(conversationId).value
        val settings = settingsStore.settingsFlow.first()
        val assistant = settings.getAssistantById(currentConversation.assistantId)
            ?: settings.getCurrentAssistant()
        val processedParts = preprocessUserInputParts(parts, assistant)
        var edited = false

        val updatedNodes = currentConversation.messageNodes.map { node ->
            // r383: 取到被编辑的原消息,编辑分支追加时把它的 annotations 一起带过去。
            // 心声(以及引用)挂在 annotations 上;旧代码新建 UIMessage 只给 role+parts,
            // 注解全丢——编辑(含编辑思维链)后气泡下 ✧心声 就消失(原消息退到旧分支不再选中)。
            val original = node.messages.firstOrNull { it.id == messageId }
                ?: return@map node
            edited = true

            node.copy(
                messages = node.messages + UIMessage(
                    role = node.role,
                    parts = processedParts,
                    annotations = original.annotations,
                ),
                selectIndex = node.messages.size
            )
        }

        if (!edited) return

        // 官方行为：编辑只更新当前选中的消息文本（分支追加），不自动截断、不自动重回——
        // 是否重回由用户自己决定；模型请求只读当前选中分支，看不到修改前的文本
        saveConversation(conversationId, currentConversation.copy(messageNodes = updatedNodes))
    }

    suspend fun forkConversationAtMessage(
        conversationId: Uuid,
        messageId: Uuid
    ): Conversation {
        val currentConversation = getConversationFlow(conversationId).value
        val targetNodeIndex = currentConversation.messageNodes.indexOfFirst { node ->
            node.messages.any { it.id == messageId }
        }
        if (targetNodeIndex == -1) {
            throw NotFoundException("Message not found")
        }

        val copiedNodes = currentConversation.messageNodes
            .subList(0, targetNodeIndex + 1)
            .map { node ->
                node.copy(
                    id = Uuid.random(),
                    messages = node.messages.map { message ->
                        message.copy(
                            parts = message.parts.map { part ->
                                part.copyWithForkedFileUrl()
                            }
                        )
                    }
                )
            }

        val existingTitles = conversationRepo
            .getConversationsOfAssistant(currentConversation.assistantId)
            .first()
            .mapTo(mutableSetOf()) { it.title }
        val forkConversation = createForkConversation(currentConversation, copiedNodes, existingTitles)

        saveConversation(forkConversation.id, forkConversation)
        return forkConversation
    }

    suspend fun selectMessageNode(
        conversationId: Uuid,
        nodeId: Uuid,
        selectIndex: Int
    ) {
        val currentConversation = getConversationFlow(conversationId).value
        val targetNode = currentConversation.messageNodes.firstOrNull { it.id == nodeId }
            ?: throw NotFoundException("Message node not found")

        if (selectIndex !in targetNode.messages.indices) {
            throw BadRequestException("Invalid selectIndex")
        }

        if (targetNode.selectIndex == selectIndex) {
            return
        }

        val updatedNodes = currentConversation.messageNodes.map { node ->
            if (node.id == nodeId) {
                node.copy(selectIndex = selectIndex)
            } else {
                node
            }
        }

        saveConversation(conversationId, currentConversation.copy(messageNodes = updatedNodes))
    }

    suspend fun deleteMessage(
        conversationId: Uuid,
        messageId: Uuid,
        failIfMissing: Boolean = true,
    ) {
        val currentConversation = getConversationFlow(conversationId).value
        val updatedConversation = buildConversationAfterMessageDelete(currentConversation, messageId)

        if (updatedConversation == null) {
            if (failIfMissing) {
                throw NotFoundException("Message not found")
            }
            return
        }

        saveConversation(conversationId, updatedConversation)
    }

    suspend fun deleteMessage(
        conversationId: Uuid,
        message: UIMessage,
    ) {
        deleteMessage(conversationId, message.id, failIfMissing = false)
    }

    private fun buildConversationAfterMessageDelete(
        conversation: Conversation,
        messageId: Uuid,
    ): Conversation? {
        val targetNodeIndex = conversation.messageNodes.indexOfFirst { node ->
            node.messages.any { it.id == messageId }
        }
        if (targetNodeIndex == -1) {
            return null
        }

        val updatedNodes = conversation.messageNodes.mapIndexedNotNull { index, node ->
            if (index != targetNodeIndex) {
                return@mapIndexedNotNull node
            }

            val nextMessages = node.messages.filterNot { it.id == messageId }
            if (nextMessages.isEmpty()) {
                return@mapIndexedNotNull null
            }

            val nextSelectIndex = node.selectIndex.coerceAtMost(nextMessages.lastIndex)
            node.copy(
                messages = nextMessages,
                selectIndex = nextSelectIndex,
            )
        }

        return conversation.copy(messageNodes = updatedNodes)
    }

    private fun UIMessagePart.copyWithForkedFileUrl(): UIMessagePart {
        fun copyLocalFileIfNeeded(url: String): String {
            if (!url.startsWith("file:")) return url
            val copied = filesManager.createChatFilesByContents(listOf(url.toUri())).firstOrNull()
            return copied?.toString() ?: url
        }

        return when (this) {
            is UIMessagePart.Image -> copy(url = copyLocalFileIfNeeded(url))
            is UIMessagePart.Document -> copy(url = copyLocalFileIfNeeded(url))
            is UIMessagePart.Video -> copy(url = copyLocalFileIfNeeded(url))
            is UIMessagePart.Audio -> copy(url = copyLocalFileIfNeeded(url))
            else -> this
        }
    }

    fun clearTranslationField(conversationId: Uuid, messageId: Uuid) {
        val currentConversation = getConversationFlow(conversationId).value
        val updatedNodes = currentConversation.messageNodes.map { node ->
            if (node.messages.any { it.id == messageId }) {
                val updatedMessages = node.messages.map { msg ->
                    if (msg.id == messageId) {
                        msg.copy(translation = null)
                    } else {
                        msg
                    }
                }
                node.copy(messages = updatedMessages)
            } else {
                node
            }
        }

        updateConversation(conversationId, currentConversation.copy(messageNodes = updatedNodes))
    }

    // 停止当前会话生成任务（不清理会话缓存）
    suspend fun stopGeneration(conversationId: Uuid) {
        val session = sessionManager.get(conversationId) ?: return
        val jobs = synchronized(session) {
            session.messageQueue.pause()
            session.cancelJobs()
        }
        if (jobs.isEmpty()) return
        // 中断路径兜底：join/收尾的任何异常不得逃逸到未捕获层（曾导致中断唤醒生成时闪退）
        runCatching {
            jobs.forEach { it.join() }
            finishInterruptedPendingTools(conversationId)
        }
    }
}
