package me.rerere.rikkahub.data.affect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 关系账本的验收:慢变量、不对称、只写行为不写台词。
 * 数值口径与 tools/…/docs/AFFECT-NUMBERS.md 十一同源,改常数先改台账。
 */
class RelationshipEngineTest {

    private val day = 24L * 3_600_000L
    private val minute = 60_000L

    private fun emotion(
        category: AffectEngine.Category,
        intensity: Float,
        tendency: AffectEngine.Tendency = AffectEngine.Tendency.SHARE,
    ) = AffectEngine.Emotion(category, intensity, tendency)

    @Test
    fun gratitudeRaisesTrustIntimacyAndDebt() {
        val before = RelationshipEngine.State(updatedAtMs = 0L)
        val after = RelationshipEngine.apply(before, listOf(emotion(AffectEngine.Category.GRATITUDE, 0.8f)), minute)

        assertTrue("信任应上升,实际 ${after.trust}", after.trust > before.trust)
        assertTrue("亲密应上升,实际 ${after.intimacy}", after.intimacy > before.intimacy)
        assertTrue("亏欠应上升(互惠规范),实际 ${after.debt}", after.debt > before.debt)
    }

    @Test
    fun trustFallsFasterThanItRises() {
        // 方向有据(Slovic 1993 trust asymmetry):破坏比建立快,负向权重是正向 2 倍
        val base = RelationshipEngine.State(updatedAtMs = 0L)
        val joy = RelationshipEngine.apply(base, listOf(emotion(AffectEngine.Category.JOY, 1f)), minute)
        val anger = RelationshipEngine.apply(base, listOf(emotion(AffectEngine.Category.ANGER, 1f)), minute)

        val up = joy.trust - base.trust
        val down = base.trust - anger.trust
        assertTrue("一次生气掉的分应大于一次开心加的分(up=$up down=$down)", down > up)
    }

    @Test
    fun oneRoundCannotMaxOutRelationship() {
        // 一轮最多动 MAX_DELTA,再长的回复也不该把关系打满
        val before = RelationshipEngine.State(updatedAtMs = 0L)
        val after = RelationshipEngine.apply(
            before,
            listOf(
                emotion(AffectEngine.Category.GRATITUDE, 1f),
                emotion(AffectEngine.Category.SECURITY, 1f),
                emotion(AffectEngine.Category.ATTRACTION, 1f),
            ),
            minute,
        )
        assertTrue("单轮信任增量应封顶(0.02),实际 ${after.trust - before.trust}", after.trust - before.trust <= 0.02f + 1e-6f)
        assertTrue(after.trust in 0f..1f)
        assertTrue(after.intimacy in 0f..1f)
    }

    @Test
    fun settleReturnsTowardBaseline() {
        val high = RelationshipEngine.State(trust = 1f, intimacy = 1f, debt = 1f, updatedAtMs = 0L)
        val half = RelationshipEngine.settle(high, (RelationshipEngine.TRUST_HALF_LIFE_DAYS * day).toLong())

        // 经过一个信任半衰期,信任应走完剩下路程的一半
        val expectedTrust = RelationshipEngine.BASELINE_TRUST +
            (1f - RelationshipEngine.BASELINE_TRUST) * 0.5f
        assertEquals(expectedTrust, half.trust, 1e-3f)
        assertTrue("亏欠应向 0 回落,实际 ${half.debt}", half.debt < 0.6f)
        assertTrue("信任不该散到基线以下,实际 ${half.trust}", half.trust >= RelationshipEngine.BASELINE_TRUST)
    }

    @Test
    fun longSilenceDoesNotTurnIntoSuspicion() {
        // 久不联系 → 回到陌生基线,而不是变成负数
        val state = RelationshipEngine.State(trust = 0.9f, intimacy = 0.9f, debt = 0.5f, updatedAtMs = 0L)
        val after = RelationshipEngine.settle(state, 365L * day)

        assertTrue(after.trust >= RelationshipEngine.BASELINE_TRUST - 1e-3f)
        assertTrue(after.debt < 0.01f)
    }

    @Test
    fun neutralRelationshipDoesNotInject() {
        val neutral = RelationshipEngine.State(
            trust = 0.5f,
            intimacy = 0.5f,
            debt = 0.05f,
            updatedAtMs = 0L,
        )
        assertNull(RelationshipEngine.prompt(neutral, "橘子"))
    }

    @Test
    fun promptTalksBehaviourNotTone() {
        val state = RelationshipEngine.State(trust = 0.9f, intimacy = 0.9f, debt = 0.6f, updatedAtMs = 0L)
        val prompt = RelationshipEngine.prompt(state, "橘子")
        assertNotNull(prompt)
        assertTrue(prompt!!.contains("橘子"))
        assertTrue(prompt.contains("关系账本"))
        // 防人格偏移:不许出现语气/口吻/风格/人设/性格这类词
        for (word in listOf("语气", "口吻", "风格", "人设", "性格")) {
            assertFalse("注入里出现了不该有的词「$word」:$prompt", prompt.contains(word))
        }
    }

    @Test
    fun lowTrustKeepsDistance() {
        val low = RelationshipEngine.State(trust = 0.1f, intimacy = 0.1f, debt = 0f, updatedAtMs = 0L)
        val prompt = RelationshipEngine.prompt(low, "TA")
        assertNotNull(prompt)
        assertTrue("低信任应体现为不主动", prompt!!.contains("不太主动"))
    }
}
