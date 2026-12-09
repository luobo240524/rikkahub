package me.rerere.rikkahub.data.innerworld

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 关键词识别与融合的 precision-first 测试:
 * 高精度词命中、否定跳过、每股上限、模型事件优先、低置信度只允许关键词微调。
 */
class DriveLexiconTest {

    @Test
    fun `想你_偏爱涨_想她被满足`() {
        val s = DriveLexicon.signalsOf("我今天真的好想你")
        assertTrue("偏爱应上涨:${s["favor"]}", (s["favor"] ?: 0f) > 0f)
        assertTrue("想她应被满足下降:${s["miss"]}", (s["miss"] ?: 0f) < 0f)
    }

    @Test
    fun `否定句_不想你_不触发`() {
        assertTrue("「不想你」不该被识别成想你", DriveLexicon.signalsOf("我不想你").isEmpty())
    }

    @Test
    fun `否定句_我不难过_不触发`() {
        assertTrue("「我不难过」不该被识别成难过", DriveLexicon.signalsOf("我不难过").isEmpty())
    }

    @Test
    fun `夸奖与关心与道歉分别命中`() {
        assertTrue((DriveLexicon.signalsOf("你真厉害")["favor"] ?: 0f) > 0f)
        assertTrue((DriveLexicon.signalsOf("早点睡,别太累")["care"] ?: 0f) > 0f)
        assertTrue((DriveLexicon.signalsOf("对不起,是我不好")["reflect"] ?: 0f) > 0f)
    }

    @Test
    fun `每股每轮有上限`() {
        val s = DriveLexicon.signalsOf("想你 想你 想你 想你 想你")
        assertTrue("偏爱封顶 0.03:${s["favor"]}", (s["favor"] ?: 0f) <= DriveLexicon.FUSED_CAP + 0.0001f)
        assertTrue("想她下限 -0.03:${s["miss"]}", (s["miss"] ?: 0f) >= -DriveLexicon.FUSED_CAP - 0.0001f)
    }

    @Test
    fun `融合_低置信度忽略事件只留关键词微调`() {
        val fused = DriveLexicon.fuse("我想你了", "", listOf("夸奖"), confidence = 0.4f)
        assertTrue("低置信度事件不该生效", (fused.deltas["favor"] ?: 0f) <= 0.03f + 0.0001f)
        assertFalse("低置信度证据里不应出现 ev", fused.evidence.contains("ev="))
    }

    @Test
    fun `融合_高置信度事件按置信度缩放`() {
        val fused = DriveLexicon.fuse("", "", listOf("夸奖"), confidence = 0.8f)
        assertEquals(0.04f, fused.deltas["favor"]!!, 0.001f) // 0.05 * 0.8
    }

    @Test
    fun `融合_关键词只补模型没覆盖的股`() {
        val fused = DriveLexicon.fuse("我今天好难过", "", listOf("夸奖"), confidence = 0.8f)
        // 事件给 favor,关键词给 care/sad;不应互相覆盖
        assertEquals(0.04f, fused.deltas["favor"]!!, 0.001f)
        assertTrue((fused.deltas["care"] ?: 0f) > 0f)
        assertTrue((fused.deltas["sad"] ?: 0f) > 0f)
    }

    @Test
    fun `融合_TA自己的回复权重低`() {
        val fused = DriveLexicon.fuse("", "我也想你", emptyList(), confidence = 0f)
        val favor = fused.deltas["favor"] ?: 0f
        // 原始关键词先封顶 FUSED_CAP,再乘回复权重 0.3
        val expected = DriveLexicon.FUSED_CAP * DriveLexicon.REPLY_WEIGHT
        assertTrue("回复权重 0.3:$expected,实际 $favor", favor in (expected - 0.001f)..(expected + 0.001f))
    }

    @Test
    fun `事业进展_野心涨`() {
        assertTrue("野心应被事业词推动", (DriveLexicon.signalsOf("我升职了")["ambition"] ?: 0f) > 0f)
    }

    @Test
    fun `被指出错_反思涨`() {
        assertTrue("反思应被指出错推动", (DriveLexicon.signalsOf("这件事是你不对")["reflect"] ?: 0f) > 0f)
    }

    @Test
    fun `短回复_无聊抬头`() {
        val fused = DriveLexicon.fuse("嗯", "", emptyList(), confidence = 0f)
        assertTrue("短回复应给无聊:${fused.deltas}", (fused.deltas["bore"] ?: 0f) > 0f)
        assertTrue("证据里应有短回复", fused.evidence.contains("短回复"))
    }

    @Test
    fun `融合_事件覆盖的股不再叠加关键词`() {
        val fused = DriveLexicon.fuse("好想你", "", listOf("想念"), confidence = 0.8f)
        // 想念事件给 favor +0.05*0.8=0.04、miss -0.06*0.8=-0.048;
        // 关键词的 favor 不再叠加,miss 也不叠加
        assertEquals(0.04f, fused.deltas["favor"]!!, 0.001f)
        assertEquals(-0.048f, fused.deltas["miss"]!!, 0.001f)
    }
}
