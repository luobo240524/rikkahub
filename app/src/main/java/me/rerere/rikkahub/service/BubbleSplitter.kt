package me.rerere.rikkahub.service

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import java.security.MessageDigest
import kotlin.uuid.Uuid

/**
 * 注入到 system prompt 的分条指令（仅 assistant.splitMessages 开启时）。
 * 由模型自己在合适的语意位置输出 <split/> 标记，客户端按标记切成多条气泡。
 */
const val SPLIT_MESSAGES_PROMPT = """
[消息分条] 你可以把一条回复拆分成多条连续发送的独立消息：在想分割的位置单独一行输出标记 <split/>。
请主动、慷慨地使用分条——聊天软件的对话习惯是多条短消息，而不是一大段长文：
- 回复包含 2 个以上独立信息点（列举、多段解释、先答后问、转换话题等）时，应当拆分
- 超过 3 句话或约 80 字的回复，必须拆分成多条
- 每条消息要像聊天软件里单独的一条消息：简短自然，通常只有一两句话
- 标记必须独占一行，不要写在代码块或表格里；标记本身不会显示给TA
- 极短回复（一两句话能说完的）可以不拆分
- 示例：
  TA：今天天气怎么样？顺便讲个笑话
  你：今天晴，气温 25 度，很适合出门。
  <split/>
  笑话来了：为什么程序员分不清万圣节和圣诞节？因为 Oct 31 == Dec 25。
[输出格式] 你的回复必须是纯文本正文。绝对禁止把回复包装成 Text(text=...)、JSON 或任何序列化/代码格式；
那会被原样显示给TA。标记（<split/>、<wake...>）是唯一的例外。
"""

private val SPLIT_MARKER_LINE = Regex("""^\s*<\s*split\s*/?\s*>\s*$""")
private val SPLIT_TAG_ANYWHERE = Regex("""<\s*/?\s*split\s*/?\s*>""")
// 裸 SVG 块:分条时必须整体保留,不能被 <split/> 或段落/句子边界拆碎
private val SVG_BLOCK = Regex("""<svg\b[\s\S]*?</svg\s*>|<svg\b[^>]*/>""", RegexOption.IGNORE_CASE)

// 强制分条时整体保留的片段(交替顺序敏感:围栏代码块必须排在行内代码之前)。
// 不保护的话,代码块里的空行会被当成段落边界、CSS/JS 的 ; ! 会被当成句末,整块代码被拆散。
// 围栏口径与 splitByMarker 一致:行首 ``` 起到下一个行首 ```;尚未闭合(流式中)时保住到文末
private val FORCE_SPLIT_PROTECTED = Regex(
    """^[ \t]*```[^\n]*(?:\n|\z).*?(?:^[ \t]*```[^\n]*|\z)|`[^`\n]+`|""" + SVG_BLOCK.pattern,
    setOf(RegexOption.MULTILINE, RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
)

private const val FORCE_SPLIT_MAX_CHARS = 60

// 强制分条的段落/句子边界正则:预编译复用(此前在循环里每次调用都新建 Regex,r495 提出)
private val FORCE_SPLIT_PARAGRAPH = Regex("\n\n+")
private val FORCE_SPLIT_SENTENCE = Regex("(?<=[。！？!?；;])\\s*")

/**
 * 强制分条：客户端按段落/句子边界硬拆文本（不依赖模型配合）。
 * - 代码块（含流式未闭合）单独成一条，行内代码、裸 SVG 不被拆开
 * - 表格、短段（≤60字）整体保留为一条
 * - 长文本按句子边界切分，累积到约 60 字成一条
 */
fun forceSplitText(text: String): List<String> {
    // 先把代码块/行内代码/裸 SVG 换成占位符,避免按空行/句子把它拆碎;分完再原样还原
    val blocks = mutableListOf<String>()
    val tokens = mutableListOf<String>()
    val protectedText = FORCE_SPLIT_PROTECTED.replace(text) { match ->
        val raw = match.value
        val head = "\u0000BLK${blocks.size}\u0000"
        blocks.add(raw)
        val isFence = raw.trimStart().startsWith("```")
        // 行内代码的占位符补足到原长度,60 字预算才按真实字数算
        val token = if (!isFence && raw.startsWith("`")) {
            head + "\u0000".repeat((raw.length - head.length).coerceAtLeast(0))
        } else head
        tokens.add(token)
        // 代码块单独成条:前后补空行,不与没空行相隔的前后文粘在一起
        if (isFence) "\n\n$token\n\n" else token
    }
    val result = mutableListOf<String>()
    val buf = StringBuilder()
    fun flush() {
        val s = buf.toString().trim()
        if (s.isNotEmpty()) result.add(s)
        buf.setLength(0)
    }
    for (block in protectedText.split(FORCE_SPLIT_PARAGRAPH)) {
        val b = block.trim()
        if (b.isEmpty()) continue
        if (b.startsWith("```") || b.startsWith("|") || b.length <= FORCE_SPLIT_MAX_CHARS) {
            flush()
            result.add(b)
            continue
        }
        val sentences = FORCE_SPLIT_SENTENCE.split(b).filter { it.isNotBlank() }
        for (sentence in sentences) {
            if (buf.isNotEmpty() && buf.length + sentence.length > FORCE_SPLIT_MAX_CHARS) flush()
            buf.append(sentence)
        }
        flush()
    }
    flush()
    if (result.isEmpty()) return listOf(text)
    return result.map { segment ->
        if (blocks.isEmpty()) segment
        else blocks.foldIndexed(segment) { index, acc, block ->
            acc.replace(tokens[index], block)
        }
    }
}

/**
 * 「消息分条」：把流式输出中的助手回复按 <split/> 标记拆分成多条气泡。
 *
 * 规则：
 * - 只处理最后一条（正在生成的）助手消息，其余历史消息原样保留
 * - 标记必须独占一行，代码块围栏(```)内的标记不生效
 * - 已完成的段落使用「原消息ID+段落序号」派生的稳定ID，
 *   保证后续流式更新原地覆盖对应气泡，而不是不断新建
 * - 最后一个未完成段落保留原消息ID，继续作为流式气泡展示
 * - 含工具调用的消息不拆分，避免破坏工具调用流程
 * - forceSplit=true 时：模型没输出标记也按段落/句子硬拆（系统强制分条）
 */
fun splitAssistantBubbles(messages: List<UIMessage>, forceSplit: Boolean = false): List<UIMessage> {
    val last = messages.lastOrNull() ?: return messages
    if (last.role != MessageRole.ASSISTANT) return messages
    if (last.parts.any { it is UIMessagePart.Tool || it is UIMessagePart.ServerTool }) return messages

    val textParts = last.parts.filterIsInstance<UIMessagePart.Text>()
    if (textParts.isEmpty()) return messages
    // 净化：剥掉模型偶发生成的 Text(text=..., metadata=null) 序列化包装
    val fullText = stripToStringWrapper(textParts.joinToString("\n"))
    val hasMarker = SPLIT_TAG_ANYWHERE.containsMatchIn(fullText)
    if (!hasMarker && !forceSplit) return messages

    val segments = if (hasMarker) splitByMarker(fullText) else forceSplitText(fullText)
    val nonTextParts = last.parts.filter { it !is UIMessagePart.Text }

    if (segments.size <= 1) {
        if (!hasMarker) return messages
        // 没有独占一行的标记；清理可能残留的行内标记后原样返回(SVG 块内的标记不动)
        val cleaned = stripSplitMarkersOutsideSvg(fullText)
        if (cleaned == fullText.trim()) return messages
        return messages.dropLast(1) + last.copy(
            parts = nonTextParts + UIMessagePart.Text(cleaned)
        )
    }

    // 未完成段落之前的、非空的段落全部「落袋为安」
    val completed = segments.dropLast(1)
        .withIndex()
        .filter { it.value.isNotBlank() }
    if (completed.isEmpty()) return messages

    val head = messages.dropLast(1)
    val committed = completed.map { (index, segment) ->
        last.copy(
            id = stableBubbleId(last.id, index),
            parts = listOf(UIMessagePart.Text(segment.trim())),
            // 尾注(token/速度/耗时)只在最后一条气泡显示, 中间气泡清空
            usage = null,
        )
    }
    val streaming = last.copy(
        parts = nonTextParts + UIMessagePart.Text(segments.last().trim())
    )
    // 诊断：把拆分输入与输出记入内置日志页，用于定位 "Text(text=" 垃圾串来源
    runCatching {
        me.rerere.common.android.Logging.log(
            "BubbleSplitter",
            buildString {
                append("IN  [")
                append(fullText.take(120).replace('\n', '␤'))
                append("] OUT ")
                append(
                    (committed.map { it.parts.filterIsInstance<UIMessagePart.Text>().first().text } +
                        listOf(segments.last().trim()))
                        .joinToString(" || ") { it.take(60).replace('\n', '␤') }
                )
            }
        )
    }
    return head + committed + listOf(streaming)
}

/**
 * 按独占一行的 <split/> 标记拆分。处于 ``` 围栏内的标记不生效，标记行本身被丢弃。
 */
/**
 * 显示层分条（供渲染端使用）：数据只存一条消息，渲染时按 <split/> 标记
 * 切成多条气泡。forceSplit=true 时无标记也按句子硬拆（与强制分条同算法）。
 */
/** 仅清理 <split/> 标记（不拆分）——分条关闭时防止标记原样显示;裸 SVG 块内的标记不误删 */
fun stripSplitMarkers(text: String): String = stripSplitMarkersOutsideSvg(text)

private fun stripSplitMarkersOutsideSvg(text: String): String {
    val svgs = mutableListOf<String>()
    val protectedText = SVG_BLOCK.replace(text) { match ->
        val token = "\u0000SVG${svgs.size}\u0000"
        svgs.add(match.value)
        token
    }
    val cleaned = SPLIT_TAG_ANYWHERE.replace(protectedText, "")
    return svgs.foldIndexed(cleaned) { index, acc, svg ->
        acc.replace("\u0000SVG$index\u0000", svg)
    }.trim()
}

/**
 * 通话链路专用:剥离模型控制标记(<split/> 分条 + <wake .../> 唤醒)并清掉标记留下的空行。
 * 用于通话 TTS 朗读源/通话字幕/通话收纳卡——这些地方不走普通消息的标记处理管线,
 * 不剥的话 <split/> 会被逐句朗读、在通话全文里裸露(见 r262 反馈截图)。
 */
fun stripChatControlMarkers(text: String): String =
    text.replace(SPLIT_TAG_ANYWHERE, "")
        .replace(WAKE_TAG, "")
        .replace(STICKER_TEXT_TAG, "")
        .lines()
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .joinToString("\n")

fun splitDisplaySegments(text: String, forceSplit: Boolean): List<String> {
    val hasMarker = SPLIT_TAG_ANYWHERE.containsMatchIn(text)
    if (!hasMarker) {
        return if (forceSplit) forceSplitText(text) else listOf(text)
    }
    return splitByMarker(text).map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf(text) }
}

private fun splitByMarker(text: String): List<String> {
    val lines = text.replace("\r\n", "\n").split("\n")
    val segments = mutableListOf<String>()
    val current = StringBuilder()
    var inFence = false
    var inSvg = false
    for ((index, line) in lines.withIndex()) {
        if (!inSvg && line.contains("<svg", ignoreCase = true) &&
            !line.contains("</svg", ignoreCase = true)
        ) {
            inSvg = true
        }
        if (line.trimStart().startsWith("```")) inFence = !inFence
        // 代码块与裸 SVG 块内的 <split/> 都不生效
        if (!inFence && !inSvg && SPLIT_MARKER_LINE.matches(line)) {
            segments.add(current.toString().trim('\n'))
            current.setLength(0)
            continue
        }
        current.append(line)
        if (index != lines.lastIndex) current.append('\n')
        if (inSvg && line.contains("</svg", ignoreCase = true)) inSvg = false
    }
    if (current.isNotBlank()) {
        segments.add(current.toString().trim('\n'))
    }
    return segments.ifEmpty { listOf(text) }
}

/**
 * 由原消息ID与段落序号确定性地派生气泡ID，
 * 同一段落在每次流式快照中都会得到同一个ID。
 */
private fun stableBubbleId(base: Uuid, index: Int): Uuid {
    val digest = MessageDigest.getInstance("MD5")
        .digest(base.toByteArray() + index.toString().toByteArray())
    return Uuid.fromByteArray(digest.copyOf(16))
}
