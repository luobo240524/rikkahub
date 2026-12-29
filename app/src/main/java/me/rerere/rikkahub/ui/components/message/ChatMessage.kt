package me.rerere.rikkahub.ui.components.message

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastAll
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastForEachIndexed
import androidx.core.content.FileProvider
import androidx.core.net.toFile
import androidx.core.net.toUri
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import me.rerere.ai.core.MessageRole
import me.rerere.ai.provider.Model
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessageAnnotation
import me.rerere.ai.ui.UIMessagePart
import me.rerere.ai.ui.isEmptyUIMessage
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.File02
import me.rerere.hugeicons.stroke.MusicNote03
import me.rerere.hugeicons.stroke.Video01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.AssistantAffectScope
import me.rerere.rikkahub.data.model.BubbleBeautify
import me.rerere.rikkahub.data.model.MessageNode
import me.rerere.rikkahub.data.model.META_GAME_INVITE_FROM
import me.rerere.rikkahub.data.model.META_GAME_INVITE_ID
import me.rerere.rikkahub.data.model.META_GAME_INVITE_MESSAGE
import me.rerere.rikkahub.data.model.META_GAME_KIND
import me.rerere.rikkahub.data.model.metaString
import me.rerere.rikkahub.data.game.ModelGameRepository
import org.koin.compose.koinInject
import me.rerere.rikkahub.data.model.replaceRegexes
import me.rerere.rikkahub.ui.components.richtext.MarkdownBlock
import me.rerere.rikkahub.ui.components.richtext.SvgPreviewDialog
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.GlassDefaults
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.OpticalSizeValue
import dev.chrisbanes.haze.glass.hazeGlass
import dev.chrisbanes.haze.glass.material3.Material3
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.isRuntimeShaderSupported
import me.rerere.rikkahub.data.datastore.BackgroundEffectType
import me.rerere.rikkahub.service.prettifyWakeTag
import me.rerere.rikkahub.service.wakeProposalId
import me.rerere.rikkahub.ui.components.richtext.ZoomableAsyncImage
import me.rerere.rikkahub.ui.components.richtext.buildMarkdownPreviewHtml
import me.rerere.rikkahub.ui.components.webview.WebViewContentCache
import me.rerere.rikkahub.ui.components.ui.ChainOfThought
import me.rerere.rikkahub.ui.components.charts.ChartCard
import me.rerere.rikkahub.ui.components.charts.ChartSpec
import me.rerere.rikkahub.ui.components.ui.Favicon
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.modifier.shimmer
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.service.stripSplitMarkers
import me.rerere.rikkahub.utils.highlightQuotes
import me.rerere.rikkahub.service.splitDisplaySegments
import me.rerere.rikkahub.ui.theme.LocalChatFontFamily
import me.rerere.rikkahub.ui.theme.resolveChatFontFamilyOrNull
import me.rerere.rikkahub.ui.theme.rememberChatFontFamily
import me.rerere.rikkahub.ui.theme.extendColors
import me.rerere.rikkahub.utils.JsonInstant
import me.rerere.rikkahub.utils.openUrl
import me.rerere.rikkahub.utils.urlDecode
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.Uuid

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatMessage(
    node: MessageNode,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    model: Model? = null,
    modelProviderName: String? = null,
    assistant: Assistant? = null,
    conversationId: Uuid? = null,
    lastMessage: Boolean = false,
    showDateTime: Boolean = true,
    showActionsRow: Boolean = true,
    showModelInfo: Boolean = true,
    onQuoteMessage: (UIMessage) -> Unit = {},
    hazeState: HazeState? = null,
    backdrop: Backdrop? = null, // 液态玻璃采样源(聊天背景层),API33+ 才渲染
    blurAllowed: Boolean = true, // 模糊降级守卫:消息过多时由调用方传 false,玻璃/磨砂退化为无模糊透色
    onFork: () -> Unit,
    onRegenerate: () -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onUpdate: (MessageNode) -> Unit,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onTranslate: ((UIMessage, Locale) -> Unit)? = null,
    onClearTranslation: (UIMessage) -> Unit = {},
    onToolApproval: ((toolCallId: String, approved: Boolean, reason: String) -> Unit)? = null,
    onToolAnswer: ((toolCallId: String, answer: String) -> Unit)? = null,
) {
    val message = node.messages[node.selectIndex]
    // 分条引用判断用的助手（assistant 可能为 null，回退当前助手）——须在 composable 上下文读取
    val splitRefAssistant = assistant ?: me.rerere.rikkahub.ui.context.LocalSettings.current.getCurrentAssistant()
    val settings = LocalSettings.current.displaySetting
    // 每助手字体覆盖优先, 否则跟随全局
    val chatFontFamily = assistant?.let { asst ->
        val ctx = LocalContext.current
        remember(asst.chatFontFamily) { asst.resolveChatFontFamilyOrNull(ctx) }
    } ?: LocalChatFontFamily.current
    ?: rememberChatFontFamily(settings)
    // 字体大小：每助手覆盖优先, 否则跟随全局
    val fontRatio = assistant?.fontSizeRatio ?: settings.fontSizeRatio
    val textStyle = LocalTextStyle.current.copy(
        fontSize = LocalTextStyle.current.fontSize * fontRatio,
        lineHeight = LocalTextStyle.current.lineHeight * fontRatio,
        fontFamily = chatFontFamily
    )
    var showActionsSheet by remember { mutableStateOf(false) }
    var showSelectCopySheet by remember { mutableStateOf(false) }
    val navController = LocalNavController.current
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    // r384 头像位置(每助手): side=头像在气泡左右两侧(微信/QQ风格), top=消息上方(默认)
    val avatarAtSide = assistant?.avatarPosition == "side"
    Column(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {
                    // 点击助手气泡：引用该消息。
                    // 分条开启时外层不得引用整条——气泡 Surface onClick 已引用单条，
                    // 两层同时触发时单条引用会被整条覆盖（用户实测引用总是整条的根因）。
                    // 分条关闭时保留原行为（点击任意位置引用整条）。
                    val splitOn = splitRefAssistant.splitMessagesEffective == true
                    if (message.role == MessageRole.ASSISTANT && !loading && !splitOn) {
                        onQuoteMessage(message)
                    }
                },
                onLongClick = {},
            ),
        horizontalAlignment = if (message.role == MessageRole.USER) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // 分条气泡：模型图标/名称只在组内首条显示
        // 该助手的"显示模型名称与用户头像"开关关闭时, 整个头部信息行(模型名称/图标、用户名称/头像)都不显示
        val showHeaderRow = (message.role == MessageRole.USER || showModelInfo) &&
            (assistant?.showHeaderInfo ?: true)
        val isUserMessage = message.role == MessageRole.USER

        // r384: 气泡正文抽成 lambda, top(上方头像)/side(左右头像) 两种布局共用,
        // 避免两处重复维护 MessagePartsBlock/翻译/心声角标
        val messageBody: @Composable () -> Unit = {
            ProvideTextStyle(textStyle) {
                MessagePartsBlock(
                    assistant = assistant,
                    role = message.role,
                    parts = message.parts,
                    annotations = message.annotations,
                    loading = loading,
                    model = model,
                    conversationId = conversationId,
                    hazeState = hazeState,
                    backdrop = backdrop,
                    blurAllowed = blurAllowed,
                    onToolApproval = onToolApproval,
                    onToolAnswer = onToolAnswer,
                    onUserMessageClick = if (isUserMessage) onEdit else null,
                    // 分条引用：只把当前气泡的 part 交给引用回调
                    onQuotePart = { p -> onQuoteMessage(message.copy(parts = listOf(p))) },
                )

                message.translation?.let { translation ->
                    CollapsibleTranslationText(
                        content = translation,
                        onClickCitation = {}
                    )
                }

                // 内心世界心声(r379+):折叠角标,点开看一句第一人称心里话。
                // 注解只在内心世界开启的助手上由分析器写入,历史消息没有就自然不显示
                if (!isUserMessage) {
                    message.annotations.firstOrNull { it is UIMessageAnnotation.InnerVoice }
                        ?.let { found -> InnerVoiceChip((found as UIMessageAnnotation.InnerVoice).text) }
                }
            }
        }

        if (avatarAtSide && !message.parts.isEmptyUIMessage()) {
            // r385 side 模式:每条消息都显示头像、不显示名称(微信/QQ 风格),头像贴气泡两侧顶部对齐。
            // 不再受 showHeaderRow/showModelInfo 门控(那是 top 模式分条时的逻辑)。
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                if (!isUserMessage) {
                    ChatMessageSideAssistantAvatar(model = model, assistant = assistant, loading = loading, message = message)
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = if (isUserMessage) Alignment.End else Alignment.Start,
                ) {
                    messageBody()
                }
                if (isUserMessage) {
                    ChatMessageSideUserAvatar(
                        avatar = assistant?.userAvatar ?: settings.userAvatar,
                        nickname = assistant?.userNickname ?: settings.userNickname,
                    )
                }
            }
        } else {
            // top 模式:头像在消息上方(原样)
            if (!message.parts.isEmptyUIMessage() && showHeaderRow) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    ChatMessageAssistantAvatar(
                        message = message,
                        model = model,
                        assistant = assistant,
                        loading = loading,
                        modifier = Modifier.weight(1f)
                    )
                    ChatMessageUserAvatar(
                        message = message,
                        avatar = assistant?.userAvatar ?: settings.userAvatar,
                        nickname = assistant?.userNickname ?: settings.userNickname,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            messageBody()
        }

        val showActions = when {
            lastMessage -> !loading
            !showActionsRow -> false // 分条中间气泡不显示操作按钮
            else -> message.parts.isEmptyUIMessage().not()
        }

        AnimatedVisibility(
            visible = showActions,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut()
        ) {
            Column(
                modifier = Modifier.animateContentSize()
            ) {
                ChatMessageActionButtons(
                    message = message,
                    onRegenerate = onRegenerate,
                    node = node,
                    showDateTime = showDateTime,
                    onUpdate = onUpdate,
                    onOpenActionSheet = {
                        showActionsSheet = true
                    },
                    onTranslate = onTranslate,
                    onClearTranslation = onClearTranslation,
                    voiceServiceEnabled = assistant?.let { !it.isLongFormMode && it.voiceServiceEnabled } ?: true,
                )
            }
        }

        EditedFilesList(
            parts = message.parts,
            assistant = assistant,
        )

        // 消息下方的用量统计:默认折叠成一行摘要(模型 · 速度 · 耗时),点开看完整明细;
        // 每助手开关只决定默认展开还是默认收起,不会把信息完全藏掉(用户 2026-12-03 澄清)
        ProvideTextStyle(textStyle) {
            ChatMessageNerdLine(
                message = message,
                model = model,
                modelProviderName = modelProviderName,
                defaultExpanded = assistant?.showFooterModelInfo == true,
            )
        }

    }
    if (showActionsSheet) {
        ChatMessageActionsSheet(
            message = message,
            onEdit = onEdit,
            onDelete = onDelete,
            onShare = onShare,
            onFork = onFork,
            model = model,
            onSelectAndCopy = {
                showSelectCopySheet = true
            },
            isFavorite = isFavorite,
            onToggleFavorite = onToggleFavorite,
            onWebViewPreview = {
                val textContent = message.parts
                    .filterIsInstance<UIMessagePart.Text>()
                    .joinToString("\n\n") { it.text }
                    .trim()
                if (textContent.isNotBlank()) {
                    val htmlContent = buildMarkdownPreviewHtml(
                        context = context,
                        markdown = textContent,
                        colorScheme = colorScheme
                    )
                    val contentId = WebViewContentCache.store(context.cacheDir, htmlContent)
                    navController.navigate(Screen.WebView(contentId = contentId))
                }
            },
            onDismissRequest = {
                showActionsSheet = false
            }
        )
    }

    if (showSelectCopySheet) {
        ChatMessageCopySheet(
            message = message,
            onDismissRequest = {
                showSelectCopySheet = false
            }
        )
    }
}

@OptIn(FlowPreview::class)
@Composable
private fun MessagePartsBlock(
    assistant: Assistant?,
    role: MessageRole,
    model: Model?,
    parts: List<UIMessagePart>,
    annotations: List<UIMessageAnnotation>,
    loading: Boolean,
    conversationId: Uuid? = null,
    hazeState: HazeState? = null,
    backdrop: Backdrop? = null, // 液态玻璃采样源(聊天背景层),API33+ 才渲染
    blurAllowed: Boolean = true, // 模糊降级守卫:消息过多时由调用方传 false,玻璃/磨砂退化为无模糊透色
    onToolApproval: ((toolCallId: String, approved: Boolean, reason: String) -> Unit)? = null,
    onToolAnswer: ((toolCallId: String, answer: String) -> Unit)? = null,
    onUserMessageClick: (() -> Unit)? = null,
    onQuotePart: ((UIMessagePart) -> Unit)? = null,
) {
    val context = LocalContext.current
    val contentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)

    // 消息输出HapticFeedback
    val hapticFeedback = LocalHapticFeedback.current
    val settings = LocalSettings.current
    val partsState by rememberUpdatedState(parts)

    val handleClickCitation: (String) -> Unit = remember {
        handler@{ citationId ->
            partsState.forEach { part ->
                if (part is UIMessagePart.Tool && part.toolName == "search_web" && part.isExecuted) {
                    val outputText = part.output.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
                    val items =
                        runCatching { JsonInstant.parseToJsonElement(outputText).jsonObject["items"]?.jsonArray }.getOrNull()
                            ?: return@forEach
                    items.forEach { item ->
                        val id = item.jsonObject["id"]?.jsonPrimitive?.content ?: return@forEach
                        val url = item.jsonObject["url"]?.jsonPrimitive?.content ?: return@forEach
                        if (citationId == id) {
                            context.openUrl(url)
                            return@handler
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(settings.displaySetting) {
        snapshotFlow { partsState }
            .debounce(50.milliseconds)
            .collect { parts ->
                if (parts.isNotEmpty() && loading && settings.displaySetting.enableMessageGenerationHapticEffect) {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                }
            }
    }

    // Render parts in original order (group thinking/tool as chain-of-thought)
    // 显示层分条：数据只存一条消息，渲染时按 <split/> 标记拆成多条文本部件（各成气泡）。
    // 分条关闭时仅清理标记（模型偶发输出的标记不应原样显示）
    // r495:结果只随「部件内容/角色/分条开关」变化——缓存后普通重组不再对全文重跑正则
    // (此前每次重组每个文本部件都要重扫一遍,分条关闭时的清理正则反而最贵:2 千字 0.3ms、2 万字 3ms)
    val splitEnabled = role == MessageRole.ASSISTANT && assistant?.splitMessagesEffective == true
    val forceSplit = assistant?.splitMode == "force"
    val displayParts = remember(parts, role, splitEnabled, forceSplit) {
        when {
            splitEnabled -> {
                parts.flatMap { p ->
                    if (p is UIMessagePart.Text && p.wakeProposalId() == null) {
                        splitDisplaySegments(p.text, forceSplit)
                            .map { seg -> UIMessagePart.Text(seg) }
                    } else {
                        listOf(p)
                    }
                }
            }
            role == MessageRole.ASSISTANT -> {
                parts.map { p ->
                    if (p is UIMessagePart.Text && p.wakeProposalId() == null) {
                        UIMessagePart.Text(stripSplitMarkers(p.text))
                    } else p
                }
            }
            else -> parts
        }
    }
    val groupedParts = remember(displayParts) { displayParts.groupMessageParts() }
    // 玻璃样式计算提升至此：ThinkingBlock(思考/工具卡)与 ContentBlock(文本气泡)共用
    // 气泡形状：助手独立设置优先，空 = 跟随全局
    val mpShapeName = assistant?.bubbleShape?.lowercase()?.takeIf { it.isNotEmpty() }
        ?: settings.displaySetting.bubbleShape.name.lowercase()
    val mpBubbleShape = when (mpShapeName) {
        "wechat" -> RoundedCornerShape(4.dp)
        "pill" -> RoundedCornerShape(24.dp)
        // 贴角圆角:大圆角为主,靠头像一角收小(用户消息右上收小,助手消息左上收小)
        "large" -> if (role == MessageRole.USER) RoundedCornerShape(22.dp, 5.dp, 22.dp, 22.dp)
                   else RoundedCornerShape(5.dp, 22.dp, 22.dp, 22.dp)
        else -> RoundedCornerShape(16.dp)
    }
    val mpIsGlass = settings.displaySetting.enableBlurEffect &&
        settings.displaySetting.backgroundEffectType == BackgroundEffectType.GLASS &&
        hazeState != null
    val mpBubbleOverride = assistant?.takeIf { it.bubbleOverride }
    // 材质不再要求先开「覆盖全局气泡样式」:选了材质即生效(与 L430 圆角分支同口径,修验收①的"两模两样"陷阱)
    val mpMaterial = assistant?.bubbleMaterial?.takeIf { it.isNotEmpty() } ?: ""
    val mpEffGlassStyle = when (mpMaterial) {
        "glass" -> "glass"      // 玻璃
        "droplet" -> "liquid"   // 水珠
        "backdrop" -> "liquid"  // 液态玻璃:API<33/降级时回退水珠 haze 样式
        "frost" -> "frost"      // 磨砂:底色填充+背景模糊
        else -> when {
            mpBubbleOverride?.bubbleGlassStyle != null -> mpBubbleOverride.bubbleGlassStyle
            mpIsGlass -> "frost"
            else -> "none"
        }
    }
    // 液态玻璃(Backdrop AGSL):API33+ 且拿到背景层且允许模糊时走真折射,否则回退 haze 水珠
    val mpUseBackdrop = mpMaterial == "backdrop" && backdrop != null &&
        blurAllowed && isRuntimeShaderSupported()
    // 模糊降级守卫:消息较多时自动去掉模糊(保留透色填充),避免长列表滚动掉帧
    val mpUseHaze = mpEffGlassStyle != "none" && hazeState != null && blurAllowed && !mpUseBackdrop
    // 气泡级液态玻璃修饰:Backdrop 的 Highlight 代替扫掠亮边(二选一,避免双边框)
    val backdropModifier = remember(mpUseBackdrop, backdrop, mpBubbleShape) {
        if (mpUseBackdrop && backdrop != null) {
            Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { mpBubbleShape },
                effects = {
                    vibrancy()
                    blur(3f.dp.toPx())
                    lens(
                        refractionHeight = 12f.dp.toPx(),
                        refractionAmount = 24f.dp.toPx(),
                        depthEffect = true,
                        // 关色散:RGB 分离出的五彩色边缘刺眼(用户 2026-12-06 拍板先去色散),折射立体感保留
                        chromaticAberration = false,
                    )
                },
                highlight = { Highlight.Default },
                shadow = null,
            )
        } else Modifier
    }
    groupedParts.fastForEach { block ->
        // 语音转写文本(voice_transcript 标记):由 Audio 分支在语音条下方渲染(可收起),这里跳过普通文本渲染
        val isVoiceTranscriptBlock = (block as? MessagePartBlock.ContentBlock)?.part?.let { pp ->
            pp is UIMessagePart.Text && pp.metadata?.get("voice_transcript")
                ?.let { it as? kotlinx.serialization.json.JsonPrimitive }?.contentOrNull == "true"
        } == true
        if (isVoiceTranscriptBlock) return@fastForEach
        when (block) {
            is MessagePartBlock.ThinkingBlock -> {
                if (block.steps.isNotEmpty()) {
                    val isReasoningOnlyBlock = block.steps.fastAll { it is ThinkingStep.ReasoningStep }
                    ChainOfThought(
                        modifier = Modifier
                            .animateContentSize()
                            .then(
                                if (settings.displaySetting.thinkingCardBorder) Modifier.border(
                                    1.4.dp,
                                    Brush.sweepGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = 0.75f),
                                            Color.White.copy(alpha = 0.15f),
                                            Color.White.copy(alpha = 0.6f),
                                            Color.White.copy(alpha = 0.2f),
                                        )
                                    ),
                                    RoundedCornerShape(16.dp)
                                ) else Modifier
                            ),
                        steps = block.steps,
                        collapsedAdaptiveWidth = isReasoningOnlyBlock,
                        cardColors = CardDefaults.cardColors(
                            // 与气泡协调：透明底 + 扫掠描边（不再是实体卡）
                            containerColor = Color.Transparent,
                        ),
                    ) { step ->
                        when (step) {
                            is ThinkingStep.ReasoningStep -> {
                                key(step.reasoning.createdAt) {
                                    ChatMessageReasoningStep(
                                        reasoning = step.reasoning,
                                        model = model,
                                        assistant = assistant,
                                        collapsedAdaptiveWidth = isReasoningOnlyBlock,
                                    )
                                }
                            }

                            is ThinkingStep.ToolStep -> {
                                key(step.tool.toolCallId.ifBlank { step.hashCode().toString() }) {
                                    ChatMessageToolStep(
                                        tool = step.tool,
                                        loading = loading && !step.tool.isExecuted,
                                        onToolApproval = onToolApproval,
                                        onToolAnswer = onToolAnswer,
                                    )
                                }
                            }

                            is ThinkingStep.ServerToolStep -> {
                                key(step.tool.toolCallId.ifBlank { step.hashCode().toString() }) {
                                    ChatMessageServerToolStep(tool = step.tool)
                                }
                            }
                        }
                    }
                }
            }

            is MessagePartBlock.ChartBlock -> key(block.index) {
                val spec = remember(block.tool.input) { ChartSpec.fromJson(block.tool.inputAsJson()) }
                spec?.let { ChartCard(spec = it) }
            }

            is MessagePartBlock.StickerBlock -> key(block.index) {
                val stickerUrl = block.tool.stickerUrlFromOutput()
                if (stickerUrl != null) {
                    ZoomableAsyncImage(
                        model = stickerUrl,
                        contentDescription = "sticker",
                        modifier = Modifier.height(140.dp)
                    )
                }
            }

            is MessagePartBlock.GeneratedImageBlock -> key(block.index) {
                ChatGeneratedImageBubble(tool = block.tool)
            }

            is MessagePartBlock.VoiceBlock -> key(block.index) {
                // send_voice 工具的语音条:复用 VoiceMessageBubble 播放(时长优先取工具输出估算值)
                val voiceUrl = block.tool.voiceUrlFromOutput()
                if (voiceUrl != null) {
                    val duration = block.tool.voiceDurationFromOutput()
                    // 点击语音条可展开文字内容:取 send_voice 工具入参 content(即念出来的原文)
                    val spokenText = runCatching {
                        (block.tool.inputAsJson() as? kotlinx.serialization.json.JsonObject)
                            ?.get("content")?.let { it as? kotlinx.serialization.json.JsonPrimitive }?.contentOrNull
                    }.getOrNull()?.takeIf { it.isNotBlank() }
                    VoiceMessageBubble(
                        part = UIMessagePart.Audio(
                            url = voiceUrl,
                            metadata = buildJsonObject {
                                put("voice", true)
                                // 与用户录音区分:TA 的 TTS 语音条才跟随全局播放倍速
                                put("tts", true)
                                if (duration > 0) put("duration", duration)
                            },
                        ),
                        transcript = spokenText,
                    )
                }
            }

            is MessagePartBlock.GroupInviteBlock -> key(block.index) {
                GroupInviteCard(
                    tool = block.tool,
                    assistantName = assistant?.name?.takeIf { it.isNotBlank() }
                        ?: LocalSettings.current.getCurrentAssistant().name.ifBlank { "助手" },
                    conversationId = conversationId,
                )
            }

            is MessagePartBlock.WakeProposalBlock -> key(block.index) {
                WakeProposalCard(
                    proposalId = block.part.wakeProposalId().orEmpty(),
                    fallbackText = block.part.text,
                )
            }

            is MessagePartBlock.GameInviteBlock -> key(block.index) {
                val tool = block.tool
                val textPart = block.part
                GameInviteCard(
                    inviteId = tool?.gameInviteField("invite_id")
                        ?: textPart?.metaString(META_GAME_INVITE_ID),
                    fallbackKind = tool?.gameInviteField("kind")
                        ?: textPart?.metaString(META_GAME_KIND).orEmpty(),
                    fallbackFrom = if (tool != null) "assistant"
                    else textPart?.metaString(META_GAME_INVITE_FROM) ?: "user",
                    fallbackMessage = tool?.gameInviteField("message")
                        ?: textPart?.metaString(META_GAME_INVITE_MESSAGE).orEmpty(),
                    fallbackAssistantId = assistant?.id?.toString(),
                    conversationId = conversationId,
                )
            }

            is MessagePartBlock.ContentBlock -> key(block.index) {
                when (val part = block.part) {
                    is UIMessagePart.Text -> {
                        // 分条引用：点击气泡即引用这一条（回调由 ChatMessage 注入）
                        // 气泡形状已在上方统一解析(助手优先,空=跟随全局)
                        val bubbleShape = mpBubbleShape
                        // 每助手气泡样式覆盖（颜色/材质/清透度/不透明度/磨砂程度/边框美化）
                        val bubbleOverride = assistant?.takeIf { it.bubbleOverride }
                        val effGlassStyle = mpEffGlassStyle
                        val effGlass = mpUseHaze
                        @Composable
                        fun buildGlassStyle(style: String): GlassStyle {
                            // 统一走 GlassDefaults.optics.copy 稳写法(与输入框一致)；磨砂模糊半径随磨砂程度(4~26dp)
                            // 三材质用 tint 拉开肉眼区分：磨砂=白雾化、玻璃=近无染色、水珠=亮面高光
                            val frostLevel = assistant?.bubbleFrostLevel ?: 0.6f
                            val (blurDp, depthV, tintV) = when (style) {
                                "frost" -> Triple((4 + 22 * frostLevel).dp, 0.4f, Color.White.copy(alpha = 0.10f))   // 磨砂
                                "frosted" -> Triple(22.dp, 0.5f, Color.White.copy(alpha = 0.08f))  // 毛玻璃(旧)
                                "glass" -> Triple(8.dp, 0.3f, Color.White.copy(alpha = 0.04f))     // 玻璃
                                "liquid" -> Triple(12.dp, 0.6f, Color.White.copy(alpha = 0.14f))   // 水珠(还原 r214 口径)
                                else -> Triple(16.dp, 0.4f, Color.Transparent)
                            }
                            return GlassStyle.Material3(
                                containerColor = Color.Transparent,
                                tint = tintV,
                            ) {
                                optics(GlassDefaults.optics.copy(
                                    blurRadius = OpticalSizeValue.Fixed(blurDp),
                                    depth = OpticalSizeValue.Fixed(depthV),
                                ))
                                shape(bubbleShape)
                            }
                        }
                        val glassModifier = if (effGlass && hazeState != null) {
                            Modifier.hazeGlass(
                                input = HazeInput.Sources(hazeState),
                                style = buildGlassStyle(effGlassStyle),
                            )
                        } else Modifier
                        val userColorOverride = assistant?.bubbleUserColor?.let { Color(it) }
                        val assistantColorOverride = assistant?.bubbleAssistantColor?.let { Color(it) }
                        val overrideAlpha = assistant?.bubbleAlpha
                        // 边框美化：编辑对象决定改哪侧，但两侧始终各自渲染自己的配置
                        val beautifyCfg = bubbleOverride?.takeIf { it.bubbleBeautifyEnabled }
                            ?.let {
                                if (role == MessageRole.USER) it.bubbleBeautifyUser
                                else it.bubbleBeautifyAssistant
                            }
                        @Composable
                        fun effectiveBubbleColor(base: Color): Color {
                            val mat = assistant?.bubbleMaterial ?: ""
                            if (mat == "droplet" || mat == "backdrop") {
                                // 水珠/液态玻璃：清透微亮珠体，立体感由折射边+rim光线提供(还原 r214 口径)
                                return Color.White.copy(alpha = 0.08f)
                            }
                            val baseColor = if (role == MessageRole.USER) {
                                userColorOverride ?: base
                            } else {
                                assistantColorOverride ?: base
                            }
                            return when (mat) {
                                // 磨砂：按所选颜色填充再模糊，填充浓度随磨砂程度略增
                                "frost" -> baseColor.copy(
                                    alpha = (0.40f + 0.38f * (assistant?.bubbleFrostLevel ?: 0.6f)).coerceAtMost(0.95f)
                                )
                                // 玻璃：清透度(仅玻璃生效)控制染色浓度
                                "glass" -> baseColor.copy(
                                    alpha = (0.06f + 0.64f * (overrideAlpha ?: 0.9f)).coerceIn(0.08f, 0.85f)
                                )
                                else -> {
                                    // 默认材质：不透明度(每助手独立,null=跟随全局)
                                    val opa = bubbleOverride?.bubbleOpacity ?: settings.displaySetting.bubbleOpacity
                                    val alpha = (overrideAlpha ?: 1f) * opa
                                    if (effGlassStyle != "none") {
                                        baseColor.copy(alpha = (alpha * 0.3f).coerceAtLeast(0.12f))
                                    } else {
                                        baseColor.copy(alpha = alpha)
                                    }
                                }
                            }
                        }
                        // 每助手自定义气泡宽度(0 = 官方默认铺满)
                        val customBubbleMaxWidth = assistant?.bubbleMaxWidth?.takeIf { it > 0 }?.dp
                        // 美化描边优先(画在内容之上,支持半包)；未开美化时玻璃材质保留扫掠亮边。
                        // 根因修复:Surface(onClick) 内部 minimumInteractiveComponentSize 会把布局节点
                        // 撑到 48dp(单行气泡内容高不足48dp,视觉填充仍按内容尺寸居中绘制),外层
                        // modifier 的 border/drawWithContent 会围着 48dp 的框画 → 单行气泡描边悬空不贴合;
                        // 两行及以上内容高≥48dp 不触发撑高,所以描边自动贴合。
                        // ①扫掠亮边改走 Surface 的 border 参数(画在与填充同尺寸的 surface 节点上)
                        // ②玻璃层与美化描边移入 Surface 内容层(与填充同尺寸),多行气泡尺寸不变不受影响
                        val sweepBorderStroke = if (beautifyCfg == null && effGlass) androidx.compose.foundation.BorderStroke(
                            1.4.dp,
                            Brush.sweepGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.75f),
                                    Color.White.copy(alpha = 0.15f),
                                    Color.White.copy(alpha = 0.6f),
                                    Color.White.copy(alpha = 0.2f),
                                )
                            )
                        ) else null
                        val beautifyBorderModifier = beautifyCfg?.let {
                            Modifier.beautifyOverlay(it, bubbleShape, MaterialTheme.colorScheme.outline)
                        } ?: Modifier
                        // 降级静态假磨砂：无模糊(haze不可用/超120条/API<12)时,磨砂材质用渐变填充保持"雾面"质感,
                        // 与默认纯色填充拉开肉眼区分度
                        val frostNoBlur = (assistant?.bubbleMaterial == "frost") && !effGlass
                        // 深色泡体文字自动翻白:烟灰液态玻璃/深色自定义色(墨夜)时正文跟 LocalContentColor 一起翻白
                        @Composable
                        fun bubbleTextOn(body: Color, transparentBody: Boolean): Color =
                            if (!transparentBody && body.luminance() < 0.45f) Color(0xFFF2F5F8)
                            else LocalContentColor.current
                        val frostFallbackModifier = if (frostNoBlur) {
                            val frostBase = if (role == MessageRole.USER) {
                                userColorOverride ?: MaterialTheme.colorScheme.primaryContainer
                            } else {
                                assistantColorOverride ?: MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                            Modifier.background(
                                Brush.verticalGradient(
                                    listOf(
                                        frostBase.copy(alpha = 0.86f),
                                        frostBase.copy(alpha = 0.58f),
                                        frostBase.copy(alpha = 0.74f),
                                    )
                                ),
                                bubbleShape,
                            )
                        } else Modifier
                        val textContent = @Composable {
                            if (role == MessageRole.USER) {
                                Box {
                                    val userBody = if (frostNoBlur) Color.Transparent
                                        else effectiveBubbleColor(MaterialTheme.colorScheme.primaryContainer)
                                    Surface(
                                        modifier = Modifier
                                            .let { if (customBubbleMaxWidth != null) it.widthIn(max = customBubbleMaxWidth) else it }
                                            .animateContentSize(),
                                        shape = bubbleShape,
                                        color = userBody,
                                        contentColor = bubbleTextOn(userBody, frostNoBlur),
                                        onClick = { onUserMessageClick?.invoke() },
                                        border = sweepBorderStroke,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .then(frostFallbackModifier)
                                                .then(glassModifier)
                                                .then(backdropModifier)
                                                .then(beautifyBorderModifier)
                                        ) {
                                            Column(modifier = Modifier.padding(8.dp)) {
                                                MarkdownBlock(
                                                    content = part.text.replaceRegexes(
                                                        assistant = assistant,
                                                        scope = AssistantAffectScope.USER,
                                                        visual = true,
                                                    ),
                                                    onClickCitation = handleClickCitation,
                                                    quoteHighlightColor = quoteHighlightColorFor(assistant),
                                                    quoteDashColor = quoteDashColorFor(assistant),
                                                )
                                            }
                                        }
                                    }
                                    beautifyCfg?.takeIf { it.sticker.isNotBlank() }?.let { BubbleSticker(it) }
                                }
                            } else {
                                if (settings.displaySetting.showAssistantBubble) {
                                    Box {
                                        val assistantBody = if (frostNoBlur) Color.Transparent
                                            else effectiveBubbleColor(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        Surface(
                                            onClick = { onQuotePart?.invoke(part) },
                                            modifier = Modifier
                                                .let { if (customBubbleMaxWidth != null) it.widthIn(max = customBubbleMaxWidth) else it }
                                                .animateContentSize(),
                                            shape = bubbleShape,
                                            color = assistantBody,
                                            contentColor = bubbleTextOn(assistantBody, frostNoBlur),
                                            border = sweepBorderStroke,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .then(frostFallbackModifier)
                                                    .then(glassModifier)
                                                    .then(backdropModifier)
                                                    .then(beautifyBorderModifier)
                                            ) {
                                                Column(modifier = Modifier.padding(8.dp)) {
                                                    MarkdownBlock(
                                                        content = prettifyWakeTag(
                                                            part.text.replaceRegexes(
                                                                assistant = assistant,
                                                                scope = AssistantAffectScope.ASSISTANT,
                                                                visual = true,
                                                            )
                                                        ),
                                                        onClickCitation = handleClickCitation,
                                                        quoteHighlightColor = quoteHighlightColorFor(assistant),
                                                        quoteDashColor = quoteDashColorFor(assistant),
                                                    )
                                                }
                                            }
                                        }
                                        beautifyCfg?.takeIf { it.sticker.isNotBlank() }?.let { BubbleSticker(it) }
                                    }
                                } else {
                                    MarkdownBlock(
                                        content = prettifyWakeTag(
                                            part.text.replaceRegexes(
                                                assistant = assistant,
                                                scope = AssistantAffectScope.ASSISTANT,
                                                visual = true,
                                            )
                                        ),
                                        onClickCitation = handleClickCitation,
                                        quoteHighlightColor = quoteHighlightColorFor(assistant),
                                        quoteDashColor = quoteDashColorFor(assistant),
                                        modifier = Modifier
                                            .animateContentSize()
                                            .clickable { onQuotePart?.invoke(part) }
                                    )
                                }
                            }
                        }

                        // 流式生成期间不启用 SelectionContainer：Markdown 在不断重渲染，
                        // 内部可选择的 Text 会频繁注册/注销，与 Compose 选择工具栏在绘制阶段
                        // 对 selectable 列表的排序产生并发修改，导致 ConcurrentModificationException。
                        // 生成结束后内容稳定，再启用文本选择。
                        if (loading) {
                            textContent()
                        } else {
                            SelectionContainer {
                                textContent()
                            }
                        }
                    }

                    is UIMessagePart.Video -> {
                        Surface(
                            tonalElevation = 2.dp,
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW)
                                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                intent.data = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    part.url.toUri().toFile()
                                )
                                val chooserIndent = Intent.createChooser(intent, null)
                                context.startActivity(chooserIndent)
                            },
                            modifier = Modifier,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Box(modifier = Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                                Icon(HugeIcons.Video01, null)
                            }
                        }
                    }

                    is UIMessagePart.Audio -> {
                        // 语音条(带 voice 标记)走应用内播放气泡;普通音频保持外链
                        val isVoiceNote = part.metadata?.get("voice")
                            ?.let { it as? kotlinx.serialization.json.JsonPrimitive }?.contentOrNull == "true"
                        if (isVoiceNote) {
                            // 语音条与转写直挂 ChatMessage 根 Column(间距由根 spacedBy(4.dp) 提供):
                            // 用户消息语音条随根 Column 的 horizontalAlignment=End 靠右;
                            // 勿再包一层裸 Column——转写行 fillMaxWidth 会把它撑满整行,语音条被挤回左侧
                            VoiceMessageBubble(part = part)
                            // 转写文本:录音时 ASR 边录边转,随语音条发出,可收起
                            val transcript = part.metadata?.get("transcript")
                                ?.let { it as? kotlinx.serialization.json.JsonPrimitive }?.contentOrNull
                            if (!transcript.isNullOrBlank()) {
                                VoiceTranscriptCollapsible(
                                    text = transcript,
                                    // 用户消息转写随语音条靠右对齐(修复转写文本独占整行靠左的错位)
                                    endAligned = role == MessageRole.USER,
                                )
                            }
                        } else Surface(
                            tonalElevation = 2.dp,
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW)
                                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                intent.data = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    part.url.toUri().toFile()
                                )
                                val chooserIndent = Intent.createChooser(intent, null)
                                context.startActivity(chooserIndent)
                            },
                            modifier = Modifier,
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            ProvideTextStyle(MaterialTheme.typography.labelSmall) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = HugeIcons.MusicNote03,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    is UIMessagePart.Image -> {
                        val isImageLoading =
                            part.url.isBlank() || part.url.matches(Regex("^data:image/[^;]*;base64,\\s*$"))
                        // 贴纸标记的图片以大尺寸展示, 不带圆角气泡感
                        val isSticker = part.metadata?.get("sticker")
                            ?.let { it as? kotlinx.serialization.json.JsonPrimitive }?.contentOrNull == "true"
                        // 聊天内生图产出的图片：大图卡片展示(用户/助手生成图都带 generated_image 标记)
                        val isGeneratedImage = part.metadata?.get("generated_image")
                            ?.let { it as? kotlinx.serialization.json.JsonPrimitive }?.contentOrNull == "true"
                        if (isImageLoading) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .shimmer(isLoading = true)
                            )
                        } else if (isGeneratedImage) {
                            ZoomableAsyncImage(
                                model = part.url,
                                contentDescription = "generated_image",
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.medium)
                                    .widthIn(max = 236.dp)
                                    .heightIn(max = 236.dp)
                            )
                        } else if (isSticker) {
                            ZoomableAsyncImage(
                                model = part.url,
                                contentDescription = "sticker",
                                modifier = Modifier.height(140.dp)
                            )
                        } else {
                            ZoomableAsyncImage(
                                model = part.url,
                                contentDescription = null,
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.medium)
                                    .height(72.dp)
                            )
                        }
                    }

                    is UIMessagePart.Document -> {
                        val isSvgDocument = part.mime.equals("image/svg+xml", ignoreCase = true) ||
                            part.fileName.endsWith(".svg", ignoreCase = true)
                        var showSvgDocument by remember(part.url) { mutableStateOf(false) }
                        Surface(
                            tonalElevation = 2.dp,
                            onClick = {
                                if (isSvgDocument) {
                                    // .svg 文件不交给外部应用，直接在对话框按矢量图渲染
                                    showSvgDocument = true
                                } else {
                                    val intent = Intent(Intent.ACTION_VIEW)
                                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    intent.data = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        part.url.toUri().toFile()
                                    )
                                    val chooserIndent = Intent.createChooser(intent, null)
                                    context.startActivity(chooserIndent)
                                }
                            },
                            modifier = Modifier,
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            ProvideTextStyle(MaterialTheme.typography.labelSmall) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    when (part.mime) {
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> {
                                            Icon(
                                                painter = painterResource(R.drawable.docx),
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }

                                        "application/pdf" -> {
                                            Icon(
                                                painter = painterResource(R.drawable.pdf),
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }

                                        else -> {
                                            Icon(
                                                imageVector = HugeIcons.File02,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    Text(
                                        text = part.fileName,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 200.dp)
                                    )
                                }
                            }
                        }
                        if (showSvgDocument) {
                            SvgPreviewDialog(
                                svg = part.url,
                                onDismissRequest = { showSvgDocument = false },
                            )
                        }
                    }

                    else -> {
                        // Skip unknown part types (e.g., deprecated ToolCall, ToolResult, Search)
                    }
                }
            }
        }
    }

    // Annotations (always rendered at the end)
    // r382: 心声注解不是网页引用——旧代码拿 annotations.isNotEmpty()/size 判显隐和计数,
    // 导致消息只有一条 InnerVoice 时气泡下冒出「1 条引用」,点开还是空白(展开列表里被 else 过滤)。
    // 这里只认真正的 UrlCitation;心声继续由气泡下的 ✧心声 折叠角标单独呈现。
    val citationAnnotations = annotations.filterIsInstance<UIMessageAnnotation.UrlCitation>()
    if (citationAnnotations.isNotEmpty()) {
        Column(
            modifier = Modifier.animateContentSize(),
        ) {
            var expand by remember { mutableStateOf(false) }
            if (expand) {
                ProvideTextStyle(
                    MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.extendColors.gray8.copy(alpha = 0.65f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .drawWithContent {
                                drawContent()
                                drawRoundRect(
                                    color = contentColor.copy(alpha = 0.2f),
                                    size = Size(width = 10f, height = size.height),
                                )
                            }
                            .padding(start = 16.dp)
                            .padding(4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        citationAnnotations.fastForEachIndexed { index, annotation ->
                            when (annotation) {
                                is UIMessageAnnotation.UrlCitation -> {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Favicon(annotation.url, modifier = Modifier.size(20.dp))
                                        Text(
                                            text = buildAnnotatedString {
                                                append("${index + 1}. ")
                                                withLink(LinkAnnotation.Url(annotation.url)) {
                                                    append(annotation.title.urlDecode())
                                                }
                                            }
                                        )
                                    }
                                }
                                // 心声注解不进引用列表(气泡下方有自己的折叠角标)
                                else -> Unit
                            }
                        }
                    }
                }
            }
            TextButton(
                onClick = {
                    expand = !expand
                }
            ) {
                Text(stringResource(R.string.citations_count, citationAnnotations.size))
            }
        }
    }
}


/**
 * 引号高亮颜色解析：把助手的配置值映射为 Compose Color。
 * theme → 跟随主题第三色（默认）；red/yellow/blue/green → 固定柔和色。
 * 开关关闭返回 null（渲染层跳过处理）。
 *
 * 注意：对话可能未绑定助手（getAssistantById 返回 null），此处回退到当前助手，
 * 否则开关打开也不会生效。
 */
@Composable
private fun quoteHighlightColorFor(assistant: Assistant?): androidx.compose.ui.graphics.Color? {
    val effective = assistant ?: LocalSettings.current.getCurrentAssistant()
    if (!effective.quoteHighlight) return null
    return quoteColorValue(effective.quoteHighlightColor)
}

/**
 * 引号虚线颜色：与高亮开关独立，只看 quoteDashUnderline；
 * 颜色复用 quoteHighlightColor（高亮关着也能单独画虚线）。
 */
@Composable
private fun quoteDashColorFor(assistant: Assistant?): androidx.compose.ui.graphics.Color? {
    val effective = assistant ?: LocalSettings.current.getCurrentAssistant()
    if (!effective.quoteDashUnderline) return null
    return quoteColorValue(effective.quoteHighlightColor)
}

@Composable
private fun quoteColorValue(key: String): androidx.compose.ui.graphics.Color {
    val scheme = MaterialTheme.colorScheme
    // 自定义取色:#RRGGBB(hex),解析失败回退主题第三色
    if (key.startsWith("#")) {
        return runCatching {
            androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(key.trim()))
        }.getOrNull() ?: scheme.tertiary
    }
    return when (key) {
        "red" -> androidx.compose.ui.graphics.Color(0xFFE57373)
        "yellow" -> androidx.compose.ui.graphics.Color(0xFFFFB74D)
        "blue" -> androidx.compose.ui.graphics.Color(0xFF64B5F6)
        "green" -> androidx.compose.ui.graphics.Color(0xFF81C784)
        "primary" -> scheme.primary
        "secondary" -> scheme.secondary
        else -> scheme.tertiary
    }
}

// ---- 气泡边框美化辅助 ----

/** 解析 #RRGGBB/#AARRGGBB 颜色,失败返回 null */
private fun parseBubbleHexColor(s: String): Color? {
    if (s.isBlank()) return null
    return runCatching { Color(android.graphics.Color.parseColor(s.trim())) }.getOrNull()
}

/** 三边开口的描边路径(openTop=true 缺顶边,否则缺底边;两侧带对侧圆角) */
/**
 * 半包描边路径：三边+两角圆弧（openTop=顶边留白）。各角半径由调用方从形状 outline 取得（已被形状按尺寸钳制）。
 */
private fun bubbleOpenEdgePath(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    tl: Float,
    tr: Float,
    br: Float,
    bl: Float,
    openTop: Boolean,
): androidx.compose.ui.graphics.Path =
    androidx.compose.ui.graphics.Path().apply {
        if (openTop) {
            // 顶边留白：左/下/右三边连续路径,两端含开口侧顶角圆弧,
            // 端点落在顶边切点上(旧版直角端点悬空在圆角弧线外=单行框线不贴合根因)
            moveTo(left + tl, top)
            if (tl > 0.01f) {
                arcTo(androidx.compose.ui.geometry.Rect(left, top, left + 2 * tl, top + 2 * tl), 270f, -90f, false)
            }
            if (bl > 0.01f) {
                lineTo(left, bottom - bl)
                arcTo(androidx.compose.ui.geometry.Rect(left, bottom - 2 * bl, left + 2 * bl, bottom), 180f, 90f, false)
            } else lineTo(left, bottom)
            if (br > 0.01f) {
                lineTo(right - br, bottom)
                arcTo(androidx.compose.ui.geometry.Rect(right - 2 * br, bottom - 2 * br, right, bottom), 90f, 90f, false)
            } else lineTo(right, bottom)
            if (tr > 0.01f) {
                lineTo(right, top + tr)
                arcTo(androidx.compose.ui.geometry.Rect(right - 2 * tr, top, right, top + 2 * tr), 0f, 90f, false)
            } else lineTo(right, top)
        } else {
            // 底边留白：左/上/右三边连续路径,两端含开口侧底角圆弧,端点落在底边切点上
            moveTo(left + bl, bottom)
            if (bl > 0.01f) {
                arcTo(androidx.compose.ui.geometry.Rect(left, bottom - 2 * bl, left + 2 * bl, bottom), 90f, 90f, false)
            }
            if (tl > 0.01f) {
                lineTo(left, top + tl)
                arcTo(androidx.compose.ui.geometry.Rect(left, top, left + 2 * tl, top + 2 * tl), 180f, 90f, false)
            } else lineTo(left, top)
            if (tr > 0.01f) {
                lineTo(right - tr, top)
                arcTo(androidx.compose.ui.geometry.Rect(right - 2 * tr, top, right, top + 2 * tr), 270f, 90f, false)
            } else lineTo(right, top)
            if (br > 0.01f) {
                lineTo(right, bottom - br)
                arcTo(androidx.compose.ui.geometry.Rect(right - 2 * br, bottom - 2 * br, right, bottom), 0f, -90f, false)
            } else lineTo(right, bottom)
        }
    }

/**
 * 边框颜色深浅：0.5=原色，<0.5 向白变浅，>0.5 向黑加深。
 */
private fun shadeBubbleColor(c: Color, shade: Float): Color {
    val s = shade.coerceIn(0f, 1f)
    return when {
        s < 0.5f -> androidx.compose.ui.graphics.lerp(c, Color.White, (0.5f - s) * 2f)
        s > 0.5f -> androidx.compose.ui.graphics.lerp(c, Color.Black, (s - 0.5f) * 2f)
        else -> c
    }
}

/**
 * 美化描边：画在气泡内容之上(避免被 Surface 填充盖住一半),支持全包/半包。
 * 圆角直接从形状本体取 outline（矮气泡里形状会自行按比例钳制圆角，手算必然走样——
 * 这就是"单行气泡框线不贴合"的根因），描边内缩半个线宽使外缘恰好贴齐气泡边界。
 * 只用稳定 DrawScope API(drawPath/arcTo/RoundRect),兼容新 BOM(ClipMode/drawOutline 已移除)。
 */
private fun Modifier.beautifyOverlay(
    cfg: BubbleBeautify,
    shape: androidx.compose.ui.graphics.Shape,
    themeColor: Color,
): Modifier = this.drawWithContent {
    drawContent()
    val base = parseBubbleHexColor(cfg.borderColor) ?: themeColor
    val color = shadeBubbleColor(base, cfg.borderColorShade)
    val stroke = cfg.borderWidth.dp.toPx().coerceAtLeast(0.5f)
    val inset = stroke / 2f
    when (val outline = shape.createOutline(size, layoutDirection, this)) {
        is androidx.compose.ui.graphics.Outline.Rounded -> {
            val rr = outline.roundRect
            val left = rr.left + inset
            val top = rr.top + inset
            val right = rr.right - inset
            val bottom = rr.bottom - inset
            val tl = (rr.topLeftCornerRadius.x - inset).coerceAtLeast(0f)
            val tr = (rr.topRightCornerRadius.x - inset).coerceAtLeast(0f)
            val br = (rr.bottomRightCornerRadius.x - inset).coerceAtLeast(0f)
            val bl = (rr.bottomLeftCornerRadius.x - inset).coerceAtLeast(0f)
            when (cfg.borderStyle) {
                "half-top" -> drawPath(
                    bubbleOpenEdgePath(left, top, right, bottom, tl, tr, br, bl, openTop = true),
                    color,
                    style = Stroke(width = stroke),
                )
                "half-bottom" -> drawPath(
                    bubbleOpenEdgePath(left, top, right, bottom, tl, tr, br, bl, openTop = false),
                    color,
                    style = Stroke(width = stroke),
                )
                else -> drawPath(
                    androidx.compose.ui.graphics.Path().apply {
                        addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                rect = androidx.compose.ui.geometry.Rect(left, top, right, bottom),
                                topLeft = androidx.compose.ui.geometry.CornerRadius(tl),
                                topRight = androidx.compose.ui.geometry.CornerRadius(tr),
                                bottomRight = androidx.compose.ui.geometry.CornerRadius(br),
                                bottomLeft = androidx.compose.ui.geometry.CornerRadius(bl),
                            )
                        )
                    },
                    color,
                    style = Stroke(width = stroke),
                )
            }
        }
        is androidx.compose.ui.graphics.Outline.Generic ->
            drawPath(outline.path, color, style = Stroke(width = stroke))
        is androidx.compose.ui.graphics.Outline.Rectangle ->
            drawRect(color, style = Stroke(width = stroke))
    }
}

/**
 * 气泡贴纸：骑在框线角上(emoji 趴在框线上,颜文字贴线上沿)。
 * 放在 Surface 外层的 Box 里,避免被气泡 shape 裁切。
 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.BubbleSticker(cfg: BubbleBeautify) {
    val themeColor = MaterialTheme.colorScheme.onSurfaceVariant
    val color = parseBubbleHexColor(cfg.borderColor) ?: themeColor
    // emoji 类(含 0x1F000+/⭐/❄ 等)用大字号"趴"在框线上；颜文字/符号用小字号贴线上沿
    val isEmoji = cfg.sticker.any {
        it.code >= 0x1F000 || it.code == 0x2B50 || it.code == 0x2728 || it.code in 0x2744..0x2749
    }
    val align = when (cfg.position) {
        "tl" -> Alignment.TopStart
        "bl" -> Alignment.BottomStart
        "br" -> Alignment.BottomEnd
        else -> Alignment.TopEnd
    }
    val dx = if (cfg.position.startsWith("t") || cfg.position.startsWith("b")) {
        if (cfg.position.endsWith("l")) 8.dp else (-8).dp
    } else 8.dp
    val dy = when {
        cfg.position.startsWith("t") -> if (isEmoji) (-15).dp else (-12).dp
        else -> if (isEmoji) 13.dp else 10.dp
    }
    Text(
        text = cfg.sticker,
        fontSize = if (isEmoji) 20.sp else 11.sp,
        fontWeight = if (isEmoji) FontWeight.Normal else FontWeight.Bold,
        color = color,
        modifier = Modifier
            .align(align)
            .graphicsLayer {
                // 贴纸倾斜角度：绕自身中心旋转，让趴框不呆板
                rotationZ = cfg.stickerAngle
            }
            .offset(x = dx, y = dy),
    )
}

/**
 * 心声(r379+):默认展开,标签与内容同一块;点一下整块折叠成「✧ 心声」一行。
 * 不再单独渲染「收起心声」标识——标签本身就是开关,省掉一行高度。
 * 数据来自消息注解 UIMessageAnnotation.InnerVoice(内心世界开启的助手,分析器异步写回)。
 */
@Composable
private fun InnerVoiceChip(text: String) {
    var expanded by remember { mutableStateOf(true) }
    Row(
        modifier = Modifier
            .padding(top = 2.dp, bottom = 2.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable { expanded = !expanded }
            .padding(horizontal = 6.dp, vertical = 3.dp),
        // 心声只挂在助手消息上(调用点已过滤 role),与助手内容同向(Start)对齐
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = "✧ 心声",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
        )
        if (expanded) {
            Text(
                text = "「$text」",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.92f),
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(start = 6.dp),
            )
        }
    }
}

/** 游戏邀请卡:我或助手发起,接受/拒绝;任一方拒绝则无法开启 */
@Composable
private fun GameInviteCard(
    inviteId: String?,
    fallbackKind: String,
    fallbackFrom: String,
    fallbackMessage: String,
    fallbackAssistantId: String?,
    conversationId: Uuid?,
) {
    val navController = LocalNavController.current
    val gameRepo: ModelGameRepository = koinInject()
    val revision by gameRepo.revision.collectAsState()
    val invite = remember(revision, conversationId, inviteId) {
        if (conversationId != null && !inviteId.isNullOrBlank()) {
            gameRepo.findInvite(conversationId.toString(), inviteId)
        } else null
    }
    val kind = invite?.kind ?: fallbackKind.ifBlank { "truth" }
    val from = invite?.from ?: fallbackFrom
    val status = invite?.status ?: "pending"
    val message = invite?.message?.takeIf { it.isNotBlank() }
        ?: fallbackMessage.ifBlank { "想一起玩一局「${if (kind == "monopoly") "大富翁·小镇漫步" else "真心话大冒险"}」吗？" }
    val assistantId = invite?.assistantId?.takeIf { it.isNotBlank() } ?: fallbackAssistantId
    val gameId = invite?.gameId.orEmpty()
    val isMonopoly = kind == "monopoly"
    val kindLabel = if (isMonopoly) "大富翁 · 小镇漫步" else "真心话大冒险"
    val icon = if (isMonopoly) "🎲" else "🎭"

    fun startGame() {
        val cid = conversationId?.toString() ?: return
        navController.navigate(
            Screen.YourWorld(
                page = "game",
                assistantId = assistantId,
                conversationId = cid,
                gameId = gameId.takeIf { it.isNotBlank() },
                gameKind = kind,
            )
        )
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f),
        ),
        modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(icon)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "游戏邀请 · $kindLabel",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    Text(
                        text = if (from == "assistant") "来自${LocalSettings.current.getCurrentAssistant().name.ifBlank { "助手" }}"
                        else "来自你",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(10.dp))
            when {
                status == "accepted" -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "双方都同意了，可以开始了",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Surface(
                            onClick = { startGame() },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primary,
                        ) {
                            Text(
                                text = "开始游戏 ›",
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                status == "declined" -> {
                    Text(
                        text = if (from == "assistant") "你拒绝了这次邀请，游戏没有开启" else "TA 拒绝了这次邀请，游戏没有开启",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                from == "assistant" -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            onClick = {
                                val cid = conversationId?.toString()
                                if (cid != null && !inviteId.isNullOrBlank()) {
                                    val updated = gameRepo.respondInvite(cid, inviteId, true)
                                    if (updated != null) startGame()
                                }
                            },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primary,
                        ) {
                            Text(
                                text = "接受",
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Surface(
                            onClick = {
                                val cid = conversationId?.toString()
                                if (cid != null && !inviteId.isNullOrBlank()) {
                                    gameRepo.respondInvite(cid, inviteId, false)
                                }
                            },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                text = "拒绝",
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "等待 TA 回应…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(
                            onClick = {
                                val cid = conversationId?.toString()
                                if (cid != null && !inviteId.isNullOrBlank()) {
                                    gameRepo.respondInvite(cid, inviteId, false)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text("取消邀请", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

/** 群聊邀请卡(TA 调用 group_chat_invite 后渲染):点按进入群聊页,成员由用户自己选 */
@Composable
private fun GroupInviteCard(
    tool: UIMessagePart.Tool,
    assistantName: String,
    conversationId: Uuid?,
) {
    val navController = LocalNavController.current
    val message = remember(tool.toolCallId, tool.input) { tool.groupInviteMessage() }
    Surface(
        onClick = {
            navController.navigate(Screen.ModelGroupChat(conversationId = conversationId?.toString()))
        },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
        ),
        modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("👥")
                }
                Text(
                    text = "群聊邀请",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = "来自$assistantName",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Text(
                        text = "去拉人 ›",
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = "点按进入群聊",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                )
            }
        }
    }
}
