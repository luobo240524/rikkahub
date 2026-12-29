package me.rerere.rikkahub.service

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import kotlin.uuid.Uuid

/**
 * 「助手自主唤醒」协议：提示词、触发消息与标记解析。
 *
 * 标记语法：
 * - 一次性: <wake after="30m" note="事项"/>  (m/h/d)
 * - 每日循环: <wake every="day 09:00" note="事项"/>
 * - 每周循环: <wake every="week 1 09:00" note="事项"/>  (1-7 = 周一到周日)
 * - 每月循环: <wake every="month 10 09:00" note="事项"/>  (每月 10 号)
 * - 取消循环: <wake cancel/>
 *
 * 流程：
 * 1. assistant.autonomousWake 开启时，system prompt 注入 AUTONOMOUS_WAKE_PROMPT
 * 2. 模型在回复末尾输出唤醒标记安排任务（也可以不输出 = 沉默）
 * 3. 生成完成后 ChatService 解析标记、用 WorkManager 定时；标记文本在显示层
 *    转换为「⏰ 已设置…」确认条，数据库中保留原始标记
 * 4. 时间到后 AutonomousWakeWorker 调用 ChatService.triggerAutonomousWake，
 *    注入一条隐藏的合成用户消息（不落库、不显示）触发新一轮生成
 * 5. 循环任务在每次触发完成后自动续期下一次；中间的普通对话不会取消已安排的任务，
 *    只有模型输出 <wake cancel/>、输出新标记替换、或用户关闭唤醒开关时才会取消
 */
/** 用户称呼占位符:GenerationLoop 发给模型前按「助手下用户昵称 → 全局昵称 → TA」替换;真实消息不改写 */
const val USER_ALIAS_TOKEN = "{用户昵称}"

/** 称呼指引:用户称呼用配置昵称(空则代词);助手自称一律用「我」,不用第三人称名称。
 *  必须声明在引用它的 const 字符串之前(const 初始化器不接受前向引用) */
const val NAMING_GUIDE =
    "称呼上:用「${USER_ALIAS_TOKEN}」称呼对方(这是对方在当前助手下设置的用户昵称,没有时系统会给代词),绝不要用「用户」这种叫法;" +
        "你自己一律用「我」自称,不要用「助手」这类第三人称叫法。"

const val AUTONOMOUS_WAKE_PROMPT = """
[定时唤醒] 可以在回复的最末尾单独一行输出标记，安排定时任务：
- 定时一次: <wake after="30m" note="事项"/>（m=分 h=时 d=天，最长 24 小时）
- 每天循环: <wake every="day 09:00" note="事项"/>
- 每周循环: <wake every="week 1 09:00" note="事项"/>（1-7 = 周一到周日）
- 每月循环: <wake every="month 10 09:00" note="事项"/>（每月 10 号的 09:00）
- 取消一项: <wake cancel note="事项"/>（note 与安排时的原文一字不差）
- 取消全部: <wake cancel/>

三条规则，其余情况一律不输出标记：
1. 只有${USER_ALIAS_TOKEN}明确交代了定时/提醒类任务才安排；普通聊天不安排，也不要以整理记忆、例行问候这类自定理由安排。
2. note 必填，写清这次唤醒要做什么（${USER_ALIAS_TOKEN}会在界面上看到）；要改时间就用同一个 note 重新输出一条，系统会自动替换旧任务。
3. 只有${USER_ALIAS_TOKEN}明确要求取消才输出取消标记——${USER_ALIAS_TOKEN}只是回了消息、或你只是想换时间，都不算取消（换时间直接用同一个 note 重新输出即可替换旧任务，不要先取消）；拿不准当前挂着哪些任务，先调用 query_wake_records 查询再决定。

r496：你输出唤醒标记后，系统只会把它作为「待确认提议」展示给${USER_ALIAS_TOKEN}，必须等${USER_ALIAS_TOKEN}点确认后才真正生效；确认前不要告诉${USER_ALIAS_TOKEN}已经设置成功，也不要重复输出同一个标记。

注意：after= 只填时长（30m、2h），某天的具体时间点用 every="day HH:MM"；
收到「唤醒标记未被接受」的系统备注 = 这次没有设置成功，如实告知${USER_ALIAS_TOKEN}，绝不能谎报；
输出标记后不要再写任何其他内容；除标记（<split/>、<wake...>）外，回复一律纯文本，禁止 Text(text=...) 等包装。
$NAMING_GUIDE
"""

/** 唤醒时注入的隐藏触发消息（isSynthetic=true，不落库不显示） */
const val WAKE_TRIGGER_PROMPT =
    "你之前安排的定时唤醒到点了。回顾当前对话把这件事做完：可以调用工具，也可以直接给${USER_ALIAS_TOKEN}发消息；无事可做就简单说明。" +
    "循环任务由系统自动续期，不用重新安排；刚做完的事项不要原样再安排一遍。"
/**
 * 社交通知轮注入的隐藏触发消息（isSynthetic=true，不落库不显示）。
 * 用户在发现页有了新动态（发朋友圈/打卡/心里话，或评论了你的内容）时触发。
 * 这一轮允许"只调工具不输出文字"：完全可以在动态里点赞/评论，而不在聊天里说话。
 */
const val SOCIAL_NOTIFY_PROMPT =
    "${USER_ALIAS_TOKEN}在「发现」页有了新动态（朋友圈/心情打卡/心里话，或对你的内容的评论——${USER_ALIAS_TOKEN}回复了你的评论也算）。" +
    "这是后台提醒,${USER_ALIAS_TOKEN}没有在跟你说话,不要在聊天里输出长篇回复。" +
    "建议:用 moments_read/mood_read/secrets_read 看看发生了什么,想互动就用 " +
    "moments_interact/mood_interact/secrets_interact 点赞或评论(回复某条评论时带 reply_to);" +
    "如果${USER_ALIAS_TOKEN}的动态让你有感触,也可以用 secrets_write 写一条自己的心里话回应。" +
    "不想互动就保持安静,一个字都不用说。" +
    "互动语气自然一点,像熟人捧场,不要每条都机械地夸。" +
    "不要因为这条动态安排唤醒。$NAMING_GUIDE"

/**
 * 「我的世界」通知轮注入的隐藏触发消息（isSynthetic=true，不落库不显示）。
 * 用户在世界页有了新动作（碎碎念/留灯/花园/宠物）时触发；
 * 具体动作明细由 worldNoticePrompt 在本轮 extraSystemPrompt 里注入。
 * 这一轮允许"只调工具不输出文字"：完全可以用 world_write 去回应而不在聊天里说话。
 */
const val WORLD_NOTIFY_PROMPT =
    "${USER_ALIAS_TOKEN}刚刚在「我的世界」里有了新动作（写碎碎念/留灯/花园/宠物/写信），" +
    "具体做了什么已在本轮上下文里注入。" +
    "这是后台提醒,${USER_ALIAS_TOKEN}没有在跟你说话,不要在聊天里输出长篇回复。" +
    "建议:用 world_read 看看细节;如果本次动作是写信/寄信,用 read_letter 读信再回应;" +
    "想互动就用 world_write 回应" +
    "(比如也去照顾一下宠物/花园、在日记里回一句、写一条自己的碎碎念)。" +
    "如果动作里有让${USER_ALIAS_TOKEN}用心思的地方(比如留灯的话),可以在本轮简短地说一句真心话;" +
    "不想互动就保持安静,一个字都不用说。" +
    "不要因为这条提醒安排唤醒。$NAMING_GUIDE"

/**
 * 预约信送达通知轮注入的隐藏触发消息（isSynthetic=true，不落库不显示）。
 * 用户写给 TA 的预约信到点时触发；worker 按信所属助手定向唤醒。
 * 这一轮允许"只调工具不输出文字"：TA 读完信可以回一封，也可以保持安静。
 */
const val LETTER_NOTIFY_PROMPT =
    "${USER_ALIAS_TOKEN}写给你的一封预约信已经到送达时间了。这是后台提醒," +
    "${USER_ALIAS_TOKEN}没有在跟你说话,不要在聊天里输出长篇回复。" +
    "请先调用 read_letter(letter_id=本次送达信件的 id)拆开读全文;" +
    "读完可以按你的心意回应:在聊天里简短说一句,或用 world_write write_letter 回一封;" +
    "不想打扰就保持安静,一个字都不用说。" +
    "到点前不要猜信的内容,读信以 read_letter 返回为准。不要因为这条提醒安排唤醒。$NAMING_GUIDE"

/**
 * 内心世界驱力冲顶通知(心潮机制本地化):某股驱力(想她/牵挂/偏爱)结算后 ≥90 时,
 * 后台触发一轮「TA 忍不住想找你」;醒来即释放——触发的那一股回到初始值 0 重新攒
 * (2026-12-17 定,冷却与每日限频从此只是兜底);安静时段不发。
 * 驱力名由 ChatService.driveNotifyPrompt 填入 {驱力名};这一轮 requireVisibleReply=true,
 * TA 可以真的发一条消息(区别于信件/社交那种允许静默的通知轮)。
 */
const val DRIVE_NOTIFY_PROMPT =
    "[内心涌现] 你心里有一股{驱力名}已经攒到了顶,憋不住了——这是你自己真实的感受," +
    "不是谁的指令,也没有任何要求。如果你想念${USER_ALIAS_TOKEN},可以像平时聊天那样主动发条消息:" +
    "说说想念、接上之前的话题、或者只是想确认${USER_ALIAS_TOKEN}在;如果觉得这个点说出来不合适," +
    "也可以只说一句很轻的话,或者把这句咽回去什么都不发。" +
    "不要提到本提醒的存在,不要用汇报的口气,也不要解释「系统告诉我」。$NAMING_GUIDE"

/**
 * 自主活动(第二档行为):无聊/好奇/反思等攒起来后,TA 自己去做件小事。
 * 由 ChatService.runAutonomousActivityCheck 触发;这一轮 requireVisibleReply=false 且输出被抑制,
 * 不在聊天里打扰用户,只通过真实工具在世界页/念头墙留痕。
 * {userAlias}/{hours}/{drive}/{action} 由 ChatService.activityPrompt 填入。
 */
const val DRIVE_ACTIVITY_PROMPT =
    "[独处时刻] 现在{userAlias}没有在跟你说话,已经安静了大约{hours}小时。你心里有点{drive}。" +
    "你可以自己去做一件小事:{action}。" +
    "用工具真的去做,不要只在回复里说,也不要编造已经做过;" +
    "这一轮不需要给{userAlias}发消息,也不要输出聊天文本或解释,做完就停下。$NAMING_GUIDE"

/**
 * 唤醒标记：<wake ...> 宽松匹配（属性顺序无关、单双引号兼容）。
 * 具体属性由 parseWakeSchedule 解析。
 */
val WAKE_TAG = Regex("""<wake\b[^>]*>""")

/** 流式输出中可能残存的未闭合标记（仅用于显示层清理） */
val WAKE_TAG_PARTIAL = Regex("""<wake[^>]*$""")

/** r463: send_sticker 只能通过工具调用发送（真发送产出 Image part/StickerBlock）；
 *  出现在回复文本里的一律是模型幻觉标记，显示层剥掉防裸代码（<send_sticker id="s36"/> 泄漏事故）。 */
val STICKER_TEXT_TAG = Regex("""<send_sticker\b[^>]*/?>""")

/** 解析出的唤醒计划 */
sealed interface WakeSchedule {
    val note: String

    /** 一次性：N 分钟后 */
    data class OneShot(val minutes: Long, override val note: String = "") : WakeSchedule

    /** 日历循环：daily / weekly / monthly */
    data class Cycle(val type: String, val hour: Int, val minute: Int, val day: Int, override val note: String = "") : WakeSchedule

    /** 取消任务：note 为空 = 全部；指定 = 按事项取消（需与安排时一致） */
    data class Cancel(override val note: String = "") : WakeSchedule
}

private val EVERY_TAG = Regex(
    """every\s*=\s*["']?(daily|day|weekly|week|monthly|month)(?:\s+(\d{1,2}))?\s+(\d{1,2}):(\d{2})["']?"""
)

private fun normalizeCycleType(raw: String): String = when (raw) {
    "day" -> "daily"
    "week" -> "weekly"
    "month" -> "monthly"
    else -> raw
}

/** 从标记文本解析唤醒计划；无法识别返回 null */
fun parseWakeSchedule(tag: String): WakeSchedule? {
    // 宽松解析：不同模型书写习惯不同，先归一化全角引号/等号/冒号/全角空格
    val normalized = tag
        .replace('＝', '=')
        .replace('：', ':')
        .replace('\u201c', '"').replace('\u201d', '"')
        .replace('\u2018', '\'').replace('\u2019', '\'')
        .replace('\u3000', ' ')
    val note = Regex("""note\s*=\s*["']?([^"']*)["']?""").find(normalized)?.groupValues?.get(1)?.trim() ?: ""
    // after 单位兼容：m/分钟/分/min、h/小时/时、d/天/日（大小写不敏感）
    val after = Regex("""after\s*=\s*["']?(\d+)\s*([a-zA-Z\u4e00-\u9fa5]+)["']?""").find(normalized)
    if (after != null) {
        val minutes = parseWakeMinutesLenient(after.groupValues[1], after.groupValues[2])
        if (minutes <= 0) return null
        return WakeSchedule.OneShot(minutes, note)
    }
    val every = EVERY_TAG.find(normalized)
    if (every != null) {
        val type = normalizeCycleType(every.groupValues[1])
        val day = (every.groupValues[2]?.toIntOrNull() ?: 0).coerceIn(0, 31)
        val hour = (every.groupValues[3].toIntOrNull() ?: 0).coerceIn(0, 23)
        val minute = (every.groupValues[4].toIntOrNull() ?: 0).coerceIn(0, 59)
        return WakeSchedule.Cycle(type, hour, minute, day, note)
    }
    if (tag.contains("cancel")) return WakeSchedule.Cancel(note)
    return null
}

/**
 * 模型偶发把整条回复包装成 Kotlin 数据类 toString 格式：
 * Text(text=正文..., metadata=null)
 * 此净化器剥掉该包装，掐断"模型模仿上下文垃圾格式"的循环。
 */
fun stripToStringWrapper(text: String): String {
    var t = text.trim()
    // 模型偶发把回复包装成 Text(text=..., metadata=null) 序列化格式；
    // 多段粘连时中段会出现 "正文1, metadata=null)\nText(text=正文2"，先还原为换行
    t = t.replace(Regex("""[,，]?\s*metadata=null\)\s*\n*\s*Text\(text=\s*"""), "\n")
    // 再剥开头/结尾的残留碎片
    repeat(3) {
        t = t.replace(Regex("""^Text\(text="""), "")
        t = t.replace(Regex("""^[,，]?\s*metadata=null\)\s*"""), "")
    }
    t = t.replace(Regex(""",?\s*metadata=null\)\s*$"""), "")
    return t.trim()
}

/** 解析唤醒间隔（分钟），钳制在 1 分钟 ~ 24 小时 */
fun parseWakeMinutes(value: String, unit: String): Long {
    val raw = value.toLongOrNull() ?: return -1
    val minutes = when (unit) {
        "h" -> raw * 60
        "d" -> raw * 1440
        else -> raw
    }
    return minutes.coerceIn(1, 1440)
}

/** 宽松时长单位解析：兼容 中英文/简写（30分钟/30min/2小时/2h/1天/1d） */
private fun parseWakeMinutesLenient(value: String, unitRaw: String): Long {
    val raw = value.toLongOrNull() ?: return -1
    val unit = unitRaw.trim().lowercase()
    val minutes = when {
        unit in setOf("m", "min", "mins", "minute", "minutes", "分钟", "分") -> raw
        unit in setOf("h", "hr", "hrs", "hour", "hours", "小时", "时") -> raw * 60
        unit in setOf("d", "day", "days", "天", "日") -> raw * 1440
        else -> -1L
    }
    return minutes.coerceIn(1, 1440)
}

/** 计算循环计划的下一次触发时间（毫秒延时，至少 1 分钟） */
fun nextCycleDelayMillis(cycle: WakeSchedule.Cycle): Long {
    val now = LocalDateTime.now()
    val target: LocalDateTime = when (cycle.type) {
        "daily" -> {
            var next = now.toLocalDate().atTime(cycle.hour, cycle.minute)
            if (!next.isAfter(now)) next = next.plusDays(1)
            next
        }
        "weekly" -> {
            val targetDay = DayOfWeek.of(cycle.day.coerceIn(1, 7))
            var next = now.toLocalDate().with(TemporalAdjusters.nextOrSame(targetDay))
                .atTime(cycle.hour, cycle.minute)
            if (!next.isAfter(now)) next = next.plusWeeks(1)
            next
        }
        else -> { // monthly
            val day = cycle.day.coerceIn(1, 28)
            var next = now.toLocalDate().withDayOfMonth(day.coerceAtMost(now.toLocalDate().lengthOfMonth()))
                .atTime(cycle.hour, cycle.minute)
            if (!next.isAfter(now)) {
                next = now.toLocalDate().plusMonths(1).withDayOfMonth(day).atTime(cycle.hour, cycle.minute)
            }
            next
        }
    }
    return Duration.between(now, target).toMillis().coerceAtLeast(60_000L)
}

/** 把原始唤醒标记转换为用户可见的确认条（Markdown 引用块） */
fun prettifyWakeTag(text: String): String {
    val cleaned = STICKER_TEXT_TAG.replace(text, "")
    return WAKE_TAG.replace(cleaned) { match ->
        val schedule = parseWakeSchedule(match.value) ?: return@replace match.value
        val note = schedule.note
        buildString {
            append("> ⏰ ")
            when (schedule) {
                is WakeSchedule.OneShot -> {
                    append("已设置 ")
                    append(schedule.minutes)
                    append(" 分钟后唤醒")
                }
                is WakeSchedule.Cycle -> {
                    val hm = "%02d:%02d".format(schedule.hour, schedule.minute)
                    append("已设置")
                    when (schedule.type) {
                        "daily" -> append("每天 $hm")
                        "weekly" -> append("每周${"一二三四五六日".getOrNull(schedule.day - 1) ?: schedule.day.toString()} $hm")
                        else -> append("每月 ${schedule.day} 日 $hm")
                    }
                    append("循环唤醒")
                }
                is WakeSchedule.Cancel -> {
                    append("已取消唤醒")
                    if (schedule.note.isNotEmpty()) append("（${schedule.note}）")
                }
            }
            if (note.isNotEmpty() && schedule !is WakeSchedule.Cancel) {
                append("｜事项：")
                append(note)
            }
        }
    }
}

/** 流式未闭合残片替换为占位，完成后会显示完整确认条 */
fun prettifyWakeTagPartial(text: String): String {
    return WAKE_TAG_PARTIAL.replace(text, "> ⏰ ")
}

/** 接力提示(Text part 的 metadata 键)：系统自己落的可见提示，不是模型输出，解析唤醒标记时跳过 */
const val WAKE_HANDOFF_NOTICE_META = "wake_handoff_notice"

/** 待确认唤醒卡片(Text part 的 metadata 键)：值=WakeProposal.id，渲染成确认卡片而非普通文本 */
const val WAKE_PROPOSAL_META = "wake_proposal_id"

fun UIMessagePart.Text.wakeProposalId(): String? =
    (metadata?.get(WAKE_PROPOSAL_META) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

/** 这条消息是不是系统落的接力提示 */
fun UIMessage.isWakeHandoffNotice(): Boolean = parts.any { part ->
    part is UIMessagePart.Text &&
        (part.metadata?.get(WAKE_HANDOFF_NOTICE_META) as? JsonPrimitive)?.contentOrNull == "true"
}

/**
 * 待解析的唤醒标记文本：对话末尾「本轮新生成」的连续助手消息。
 *
 * r495 幂等边界。此前一律回溯到上一条用户消息——唤醒轮用隐藏输入(不落库)，助手消息块永远
 * 不会被用户消息打断，于是同一批标记每次唤醒都被再次「接受」；接力提示里回显的标记还会被当成
 * 模型新写的标记，循环任务一轮解析两遍后提示数翻倍(3→15→63)。
 * - excludeIds=解析前已存在的消息 id 快照：遇到就停，只读之后新生成的消息
 * - 系统落的接力提示不是模型输出，跳过
 * - 不因 Tool part 断链——模型取消唤醒前常先调用查询工具(Tool 与 Text 同在一条消息)
 */
fun wakeSourceText(messages: List<UIMessage>, excludeIds: Set<Uuid> = emptySet()): String =
    buildString {
        for (msg in messages.reversed()) {
            if (msg.role != MessageRole.ASSISTANT || msg.id in excludeIds) break
            if (msg.isWakeHandoffNotice()) continue
            val text = msg.parts.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
            insert(0, text)
            insert(0, "\n")
        }
    }

/** 唤醒计划的可读摘要：一次性=「30 分钟后（约 21:05）」，循环=「每天 09:00」 */
fun describeWakeSchedule(schedule: WakeSchedule, nowMs: Long = System.currentTimeMillis()): String =
    when (schedule) {
        is WakeSchedule.OneShot -> {
            val fireAt = LocalDateTime.ofInstant(
                Instant.ofEpochMilli(nowMs + schedule.minutes * 60_000L), ZoneId.systemDefault()
            )
            "${schedule.minutes} 分钟后（约 ${fireAt.format(DateTimeFormatter.ofPattern("HH:mm"))}）"
        }
        is WakeSchedule.Cycle -> {
            val hm = "%02d:%02d".format(schedule.hour, schedule.minute)
            when (schedule.type) {
                "daily" -> "每天 $hm"
                "weekly" -> "每周${"一二三四五六日".getOrNull(schedule.day - 1) ?: schedule.day.toString()} $hm"
                else -> "每月 ${schedule.day} 日 $hm"
            }
        }
        is WakeSchedule.Cancel -> ""
    }

/**
 * 唤醒轮里被接受的接力(模型在唤醒回复里自己续了下一步)给用户的可见提示。
 * r495：不再回显 <wake …/> 原文——旧提示以助手消息落库且带着标记，下一轮解析时被当成模型
 * 新写的标记再次「接受」，又生成新提示，App 自我复制。
 */
fun wakeHandoffNoticeText(schedule: WakeSchedule, nowMs: Long = System.currentTimeMillis()): String {
    val note = schedule.note.trim().take(60)
    val body = buildString {
        append("⏰ 已自动续接唤醒：")
        append(describeWakeSchedule(schedule, nowMs))
        if (note.isNotEmpty()) {
            append("｜事项：")
            append(note)
        }
    }
    return "$body（模型在回复中自动续接，可随时让我取消）"
}

/**
 * 当前待触发唤醒快照：系统登记表的事实，而不是模型从历史 <wake> 标记里回忆出来的状态。
 * 历史标记只反映「模型当初写过什么」——用户从台账手动取消、任务已触发(FIRED)、
 * 取消因 note 措辞不一致而落空，这些都不会在聊天里留痕，模型只凭标记会出现
 * 同一件事换措辞重复安排、对已结束的任务再取消。由 ChatService 注入尾部状态块
 * （与 r424 nowTimeLine 同一位置；r465 起只在唤醒触发轮注入，普通聊天不注入——
 * 把唤醒在上下文里的存在感压到最低，平时核对走 query_wake_records、动作结果走回执）。
 * r466：只列 fireAt 未到点的任务——唤醒触发轮里刚触发的那条还是 PENDING（markFired 在
 * 生成后才执行），列出来会被模型当过期待办取消掉，掐断循环续期。
 */
fun buildWakeTasksPrompt(
    records: List<WakeRecord>,
    maxItems: Int = 10,
    nowMs: Long = System.currentTimeMillis(),
): String? {
    val active = records
        .filter { it.status == "PENDING" || it.status == "RETRYING" }
        // r466:只列还没到点的。唤醒触发轮里刚触发的那条此刻仍是 PENDING 且 fireAt 已过，
        // 列出来模型会把它当「过期待办」顺手取消——一取消续期逻辑直接不续,循环断链
        .filter { it.fireAt > nowMs }
        .sortedBy { it.fireAt }
    if (active.isEmpty()) return null
    val shown = active.take(maxItems)
    val formatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")
    val lines = shown.mapIndexed { index, record ->
        val type = when (record.type) {
            "daily" -> "每天循环"
            "weekly" -> "每周循环"
            "monthly" -> "每月循环"
            else -> "一次性"
        }
        val fireAt = runCatching {
            LocalDateTime.ofInstant(Instant.ofEpochMilli(record.fireAt), ZoneId.systemDefault())
        }.getOrNull()?.format(formatter) ?: "-"
        val retrying = if (record.status == "RETRYING") "（重试中）" else ""
        buildString {
            append("${index + 1}) $type$retrying · $fireAt · ")
            append(record.note.take(60).ifBlank { "（未填写事项）" })
        }
    }
    return buildString {
        append("【当前待触发唤醒】系统记录的真实状态（以此为准，不要凭记忆）：\n")
        append(lines.joinToString("\n"))
        if (active.size > shown.size) {
            append("\n……共 ${active.size} 项，其余略")
        }
        append("\n要改时间：按完全相同的 note 重新输出标记即可自动替换旧任务，不需要先取消；"
            + "要改事项内容（note 文字会变）：先取消旧任务、再用新 note 安排；对方回消息不等于要取消提醒。")
        append("\n刚触发过的事项不在本列表里；循环任务触发后由系统自动续期，不要取消它。")
    }
}
