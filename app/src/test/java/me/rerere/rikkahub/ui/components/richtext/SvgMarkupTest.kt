package me.rerere.rikkahub.ui.components.richtext

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SvgMarkupTest {
    @OptIn(ExperimentalEncodingApi::class)
    private fun decodeDataUri(uri: String): String =
        String(Base64.decode(uri.substringAfter(',')))

    @Test
    fun dataUriAddsNamespaceAndKeepsMarkup() {
        val raw = """<svg viewBox="0 0 200 100"><circle cx="100" cy="50" r="40" fill="red"/></svg>"""

        val uri = svgToDataUri(raw)
        val decoded = decodeDataUri(uri)

        assertTrue(uri.startsWith("data:image/svg+xml;base64,"))
        assertTrue(decoded.contains("xmlns=\"http://www.w3.org/2000/svg\""))
        assertTrue(decoded.contains("<circle"))
        assertTrue(decoded.endsWith("</svg>"))
    }

    @Test
    fun aspectRatioUsesViewBox() {
        assertEquals(
            2f,
            svgAspectRatio("""<svg viewBox="0 0 200 100"><rect width="200" height="100"/></svg>"""),
            0.001f,
        )
    }

    @Test
    fun aspectRatioUsesNumericWidthHeight() {
        assertEquals(
            1.5f,
            svgAspectRatio("""<svg width="300" height="200"><rect width="300" height="200"/></svg>"""),
            0.001f,
        )
    }

    @Test
    fun aspectRatioIgnoresPercentageAndStrokeWidth() {
        // 百分比宽高无法当像素用,有 viewBox 时以 viewBox 为准
        assertEquals(
            1.25f,
            svgAspectRatio("""<svg width="100%" height="100%" viewBox="0 0 500 400"><path stroke-width="8"/></svg>"""),
            0.001f,
        )
        // 只有 stroke-width 没有 width/height,回退 1:1
        assertEquals(1f, svgAspectRatio("""<svg><path stroke-width="8"/></svg>"""), 0.001f)
    }
}
