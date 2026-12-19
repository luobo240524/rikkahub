package me.rerere.rikkahub.ui.pages.groupchat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.ArrowLeft01
import me.rerere.hugeicons.stroke.ArrowUp01
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.Check
import me.rerere.hugeicons.stroke.Settings02
import me.rerere.rikkahub.data.ai.tools.local.LocalToolOption
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.data.groupchat.GroupQuote
import me.rerere.rikkahub.data.groupchat.ModelGroupMember
import me.rerere.rikkahub.data.groupchat.ModelGroupSession
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.MessageNode
import me.rerere.rikkahub.data.stickers.StickerStore
import me.rerere.rikkahub.service.forceSplitText
import me.rerere.rikkahub.ui.components.ai.SimpleFaceIcon
import me.rerere.rikkahub.ui.components.ai.StickerPanel
import me.rerere.rikkahub.ui.components.message.ChatMessage
import me.rerere.rikkahub.ui.components.richtext.ZoomableAsyncImage
import me.rerere.rikkahub.ui.components.ui.AutoAIIcon
import me.rerere.rikkahub.ui.components.ui.UIAvatar
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.pages.chat.AssistantBackground
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf

private val INITIATIVE_LABELS = listOf(
    "always" to "每轮都说",
    "random" to "随机插话",
    "mentioned" to "被点名才说",
    "silent" to "潜水静默",
)

private fun initiativeLabel(value: String): String =
    INITIATIVE_LABELS.firstOrNull { it.first == value }?.second ?: "随机插话"

private val ORDER_LABELS = listOf(
    "sequential" to "顺序发言",
    "random" to "每轮随机",
    "mentioned" to "只被点名",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ModelGroupChatPage(
    conversationId: String? = null,
    vm: ModelGroupChatVM = koinViewModel(parameters = { parametersOf(conversationId.orEmpty()) }),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    val scope = rememberCoroutineScope()
    val stickerStore: StickerStore = koinInject()
    val stickers = stickerStore.stickers.collectAsStateWithLifecycle().value.sortedByDescending { it.pinned }
    var input by rememberSaveable { mutableStateOf("") }
    var showStickerPanel by remember { mutableStateOf(false) }
    var quoted by remember { mutableStateOf<GroupQuote?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    var showResumeDialog by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var pickerSelected by remember { mutableStateOf(setOf<String>()) }
    val listState = rememberLazyListState()
    val activeSession = state.session?.takeIf { it.active }

    // 没有进行中的群聊:有历史会话 → 让用户选继续上次还是开新会话;没有历史 → 直接选人开新会话
    LaunchedEffect(state.loading, activeSession?.groupId, state.archived.size) {
        if (!state.loading && activeSession == null) {
            if (state.archived.isNotEmpty()) showResumeDialog = true else showPicker = true
        } else if (activeSession != null) {
            showResumeDialog = false
        }
    }

    val totalCount = state.messages.size + (if (state.streamingGuest != null) 1 else 0)
    LaunchedEffect(totalCount, state.messages.lastOrNull()?.content?.length, state.streamingGuest?.text?.length) {
        if (totalCount > 0) {
            listState.animateScrollToItem((totalCount - 1).coerceAtLeast(0))
        }
    }

    val memberNames = buildList {
        if (state.assistantName.isNotBlank()) add(state.assistantName)
        activeSession?.members?.forEach { add(it.displayName.ifBlank { it.providerName.ifBlank { "模型" } }) }
    }
    // 群聊气泡(材质/宽度/配色/形状)与聊天背景全部跟随当前助手设置
    val settings = LocalSettings.current
    val effectiveAssistant = settings.assistants.firstOrNull { it.id.toString() == state.assistantId }
        ?: state.assistant
        ?: settings.getCurrentAssistant()
    val bubbleAssistant = remember(effectiveAssistant) {
        effectiveAssistant.copy(
            showHeaderInfo = false,
            avatarPosition = "top",
            splitMessages = false,
        )
    }
    val canSendSticker = effectiveAssistant.localTools.contains(LocalToolOption.SendSticker)
    val hazeState = rememberHazeState()
    val backdrop = rememberLayerBackdrop()
    val blurAllowed = state.messages.size <= 120 || !settings.displaySetting.lowPerfAutoDowngrade

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .layerBackdrop(backdrop)
        ) {
            AssistantBackground(
                setting = settings,
                assistant = effectiveAssistant,
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(hazeState),
            )
        }
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(HugeIcons.ArrowLeft01, "返回")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = activeSession?.title?.takeIf { it.isNotBlank() } ?: "群聊",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (activeSession == null) "拉几个模型一起聊"
                            else memberNames.joinToString("、"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    if (activeSession != null) {
                        IconButton(
                            onClick = { showSettings = true },
                        ) {
                            Icon(HugeIcons.Settings02, "群聊设置")
                        }
                        TextButton(
                            onClick = {
                                vm.endGroup()
                                navController.popBackStack()
                            },
                            enabled = !state.roundActive,
                        ) {
                            Text("结束")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                ),
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (activeSession != null) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item {
                        MemberChip(
                            name = state.assistantName.ifBlank { "助手" },
                            isHost = true,
                            modelId = null,
                            avatar = state.assistantAvatar,
                            enabled = !state.roundActive,
                            onClick = { input = appendMention(input, state.assistantName) },
                            onLongClick = null,
                            onRemove = null,
                        )
                    }
                    items(activeSession.members, key = { it.modelId }) { member ->
                        val name = member.displayName.ifBlank { member.providerName.ifBlank { "模型" } }
                        MemberChip(
                            name = name,
                            isHost = false,
                            modelId = member.modelId,
                            avatar = null,
                            enabled = !state.roundActive,
                            onClick = { input = appendMention(input, name) },
                            onLongClick = if (state.roundActive) null else ({ vm.removeMember(member.modelId) }),
                            onRemove = if (state.roundActive) null else ({ vm.removeMember(member.modelId) }),
                        )
                    }
                    item {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.Transparent,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(enabled = !state.roundActive) {
                                    pickerSelected = activeSession.members.map { it.modelId }.toSet()
                                    showPicker = true
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    HugeIcons.Add01,
                                    null,
                                    modifier = Modifier.size(15.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    "拉人",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            if (state.error != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = state.error.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = vm::dismissError) {
                            Text("知道了")
                        }
                    }
                }
            }

            if (activeSession == null) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (state.loading) {
                        CircularProgressIndicator()
                    } else {
                        Text(
                            text = "拉几个模型进来，和你跟 ${state.assistantName.ifBlank { "TA" }} 一起聊天吧。",
                            modifier = Modifier.padding(horizontal = 24.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (state.messages.isEmpty() && state.streamingGuest == null) {
                        item {
                            Text(
                                text = "对群里说点什么吧，大家会按设置里的顺序和主动性接话；也可以 @ 成员点名。",
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 16.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(state.messages, key = { it.id }) { msg ->
                        GroupMessageItem(
                            msg = msg,
                            assistantName = state.assistantName,
                            assistantAvatar = state.assistantAvatar,
                            bubbleAssistant = bubbleAssistant,
                            hazeState = hazeState,
                            backdrop = backdrop,
                            blurAllowed = blurAllowed,
                            onQuote = if (!state.roundActive) {
                                {
                                    quoted = GroupQuote(
                                        author = msg.authorName,
                                        text = quoteSnippet(msg),
                                        id = msg.id,
                                    )
                                }
                            } else null,
                        )
                    }
                    state.streamingGuest?.let { guest ->
                        item(key = "streaming_${guest.modelId}") {
                            StreamingGuestItem(
                                guest = guest,
                                bubbleAssistant = bubbleAssistant,
                                hazeState = hazeState,
                                backdrop = backdrop,
                                blurAllowed = blurAllowed,
                            )
                        }
                    }
                    if (state.roundActive && state.status != null && state.streamingGuest == null) {
                        item(key = "status") {
                            Text(
                                text = state.status.orEmpty(),
                                modifier = Modifier.padding(start = 38.dp, top = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (showStickerPanel && activeSession != null && !state.roundActive && canSendSticker) {
                StickerPanel(
                    stickers = stickers,
                    stickerUrl = { sticker -> stickerStore.fileUrl(sticker) },
                    store = stickerStore,
                    onPick = { sticker ->
                        showStickerPanel = false
                        val text = input
                        input = ""
                        val q = quoted
                        quoted = null
                        vm.send(text, stickers = listOf(sticker), quote = q)
                    },
                    onImportUrls = { entries ->
                        scope.launch {
                            entries.forEach { (url, desc) -> stickerStore.addFromUrl(url, desc) }
                        }
                    },
                    onImportUri = { uri, desc ->
                        scope.launch { stickerStore.addFromUri(uri, desc) }
                    },
                    onRemove = { sticker -> stickerStore.remove(sticker.id) },
                )
            }
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                tonalElevation = 2.dp,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().imePadding().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    quoted?.let { q ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "『引用』${q.author.ifBlank { "消息" }}：${q.text}".take(80),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { quoted = null }) {
                                    Text("✕")
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("对群里说点什么…") },
                            shape = RoundedCornerShape(24.dp),
                            maxLines = 4,
                            enabled = activeSession != null && !state.roundActive,
                        )
                        if (activeSession != null && !state.roundActive && canSendSticker) {
                            IconButton(onClick = { showStickerPanel = !showStickerPanel }) {
                                SimpleFaceIcon()
                            }
                        }
                        if (state.roundActive) {
                            FilledIconButton(
                                onClick = vm::stopRound,
                                enabled = activeSession != null,
                            ) {
                                Icon(HugeIcons.Cancel01, "停止生成")
                            }
                        } else {
                            FilledIconButton(
                                onClick = {
                                    val text = input
                                    input = ""
                                    val q = quoted
                                    quoted = null
                                    showStickerPanel = false
                                    vm.send(text, quote = q)
                                },
                                enabled = input.isNotBlank() && activeSession != null,
                            ) {
                                Icon(HugeIcons.ArrowUp01, "发送")
                            }
                        }
                    }
                }
            }
        }
    }
    }

    if (showResumeDialog && activeSession == null) {
        ResumeGroupDialog(
            archived = state.archived,
            onResume = { session ->
                showResumeDialog = false
                vm.resumeSession(session)
            },
            onNew = {
                showResumeDialog = false
                pickerSelected = emptySet()
                showPicker = true
            },
            onDismiss = {
                showResumeDialog = false
                navController.popBackStack()
            },
        )
    }

    if (showPicker) {
        MemberPickerDialog(
            options = state.options,
            selectedIds = if (activeSession != null) activeSession.members.map { it.modelId }.toSet()
            else pickerSelected,
            editMode = activeSession != null,
            onToggle = { option ->
                if (activeSession != null) {
                    vm.toggleMember(option)
                } else {
                    pickerSelected = if (option.modelId in pickerSelected) pickerSelected - option.modelId
                    else pickerSelected + option.modelId
                }
            },
            onConfirm = {
                if (activeSession == null) {
                    val selected = state.options.filter { it.modelId in pickerSelected }
                    vm.startGroup(selected)
                }
                showPicker = false
            },
            onDismiss = {
                showPicker = false
                if (activeSession == null) navController.popBackStack()
            },
        )
    }

    if (showSettings && activeSession != null) {
        GroupSettingsSheet(
            session = activeSession,
            assistantName = state.assistantName,
            assistantAvatar = state.assistantAvatar,
            onDismiss = { showSettings = false },
            onSetOrder = vm::setOrder,
            onSetHostInitiative = vm::setHostInitiative,
            onSetMemberInitiative = vm::setMemberInitiative,
            onSetAutoContinue = vm::setAutoContinue,
            onRemoveMember = vm::removeMember,
        )
    }
}

private fun appendMention(input: String, name: String): String {
    val n = name.trim()
    if (n.isEmpty()) return input
    return if (input.isBlank()) "@$n " else input.trimEnd() + " @" + n + " "
}

private fun quoteSnippet(msg: GroupMessageUi): String =
    msg.content.trim().take(120).ifBlank { if (msg.stickers.isNotEmpty()) "[表情包]" else "[消息]" }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MemberChip(
    name: String,
    isHost: Boolean,
    modelId: String?,
    avatar: me.rerere.rikkahub.data.model.Avatar?,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onRemove: (() -> Unit)?,
) {
    val background = if (isHost) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
    val foreground = if (isHost) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val base = Modifier
        .clip(RoundedCornerShape(50))
        .background(background)
        .combinedClickable(
            enabled = enabled,
            onClick = onClick,
            onLongClick = onLongClick,
        )
        .padding(start = 4.dp, end = if (onRemove != null) 2.dp else 10.dp, top = 4.dp, bottom = 4.dp)
    Row(
        modifier = base,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (isHost && avatar != null) {
            UIAvatar(
                name = name,
                value = avatar,
                modifier = Modifier.size(26.dp),
            )
        } else {
            AutoAIIcon(
                name = name,
                modifier = Modifier.size(26.dp),
            )
        }
        Text(
            text = name,
            style = MaterialTheme.typography.labelMedium,
            color = foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (onRemove != null && !isHost) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable(enabled = enabled, onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "×",
                    style = MaterialTheme.typography.labelMedium,
                    color = foreground.copy(alpha = 0.75f),
                )
            }
        }
    }
}

@Composable
private fun GroupBubbleText(
    text: String,
    role: MessageRole,
    assistant: Assistant?,
    hazeState: HazeState?,
    backdrop: Backdrop?,
    blurAllowed: Boolean,
    loading: Boolean = false,
    onQuote: (() -> Unit)? = null,
) {
    val segments = remember(text) {
        forceSplitText(text).map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf(text) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        segments.forEach { segment ->
            val node = remember(segment, role) {
                MessageNode.of(
                    UIMessage(
                        role = role,
                        parts = listOf(UIMessagePart.Text(segment)),
                    )
                )
            }
            // 直接复用聊天页 ChatMessage 的气泡渲染:材质(默认/磨砂/玻璃/水珠/液态玻璃)、
            // 气泡最大宽度、形状、颜色/不透明度、字体、正则与边框美化全部跟随当前助手设置
            ChatMessage(
                node = node,
                assistant = assistant,
                showDateTime = false,
                showActionsRow = false,
                hazeState = hazeState,
                backdrop = backdrop,
                blurAllowed = blurAllowed,
                loading = loading,
                onQuoteMessage = { onQuote?.invoke() },
                onFork = {},
                onRegenerate = {},
                onEdit = { onQuote?.invoke() },
                onShare = {},
                onDelete = {},
                onUpdate = {},
            )
        }
    }
}

@Composable
private fun GroupQuoteBanner(quote: GroupQuote, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    ) {
        Text(
            text = "引用 ${quote.author.ifBlank { "消息" }}：${quote.text}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun GroupMessageItem(
    msg: GroupMessageUi,
    assistantName: String,
    assistantAvatar: me.rerere.rikkahub.data.model.Avatar,
    bubbleAssistant: Assistant?,
    hazeState: HazeState?,
    backdrop: Backdrop?,
    blurAllowed: Boolean,
    onQuote: (() -> Unit)? = null,
) {
    if (msg.role == "user") {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                msg.quote?.let { quote ->
                    GroupQuoteBanner(quote = quote, modifier = Modifier.widthIn(max = 280.dp))
                }
                if (msg.content.isNotBlank()) {
                    GroupBubbleText(
                        text = msg.content,
                        role = MessageRole.USER,
                        assistant = bubbleAssistant,
                        hazeState = hazeState,
                        backdrop = backdrop,
                        blurAllowed = blurAllowed,
                        onQuote = onQuote,
                    )
                }
                msg.stickers.forEach { url ->
                    ZoomableAsyncImage(
                        model = url,
                        contentDescription = "表情包",
                        modifier = Modifier.height(120.dp),
                    )
                }
            }
        }
        return
    }
    val isHost = msg.role == "host"
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        if (isHost) {
            UIAvatar(
                name = assistantName.ifBlank { "助手" },
                value = assistantAvatar,
                modifier = Modifier.padding(top = 2.dp).size(30.dp),
            )
        } else {
            AutoAIIcon(
                name = msg.authorName,
                modifier = Modifier.padding(top = 2.dp).size(30.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = msg.authorName,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(3.dp))
            msg.quote?.let { quote ->
                GroupQuoteBanner(
                    quote = quote,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                )
            }
            if (msg.content.isBlank() && msg.stickers.isEmpty()) {
                GroupBubbleText(
                    text = "…",
                    role = MessageRole.ASSISTANT,
                    assistant = bubbleAssistant,
                    hazeState = hazeState,
                    backdrop = backdrop,
                    blurAllowed = blurAllowed,
                    onQuote = onQuote,
                )
            } else {
                if (msg.content.isNotBlank()) {
                    GroupBubbleText(
                        text = msg.content,
                        role = MessageRole.ASSISTANT,
                        assistant = bubbleAssistant,
                        hazeState = hazeState,
                        backdrop = backdrop,
                        blurAllowed = blurAllowed,
                        onQuote = onQuote,
                    )
                }
                msg.stickers.forEach { url ->
                    Spacer(Modifier.height(4.dp))
                    ZoomableAsyncImage(
                        model = url,
                        contentDescription = "表情包",
                        modifier = Modifier.height(120.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StreamingGuestItem(
    guest: StreamingGuestUi,
    bubbleAssistant: Assistant?,
    hazeState: HazeState?,
    backdrop: Backdrop?,
    blurAllowed: Boolean,
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        AutoAIIcon(
            name = guest.name,
            modifier = Modifier.padding(top = 2.dp).size(30.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = guest.name,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(3.dp))
            GroupBubbleText(
                text = guest.text.ifEmpty { "正在想…" },
                role = MessageRole.ASSISTANT,
                assistant = bubbleAssistant,
                hazeState = hazeState,
                backdrop = backdrop,
                blurAllowed = blurAllowed,
                loading = true,
            )
        }
    }
}

@Composable
private fun ResumeGroupDialog(
    archived: List<ModelGroupSession>,
    onResume: (ModelGroupSession) -> Unit,
    onNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("继续上次群聊？") },
        text = {
            Column {
                Text(
                    text = "上次群聊的记录还在。可以接着上次继续聊，也可以开一个新会话。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                ) {
                    archived.asReversed().take(6).forEach { session ->
                        val names = session.members.joinToString("、") {
                            it.displayName.ifBlank { it.providerName.ifBlank { "模型" } }
                        }
                        val displayTitle = session.title.ifBlank { names.ifBlank { "群聊" } }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onResume(session) }
                                .padding(horizontal = 6.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("👥")
                            }
                            Spacer(Modifier.width(9.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displayTitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (session.endedAt > 0) "上次聊天 · 点击继续" else "点击继续",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = "继续 ›",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onNew) {
                Text("开新会话")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("返回")
            }
        },
    )
}

@Composable
private fun MemberPickerDialog(
    options: List<GroupModelOption>,
    selectedIds: Set<String>,
    editMode: Boolean,
    onToggle: (GroupModelOption) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editMode) "管理群成员" else "拉模型进群") },
        text = {
            Column {
                Text(
                    text = "从已配置的模型里挑成员 —— 选的是模型，不是助手",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                if (options.isEmpty()) {
                    Text(
                        text = "还没有已配置的模型，请先去 设置 → 模型 里添加。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        options.forEach { option ->
                            val selected = option.modelId in selectedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                        } else {
                                            Color.Transparent
                                        }
                                    )
                                    .clickable { onToggle(option) }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AutoAIIcon(
                                    name = option.label.ifBlank { option.rawModelId },
                                    modifier = Modifier.size(28.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = option.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    Text(
                                        text = listOf(option.providerName, option.rawModelId)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = HugeIcons.Check,
                                            contentDescription = "已选",
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = editMode || selectedIds.isNotEmpty(),
            ) {
                Text(if (editMode) "完成" else "开始群聊")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (editMode) "取消" else "返回")
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupSettingsSheet(
    session: ModelGroupSession,
    assistantName: String,
    assistantAvatar: me.rerere.rikkahub.data.model.Avatar,
    onDismiss: () -> Unit,
    onSetOrder: (String) -> Unit,
    onSetHostInitiative: (String) -> Unit,
    onSetMemberInitiative: (String, String) -> Unit,
    onSetAutoContinue: (Boolean) -> Unit,
    onRemoveMember: (String) -> Unit,
) {
    var expandedInitiativeFor by remember { mutableStateOf<String?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = "群聊设置",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(14.dp))

            // 自动接话
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "模型互相 @ 自动接话",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "开启后，模型或助手在回复里 @ 别的成员，就会自动接着聊下去；关掉则每轮等你发消息。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = session.autoContinue,
                    onCheckedChange = onSetAutoContinue,
                )
            }
            Spacer(Modifier.height(14.dp))

            Text(
                text = "发言顺序",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                ORDER_LABELS.forEach { (value, label) ->
                    val selected = session.order == value
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (selected) MaterialTheme.colorScheme.surface else Color.Transparent)
                            .clickable { onSetOrder(value) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }
            Spacer(Modifier.height(7.dp))
            Text(
                text = "你说完后按这个顺序叫成员说话：顺序=助手先、其余按成员顺序；随机=每轮打乱；只被点名=只有你点到的才说话。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = "成员主动性",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "点成员右侧可调主动性；长按成员 chip 或点下方「移出」可踢出群聊。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            InitiativeRow(
                name = assistantName.ifBlank { "助手" },
                subtitle = "助手的主动性也可以调",
                isHost = true,
                modelId = null,
                avatar = assistantAvatar,
                initiative = session.hostInitiative,
                expanded = expandedInitiativeFor == "host",
                onExpand = { expandedInitiativeFor = if (expandedInitiativeFor == "host") null else "host" },
                onSelectInitiative = {
                    onSetHostInitiative(it)
                    expandedInitiativeFor = null
                },
                onRemove = null,
            )
            session.members.forEach { member ->
                val name = member.displayName.ifBlank { member.providerName.ifBlank { "模型" } }
                InitiativeRow(
                    name = name,
                    subtitle = null,
                    isHost = false,
                    modelId = member.modelId,
                    avatar = null,
                    initiative = member.initiative,
                    expanded = expandedInitiativeFor == member.modelId,
                    onExpand = {
                        expandedInitiativeFor = if (expandedInitiativeFor == member.modelId) null else member.modelId
                    },
                    onSelectInitiative = {
                        onSetMemberInitiative(member.modelId, it)
                        expandedInitiativeFor = null
                    },
                    onRemove = { onRemoveMember(member.modelId) },
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "点群聊里的成员可以单独「点名」发言；顺序和主动性只在 App 层决定叫谁说话，不会给模型加任何提示词。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun InitiativeRow(
    name: String,
    subtitle: String?,
    isHost: Boolean,
    modelId: String?,
    avatar: me.rerere.rikkahub.data.model.Avatar?,
    initiative: String,
    expanded: Boolean,
    onExpand: () -> Unit,
    onSelectInitiative: (String) -> Unit,
    onRemove: (() -> Unit)?,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            if (isHost && avatar != null) {
                UIAvatar(
                    name = name,
                    value = avatar,
                    modifier = Modifier.size(32.dp),
                )
            } else {
                AutoAIIcon(
                    name = name,
                    modifier = Modifier.size(32.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Box {
                Surface(
                    shape = RoundedCornerShape(15.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.clip(RoundedCornerShape(15.dp)).clickable { onExpand() },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = initiativeLabel(initiative),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "▾",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = onExpand,
                ) {
                    INITIATIVE_LABELS.forEach { (value, label) ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = label + if (value == initiative) "  ✓" else "",
                                    color = if (value == initiative) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (value == initiative) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            onClick = { onSelectInitiative(value) },
                        )
                    }
                }
            }
            if (onRemove != null) {
                TextButton(onClick = onRemove, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
                    Text(
                        text = "移出",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
    }
}
