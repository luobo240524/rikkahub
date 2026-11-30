package me.rerere.rikkahub.data.vitals

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 分析器 JSON 解析加固测试:ev 支持字符串/数组多标签,conf 置信度透传;
 * 严格 JSON 失败时宽松正则仍能抓到数组事件。
 */
class VitalsTagParserTest {

    @Test
    fun `严格JSON_事件数组与置信度`() {
        val parsed = VitalsTagParser.parseFlexible(
            """<vitals>{"v":0.2,"a":0.3,"ev":["关心","分享"],"conf":0.8}</vitals>"""
        )
        assertNotNull(parsed)
        assertEquals(listOf("关心", "分享"), parsed!!.evs)
        assertEquals(0.8f, parsed.conf!!, 0.0001f)
    }

    @Test
    fun `字符串逗号事件`() {
        val parsed = VitalsTagParser.parseFlexible(
            """{"v":-0.2,"a":0.4,"ev":"冷落，争吵","conf":0.9}"""
        )
        assertNotNull(parsed)
        assertEquals(listOf("冷落", "争吵"), parsed!!.evs)
        assertEquals(0.9f, parsed.conf!!, 0.0001f)
    }

    @Test
    fun `宽松兜底_单引号数组事件`() {
        val parsed = VitalsTagParser.parseFlexible(
            """<vitals>{"v": 0.2, "a": 0.3, "ev": ['关心', '分享'], "conf": 0.7}</vitals>"""
        )
        assertNotNull(parsed)
        assertEquals(listOf("关心", "分享"), parsed!!.evs)
        assertEquals(0.7f, parsed.conf!!, 0.0001f)
    }

    @Test
    fun `最多两个事件`() {
        val parsed = VitalsTagParser.parseFlexible(
            """{"v":0.1,"a":0.2,"ev":["夸奖","关心","分享"],"conf":0.9}"""
        )
        assertNotNull(parsed)
        assertEquals(2, parsed!!.evs.size)
    }

    @Test
    fun `没报conf时为null`() {
        val parsed = VitalsTagParser.parseFlexible("""{"v":0.1,"a":0.2,"ev":"关心"}""")
        assertNotNull(parsed)
        assertNull(parsed!!.conf)
        assertEquals(listOf("关心"), parsed.evs)
    }
}
