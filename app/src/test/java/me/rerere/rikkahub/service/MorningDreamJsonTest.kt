package me.rerere.rikkahub.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MorningDreamJsonTest {
    @Test
    fun `parses plain json`() {
        val parsed = parseDreamJson("""{"text":"梦见海边","imagery":"海、灯","mood":"温柔"}""")
        assertEquals(Triple("梦见海边", "海、灯", "温柔"), parsed)
    }

    @Test
    fun `parses fenced json with surrounding prose`() {
        val parsed = parseDreamJson(
            """
            好的，这是今夜的梦：
            ```json
            {"text":"梦见旧书店","imagery":"书、尘光","mood":"安静"}
            ```
            希望你喜欢。
            """.trimIndent()
        )
        assertEquals(Triple("梦见旧书店", "书、尘光", "安静"), parsed)
    }

    @Test
    fun `rejects empty or malformed output`() {
        assertNull(parseDreamJson("我今天不想做梦"))
        assertNull(parseDreamJson("""{"imagery":"海"}"""))
        assertNull(parseDreamJson("""{"text":"  "}"""))
    }
}
