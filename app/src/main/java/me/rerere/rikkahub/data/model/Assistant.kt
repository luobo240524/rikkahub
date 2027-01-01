package me.rerere.rikkahub.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import me.rerere.ai.core.MessageRole
import me.rerere.ai.provider.CustomBody
import me.rerere.ai.provider.CustomHeader
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.core.ReasoningLevel
import me.rerere.rikkahub.data.datastore.ChatFontFamily
import me.rerere.rikkahub.data.ai.tools.local.LocalToolOption
import me.rerere.rikkahub.utils.SimpleCache
import java.util.concurrent.TimeUnit
import kotlin.uuid.Uuid

@Serializable
data class Assistant(
    val id: Uuid = Uuid.random(),
    val chatModelId: Uuid? = null, // 如果为null, 使用全局默认模型
    val name: String = "",
    val avatar: Avatar = Avatar.Dummy,
    val useAssistantAvatar: Boolean = false, // 使用助手头像替代模型头像
    val tags: List<Uuid> = emptyList(),
    val systemPrompt: String = "",
    val temperature: Float? = null,
    val topP: Float? = null,
    // 上下文消息条数上限, 超出后阶梯式截断; 0 表示不限制
    val contextMessageLimit: Int = 0,
    val streamOutput: Boolean = true,
    val splitMessages: Boolean = false, // 按段落空行把助手回复拆分成多条气泡(每个助手独立)
    val splitPrompt: String? = null,
    val splitMode: String = "auto", // 分条模式: auto=模型自判, force=强制分条 // 消息分条提示词(null/空 = 使用默认)
    val autonomousWake: Boolean = false, // 自主唤醒：模型可在回复末尾安排定时唤醒(每个助手独立)
    val assistantMode: AssistantMode = AssistantMode.SMALL_PHONE, // 助手使用模式: 小手机=发现/社交/语音/唤醒全部可用; 长文=整组收纳,只保留纯聊天(字段值保留,切回恢复)
    val idleNotifyEnabled: Boolean = false, // 静默提醒：开启后满1小时无新消息后台提醒；关闭=仅唤醒事项到点才提醒(需先开自主唤醒)
    val idleNotifyMinutes: Int = 15, // r436:静默提醒阈值(分钟)——满多少分钟无新消息提醒一次,由用户自定,最小 15(与轮询周期同刻度);同一段静默期内每再满一个阈值再提醒一次
    val wakePrompt: String? = null, // 自主唤醒提示词(null/空 = 使用默认)
    val wakeDailyLimit: Int = 20, // 每日自主唤醒次数上限(0 = 不限制)
    val showHeaderInfo: Boolean = true, // 显示模型名称/图标与用户名称/头像(全局开关开启时, 每个助手可独立关闭)
    val avatarPosition: String = "top", // 头像位置(每助手独立): top=消息上方(现有行为,默认) / side=消息左右两侧(微信/QQ风格: 用户头像在右、助手头像在左,与气泡同一行)
    val showFooterModelInfo: Boolean = false, // 用量统计默认展开(每助手独立):true=默认展开完整明细;false=只显示一行极简摘要(模型·上下文·缓存%),点击展开
    val showAsrWaveButton: Boolean? = null, // 输入框旁的语音波纹按钮(语音转文字):null=跟随全局偏好,true/false=该助手独立开关
    // 按助手的用户身份：null = 跟随全局 displaySetting；非 null = 该助手独立配置
    val userAvatar: Avatar? = null,
    val userNickname: String? = null,
    // 引号字体高亮：把回复中引号内的文字染色（按助手独立）
    val quoteHighlight: Boolean = false, // 严格跟随开关：默认关，开了才高亮（每助手独立）
    val quoteHighlightColor: String = "theme", // theme=跟随主题 tertiary / red / yellow / blue / green / primary / secondary / #RRGGBB=自定义取色
    val quoteDashUnderline: Boolean = false, // 引号内文字画虚线：与高亮独立开关，颜色共用 quoteHighlightColor
    val chatFontFamily: ChatFontFamily? = null, // 对话字体覆盖(null = 跟随全局设置)
    val chatCustomFontPath: String? = null, // 自定义字体文件相对路径(chatFontFamily=CUSTOM 时生效)
    val chatCustomFontName: String? = null, // 导入时的字体显示名(下拉展示;null=旧数据,回退读字体内部家族名)
    val fontSizeRatio: Float? = null, // 对话字体大小覆盖(null = 跟随全局设置)
    val bubbleMaxWidth: Int = 0, // 自定义气泡最大宽度 dp(0 = 默认官方铺满宽度)
    val stickerToolLimit: Int = 50, // 助手可见贴纸数量上限(0 = 全部)
    val bubbleOverride: Boolean = false, // 覆盖全局气泡样式
    val bubbleAssistantColor: Long? = null, // 助手气泡颜色 ARGB(null = 主题色)
    val bubbleUserColor: Long? = null, // 用户气泡颜色 ARGB(null = 主题色)
    val bubbleGlassStyle: String = "none", // 玻璃风格: none/frost(磨砂)/liquid(液态) —— 旧字段,材质未设置时兜底
    val bubbleMaterial: String = "", // 气泡材质: ""(默认)/frost(磨砂)/glass(玻璃)/droplet(水珠)/backdrop(液态玻璃,AGSL 折射,API33+ 否则回退水珠) —— 优先于玻璃风格(neumorph 实心立体已移除)
    val bubbleNeuEffect: String = "raised", // (已废弃)实心立体效果:材质已移除,字段仅为旧备份反序列化兼容保留
    val voiceServiceEnabled: Boolean = false, // 语音服务总开关(每个助手独立,默认关): 文字转语音(消息小喇叭/TTS工具/语音条)与语音通话都以此为准;关闭时消息上的喇叭图标直接隐藏,防误点产生 TTS 消费
    val voiceCallEnabled: Boolean = false, // 语音通话开关: 开启后发现页/侧边栏可拨打,助手获得主动来电(voice_call_ring)能力;需同时开语音服务总开关才生效
    val voiceCallModelId: Uuid? = null, // 通话专用模型(null = 跟随聊天模型);通话轮自动截短上下文并屏蔽无关工具
    val voiceCallSkipThinking: Boolean = true, // 通话跳过思考: 通话轮强制关闭模型思考(reasoning OFF),首字延迟大幅下降(用户确认默认开)
    val voiceCallMode: Boolean = false, // (仅运行时)通话轮标记:随 assistantOverride 注入,工具工厂据此只保留挂断工具,记忆/搜索/MCP/技能/工作区全下线;不落库,默认 false
    val gameRoomEnabled: Boolean = false, // 游戏室开关(每助手独立,默认关): 开启后聊天页侧栏 ✨ 菜单出现「游戏室」,和 TA 玩真心话大冒险/大富翁,游戏记录写进当前对话;仅小手机模式可用
    val imageGenEnabled: Boolean = false, // 生图开关(每助手独立,默认关): 开启后聊天输入栏出现生图按钮，TA 获得 generate_image 工具，生成图片显示在当前对话;仅小手机模式可用
    val discoverEnabled: Boolean = true, // 发现页入口开关: 开启后聊天页顶栏显示地球下拉;关闭 = 顶栏隐藏地球(每助手独立)
    val timelineEnabled: Boolean = false, // 时间轴读写开关: 开启后助手获得 timeline_read/timeline_write 工具(查看/记录事件与提醒)
    val worldEnabled: Boolean = false, // 「我的世界」总开关(每助手独立): 开启后 TA 获得 world_read/world_write 工具、发现页/顶栏下拉出现入口、每聊一轮粮仓+1;默认关(与社交功能同口径,助手页手动开启)
    val readTogetherAutoStudy: Boolean = false, // 共读自动学习(每助手独立): 翻到新章节时 TA 用快速模型自动读一遍并记笔记/记忆/技能提案;默认关,需先开 read_together 工具
    val vitalsEnabled: Boolean = false, // 生命体征开关(每个助手独立): 开启后记录该助手的情绪脉冲并在聊天页/生命体征页显示心跳;默认关
    val vitalsInjectEnabled: Boolean = false, // 状态注入开关(每个助手独立,随开随关): 开启后每轮对话把「此刻」状态注入给 TA,关闭则 TA 照常聊天;需先开生命体征才有真实数据
    val innerWorldEnabled: Boolean = false, // 内心世界总开关(每个助手独立): 开启后 11 股驱力随时间与互动真实结算、心声/念头落库、早间生成梦、驱力冲顶时 TA 可能主动来找你;默认关(r378 曾默认开,存量助手被静默打开后冲顶醒来,用户拍板改关;存量经 settings v4 迁移一次性置关,想开在助手页手动开);关闭仅停止更新
    val bubbleLiquidStyle: String = "clear", // (已废弃)水珠质感子选项:水珠已还原为 r214 单一经典样式,字段仅为旧备份兼容保留
    val bubbleShape: String = "", // 气泡形状: ""(跟随全局)/rounded(圆角)/pill(胶囊)/wechat(微信)/large(贴角圆角)
    val bubbleAlpha: Float = 0.9f, // 清透度 0..1(仅玻璃材质生效)
    val bubbleOpacity: Float? = null, // 不透明度 0..1(null = 跟随全局 displaySetting.bubbleOpacity; 仅默认材质生效)
    val bubbleFrostLevel: Float = 0.6f, // 磨砂程度 0..1(仅磨砂材质生效: 模糊半径与填充浓度随之变化)
    val bubbleBeautifyEnabled: Boolean = false, // 气泡边框美化总开关
    val bubbleBeautifyScope: String = "both", // 应用范围: assistant(仅助手)/user(仅用户)/both(两侧同时)
    val bubbleBeautifyAssistant: BubbleBeautify = BubbleBeautify(sticker = "=U-U="), // 助手气泡美化配置
    val bubbleBeautifyUser: BubbleBeautify = BubbleBeautify(sticker = "♡", borderColor = "theme"), // 用户气泡美化配置
    val enableMemory: Boolean = false,
    val memoryDiaryStyle: String = "warm", // 记忆日记纸面样式: warm=原版暖纸 / white=白色类纸(每助手独立)
    val useGlobalMemory: Boolean = false, // 使用全局共享记忆而非助手隔离记忆
    val enableRecentChatsReference: Boolean = false,
    val messageTemplate: String = "{{ message }}",
    val presetMessages: List<UIMessage> = emptyList(),
    val quickMessageIds: Set<Uuid> = emptySet(),
    val regexes: List<AssistantRegex> = emptyList(),
    val reasoningLevel: ReasoningLevel = ReasoningLevel.AUTO,
    val maxTokens: Int? = null,
    val customHeaders: List<CustomHeader> = emptyList(),
    val customBodies: List<CustomBody> = emptyList(),
    val mcpServers: Set<Uuid> = emptySet(),
    val localTools: List<LocalToolOption> = listOf(LocalToolOption.TimeInfo),
    val enableWebSearch: Boolean = false, // 网络搜索开关(每个助手独立)
    val workspaceId: Uuid? = null,
    val background: String? = null, // 聊天页背景图地址(本地文件 URI 或网络 URL), 为 null 时无背景
    val backgroundOpacity: Float = 1.0f, // 背景图不透明度(0~1)
    val backgroundVeilOverride: Boolean? = null, // 聊天背景遮罩:null=跟随全局界面偏好,true/false=该助手独立设置
    val useGradientBackground: Boolean = false, // 开启后聊天页使用动态渐变背景
    val modeInjectionIds: Set<Uuid> = emptySet(),      // 关联的模式注入 ID
    val lorebookIds: Set<Uuid> = emptySet(),            // 关联的 Lorebook ID
    val enabledSkills: Set<String> = emptySet(),        // 启用的 skill 名称列表
    val enableTimeReminder: Boolean = false,            // 时间间隔提醒注入
    val timeReminderIntervalMinutes: Int = 60,          // 时间提醒间隔（分钟，至少 1 分钟）
    val allowConversationSystemPrompt: Boolean = false, // 允许对话单独重写 system prompt
    val allowConversationPromptInjection: Boolean = false, // 允许对话单独绑定提示词注入
) {
    /** 长文模式:发现页/社交/语音/世界/体征/内心世界/唤醒整组收纳,运行时一律视为关闭 */
    val isLongFormMode: Boolean get() = assistantMode == AssistantMode.LONG_FORM

    /** 有效分条开关:小手机模式才生效，长文模式强制关闭(字段值保留) */
    val splitMessagesEffective: Boolean get() = splitMessages && !isLongFormMode

    /** 有效生图开关:小手机模式才生效，长文模式强制关闭(字段值保留) */
    val imageGenActive: Boolean get() = imageGenEnabled && !isLongFormMode
}

@Serializable
enum class AssistantMode {
    @SerialName("small_phone")
    SMALL_PHONE,

    @SerialName("long_form")
    LONG_FORM,
}

@Serializable
data class QuickMessage(
    val id: Uuid = Uuid.random(),
    val title: String = "",
    val content: String = "",
)

/**
 * 气泡边框美化配置（助手气泡/用户气泡分侧独立）
 */
@Serializable
data class BubbleBeautify(
    val enabled: Boolean = true, // 旧字段保留兼容旧备份解析,渲染已改由 bubbleBeautifyScope 决定
    val sticker: String = "", // 贴纸内容(颜文字或emoji, 空 = 无贴纸)
    val position: String = "tr", // 贴纸位置: tl/tr/bl/br(同侧统一)
    val stickerAngle: Float = 0f, // 贴纸倾斜角度 -45..45 度(0 = 正立)
    val borderColor: String = "", // 边框颜色: ""(跟随主题)/"#RRGGBB"
    val borderColorShade: Float = 0.5f, // 边框颜色深浅 0..1(0.5=原色, <0.5向白变浅, >0.5向黑加深)
    val borderWidth: Float = 1.5f, // 边框粗细 dp
    val borderStyle: String = "full", // 全包 full / 半包-顶边留白 half-top / 半包-底边留白 half-bottom
)


@Serializable
enum class AssistantAffectScope {
    USER,
    ASSISTANT,
}

@Serializable
data class AssistantRegex(
    val id: Uuid,
    val name: String = "",
    val enabled: Boolean = true,
    val findRegex: String = "", // 正则表达式
    val replaceString: String = "", // 替换字符串
    val affectingScope: Set<AssistantAffectScope> = setOf(),
    val visualOnly: Boolean = false, // 是否仅在视觉上影响
)

// 流式输出时每个chunk都会调用replaceRegexes，正则必须缓存编译结果，
// 否则长回复期间会重复编译上万次；编译失败也缓存，避免反复构造异常
private val regexCache = SimpleCache.builder<String, Result<Regex>>()
    .expireAfterWrite(10, TimeUnit.MINUTES)
    .build()

private fun compileRegexCached(pattern: String): Regex? {
    regexCache.getIfPresent(pattern)?.let { return it.getOrNull() }
    val result = runCatching { Regex(pattern) }.onFailure { it.printStackTrace() }
    regexCache.put(pattern, result)
    return result.getOrNull()
}

fun String.replaceRegexes(
    assistant: Assistant?,
    scope: AssistantAffectScope,
    visual: Boolean = false
): String {
    if (assistant == null) return this
    if (assistant.regexes.isEmpty()) return this
    return assistant.regexes.fold(this) { acc, regex ->
        if (regex.enabled && regex.visualOnly == visual && regex.affectingScope.contains(scope)) {
            val compiled = compileRegexCached(regex.findRegex) ?: return@fold acc
            try {
                acc.replace(
                    regex = compiled,
                    replacement = regex.replaceString,
                )
            } catch (e: Exception) {
                e.printStackTrace()
                // 替换字符串可能引用不存在的分组，失败时返回原字符串
                acc
            }
        } else {
            acc
        }
    }
}

/**
 * 注入位置
 */
@Serializable
enum class InjectionPosition {
    @SerialName("before_system_prompt")
    BEFORE_SYSTEM_PROMPT,   // 系统提示词之前

    @SerialName("after_system_prompt")
    AFTER_SYSTEM_PROMPT,    // 系统提示词之后（最常用）

    @SerialName("top_of_chat")
    TOP_OF_CHAT,            // 对话最开头（第一条用户消息之前）

    @SerialName("bottom_of_chat")
    BOTTOM_OF_CHAT,         // 最新消息之前（当前用户输入之前）

    @SerialName("at_depth")
    AT_DEPTH,               // 在指定深度位置插入（从最新消息往前数）
}

/**
 * 提示词注入
 *
 * - ModeInjection: 基于模式开关的注入（如学习模式）
 * - RegexInjection: 基于正则匹配的注入（Lorebook）
 */
@Serializable
sealed class PromptInjection {
    abstract val id: Uuid
    abstract val name: String
    abstract val enabled: Boolean
    abstract val priority: Int
    abstract val position: InjectionPosition
    abstract val content: String
    abstract val injectDepth: Int  // 当 position 为 AT_DEPTH 时使用，表示从最新消息往前数的位置
    abstract val role: MessageRole  // 注入角色：USER 或 ASSISTANT

    /**
     * 模式注入 - 基于开关状态触发
     */
    @Serializable
    @SerialName("mode")
    data class ModeInjection(
        override val id: Uuid = Uuid.random(),
        override val name: String = "",
        override val enabled: Boolean = true,
        override val priority: Int = 0,
        override val position: InjectionPosition = InjectionPosition.AFTER_SYSTEM_PROMPT,
        override val content: String = "",
        override val injectDepth: Int = 4,
        override val role: MessageRole = MessageRole.USER,
    ) : PromptInjection()

    /**
     * 正则注入 - 基于内容匹配触发（世界书）
     */
    @Serializable
    @SerialName("regex")
    data class RegexInjection(
        override val id: Uuid = Uuid.random(),
        override val name: String = "",
        override val enabled: Boolean = true,
        override val priority: Int = 0,
        override val position: InjectionPosition = InjectionPosition.AFTER_SYSTEM_PROMPT,
        override val content: String = "",
        override val injectDepth: Int = 4,
        override val role: MessageRole = MessageRole.USER,
        val keywords: List<String> = emptyList(),  // 触发关键词
        val useRegex: Boolean = false,             // 是否使用正则匹配
        val caseSensitive: Boolean = false,        // 大小写敏感
        val scanDepth: Int = 4,                    // 扫描最近N条消息
        val constantActive: Boolean = false,       // 常驻激活（无需匹配）
    ) : PromptInjection()
}

/**
 * Lorebook - 组织管理多个 RegexInjection
 */
@Serializable
data class Lorebook(
    val id: Uuid = Uuid.random(),
    val name: String = "",
    val description: String = "",
    val enabled: Boolean = true,
    val entries: List<PromptInjection.RegexInjection> = emptyList(),
)

/**
 * 检查 RegexInjection 是否被触发
 *
 * @param context 要扫描的上下文文本
 * @return 是否触发
 */
fun PromptInjection.RegexInjection.isTriggered(context: String): Boolean {
    if (!enabled) return false
    if (constantActive) return true
    if (keywords.isEmpty()) return false

    return keywords.any { keyword ->
        if (useRegex) {
            try {
                val options = if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
                Regex(keyword, options).containsMatchIn(context)
            } catch (e: Exception) {
                false
            }
        } else {
            if (caseSensitive) {
                context.contains(keyword)
            } else {
                context.contains(keyword, ignoreCase = true)
            }
        }
    }
}

/**
 * 从消息列表中提取用于匹配的上下文文本
 *
 * @param messages 消息列表
 * @param scanDepth 扫描深度（最近N条消息）
 * @return 拼接的文本内容
 */
fun extractContextForMatching(
    messages: List<UIMessage>,
    scanDepth: Int
): String {
    return messages
        .takeLast(scanDepth)
        .joinToString("\n") { it.toText() }
}

/**
 * 获取所有被触发的注入，按优先级排序
 *
 * @param injections 所有注入规则
 * @param context 上下文文本
 * @return 被触发的注入列表，按优先级降序排列
 */
fun getTriggeredInjections(
    injections: List<PromptInjection.RegexInjection>,
    context: String
): List<PromptInjection.RegexInjection> {
    return injections
        .filter { it.isTriggered(context) }
        .sortedByDescending { it.priority }
}
