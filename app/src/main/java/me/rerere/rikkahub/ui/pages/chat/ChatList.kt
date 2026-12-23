package me.rerere.rikkahub.ui.pages.chat

import me.rerere.rikkahub.ui.components.richtext.MarkdownBlock
import me.rerere.rikkahub.ui.components.richtext.ZoomableAsyncImage
import me.rerere.rikkahub.ui.components.message.stickerUrlFromOutput
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Tick01
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.ArrowUp01
import me.rerere.hugeicons.stroke.ArrowDownDouble
import me.rerere.hugeicons.stroke.ArrowUpDouble
import me.rerere.hugeicons.stroke.CursorPointer01
import me.rerere.hugeicons.stroke.Search01
import me.rerere.hugeicons.stroke.Cancel01
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalScrollCaptureInProgress
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceAtLeast
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import com.kyant.backdrop.backdrops.LayerBackdrop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.toJavaLocalDateTime
import kotlinx.serialization.json.contentOrNull
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.getAssistantById
import me.rerere.rikkahub.data.groupchat.ModelGroupRepository
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.data.model.MessageNode
import me.rerere.rikkahub.data.model.gameAuthor
import me.rerere.rikkahub.data.model.gameAuthorName
import me.rerere.rikkahub.data.model.gameId
import me.rerere.rikkahub.data.model.gameKind
import me.rerere.rikkahub.data.model.gameRound
import me.rerere.rikkahub.data.model.groupAuthor
import me.rerere.rikkahub.data.model.groupAuthorName
import me.rerere.rikkahub.data.model.groupId
import me.rerere.rikkahub.data.model.groupModelId
import me.rerere.rikkahub.data.model.isGameEnded
import me.rerere.rikkahub.data.model.isGroupEnded
import me.rerere.rikkahub.data.model.quoteAuthor
import me.rerere.rikkahub.data.model.quoteText
import me.rerere.rikkahub.service.ChatError
import me.rerere.rikkahub.ui.components.message.ChatMessage
import me.rerere.rikkahub.ui.components.message.VoiceMessageBubble
import me.rerere.rikkahub.ui.components.ui.AutoAIIcon
import me.rerere.rikkahub.ui.components.ui.ErrorCardsDisplay
import me.rerere.rikkahub.ui.components.ui.ListSelectableItem
import me.rerere.rikkahub.ui.components.ui.RabbitLoadingIndicator
import me.rerere.rikkahub.ui.components.ui.Tooltip
import me.rerere.rikkahub.ui.components.ui.UIAvatar
import me.rerere.rikkahub.ui.hooks.ImeLazyListAutoScroller
import me.rerere.rikkahub.ui.theme.ChatFontProvider
import me.rerere.rikkahub.utils.plus
import kotlin.math.roundToInt
import kotlin.uuid.Uuid
import org.koin.compose.koinInject

private const val TAG = "ChatList"
private const val LoadingIndicatorKey = "LoadingIndicator"
private const val ScrollBottomKey = "ScrollBottomKey"

/** 连续消息分组的说话人身份:群聊 host/各 guest 都是 ASSISTANT 角色,按群聊作者+模型区分 */
private fun speakerRunKey(message: UIMessage): String {
    val gid = message.groupId() ?: return "role:${message.role}"
    return when (message.groupAuthor()) {
        "user" -> "g:$gid:user"
        "host" -> "g:$gid:host:${message.groupAuthorName().orEmpty()}"
        else -> "g:$gid:model:${message.groupModelId().orEmpty()}:${message.groupAuthorName().orEmpty()}"
    }
}

@Composable
fun ChatList(
    innerPadding: PaddingValues,
    conversation: Conversation,
    state: LazyListState,
    loading: Boolean,
    processingStatus: String? = null,
    previewMode: Boolean,
    settings: Settings,
    hazeState: HazeState,
    backdrop: LayerBackdrop? = null,
    errors: List<ChatError> = emptyList(),
    onDismissError: (Uuid) -> Unit = {},
    onClearAllErrors: () -> Unit = {},
    onRegenerate: (UIMessage) -> Unit = {},
    onEdit: (UIMessage) -> Unit = {},
    onForkMessage: (UIMessage) -> Unit = {},
    onQuote: (UIMessage) -> Unit = {},
    onDelete: (UIMessage) -> Unit = {},
    onUpdateMessage: (MessageNode) -> Unit = {},
    onClickSuggestion: (String) -> Unit = {},
    onTranslate: ((UIMessage, java.util.Locale) -> Unit)? = null,
    onClearTranslation: (UIMessage) -> Unit = {},
    onJumpToMessage: (Int) -> Unit = {},
    onToolApproval: ((toolCallId: String, approved: Boolean, reason: String) -> Unit)? = null,
    onToolAnswer: ((toolCallId: String, answer: String) -> Unit)? = null,
    onToggleFavorite: ((MessageNode) -> Unit)? = null,
    onConversationSystemPromptChange: ((String?) -> Unit)? = null,
    onEndGame: (String) -> Unit = {},
) {
    AnimatedContent(
        targetState = previewMode,
        label = "ChatListMode",
        transitionSpec = {
            (fadeIn() + scaleIn(initialScale = 0.8f) togetherWith fadeOut() + scaleOut(targetScale = 0.8f))
        }
    ) { target ->
        if (target) {
            ChatListPreview(
                innerPadding = innerPadding,
                conversation = conversation,
                settings = settings,
                hazeState = hazeState,
                onJumpToMessage = onJumpToMessage,
                animatedVisibilityScope = this@AnimatedContent,
            )
        } else {
            ChatListNormal(
                innerPadding = innerPadding,
                conversation = conversation,
                state = state,
                loading = loading,
                processingStatus = processingStatus,
                settings = settings,
                hazeState = hazeState,
                backdrop = backdrop,
                errors = errors,
                onDismissError = onDismissError,
                onClearAllErrors = onClearAllErrors,
                onRegenerate = onRegenerate,
                onEdit = onEdit,
                onForkMessage = onForkMessage,
    onQuote = onQuote,
                onDelete = onDelete,
                onUpdateMessage = onUpdateMessage,
                onClickSuggestion = onClickSuggestion,
                onTranslate = onTranslate,
                onClearTranslation = onClearTranslation,
                animatedVisibilityScope = this@AnimatedContent,
                onToolApproval = onToolApproval,
                onToolAnswer = onToolAnswer,
                onToggleFavorite = onToggleFavorite,
                onConversationSystemPromptChange = onConversationSystemPromptChange,
                onEndGame = onEndGame,
            )
        }
    }
}

@Composable
private fun ChatListNormal(
    innerPadding: PaddingValues,
    conversation: Conversation,
    state: LazyListState,
    loading: Boolean,
    processingStatus: String? = null,
    settings: Settings,
    hazeState: HazeState,
    backdrop: LayerBackdrop? = null,
    errors: List<ChatError>,
    onDismissError: (Uuid) -> Unit,
    onClearAllErrors: () -> Unit,
    onRegenerate: (UIMessage) -> Unit,
    onEdit: (UIMessage) -> Unit,
    onForkMessage: (UIMessage) -> Unit,
    onQuote: (UIMessage) -> Unit,
    onDelete: (UIMessage) -> Unit,
    onUpdateMessage: (MessageNode) -> Unit,
    onClickSuggestion: (String) -> Unit,
    onTranslate: ((UIMessage, java.util.Locale) -> Unit)?,
    onClearTranslation: (UIMessage) -> Unit,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onToolApproval: ((toolCallId: String, approved: Boolean, reason: String) -> Unit)? = null,
    onToolAnswer: ((toolCallId: String, answer: String) -> Unit)? = null,
    onToggleFavorite: ((MessageNode) -> Unit)? = null,
    onConversationSystemPromptChange: ((String?) -> Unit)? = null,
    onEndGame: (String) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val loadingState by rememberUpdatedState(loading)
    var isRecentScroll by remember { mutableStateOf(false) }
    val conversationUpdated by rememberUpdatedState(conversation)
    val density = LocalDensity.current
    val activity = LocalContext.current as? me.rerere.rikkahub.RouteActivity

    DisposableEffect(Unit) {
        val listener: (Boolean) -> Boolean = { isVolumeUp ->
            if (settings.displaySetting.enableVolumeKeyScroll) {
                val bottomPaddingPx = with(density) {
                    (32.dp + innerPadding.calculateBottomPadding()).toPx()
                }
                val scrollAmount = (state.layoutInfo.viewportSize.height - bottomPaddingPx) *
                    settings.displaySetting.volumeKeyScrollRatio
                scope.launch { state.scrollBy(if (isVolumeUp) -scrollAmount else scrollAmount) }
                true
            } else false
        }
        activity?.volumeKeyListeners?.add(listener)
        onDispose {
            activity?.volumeKeyListeners?.remove(listener)
        }
    }

    fun List<LazyListItemInfo>.isAtBottom(): Boolean {
        val lastItem = lastOrNull() ?: return false
        val inputBarHeight = with(density) { innerPadding.calculateBottomPadding().toPx() }
        val lastPos = lastItem.offset + lastItem.size
        val inputPos = (state.layoutInfo.viewportEndOffset - inputBarHeight.roundToInt())
        // println("lastPos = $lastPos, inputPos = $inputPos  | ${lastPos <= inputPos - 8}")
        return lastPos <= inputPos - 8
    }

    // 聊天选择
    val selectedItems = remember { mutableStateListOf<Uuid>() }
    var selecting by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }

    // 自动跟随键盘滚动
    ImeLazyListAutoScroller(lazyListState = state)

    // 对话大小警告对话框
    val sizeInfo = rememberConversationSizeInfo(conversation)
    var showSizeWarningDialog by rememberSaveable(conversation.id) { mutableStateOf(true) }
    if (sizeInfo.showWarning && showSizeWarningDialog) {
        ConversationSizeWarningDialog(
            sizeInfo = sizeInfo,
            onDismiss = { showSizeWarningDialog = false }
        )
    }

    val assistant = remember(settings.assistants, conversation.assistantId) {
        settings.getAssistantById(conversation.assistantId)
    }
    // 模型 id -> (模型, 所属供应商名)：消息下方展示"供应商 · 模型"用
    val modelById = remember(settings.providers) {
        settings.providers
            .flatMap { provider -> provider.models.map { it.id to (it to provider.name) } }
            .toMap()
    }
    // 群聊自动生成的标题(按 groupId):repo revision 变化时刷新
    val groupRepository: ModelGroupRepository = koinInject()
    val groupRevision by groupRepository.revision.collectAsStateWithLifecycle()
    val groupTitles = remember(conversation.id, groupRevision) {
        runCatching {
            val groupState = groupRepository.load(conversation.id.toString())
            buildMap {
                groupState.archived.forEach { put(it.groupId, it.title) }
                groupState.session?.let { put(it.groupId, it.title) }
            }
        }.getOrDefault(emptyMap())
    }
    val lastMessageIndex = conversation.messageNodes.lastIndex

    // 语音通话收纳卡分组:同一通电话的连续消息归为一段,整段渲染成一张便签式收纳卡
    val callDisplayItems = remember(conversation.messageNodes) {
        buildCallDisplayItems(conversation.messageNodes)
    }

    Box(
        modifier = Modifier
            .fillMaxSize(),
    ) {
        // 自动滚动到底部
        if (settings.displaySetting.enableAutoScroll) {
            LaunchedEffect(state) {
                snapshotFlow { state.layoutInfo.visibleItemsInfo }.collect { visibleItemsInfo ->
                    // println("is bottom = ${visibleItemsInfo.isAtBottom()}, scroll = ${state.isScrollInProgress}, can_scroll = ${state.canScrollForward}, loading = $loading")
                    if (!state.isScrollInProgress && loadingState) {
                        if (visibleItemsInfo.isAtBottom()) {
                            state.requestScrollToItem(conversationUpdated.messageNodes.lastIndex + 10)
                            // Log.i(TAG, "ChatList: scroll to ${conversationUpdated.messageNodes.lastIndex}")
                        }
                    }
                }
            }
        }

        // 判断最近是否滚动
        LaunchedEffect(state.isScrollInProgress) {
            if (state.isScrollInProgress) {
                isRecentScroll = true
                delay(1500)
                isRecentScroll = false
            } else {
                delay(1500)
                isRecentScroll = false
            }
        }

        ChatFontProvider(displaySetting = settings.displaySetting) {
            LazyColumn(
                state = state,
                contentPadding = PaddingValues(16.dp) + PaddingValues(bottom = 32.dp + innerPadding.calculateBottomPadding()),
                horizontalAlignment = Alignment.CenterHorizontally,
                // 分条消息垂直间距：设置页可调(8~28dp,默认12)
                verticalArrangement = Arrangement.spacedBy(settings.displaySetting.chatSpacingDp.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(state = hazeState)
                    .padding(top = innerPadding.calculateTopPadding()),
            ) {
            items(
                count = callDisplayItems.size,
                key = { displayIndex -> callDisplayItems[displayIndex].keyOf(conversation.messageNodes) },
            ) { displayIndex ->
                when (val display = callDisplayItems[displayIndex]) {
                    is CallDisplayGroup -> {
                        // 语音通话收纳卡:同一通电话整段折叠为一张便签(主题色),选择时整组一起选/删
                        val firstId = conversation.messageNodes[display.startIndex].id
                        val members = (display.startIndex..display.endIndex)
                            .map { conversation.messageNodes[it].id }
                        ListSelectableItem(
                            key = firstId,
                            onSelectChange = {
                                if (selectedItems.contains(firstId)) {
                                    selectedItems.removeAll(members)
                                } else {
                                    selectedItems.addAll(members)
                                }
                            },
                            selectedKeys = selectedItems,
                            enabled = selecting,
                        ) {
                            CallRecordCard(
                                messages = conversation.messageNodes
                                    .subList(display.startIndex, display.endIndex + 1)
                                    .map { it.currentMessage },
                                assistantName = assistant?.name?.ifBlank { null } ?: "助手",
                                userName = assistant?.userNickname?.takeIf { it.isNotBlank() }
                                    ?: settings.displaySetting.userNickname.takeIf { it.isNotBlank() }
                                    ?: "你",
                            )
                        }
                    }
                    is GroupChatDisplayGroup -> {
                        val memberIds = display.messageIndices.map { conversation.messageNodes[it].id }
                        val firstId = conversation.messageNodes[display.startIndex].id
                        ListSelectableItem(
                            key = firstId,
                            onSelectChange = {
                                if (selectedItems.contains(firstId)) {
                                    selectedItems.removeAll(memberIds)
                                } else {
                                    selectedItems.addAll(memberIds)
                                }
                            },
                            selectedKeys = selectedItems,
                            enabled = selecting,
                        ) {
                            GroupChatRecordCard(
                                messages = display.messageIndices
                                    .map { conversation.messageNodes[it].currentMessage },
                                title = groupTitles[display.groupId],
                                assistantName = assistant?.name?.ifBlank { null } ?: "助手",
                                assistantAvatar = assistant?.avatar ?: Avatar.Dummy,
                                userName = assistant?.userNickname?.takeIf { it.isNotBlank() }
                                    ?: settings.displaySetting.userNickname.takeIf { it.isNotBlank() }
                                    ?: "你",
                            )
                        }
                    }
                    is GameDisplayGroup -> {
                        val memberIds = display.messageIndices.map { conversation.messageNodes[it].id }
                        val firstId = conversation.messageNodes[display.startIndex].id
                        ListSelectableItem(
                            key = firstId,
                            onSelectChange = {
                                if (selectedItems.contains(firstId)) {
                                    selectedItems.removeAll(memberIds)
                                } else {
                                    selectedItems.addAll(memberIds)
                                }
                            },
                            selectedKeys = selectedItems,
                            enabled = selecting,
                        ) {
                            GameRecordCard(
                                messages = display.messageIndices
                                    .map { conversation.messageNodes[it].currentMessage },
                                gameId = display.gameId,
                                gameKind = display.gameKind,
                                assistantName = assistant?.name?.ifBlank { null } ?: "助手",
                                assistantAvatar = assistant?.avatar ?: Avatar.Dummy,
                                userName = assistant?.userNickname?.takeIf { it.isNotBlank() }
                                    ?: settings.displaySetting.userNickname.takeIf { it.isNotBlank() }
                                    ?: "你",
                                onEndGame = onEndGame,
                            )
                        }
                    }
                    is CallDisplayNode -> {
                        val index = display.index
                        val node = conversation.messageNodes[index]
                        // 隐藏合成消息（如唤醒拒绝备注）：只给模型看，不在界面显示
                        if (node.currentMessage.isSynthetic) return@items
                        Column {
                            // 连续同角色消息(如分条气泡)只在最后一条显示时间戳和操作按钮;
                            // 群聊里 host/各 guest 落库都是 ASSISTANT 角色,必须按说话人身份分组,
                            // 否则不同模型的 guest 消息会被当作同一轮助手回复(不显示名字/头像)。
                            val nodeRunKey = speakerRunKey(node.currentMessage)
                            val isLastOfRun = index == conversation.messageNodes.lastIndex ||
                                speakerRunKey(conversation.messageNodes[index + 1].currentMessage) != nodeRunKey
                            val isFirstOfRun = index == 0 ||
                                speakerRunKey(conversation.messageNodes[index - 1].currentMessage) != nodeRunKey
                            val showDateTime = isLastOfRun
                            ListSelectableItem(
                                key = node.id,
                                onSelectChange = {
                                    if (!selectedItems.contains(node.id)) {
                                        selectedItems.add(node.id)
                                    } else {
                                        selectedItems.remove(node.id)
                                    }
                                },
                                selectedKeys = selectedItems,
                                enabled = selecting,
                            ) {
                                val modelInfo = node.currentMessage.modelId?.let(modelById::get)
                                ChatMessage(
                                    node = node,
                                    model = modelInfo?.first,
                                    modelProviderName = modelInfo?.second,
                                    assistant = assistant,
                                    conversationId = conversation.id,
                                    loading = loading && index == lastMessageIndex,
                                    hazeState = hazeState,
                                    backdrop = backdrop,
                                    // 模糊降级守卫：消息超过 120 条时关闭玻璃/磨砂的背景模糊(保留透色填充)
                                    blurAllowed = conversation.messageNodes.size <= 120 ||
                                        !settings.displaySetting.lowPerfAutoDowngrade,
                                    onRegenerate = {
                                        onRegenerate(node.currentMessage)
                                    },
                                    onEdit = {
                                        onEdit(node.currentMessage)
                                    },
                                    onFork = {
                                        onForkMessage(node.currentMessage)
                                    },
                                    onQuoteMessage = { quoted ->
                                        // 用调用方传入的消息（分条时是单条气泡的 copy，未分条是整条）
                                        onQuote(quoted)
                                    },
                                    onDelete = {
                                        onDelete(node.currentMessage)
                                    },
                                    onShare = {
                                        selecting = true  // 使用 CoroutineScope 延迟状态更新
                                        selectedItems.clear()
                                        selectedItems.addAll(conversation.messageNodes.map { it.id }
                                            .subList(0, conversation.messageNodes.indexOf(node) + 1))
                                    },
                                    onUpdate = {
                                        onUpdateMessage(it)
                                    },
                                    isFavorite = node.isFavorite,
                                    showDateTime = showDateTime,
                                    showActionsRow = isLastOfRun,
                                    showModelInfo = isFirstOfRun,
                                    onToggleFavorite = {
                                        onToggleFavorite?.invoke(node)
                                    },
                                    onTranslate = onTranslate,
                                    onClearTranslation = onClearTranslation,
                                    onToolApproval = onToolApproval,
                                    onToolAnswer = onToolAnswer,
                                    lastMessage = index == lastMessageIndex,
                                )
                            }
                        }
                    }
                }
            }

            if (!loading && assistant?.allowConversationSystemPrompt == true && onConversationSystemPromptChange != null) {
                item(key = "ConversationSystemPrompt") {
                    ConversationSystemPromptButton(
                        customSystemPrompt = conversation.customSystemPrompt,
                        onSystemPromptChange = onConversationSystemPromptChange,
                    )
                }
            }

            if (loading) {
                item(LoadingIndicatorKey) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RabbitLoadingIndicator(
                            modifier = Modifier.size(28.dp)
                        )
                        AnimatedVisibility(
                            visible = processingStatus != null,
                        ) {
                            Text(
                                text = processingStatus ?: "",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // 为了能正确滚动到这
            item(ScrollBottomKey) {
                Spacer(
                    Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                )
            }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // 错误消息卡片
            ErrorCardsDisplay(
                errors = errors,
                onDismissError = onDismissError,
                onClearAllErrors = onClearAllErrors,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(5f)
            )

            // 完成选择
            AnimatedVisibility(
                visible = selecting,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = -(48).dp),
                enter = slideInVertically(
                    initialOffsetY = { it * 2 },
                ),
                exit = slideOutVertically(
                    targetOffsetY = { it * 2 },
                ),
            ) {
                HorizontalFloatingToolbar(
                    expanded = true,
                ) {
                    Tooltip(
                        tooltip = {
                            Text("Clear selection")
                        }
                    ) {
                        IconButton(
                            onClick = {
                                selecting = false
                                selectedItems.clear()
                            }
                        ) {
                            Icon(HugeIcons.Cancel01, null)
                        }
                    }
                    Tooltip(
                        tooltip = {
                            Text("Select all")
                        }
                    ) {
                        IconButton(
                            onClick = {
                                if (selectedItems.isNotEmpty()) {
                                    selectedItems.clear()
                                } else {
                                    selectedItems.addAll(conversation.messageNodes.map { it.id })
                                }
                            }
                        ) {
                            Icon(HugeIcons.CursorPointer01, null)
                        }
                    }
                    Tooltip(
                        tooltip = {
                            Text("Confirm")
                        }
                    ) {
                        FilledIconButton(
                            onClick = {
                                selecting = false
                                val messages = conversation.messageNodes.filter { it.id in selectedItems }
                                if (messages.isNotEmpty()) {
                                    showExportSheet = true
                                }
                            }
                        ) {
                            Icon(HugeIcons.Tick01, null)
                        }
                    }
                }
            }

            // 导出对话框
            ChatExportSheet(
                visible = showExportSheet,
                onDismissRequest = {
                    showExportSheet = false
                    selectedItems.clear()
                },
                conversation = conversation,
                selectedMessages = conversation.messageNodes.filter { it.id in selectedItems }
                    .map { it.currentMessage }
            )

            val captureProgress = LocalScrollCaptureInProgress.current

            // 消息快速跳转
            MessageJumper(
                show = isRecentScroll && !state.isScrollInProgress && settings.displaySetting.showMessageJumper && !captureProgress,
                onLeft = settings.displaySetting.messageJumperOnLeft,
                scope = scope,
                state = state
            )

            // Suggestion
            if (conversation.chatSuggestions.isNotEmpty() && !captureProgress) {
                ChatSuggestionsRow(
                    conversation = conversation,
                    onClickSuggestion = onClickSuggestion,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}

/**
 * 提取包含搜索词的文本片段，确保匹配词在开头可见
 */
private fun extractMatchingSnippet(
    text: String,
    query: String
): String {
    if (query.isBlank()) {
        return text
    }

    val matchIndex = text.indexOf(query, ignoreCase = true)
    if (matchIndex == -1) {
        return text
    }

    // 直接从匹配词开始显示，确保匹配词在最前面
    val snippet = text.substring(matchIndex)

    // 只在前面有内容时添加省略号
    return if (matchIndex > 0) {
        "...$snippet"
    } else {
        snippet
    }
}

private fun buildHighlightedText(
    text: String,
    query: String,
    highlightColor: Color
): AnnotatedString {
    if (query.isBlank()) {
        return AnnotatedString(text)
    }

    return buildAnnotatedString {
        var startIndex = 0
        var index = text.indexOf(query, startIndex, ignoreCase = true)

        while (index >= 0) {
            // 添加高亮前的文本
            append(text.substring(startIndex, index))

            // 添加高亮文本
            withStyle(
                style = SpanStyle(
                    background = highlightColor,
                    color = Color.Black
                )
            ) {
                append(text.substring(index, index + query.length))
            }

            startIndex = index + query.length
            index = text.indexOf(query, startIndex, ignoreCase = true)
        }

        // 添加剩余文本
        if (startIndex < text.length) {
            append(text.substring(startIndex))
        }
    }
}

@Composable
private fun ChatListPreview(
    innerPadding: PaddingValues,
    conversation: Conversation,
    settings: Settings,
    hazeState: HazeState,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onJumpToMessage: (Int) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }

    // 过滤消息，同时保留原始 index 避免后续 O(n) indexOf 查找
    val filteredMessages = remember(conversation.messageNodes, searchQuery) {
        if (searchQuery.isBlank()) {
            conversation.messageNodes.mapIndexed { index, node -> index to node }
        } else {
            conversation.messageNodes.mapIndexed { index, node -> index to node }
                .filter { (_, node) -> node.currentMessage.toText().contains(searchQuery, ignoreCase = true) }
        }
    }

    Column(
        modifier = Modifier
            .padding(top = innerPadding.calculateTopPadding())
            .fillMaxSize()
            .hazeSource(state = hazeState),
    ) {
        // 搜索框
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            placeholder = { Text(stringResource(R.string.history_page_search)) },
            leadingIcon = {
                Icon(
                    imageVector = HugeIcons.Search01,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(
                            imageVector = HugeIcons.Cancel01,
                            contentDescription = "Clear",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            },
            singleLine = true,
            shape = CircleShape,
            maxLines = 1,
        )

        // 消息预览
        LazyColumn(
            contentPadding = PaddingValues(16.dp) + PaddingValues(bottom = 32.dp + innerPadding.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            itemsIndexed(
                items = filteredMessages,
                key = { index, item -> item.second.id },
            ) { _, (originalIndex, node) ->
                val message = node.currentMessage
                val isUser = message.role == me.rerere.ai.core.MessageRole.USER
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (!isUser) Modifier.padding(end = 24.dp) else Modifier
                        ),
                    horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Row(
                            modifier = Modifier
                                .clickable {
                                    onJumpToMessage(originalIndex)
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val highlightColor = MaterialTheme.colorScheme.tertiaryContainer
                            val highlightedText = remember(searchQuery, message) {
                                val fullText = message.toText().trim().ifBlank { "[...]" }
                                val messageText = extractMatchingSnippet(
                                    text = fullText,
                                    query = searchQuery
                                )
                                buildHighlightedText(
                                    text = messageText,
                                    query = searchQuery,
                                    highlightColor = highlightColor
                                )
                            }
                            Text(
                                text = highlightedText,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatSuggestionsRow(
    modifier: Modifier = Modifier,
    conversation: Conversation,
    onClickSuggestion: (String) -> Unit
) {
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(conversation.chatSuggestions) { suggestion ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable {
                        onClickSuggestion(suggestion)
                    }
                    .background(MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp))
                    .padding(vertical = 4.dp, horizontal = 8.dp),
            ) {
                Text(
                    text = suggestion,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun BoxScope.MessageJumper(
    show: Boolean,
    onLeft: Boolean,
    scope: CoroutineScope,
    state: LazyListState
) {
    AnimatedVisibility(
        visible = show,
        modifier = Modifier.align(if (onLeft) Alignment.CenterStart else Alignment.CenterEnd),
        enter = slideInHorizontally(
            initialOffsetX = { if (onLeft) -it * 2 else it * 2 },
        ),
        exit = slideOutHorizontally(
            targetOffsetX = { if (onLeft) -it * 2 else it * 2 },
        )
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = {
                    scope.launch {
                        state.scrollToItem(0)
                    }
                },
                shape = CircleShape,
                tonalElevation = 4.dp,
                color = MaterialTheme.colorScheme.surfaceColorAtElevation(
                    4.dp
                ).copy(alpha = 0.65f)
            ) {
                Icon(
                    imageVector = HugeIcons.ArrowUpDouble,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(4.dp)
                )
            }
            Surface(
                onClick = {
                    scope.launch {
                        state.animateScrollToItem(
                            (state.firstVisibleItemIndex - 1).fastCoerceAtLeast(
                                0
                            )
                        )
                    }
                },
                shape = CircleShape,
                tonalElevation = 4.dp,
                color = MaterialTheme.colorScheme.surfaceColorAtElevation(
                    4.dp
                ).copy(alpha = 0.65f)
            ) {
                Icon(
                    imageVector = HugeIcons.ArrowUp01,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(4.dp)
                )
            }
            Surface(
                onClick = {
                    scope.launch {
                        state.animateScrollToItem(state.firstVisibleItemIndex + 1)
                    }
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceColorAtElevation(
                    4.dp
                ).copy(alpha = 0.65f)
            ) {
                Icon(
                    imageVector = HugeIcons.ArrowDown01,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(4.dp)
                )
            }
            Surface(
                onClick = {
                    scope.launch {
                        state.scrollToItem(state.layoutInfo.totalItemsCount - 1)
                    }
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceColorAtElevation(
                    4.dp
                ).copy(alpha = 0.65f),
            ) {
                Icon(
                    imageVector = HugeIcons.ArrowDownDouble,
                    contentDescription = stringResource(R.string.chat_page_scroll_to_bottom),
                    modifier = Modifier
                        .padding(4.dp)
                )
            }
        }
    }
}
/** 语音通话消息判定:任一 Text 部件带 voice_call 元数据(用户侧 enqueue 时打,助手侧生成时打) */
private fun UIMessage.isVoiceCallMessage(): Boolean = parts.any {
    it is UIMessagePart.Text &&
        (it.metadata?.get("voice_call") as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull == "true"
}

private fun UIMessage.voiceCallId(): String? = parts.firstNotNullOfOrNull { part ->
    (part as? UIMessagePart.Text)?.metadata?.get("call_id")
        ?.let { v -> (v as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }
}

/** 是否同一通电话:有 call_id 按 id 比对;无(旧数据/聊天页语音模式)按时间同日相差<=3分钟归组 */
private fun sameVoiceCall(a: UIMessage, b: UIMessage): Boolean {
    val ca = a.voiceCallId()
    val cb = b.voiceCallId()
    if (ca != null && cb != null) return ca == cb
    if (a.createdAt.date != b.createdAt.date) return false
    val ma = a.createdAt.hour * 60 + a.createdAt.minute
    val mb = b.createdAt.hour * 60 + b.createdAt.minute
    return kotlin.math.abs(ma - mb) <= 3
}

/** 聊天列表展示单元:普通消息节点 / 语音通话收纳组 / 群聊收纳组 / 游戏记录组 */
private sealed interface CallDisplay {
    val startIndex: Int
    val endIndex: Int

    /** 跳转/滚动用的稳定 key(节点 id) */
    fun keyOf(nodes: List<MessageNode>): Any
}

private data class CallDisplayNode(val index: Int) : CallDisplay {
    override val startIndex get() = index
    override val endIndex get() = index
    override fun keyOf(nodes: List<MessageNode>): Any = nodes[index].id
}

private data class CallDisplayGroup(
    override val startIndex: Int,
    override val endIndex: Int,
) : CallDisplay {
    override fun keyOf(nodes: List<MessageNode>): Any = nodes[startIndex].id
}

private data class GroupChatDisplayGroup(
    override val startIndex: Int,
    override val endIndex: Int,
    val groupId: String,
    val messageIndices: List<Int>,
) : CallDisplay {
    override fun keyOf(nodes: List<MessageNode>): Any = nodes[startIndex].id
}

private data class GameDisplayGroup(
    override val startIndex: Int,
    override val endIndex: Int,
    val gameId: String,
    val gameKind: String,
    val messageIndices: List<Int>,
) : CallDisplay {
    override fun keyOf(nodes: List<MessageNode>): Any = nodes[startIndex].id
}

/**
 * 归组:
 * - 连续的通话消息(同 call_id 或时间相近)折叠为一段;
 * - 已结束的群聊(带 group_end 标记)按 group_id 整段折叠成群聊卡;
 * - 游戏记录按 game_id 折叠成游戏记录卡;
 * - 合成消息不展示也不打断归组。
 */
private fun buildCallDisplayItems(nodes: List<MessageNode>): List<CallDisplay> {
    val endedGroups = mutableSetOf<String>()
    val gameIds = mutableSetOf<String>()
    nodes.forEach { node ->
        val msg = node.currentMessage
        if (msg.isSynthetic) return@forEach
        msg.groupId()?.let { gid -> if (msg.isGroupEnded()) endedGroups.add(gid) }
        msg.gameId()?.let { gameIds.add(it) }
    }
    val items = mutableListOf<CallDisplay>()
    val emittedGroups = mutableSetOf<String>()
    val emittedGames = mutableSetOf<String>()
    var i = 0
    while (i < nodes.size) {
        val message = nodes[i].currentMessage
        if (message.isSynthetic) {
            i += 1
            continue
        }
        val gid = message.groupId()
        if (gid != null && gid in endedGroups) {
            if (gid !in emittedGroups) {
                emittedGroups.add(gid)
                val indices = nodes.indices.filter { idx ->
                    val m = nodes[idx].currentMessage
                    !m.isSynthetic && m.groupId() == gid
                }
                if (indices.isNotEmpty()) {
                    items.add(GroupChatDisplayGroup(indices.first(), indices.last(), gid, indices))
                }
            }
            i += 1
            continue
        }
        val gameId = message.gameId()
        if (gameId != null && gameId in gameIds) {
            if (gameId !in emittedGames) {
                emittedGames.add(gameId)
                val indices = nodes.indices.filter { idx ->
                    val m = nodes[idx].currentMessage
                    !m.isSynthetic && m.gameId() == gameId
                }
                if (indices.isNotEmpty()) {
                    val kind = nodes[indices.first()].currentMessage.gameKind().orEmpty()
                    items.add(GameDisplayGroup(indices.first(), indices.last(), gameId, kind, indices))
                }
            }
            i += 1
            continue
        }
        if (message.isVoiceCallMessage()) {
            var j = i
            while (j + 1 < nodes.size &&
                !nodes[j + 1].currentMessage.isSynthetic &&
                nodes[j + 1].currentMessage.isVoiceCallMessage() &&
                sameVoiceCall(nodes[j].currentMessage, nodes[j + 1].currentMessage)
            ) j += 1
            items.add(CallDisplayGroup(i, j))
            i = j + 1
        } else {
            items.add(CallDisplayNode(i))
            i += 1
        }
    }
    return items
}

/**
 * 语音通话收纳卡(便签/记事本风,主题色适配):同一通电话的全部消息收纳进一张便签,
 * 收起时一行卡片(方向+轮数+时长+时间),点开查看全文;左侧主题色竖线=记事本装订边,
 * 背景用 primaryContainer 半透明+主题色细描边,深浅色主题自动适配。
 */
@Composable
private fun CallRecordCard(
    messages: List<UIMessage>,
    assistantName: String,
    userName: String,
) {
    val first = messages.firstOrNull() ?: return
    val last = messages.last()
    var expanded by rememberSaveable(first.id.toString()) { mutableStateOf(false) }
    val rounds = messages.count { it.role == MessageRole.USER }
    val durationSec = java.time.Duration.between(
        first.createdAt.toJavaLocalDateTime(),
        last.createdAt.toJavaLocalDateTime(),
    ).seconds.coerceAtLeast(0)
    val durationText = formatCallCardDuration(durationSec)
    val initiatedByAssistant = messages.any { message ->
        message.parts.filterIsInstance<UIMessagePart.Text>().any {
            (it.metadata?.get("call_from") as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull == "assistant"
        }
    }
    // 方向文案用真实称呼(r274验收:不出现「TA」泛称)
    val direction = if (initiatedByAssistant) "${assistantName}打来的" else "${userName}拨打的"
    val timeText = "%02d:%02d".format(first.createdAt.hour, first.createdAt.minute)
    // C 版设计:收起=主题色渐变玻璃胶囊(与液态玻璃气泡一族),展开=切到明面面板(可读性优先)。
    // 去掉了旧版的装订边竖线/描边/"点击查看全文"死文案。
    Surface(
        onClick = { expanded = !expanded },
        shape = if (expanded) RoundedCornerShape(20.dp) else RoundedCornerShape(28.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.background(
                if (expanded) {
                    SolidColor(MaterialTheme.colorScheme.surface)
                } else {
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.surface,
                        )
                    )
                }
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 玻璃圆徽章:白蒙层圆形
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("📞")
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "语音通话 · $direction",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "$rounds 轮 · $timeText",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = durationText,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = HugeIcons.ArrowDown01,
                    contentDescription = if (expanded) "收起" else "展开",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(16.dp)
                        .rotate(if (expanded) 180f else 0f),
                )
            }
            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    messages.forEach { message -> CallRecordEntry(message, assistantName) }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "通话结束 · 共 $rounds 轮 · $durationText",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/** 收纳卡里的一轮:角色+时间+语音条(可回放)+全文 */
@Composable
private fun CallRecordEntry(
    message: UIMessage,
    assistantName: String,
) {
    val isUser = message.role == MessageRole.USER
    Column(modifier = Modifier.padding(top = 6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (isUser) "你" else assistantName,
                style = MaterialTheme.typography.labelSmall,
                color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
            )
            Text(
                text = "%02d:%02d".format(message.createdAt.hour, message.createdAt.minute),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // 用户语音条:保留可回放气泡
        message.parts.filterIsInstance<UIMessagePart.Audio>().firstOrNull()?.let { audio ->
            Spacer(Modifier.height(4.dp))
            VoiceMessageBubble(part = audio)
        }
        // 文字内容(用户侧=语音转写,助手侧=回复原文);剥离 <split/>/<wake> 标记防通话全文裸露
        val text = me.rerere.rikkahub.service.stripChatControlMarkers(
            message.parts.filterIsInstance<UIMessagePart.Text>()
                .joinToString("\n") { it.text }
        )
        if (text.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

private fun formatCallCardDuration(sec: Long): String = when {
    sec < 60L -> "${sec}秒"
    sec < 3600L -> "${sec / 60L}分${sec % 60L}秒"
    else -> "${sec / 3600L}小时${(sec % 3600L) / 60L}分"
}

/** 群聊收纳卡:结束时按 group_id 折叠整段群聊(收起=胶囊,展开=带头像昵称的发言记录) */
@Composable
private fun GroupChatRecordCard(
    messages: List<UIMessage>,
    title: String? = null,
    assistantName: String,
    assistantAvatar: Avatar,
    userName: String,
) {
    val first = messages.firstOrNull() ?: return
    var expanded by rememberSaveable(first.id.toString()) { mutableStateOf(false) }
    val names = messages.filter { it.groupAuthor() != "user" }
        .mapNotNull { m -> m.groupAuthorName()?.takeIf { it.isNotBlank() } }
        .distinct()
    val titleText = title?.takeIf { it.isNotBlank() }
        ?: if (names.isEmpty()) "群聊" else "群聊 · ${names.joinToString("、")}"
    val rounds = messages.count { it.role == MessageRole.USER }
    val timeText = "%02d:%02d".format(first.createdAt.hour, first.createdAt.minute)
    Surface(
        onClick = { expanded = !expanded },
        shape = if (expanded) RoundedCornerShape(20.dp) else RoundedCornerShape(28.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.background(
                if (expanded) {
                    SolidColor(MaterialTheme.colorScheme.surface)
                } else {
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.surface,
                        )
                    )
                }
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("👥")
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "$rounds 轮 · $timeText · 共 ${messages.size} 条",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = HugeIcons.ArrowDown01,
                    contentDescription = if (expanded) "收起" else "展开",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(16.dp)
                        .rotate(if (expanded) 180f else 0f),
                )
            }
            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    messages.forEach { message ->
                        GroupRecordEntry(message, assistantName, assistantAvatar, userName)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "群聊结束 · 共 ${messages.size} 条",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupRecordEntry(
    message: UIMessage,
    assistantName: String,
    assistantAvatar: Avatar,
    userName: String,
) {
    val author = message.groupAuthor()
    val isUser = author == "user" || message.role == MessageRole.USER
    val isHost = author == "host"
    val name = message.groupAuthorName()?.takeIf { it.isNotBlank() } ?: when {
        isUser -> userName
        isHost -> assistantName
        else -> "模型"
    }
    Column(modifier = Modifier.padding(top = 6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (isUser) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "我",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            } else if (isHost) {
                UIAvatar(
                    name = assistantName,
                    value = assistantAvatar,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                AutoAIIcon(
                    name = name,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = name,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
            )
            Text(
                text = "%02d:%02d".format(message.createdAt.hour, message.createdAt.minute),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val quoteSnippet = message.quoteText()?.takeIf { it.isNotBlank() }
        if (quoteSnippet != null) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = "引用 ${message.quoteAuthor()?.takeIf { it.isNotBlank() } ?: "消息"}：$quoteSnippet",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val text = me.rerere.rikkahub.service.stripChatControlMarkers(
            message.parts.filterIsInstance<UIMessagePart.Text>()
                .joinToString("\n") { it.text }
        ).trim()
        if (text.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            MarkdownBlock(
                content = text,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        val stickerUrls = message.parts.mapNotNull { p ->
            when (p) {
                is UIMessagePart.Image -> p.url.takeIf { it.isNotBlank() }
                is UIMessagePart.Tool -> if (p.toolName == "send_sticker") p.stickerUrlFromOutput() else null
                else -> null
            }
        }
        stickerUrls.forEach { url ->
            Spacer(Modifier.height(2.dp))
            ZoomableAsyncImage(
                model = url,
                contentDescription = "表情包",
                modifier = Modifier.height(96.dp),
            )
        }
    }
}

/** 游戏记录卡:游戏过程写进当前对话,按 game_id 折叠;收起/展开,内容已进入助手上下文 */
@Composable
private fun GameRecordCard(
    messages: List<UIMessage>,
    gameId: String,
    gameKind: String,
    assistantName: String,
    assistantAvatar: Avatar,
    userName: String,
    onEndGame: (String) -> Unit,
) {
    val first = messages.firstOrNull() ?: return
    var expanded by rememberSaveable(first.id.toString()) { mutableStateOf(false) }
    val kind = gameKind.ifBlank { messages.firstNotNullOfOrNull { it.gameKind() }.orEmpty() }
    val isMonopoly = kind == "monopoly"
    val title = if (isMonopoly) "游戏室 · 大富翁 · 小镇漫步" else "游戏室 · 真心话大冒险"
    val icon = if (isMonopoly) "🎲" else "🎭"
    val rounds = messages.maxOfOrNull { it.gameRound() } ?: 0
    val roundsLabel = if (isMonopoly) "$rounds 回合" else "$rounds 轮"
    val ended = messages.any { it.isGameEnded() }
    val timeText = "%02d:%02d".format(first.createdAt.hour, first.createdAt.minute)
    Surface(
        onClick = { expanded = !expanded },
        shape = if (expanded) RoundedCornerShape(20.dp) else RoundedCornerShape(28.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.background(
                if (expanded) {
                    SolidColor(MaterialTheme.colorScheme.surface)
                } else {
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.surface,
                        )
                    )
                }
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(icon)
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "和$assistantName · $roundsLabel · $timeText",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!ended) {
                    Text(
                        text = "结束游戏",
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.65f))
                            .clickable { onEndGame(gameId) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Icon(
                    imageVector = HugeIcons.ArrowDown01,
                    contentDescription = if (expanded) "收起" else "展开",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(16.dp)
                        .rotate(if (expanded) 180f else 0f),
                )
            }
            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    messages.forEach { message ->
                        GameRecordEntry(message, assistantName, assistantAvatar, userName)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (ended) "游戏结束 · 共 $roundsLabel" else "游戏进行中 · 共 $roundsLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun GameRecordEntry(
    message: UIMessage,
    assistantName: String,
    assistantAvatar: Avatar,
    userName: String,
) {
    val isUser = message.gameAuthor() == "user" || message.role == MessageRole.USER
    val name = message.gameAuthorName()?.takeIf { it.isNotBlank() }
        ?: if (isUser) userName else assistantName
    Column(modifier = Modifier.padding(top = 6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (isUser) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "我",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            } else {
                UIAvatar(
                    name = assistantName,
                    value = assistantAvatar,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = name,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
            )
            Text(
                text = "%02d:%02d".format(message.createdAt.hour, message.createdAt.minute),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val text = me.rerere.rikkahub.service.stripChatControlMarkers(
            message.parts.filterIsInstance<UIMessagePart.Text>()
                .joinToString("\n") { it.text }
        ).trim()
        if (text.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
