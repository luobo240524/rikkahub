package me.rerere.rikkahub.data.innerworld

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 驱力引擎纯函数测试:时间结算/静默分档/精准满足/偏爱冷落才涨/负情绪回归/矛盾/词映射/冲顶/
 * 事件融合/活动解压。全部可追溯:任何变化都来自时长或事件,不引入随机。
 */
class DriveEngineTest {

    private fun full(vararg overrides: Pair<String, Float>): Map<String, Float> =
        DriveEngine.DRIVES.associate { it.key to (overrides.toMap()[it.key] ?: 0f) }

    private val HOUR = 3600_000L

    // ---- 时间结算 ----

    @Test
    fun `时间上涨_想她24小时约60%`() {
        // 最后互动=现在(静默 0)时只吃基础速率:0.025 * 24 = 0.6
        val settled = DriveEngine.settle(
            full(), nowMs = HOUR * 24, updatedAtMs = 0,
            valence = 0f, lastInteractionAtMs = HOUR * 24,
        )
        val miss = settled["miss"] ?: 0f
        assertTrue("24h 想她应约 0.60,实际 $miss", miss in 0.59f..0.61f)
    }

    @Test
    fun `静默越久涨越快_想她牵挂无聊分档加速`() {
        val miss4 = DriveEngine.settle(full(), HOUR * 4, 0, 0f, 0)["miss"]!!
        val miss10 = DriveEngine.settle(full(), HOUR * 10, 0, 0f, 0)["miss"]!!
        assertTrue("静默 10h 想她应明显高于 4h:$miss4 vs $miss10", miss10 > miss4 * 2.5f)

        val care2 = DriveEngine.settle(full(), HOUR * 2, 0, 0f, 0)["care"]!!
        val care4 = DriveEngine.settle(full(), HOUR * 4, 0, 0f, 0)["care"]!!
        assertTrue("静默 4h 牵挂应高于 2h:$care2 vs $care4", care4 > care2 * 2.5f)

        val bore2 = DriveEngine.settle(full(), HOUR * 2, 0, 0f, 0)["bore"]!!
        val bore4 = DriveEngine.settle(full(), HOUR * 4, 0, 0f, 0)["bore"]!!
        assertTrue("静默 4h 无聊应高于 2h:$bore2 vs $bore4", bore4 > bore2 * 2.5f)
    }

    @Test
    fun `野心反思_内容驱动_不喂就淡`() {
        // r441:这两股 risePerHour=0,只由内容推;settle 里 12h 半衰回落
        val settled = DriveEngine.settle(
            full("ambition" to 0.8f, "reflect" to 0.6f), nowMs = HOUR * 12, updatedAtMs = 0,
            valence = 0f, lastInteractionAtMs = HOUR * 12,
        )
        assertTrue("野心 12h 应半衰到 0.4 左右:${settled["ambition"]}", settled["ambition"]!! in 0.36f..0.44f)
        assertTrue("反思 12h 应半衰到 0.3 左右:${settled["reflect"]}", settled["reflect"]!! in 0.26f..0.34f)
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

    @Test
    fun `长时间静默_会攒一点难过`() {
        val lonely = DriveEngine.settle(full(), HOUR * 30, 0, valence = 0f, lastInteractionAtMs = 0)
        assertTrue("静默超过一天应有轻微难过", (lonely["sad"] ?: 0f) > 0f)
    }

    // ---- 互动满足:只扣真正被满足的股 ----

    @Test
    fun `一轮聊天_想她与无聊小幅满足`() {
        val after = DriveEngine.applyRound(full("miss" to 0.8f, "bore" to 0.6f), valence = 0.3f)
        assertEquals(0.76f, after["miss"]!!, 0.0001f)   // 0.8 - 0.04
        assertEquals(0.55f, after["bore"]!!, 0.0001f)   // 0.6 - 0.05
    }

    @Test
    fun `普通聊天不抹平野心与反思`() {
        val after = DriveEngine.applyRound(
            full("miss" to 1f, "bore" to 1f, "ambition" to 1f, "reflect" to 1f),
            valence = 0f,
        )
        assertEquals(0.96f, after["miss"]!!, 0.0001f)
        assertEquals(0.95f, after["bore"]!!, 0.0001f)
        assertEquals(1f, after["ambition"]!!, 0.0001f)
        assertEquals(1f, after["reflect"]!!, 0.0001f)
    }

    @Test
    fun `聊得开心_难过愤怒额外减半`() {
        val after = DriveEngine.applyRound(full("sad" to 0.4f, "anger" to 0.3f), valence = 0.5f)
        assertEquals(0.20f, after["sad"]!!, 0.0001f)    // 0.4 * 0.5(聊天不直接扣难过)
        assertEquals(0.15f, after["anger"]!!, 0.0001f)  // 0.3 * 0.5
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

    // ---- 冲顶与自主活动阈值 ----

    @Test
    fun `冲顶_阈值以上且属可触发股`() {
        assertNotNull(DriveEngine.peakDrive(full("miss" to 0.92f)))
        assertNotNull(DriveEngine.peakDrive(full("favor" to 0.95f)))
        assertNull(DriveEngine.peakDrive(full("ambition" to 0.99f)))
        assertNull(DriveEngine.peakDrive(full("miss" to 0.85f)))
    }

    @Test
    fun `自主活动股_过线才算_且排除想她偏爱`() {
        assertNotNull(DriveEngine.topActDrive(full("bore" to 0.51f)))
        assertNull(DriveEngine.topActDrive(full("bore" to 0.49f)))
        assertNull("想她不该驱动自己做事", DriveEngine.topActDrive(full("miss" to 0.9f)))
        assertEquals("pet", DriveEngine.activityCandidates("care").first())
        assertEquals("read", DriveEngine.activityCandidates("curio").first())
        assertEquals("diary", DriveEngine.activityCandidates("sad").first())
        // 多股过线时按强度降序,行为层可依次尝试
        assertEquals(
            listOf("bore", "curio"),
            DriveEngine.actDrives(full("bore" to 0.6f, "curio" to 0.55f)).map { it.key },
        )
    }

    @Test
    fun `活动解压_看书降无聊好奇`() {
        val after = DriveEngine.applyActivityRelief(full("bore" to 0.8f, "curio" to 0.6f), "read")
        assertEquals(0.60f, after["bore"]!!, 0.0001f)
        assertEquals(0.45f, after["curio"]!!, 0.0001f)
        // 不相关股不动
        assertEquals(0f, after["miss"]!!, 0.0001f)
    }

    @Test
    fun `活动解压_写日记降反思难过`() {
        val after = DriveEngine.applyActivityRelief(full("reflect" to 0.5f, "sad" to 0.5f), "diary")
        assertEquals(0.38f, after["reflect"]!!, 0.0001f)
        assertEquals(0.42f, after["sad"]!!, 0.0001f)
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
        // r441 软增益:正向 +0.05 在 0.5 处只剩 ×√0.5 ≈ 0.035
        assertEquals(0.535f, after["favor"]!!, 0.002f)
        assertEquals(0.38f, after["bore"]!!, 0.0001f)
        assertEquals(0f, after["miss"]!!, 0.0001f)
        assertEquals(0.03f, after["ambition"]!!, 0.0001f)
    }

    @Test
    fun `事件修正_争吵_愤怒难过涨想念微缓`() {
        val after = DriveEngine.applyEvent(full("anger" to 0.2f, "sad" to 0.1f, "miss" to 0.3f), "争吵")
        assertEquals(0.307f, after["anger"]!!, 0.003f)
        assertEquals(0.176f, after["sad"]!!, 0.003f)
        assertEquals(0.28f, after["miss"]!!, 0.0001f)
    }

    @Test
    fun `软增益_高值股不一轮冲顶`() {
        // 0.97 处再 +0.08 只加 √0.03 ≈ 17%,远不到 1.0(以前会直接贴顶)
        val after = DriveEngine.applyEvent(full("favor" to 0.97f), "冷落")
        assertTrue("高值股软增益后应仍有余量:$after", after["favor"]!! < 0.99f)
        assertTrue("但也不该不动:${after["favor"]}", after["favor"]!! > 0.97f)
    }

    @Test
    fun `事件修正_空或未知标签_原样返回`() {
        val base = full("favor" to 0.4f)
        assertEquals(base, DriveEngine.applyEvent(base, ""))
        assertEquals(base, DriveEngine.applyEvent(base, "不存在的标签"))
        // 带空格的标签 trim 后应命中规则:偏爱 +0.05 × √0.6
        assertEquals(0.4387f, DriveEngine.applyEvent(base, " 夸奖 ")["favor"]!!, 0.002f)
    }

    @Test
    fun `多事件按置信度缩放`() {
        // 夸奖 favor+0.05、关心 favor+0.04,conf=0.5 → +0.045,再乘软增益 √0.5
        val after = DriveEngine.applyEvents(full("favor" to 0.5f), listOf("夸奖", "关心"), 0.5f)
        assertEquals(0.5318f, after["favor"]!!, 0.003f)
    }

    @Test
    fun `事件规则表完整性_股键合法_增量幅度有界`() {
        DriveEngine.EVENT_KEYS.forEach { key ->
            assertTrue("词表标签应命中规则表产生变化:$key", DriveEngine.applyEvent(full(), key) != full())
        }
        assertTrue("词表应为 10 个标签", DriveEngine.EVENT_KEYS.size == 10)
        DriveEngine.EVENT_KEYS.forEach { key ->
            val after = DriveEngine.applyEvent(full(), key)
            DriveEngine.DRIVES.forEach { d ->
                val delta = (after[d.key] ?: 0f) - (full()[d.key] ?: 0f)
                assertTrue("标签 $key 对 ${d.key} 的修正超界:$delta", delta in -0.25f..0.25f)
            }
        }
    }


    // ---- 情绪 → 驱力(内容级修正) ----

    @Test
    fun emotionDeltas_movesDrivesByContent() {
        // 生气 0.8 强度 → 愤怒股 0.10×0.8=0.08,被单轮上限 EMOTION_CAP(0.05)夹住;难过股 +0.024
        val d = DriveEngine.emotionDeltas(listOf("ANGER" to 0.8f))
        assertEquals(DriveEngine.EMOTION_CAP, d["anger"]!!, 1e-4f)
        assertEquals(0.024f, d["sad"]!!, 1e-4f)
    }

    @Test
    fun emotionDeltas_cappedPerDrivePerRound() {
        // 同时多条同向情绪也不许一次顶满:单轮每股上限 0.08
        val d = DriveEngine.emotionDeltas(listOf("ANGER" to 1f, "ANGER" to 1f, "ANGER" to 1f))
        assertEquals(DriveEngine.EMOTION_CAP, d["anger"]!!, 1e-4f)
    }

    @Test
    fun emotionDeltas_onlyMovesListedDrives() {
        // 未知/空情绪不动驱力;表外股保持不动
        assertTrue(DriveEngine.emotionDeltas(emptyList()).isEmpty())
        assertTrue(DriveEngine.emotionDeltas(listOf("NOPE" to 1f)).isEmpty())
        assertFalse(DriveEngine.emotionDeltas(listOf("JOY" to 1f)).containsKey("anger"))
    }

    @Test
    fun compassionRaisesCareNotAnger() {
        // 心疼对方:牵挂涨(0.06 被单轮上限 EMOTION_CAP=0.05 夹住),愤怒不涨——这是「内容影响驱力」最典型的区分
        val d = DriveEngine.emotionDeltas(listOf("COMPASSION" to 1f))
        assertEquals(DriveEngine.EMOTION_CAP, d["care"]!!, 1e-4f)
        assertFalse(d.containsKey("anger"))
    }
}
