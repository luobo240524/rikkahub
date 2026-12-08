package me.rerere.rikkahub.utils

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle

/**
 * 引号内文字高亮（移植自官方 3.0.0 MarkdownInline.InlineTextBuilder.appendText）。
 *
 * 规则（与官方一致）：
 * - 配对引号："…"、"…"、「…」、『…』；单引号常作撇号（don't），不参与配对
 * - 只高亮已闭合的引号对：流式输出或孤立引号不会把后面整段染花
 * - 引号可跨越加粗/链接等既有样式（本后处理只叠加 color，不清除原样式）
 * - 调用方传入的颜色为 null 时原样返回（开关关闭）
 */

private val QUOTE_PAIRS = mapOf(
    '"' to '"',
    '“' to '”',
    '「' to '」',
    '『' to '』',
)

/**
 * 找出文本里「已闭合的引号对」区间 [start, end)（含两侧引号）。
 * 单引号常作撇号（don't），不参与配对；流式输出或孤立引号不会把后面整段算进来。
 *
 * 引号高亮与引号虚线共用这份区间，保证两个开关作用范围完全一致。
 */
fun quoteRanges(text: String): List<IntRange> {
    if (text.isEmpty()) return emptyList()

    val ranges = mutableListOf<IntRange>()
    var pendingClose: Char? = null
    var pendingStart = 0

    text.forEachIndexed { index, char ->
        val close = pendingClose
        if (close == null) {
            QUOTE_PAIRS[char]?.let {
                pendingClose = it
                pendingStart = index
            }
        } else if (char == close) {
            ranges.add(pendingStart until index + 1)
            pendingClose = null
        }
    }
    return ranges
}

/**
 * 给已构建好的 AnnotatedString 中「已闭合的引号对」叠加颜色。
 *
 * @param annotated 原始 AnnotatedString（含加粗/链接等样式）
 * @param color 高亮颜色；null 表示不高亮
 * @return 叠加颜色后的 AnnotatedString（无引号对时原样返回）
 */
fun highlightQuotes(annotated: AnnotatedString, color: Color?): AnnotatedString {
    if (color == null) return annotated
    val ranges = quoteRanges(annotated.text)
    if (ranges.isEmpty()) return annotated

    val style = SpanStyle(color = color)
    // 用构造器直接复制原 AnnotatedString（文本+全部 span），再叠加颜色，避免 append 的复制差异
    val builder = AnnotatedString.Builder(annotated)
    ranges.forEach { range ->
        builder.addStyle(style, range.first, range.last + 1)
    }
    return builder.toAnnotatedString()
}
