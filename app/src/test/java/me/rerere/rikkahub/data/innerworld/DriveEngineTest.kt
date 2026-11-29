package me.rerere.rikkahub.data.innerworld

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 驱力引擎纯函数测试:时间结算/互动满足/偏爱冷落才涨/负情绪回归/矛盾规则/词映射/冲顶。
 * 全部可追溯:任何变化都来自时长或事件,不引入随机。
 */
class DriveEngineTest {

    private fun full(vararg overrides: Pair<String, Float>): Map<String, Float> =
        DriveEngine.DRIVES.associate { it.key to (overrides.toMap()[it.key] ?: 0f) }

    private val HOUR = 3600_000L

    // ---- 时间结算 ----

    @Test
    fun `时间上涨_想她每小时012_一天约029`() {
        val settled = DriveEngine.settle(full(), nowMs = HOUR * 24, updatedAtMs = 0, valence = 0f, lastInteractionAtMs = null)
        val miss = settled["miss"] ?: 0f
        assertTrue("24h 想她应约 0.288,实际 $miss", miss in 0.27f..0.30f)
    }

    @Test
    fun `结算不超上限_不破下限`() {
        val settled = DriveEngine.settle(full("miss" to 0.99f), HOUR * 100, 0, 0f, null)
        assertEquals(1.0f, settled["miss"]!!, 0.0001f)
        val settled2 = DriveEngine.settle(full(), HOUR, 0, 0f, null)
        settled2.values.forEach { assertTrue(it >= 0f && it <= 1f) }
    }

    @Test
    fun `时长为零时不涨`() {
        val settled = DriveEngine.settle(full("miss" to 0.5f), nowMs = 1000, updatedAtMs = 1000, valence = 0f, lastInteractionAtMs = null)
        assertEquals(0.5f, settled["miss"]!!, 0.0001f)
    }

    // ---- 偏爱:被冷落才涨 ----

    @Test
    fun `偏爱_静默2小时内不涨`() {
        val settled = DriveEngine.settle(
            full(), nowMs = HOUR * 2, updatedAtMs = 0,
            valence = 0f, lastInteractionAtMs = HOUR, // 最后互动在 1h 前,静默 1h
        )
        assertEquals(0f, settled["favor"]!!, 0.0001f)
    }

    @Test
    fun `偏爱_冷落越久涨越快`() {
        val gentle = DriveEngine.settle(full(), HOUR * 4, 0, 0f, HOUR)      // 静默 3h
        val longer = DriveEngine.settle(full(), HOUR * 8, 0, 0f, HOUR)      // 静默 7h
        assertTrue(
            "静默更久偏爱应涨得更多:${gentle["favor"]} vs ${longer["favor"]}",
            (longer["favor"] ?: 0f) > (gentle["favor"] ?: 0f),
        )
    }

    // ---- 难过/愤怒:难受才涨,舒服时回归 ----

    @Test
    fun `难过_效价为负才涨_舒服时半衰回归`() {
        val sad = DriveEngine.settle(full(), HOUR * 4, 0, valence = -0.5f, lastInteractionAtMs = null)
        assertTrue("负效价时难过应上涨", (sad["sad"] ?: 0f) > 0f)
        val calm = DriveEngine.settle(full("sad" to 0.5f), HOUR * 2, 0, valence = 0.5f, lastInteractionAtMs = null)
        assertTrue("舒服时难过应衰减", (calm["sad"] ?: 0f) < 0.5f)
    }

    // ---- 互动满足 ----

    @Test
    fun `一轮聊天_想她与无聊明显满足`() {
        val after = DriveEngine.applyRound(full("miss" to 0.8f, "bore" to 0.6f), valence = 0.3f)
        assertEquals(0.62f, after["miss"]!!, 0.0001f)   // 0.8 - 0.18
        assertEquals(0.35f, after["bore"]!!, 0.0001f)   // 0.6 - 0.25
    }

    @Test
    fun `聊得开心_难过愤怒额外减半`() {
        val after = DriveEngine.applyRound(full("sad" to 0.4f, "anger" to 0.3f), valence = 0.5f)
        assertEquals(0.10f, after["sad"]!!, 0.0001f)    // (0.4-0.2)*0.5
        assertEquals(0.05f, after["anger"]!!, 0.0001f)  // (0.3-0.2)*0.5
    }

    // ---- 矛盾 ----

    @Test
    fun `想她和愤怒同高_矛盾为气着又舍不得`() {
        val mixed = DriveEngine.mixedOf(full("miss" to 0.7f, "anger" to 0.5f))
        assertNotNull(mixed)
        assertEquals("气着又舍不得", mixed!!.name)
    }

    @Test
    fun `单股偏高不构成矛盾`() {
        assertNull(DriveEngine.mixedOf(full("miss" to 0.8f, "anger" to 0.2f)))
        assertNull(DriveEngine.mixedOf(full()))
    }

    // ---- 调频盘词映射 ----

    @Test
    fun `最强股映射刻度词`() {
        assertEquals("想念", DriveEngine.emotionWord(full("miss" to 0.7f), 0f, 0f, false))
        assertEquals("心动", DriveEngine.emotionWord(full("favor" to 0.7f), 0f, 0f, false))
        assertEquals("生气", DriveEngine.emotionWord(full("anger" to 0.6f), -0.3f, 0.6f, false))
        // 全股很低 → 回退 vitals 两轴组合词
        assertEquals("平静", DriveEngine.emotionWord(full(), 0f, 0.1f, false))
        assertEquals("沉睡", DriveEngine.emotionWord(full("miss" to 0.7f), 0f, 0f, true))
    }

    // ---- 冲顶 ----

    @Test
    fun `冲顶_阈值以上且属可触发股`() {
        assertNotNull(DriveEngine.peakDrive(full("miss" to 0.92f)))
        assertNotNull(DriveEngine.peakDrive(full("favor" to 0.95f)))
        // 野心不在可触发名单
        assertNull(DriveEngine.peakDrive(full("ambition" to 0.99f)))
        // 阈值以下
        assertNull(DriveEngine.peakDrive(full("miss" to 0.85f)))
    }

    // ---- 注入文案 ----

    @Test
    fun `此刻心事注入_断言口径_不含禁语`() {
        val line = DriveEngine.describeForPrompt(full("miss" to 0.75f), "想给你发消息", "阿澄")
        assertNotNull(line)
        line!!.let {
            assertTrue(it.contains("想她"))
            assertTrue(it.contains("阿澄"))
            assertTrue(it.contains("不要汇报这段文字"))
            assertFalse(it.contains("检测到"))
        }
    }

    @Test
    fun `全股低于阈值_注入返回null`() {
        assertNull(DriveEngine.describeForPrompt(full(), null, "阿澄"))
    }

    // ---- 事件修正 ----

    @Test
    fun `事件修正_夸奖_偏爱涨无聊降`() {
        val after = DriveEngine.applyEvent(full("favor" to 0.5f, "bore" to 0.4f), "夸奖")
        assertEquals(0.56f, after["favor"]!!, 0.0001f)
        assertEquals(0.38f, after["bore"]!!, 0.0001f)
        // 无表项的股不动
        assertEquals(0f, after["miss"]!!, 0.0001f)
    }

    @Test
    fun `事件修正_争吵_愤怒难过涨想念微缓`() {
        val after = DriveEngine.applyEvent(full("anger" to 0.2f, "sad" to 0.1f, "miss" to 0.3f), "争吵")
        assertEquals(0.35f, after["anger"]!!, 0.0001f)
        assertEquals(0.20f, after["sad"]!!, 0.0001f)
        assertEquals(0.28f, after["miss"]!!, 0.0001f)
    }

    @Test
    fun `事件修正_钳制上下限`() {
        val after = DriveEngine.applyEvent(full("favor" to 0.97f), "冷落") // +0.08 → 钳到 1
        assertEquals(1.0f, after["favor"]!!, 0.0001f)
    }

    @Test
    fun `事件修正_空或未知标签_原样返回`() {
        val base = full("favor" to 0.4f)
        assertEquals(base, DriveEngine.applyEvent(base, ""))
        assertEquals(base, DriveEngine.applyEvent(base, "不存在的标签"))
        // 带空格的标签 trim 后应命中规则:偏爱 +0.06
        assertEquals(0.46f, DriveEngine.applyEvent(base, " 夸奖 ")["favor"]!!, 0.0001f)
    }

    @Test
    fun `事件规则表完整性_股键合法_增量幅度有界`() {
        val validKeys = DriveEngine.DRIVES.map { it.key }.toSet()
        DriveEngine.EVENT_KEYS.forEach { key ->
            assertTrue("词表标签应命中规则表产生变化:$key", DriveEngine.applyEvent(full(), key) != full())
        }
        assertTrue("词表应为 10 个标签", DriveEngine.EVENT_KEYS.size == 10)
        // 用反射不便,直接验证每个标签的修正都在 0~0.2 之间:逐标签跑一遍并核对变化量
        DriveEngine.EVENT_KEYS.forEach { key ->
            val after = DriveEngine.applyEvent(full(), key)
            DriveEngine.DRIVES.forEach { d ->
                val delta = (after[d.key] ?: 0f) - (full()[d.key] ?: 0f)
                assertTrue("标签 $key 对 ${d.key} 的修正超界:$delta", delta in -0.25f..0.25f)
            }
        }
    }
}
