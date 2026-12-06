package me.rerere.rikkahub.data.affect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「回得快慢」的验收:只在强下行情绪时才拖时间,上限硬约束。
 * 数值都是无依据的工程值(见 docs/AFFECT-NUMBERS.md 十一),这里锁的是行为语义不是具体毫秒。
 */
class AffectTimingTest {

    private fun emotion(
        category: AffectEngine.Category,
        intensity: Float,
        tendency: AffectEngine.Tendency,
    ) = AffectEngine.Emotion(category, intensity, tendency)

    @Test
    fun noEmotionNoDelay() {
        assertEquals(0L, AffectTiming.delayFor(emptyList()))
    }

    @Test
    fun weakEmotionNoDelay() {
        val weak = listOf(emotion(AffectEngine.Category.ANXIETY, 0.2f, AffectEngine.Tendency.AVOID))
        assertEquals("弱情绪不该被看出来", 0L, AffectTiming.delayFor(weak))
    }

    @Test
    fun strongAvoidDelaysButRespectsCap() {
        val strong = listOf(emotion(AffectEngine.Category.FEAR, 1f, AffectEngine.Tendency.AVOID))
        val delay = AffectTiming.delayFor(strong)
        assertTrue("强回避应明显变慢,实际 $delay", delay > 2_000L)
        assertTrue("延迟不能超过上限,实际 $delay", delay <= AffectTiming.MAX_DELAY_MS)
    }

    @Test
    fun confrontationDelaysLessThanAvoidance() {
        val intensity = 0.9f
        val avoid = AffectTiming.delayFor(listOf(emotion(AffectEngine.Category.ANXIETY, intensity, AffectEngine.Tendency.AVOID)))
        val confront = AffectTiming.delayFor(listOf(emotion(AffectEngine.Category.ANGER, intensity, AffectEngine.Tendency.CONFRONT)))
        assertTrue("对抗的停顿应小于回避(avoid=$avoid confront=$confront)", confront < avoid)
    }

    @Test
    fun positiveEmotionsDoNotSlowDown() {
        val positive = listOf(
            emotion(AffectEngine.Category.JOY, 0.9f, AffectEngine.Tendency.SHARE),
            emotion(AffectEngine.Category.GRATITUDE, 0.9f, AffectEngine.Tendency.ATTACH),
        )
        assertEquals(0L, AffectTiming.delayFor(positive))
    }

    @Test
    fun onlyStrongestEmotionCounts() {
        val mixed = listOf(
            emotion(AffectEngine.Category.JOY, 0.9f, AffectEngine.Tendency.SHARE),
            emotion(AffectEngine.Category.ANXIETY, 0.4f, AffectEngine.Tendency.AVOID),
        )
        // 最强是喜悦 → 不拖;弱的不安不单独生效
        assertEquals(0L, AffectTiming.delayFor(mixed))
    }
}
