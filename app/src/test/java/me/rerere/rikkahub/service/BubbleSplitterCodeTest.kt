package me.rerere.rikkahub.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 分条不得拆碎代码：围栏代码块（含流式未闭合）、行内代码 */
class BubbleSplitterCodeTest {
    // 空行 + 分号/感叹号/句号齐全：按空行切块、按句末切句都会在这里断开
    private val html = """
        ```html
        <!DOCTYPE html>
        <html>
        <head>
        <style>
        body { margin: 0; color: #fff; }
        </style>
        </head>

        <body>
        <p>你好。世界！</p>
        </body>
        </html>
        ```
    """.trimIndent()

    // 超过 60 字，确保走到按句子边界切分的分支
    private val longTail =
        "后面还有一段很长的说明文字，用来触发按句子拆分，所以这里要多写一些字数才行。再来一句！这一句纯粹是用来凑长度的。最后一句？"

    @Test
    fun forceSplitKeepsFencedCodeWithBlankLinesAtomic() {
        // 代码块紧跟在说明后面（中间不空行），且代码内部有空行
        val text = "给你一个可以直接跑的示例：\n$html\n\n$longTail"

        val segments = forceSplitText(text)

        // 代码块完整，单独成一条
        assertEquals(listOf(html), segments.filter { it.contains("```") })
        // 前后文照常分条，一个字不丢
        assertEquals(
            "给你一个可以直接跑的示例：$longTail",
            segments.filterNot { it.contains("```") }.joinToString("")
        )
        assertEquals("最后一句？", segments.last())
    }

    @Test
    fun forceSplitKeepsUnclosedFenceAtomicWhileStreaming() {
        val segments = forceSplitText("先看代码：\n```html\n<html>\n<body>你好。</body>")

        assertEquals(listOf("先看代码：", "```html\n<html>\n<body>你好。</body>"), segments)
    }

    @Test
    fun forceSplitKeepsAdjacentFencesSeparate() {
        val first = "```kotlin\nval a = 1\n```"
        val second = "```kotlin\nval b = 2\n```"

        assertEquals(listOf(first, second), forceSplitText("$first\n\n$second"))
    }

    @Test
    fun forceSplitKeepsInlineCodeAtomic() {
        // 前一句把缓冲区填到接近 60 字，行内代码正好跨过成条边界
        val lead = "这句话专门用来把缓冲区填满，所以要写得很长很长很长很长很长很长很长很长很长才行。"
        val text = "${lead}然后执行 `git commit; echo 完成。继续` 这一步。"

        val segments = forceSplitText(text)

        assertEquals(listOf(lead, "然后执行 `git commit; echo 完成。继续` 这一步。"), segments)
    }

    @Test
    fun markerSplitKeepsFencedCodeAtomic() {
        // 模型把标记写进了代码块：不应生效，前后两处标记照常分条
        val codeWithMarker = html.replace("<body>", "<split/>\n<body>")
        val text = "前文\n<split/>\n$codeWithMarker\n<split/>\n后文"

        val segments = splitDisplaySegments(text, forceSplit = false)

        assertEquals(listOf("前文", codeWithMarker, "后文"), segments)
        assertTrue(segments[1].contains("<split/>\n<body>"))
    }
}
