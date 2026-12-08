package me.rerere.rikkahub.data.affect

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行为门控的验收:重点是「别越界」——只影响长度/追问,不碰说话方式。
 */
class BehaviorGateTest {

    private fun emotion(
        category: AffectEngine.Category,
        intensity: Float,
        tendency: AffectEngine.Tendency,
    ) = AffectEngine.Emotion(category, intensity, tendency)

    @Test
    fun weakEmotionDoesNotInject() {
        val state = AffectEngine.State()
        val decision = BehaviorGate.decide(state, listOf(emotion(AffectEngine.Category.JOY, 0.2f, AffectEngine.Tendency.SHARE)))
        assertFalse(decision.inject)
        assertTrue(decision.instruction.isEmpty())
    }

    @Test
    fun strongWithdrawalShortensAndStopsFollowUp() {
        val state = AffectEngine.State()
        val decision = BehaviorGate.decide(
            state,
            listOf(emotion(AffectEngine.Category.SADNESS, 0.9f, AffectEngine.Tendency.WITHDRAW)),
        )
        assertTrue(decision.inject)
        assertFalse("退缩不该追问", decision.followUp)
        assertTrue(decision.brevity == BehaviorGate.Brevity.SHORT)
    }

    @Test
    fun strongAttachWantsMoreAndFollowsUp() {
        val decision = BehaviorGate.decide(
            AffectEngine.State(),
            listOf(emotion(AffectEngine.Category.ATTRACTION, 0.85f, AffectEngine.Tendency.ATTACH)),
        )
        assertTrue(decision.inject)
        assertTrue(decision.followUp)
        assertTrue(decision.brevity == BehaviorGate.Brevity.LONG)
    }

    @Test
    fun badMoodLowersThreshold() {
        // 同一强度:心情差时更容易过线(OCC:阈值随 mood 浮动)
        val neutral = AffectEngine.State(mood = 0f)
        val gloomy = AffectEngine.State(mood = -0.6f)
        val weakish = listOf(emotion(AffectEngine.Category.ANGER, 0.24f, AffectEngine.Tendency.CONFRONT))

        assertFalse("中性心情下不该过线", BehaviorGate.decide(neutral, weakish).inject)
        assertTrue("心情差时同样的强度应该过线", BehaviorGate.decide(gloomy, weakish).inject)
    }

    @Test
    fun boredomNeverDrivesBehavior() {
        // 无聊是「没事发生」的兜底,不是被触发的情绪:强度再高也不该推动行为,
        // 否则「哦」「在忙，晚点说」这种中性轮次会开始追问,把沉默演成话多。
        val decision = BehaviorGate.decide(
            AffectEngine.State(mood = -1f), // 阈值降到最低也不许过
            listOf(emotion(AffectEngine.Category.BOREDOM, 1f, AffectEngine.Tendency.EXPLORE)),
        )
        assertFalse(decision.inject)
        assertTrue(decision.instruction.isEmpty())
    }

    @Test
    fun boredomDoesNotMaskRealEmotion() {
        // 真的有事发生时,无聊即使强度更高也不能把别的情绪挤掉
        val decision = BehaviorGate.decide(
            AffectEngine.State(),
            listOf(
                emotion(AffectEngine.Category.BOREDOM, 0.35f, AffectEngine.Tendency.EXPLORE),
                emotion(AffectEngine.Category.COMPASSION, 0.30f, AffectEngine.Tendency.COMFORT),
            ),
        )
        assertTrue(decision.inject)
        assertTrue(decision.instruction.contains("心疼"))
    }

    @Test
    fun strongCompassionWantsToAskMore() {
        // 心疼 → 想多问一句对方现在怎么样(不是回避,也不是退缩)
        val decision = BehaviorGate.decide(
            AffectEngine.State(),
            listOf(emotion(AffectEngine.Category.COMPASSION, 0.8f, AffectEngine.Tendency.COMFORT)),
        )
        assertTrue(decision.inject)
        assertTrue(decision.followUp)
        assertTrue(decision.brevity == BehaviorGate.Brevity.LONG)
    }

    @Test
    fun instructionNeverTalksAboutToneOrPersona() {
        // 防人格偏移:指令只许谈「想不想说/说多少/要不要问」,不许谈语气、风格、人设
        val forbidden = listOf("语气", "口吻", "风格", "人设", "性格", "撒娇", "冷淡地")
        val tendencies = AffectEngine.Tendency.entries
        for (t in tendencies) {
            val decision = BehaviorGate.decide(
                AffectEngine.State(),
                listOf(emotion(AffectEngine.Category.ANGER, 1f, t)),
            )
            if (!decision.inject) continue
            for (word in forbidden) {
                assertFalse("指令里出现了不该有的词「$word」:$t", decision.instruction.contains(word))
            }
        }
    }

    @Test
    fun mediumStrengthDoesNotOveract() {
        // 中等强度(刚过线、还在 +0.10 的缓冲带里):退缩被降级为正常长度,不额外加戏
        val decision = BehaviorGate.decide(
            AffectEngine.State(),
            listOf(emotion(AffectEngine.Category.SADNESS, 0.32f, AffectEngine.Tendency.WITHDRAW)),
        )
        assertTrue(decision.inject)
        assertTrue(decision.brevity == BehaviorGate.Brevity.NORMAL)
    }

    @Test
    fun strongEnoughGoesShort() {
        // 超过缓冲带(0.28 + 0.10)才真的收短
        val decision = BehaviorGate.decide(
            AffectEngine.State(),
            listOf(emotion(AffectEngine.Category.SADNESS, 0.45f, AffectEngine.Tendency.WITHDRAW)),
        )
        assertTrue(decision.inject)
        assertTrue(decision.brevity == BehaviorGate.Brevity.SHORT)
    }
}
