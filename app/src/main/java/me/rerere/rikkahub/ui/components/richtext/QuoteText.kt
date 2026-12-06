package me.rerere.rikkahub.ui.components.richtext

import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.rerere.rikkahub.utils.quoteRanges

/**
 * 引号内文字虚线：与引号高亮同源（quoteRanges），但只负责在引号区间下方画虚线。
 *
 * 为什么不用 TextDecoration.Underline：Compose 原生下划线只有实线，没有虚线样式；
 * 这里在 Text 绘制完成后按 TextLayoutResult 逐行取引号区间的 x 范围补一条 dashed 线。
 *
 * 颜色由 [LocalQuoteDashColor] 下发：null = 开关关闭，不做任何事；与高亮开关互不影响。
 */
@Composable
internal fun QuoteText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    inlineContent: Map<String, InlineTextContent> = emptyMap(),
    style: TextStyle = LocalTextStyle.current,
    softWrap: Boolean = true,
    overflow: TextOverflow = TextOverflow.Clip,
    maxLines: Int = Int.MAX_VALUE,
) {
    val dashColor = LocalQuoteDashColor.current
    val ranges = remember(text.text, dashColor) {
        if (dashColor == null) emptyList() else quoteRanges(text.text)
    }
    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    val dashModifier = if (dashColor != null && ranges.isNotEmpty()) {
        Modifier.drawWithContent {
            drawContent()
            layoutResult?.let { drawQuoteDashes(it, ranges, dashColor) }
        }
    } else {
        Modifier
    }

    Text(
        text = text,
        modifier = modifier.then(dashModifier),
        inlineContent = inlineContent,
        style = style,
        softWrap = softWrap,
        overflow = overflow,
        maxLines = maxLines,
        onTextLayout = { layoutResult = it },
    )
}

private fun DrawScope.drawQuoteDashes(
    layout: TextLayoutResult,
    ranges: List<IntRange>,
    color: Color,
) {
    val textLength = layout.layoutInput.text.length
    if (textLength <= 0) return

    val strokeWidth = 1.dp.toPx()
    val pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.4.dp.toPx()))
    val baselineOffset = 1.6.dp.toPx()

    ranges.forEach { range ->
        val start = range.first.coerceIn(0, textLength - 1)
        val endExclusive = (range.last + 1).coerceIn(start + 1, textLength)
        val firstLine = layout.getLineForOffset(start)
        val lastLine = layout.getLineForOffset(endExclusive - 1)
        for (line in firstLine..lastLine) {
            val lineStart = layout.getLineStart(line)
            val lineEnd = layout.getLineEnd(line, visibleEnd = true)
            val segStart = maxOf(start, lineStart)
            val segEnd = minOf(endExclusive, lineEnd)
            if (segEnd <= segStart) continue
            val x1 = layout.getHorizontalPosition(segStart, usePrimaryDirection = true)
            val x2 = layout.getHorizontalPosition(segEnd, usePrimaryDirection = true)
            val y = layout.getLineBaseline(line) + baselineOffset
            drawLine(
                color = color,
                start = Offset(x1, y),
                end = Offset(x2, y),
                strokeWidth = strokeWidth,
                pathEffect = pathEffect,
            )
        }
    }
}
