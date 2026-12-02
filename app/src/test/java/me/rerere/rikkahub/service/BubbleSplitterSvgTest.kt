package me.rerere.rikkahub.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BubbleSplitterSvgTest {
    private val svg = """
        <svg viewBox="0 0 100 100">
          <circle cx="50" cy="50" r="40" fill="red"/>

          <path d="M0 0 L100 100"/>
        </svg>
    """.trimIndent()

    @Test
    fun forceSplitKeepsSvgAtomic() {
        val text = "第一段说明。\n\n$svg\n\n后面还有一段很长的说明文字，用来触发按句子拆分。再来一句！最后一句？"
        val segments = forceSplitText(text)

        assertEquals(1, segments.count { it.contains("<svg") })
        val withSvg = segments.first { it.contains("<svg") }
        assertTrue(withSvg.contains("</svg>"))
        assertTrue(withSvg.contains("<circle"))
        assertTrue(withSvg.contains("<path"))
        // 不允许任何片段出现半个 SVG
        assertFalse(segments.any { it.contains("<svg") && !it.contains("</svg>") })
        assertFalse(segments.any { it.contains("</svg>") && !it.contains("<svg") })
    }

    @Test
    fun markerInsideSvgDoesNotSplit() {
        val svgWithMarker = svg.replace("  <path", "  <split/>\n  <path")
        val text = "前文\n$svgWithMarker\n后文"

        val segments = splitDisplaySegments(text, forceSplit = false)

        assertEquals(1, segments.size)
        assertTrue(segments[0].contains("<split/>"))
        assertTrue(segments[0].contains("</svg>"))
    }

    @Test
    fun stripKeepsMarkerInsideSvg() {
        val svgWithMarker = svg.replace("  <path", "  <split/>\n  <path")
        val text = "前文<split/>\n$svgWithMarker"

        val cleaned = stripSplitMarkers(text)

        assertFalse(cleaned.contains("前文<split/>"))
        assertTrue(cleaned.contains("<split/>"))
        assertTrue(cleaned.contains("<circle"))
        assertTrue(cleaned.contains("</svg>"))
    }
}
