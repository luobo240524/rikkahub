package me.rerere.rikkahub.data.affect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

/**
 * 情感-动机层的离线验收。
 * 数值与 tools/sim_affect.py 同源:仿真先跑通、再落到这里当回归基线。
 */
class AffectEngineTest {

    private val minute = 60_000L
    private val hour = 60 * minute

    // ---------------- 衰减 ----------------

    @Test
    fun decayBringsEverythingBackToBaseline() {
        val stressed = AffectEngine.State(
            valence = -0.8f,
            arousal = 0.9f,
            dominance = 0.7f,
            mood = -0.5f,
            baseline = 0f,
            updatedAtMs = 0L,
        )
        val calm = AffectEngine.decay(stressed, 48 * hour)

        assertTrue("效价应回到基线附近,实际 ${calm.valence}", abs(calm.valence) < 0.05f)
        assertTrue("唤醒应回落,实际 ${calm.arousal}", calm.arousal < 0.2f)
        assertTrue("支配感应散掉,实际 ${calm.dominance}", abs(calm.dominance) < 0.05f)
        assertTrue("心境应回到基线,实际 ${calm.mood}", abs(calm.mood) < 0.02f)
    }

    @Test
    fun decayNeverLeavesRange() {
        val wild = AffectEngine.State(valence = 1f, arousal = 1f, dominance = -1f, mood = -1f, updatedAtMs = 0L)
        val after = AffectEngine.decay(wild, 7 * 24 * hour)
        assertTrue(after.valence in -1f..1f)
        assertTrue(after.arousal in 0f..1f)
        assertTrue(after.dominance in -1f..1f)
        assertTrue(after.mood in -1f..1f)
    }

    // ---------------- 单事件 ----------------

    @Test
    fun oneStrongEventDoesNotPinTheState() {
        val ap = Appraisal(
            goalRelevance = 1f,
            novelty = 0.9f,
            pleasantness = -1f,
            expectationDiscrepancy = -1f,
            goalConduciveness = -1f,
            urgency = 1f,
            causalAttribution = -1f,
            controllability = 0.1f,
            power = 0.1f,
            normConsistency = -1f,
            selfInvolvement = 1f,
        )
        val result = AffectEngine.appraise(AffectEngine.State(), ap, 0L)

        assertTrue("单次最坏事件不该把人打进 -1,实际 ${result.state.valence}", result.state.valence > -0.95f)
        assertTrue("单次最坏事件唤醒应高但没到 1,实际 ${result.state.arousal}", result.state.arousal > 0.3f)
        assertTrue(result.state.valence >= -1f)
        assertTrue(result.state.arousal <= 1f)
    }

    @Test
    fun quarrelProducesBothAngerAndGrievance() {
        // 「对方有错、我也在乎、但我说得上话」——现实里最常见的又气又委屈
        val ap = Appraisal(
            goalRelevance = 0.85f,
            novelty = 0.4f,
            pleasantness = -0.7f,
            goalConduciveness = -0.7f,
            urgency = 0.8f,
            causalAttribution = -0.5f,
            controllability = 0.6f,
            power = 0.6f,
            normConsistency = -0.5f,
            selfInvolvement = 0.8f,
        )
        val categories = AffectEngine.appraise(AffectEngine.State(), ap, 0L).emotions.map { it.category }

        assertTrue("应出现生气,实际 $categories", categories.contains(AffectEngine.Category.ANGER))
        assertTrue("应同时出现委屈,实际 $categories", categories.contains(AffectEngine.Category.GRIEVANCE))
    }

    @Test
    fun helplessWorryAboutTheOtherIsCompassionNotSadness() {
        // 对方出事、自己帮不上:这是心疼(对他人不利的后果),不是「我难过」。
        val ap = Appraisal(
            goalRelevance = 0.8f,
            novelty = 0.3f,
            pleasantness = -0.6f,
            goalConduciveness = -0.6f,
            urgency = 0.7f,
            causalAttribution = -0.8f,
            controllability = 0.15f,
            power = 0.15f,
            normConsistency = 0.2f,
            selfInvolvement = 0.5f,
            otherFocus = 1f,
        )
        val categories = AffectEngine.appraise(AffectEngine.State(), ap, 0L).emotions.map { it.category }

        assertTrue("应出现心疼,实际 $categories", categories.contains(AffectEngine.Category.COMPASSION))
        assertFalse("不该是难过,实际 $categories", categories.contains(AffectEngine.Category.SADNESS))
    }

    @Test
    fun tiredUserGetsCompassionNotGuilt() {
        // 用户 2026-12-06 报的缺陷:「今天好累」被判成内疚。正确的是心疼。
        val ap = Appraisal(
            goalRelevance = 0.7f,
            novelty = 0.2f,
            pleasantness = -0.5f,
            goalConduciveness = -0.3f,
            urgency = 0.4f,
            causalAttribution = 0.6f,
            controllability = 0.2f,
            power = 0.2f,
            normConsistency = 0.1f,
            selfInvolvement = 0.5f,
            otherFocus = 0.9f,
        )
        val emotions = AffectEngine.appraise(AffectEngine.State(), ap, 0L).emotions

        assertEquals(
            "「今天好累」应首先判成心疼,实际 ${emotions.map { it.category }}",
            AffectEngine.Category.COMPASSION,
            emotions.first().category,
        )
        assertFalse("不该是内疚", emotions.any { it.category == AffectEngine.Category.GUILT })
    }

    @Test
    fun breakupIsLossNotAnxiety() {
        // 缺陷:「我们分手吧」判成不安。正确是难过/失落(已经发生、没法挽回)。
        val ap = Appraisal(
            goalRelevance = 1f,
            novelty = 0.6f,
            pleasantness = -1f,
            goalConduciveness = -1f,
            urgency = 0.9f,
            causalAttribution = -0.5f,
            controllability = 0.1f,
            power = 0.1f,
            selfInvolvement = 1f,
            outcomeProbability = 0.75f,
        )
        val emotions = AffectEngine.appraise(AffectEngine.State(), ap, 0L).emotions
        val categories = emotions.map { it.category }

        assertTrue("应出现失落,实际 $categories", categories.contains(AffectEngine.Category.LOSS))
        assertNotEquals(
            "分手不该首先判成不安,实际 $categories",
            AffectEngine.Category.ANXIETY,
            categories.first(),
        )
    }

    @Test
    fun uncertainProbeBecomesAnxiety() {
        // 缺陷:「你是不是生气了」没有任何情绪。结果说不准 + 自己使不上劲 → 不安。
        val ap = Appraisal(
            goalRelevance = 0.8f,
            novelty = 0.4f,
            pleasantness = -0.3f,
            goalConduciveness = -0.2f,
            urgency = 0.5f,
            causalAttribution = -0.3f,
            controllability = 0.3f,
            power = 0.3f,
            selfInvolvement = 0.6f,
            otherFocus = 0.3f,
            outcomeProbability = 0.3f,
        )
        val emotions = AffectEngine.appraise(AffectEngine.State(), ap, 0L).emotions

        assertTrue(
            "应出现不安,实际 ${emotions.map { it.category }}",
            emotions.any { it.category == AffectEngine.Category.ANXIETY },
        )
    }

    @Test
    fun emotionsCoexistWithContinuousIntensity() {
        // 原型匹配的核心:一次事件可以同时有多种情绪、强度连续,不是「命中一个」。
        val ap = Appraisal(
            goalRelevance = 1f,
            novelty = 0.6f,
            pleasantness = -0.8f,
            goalConduciveness = -0.9f,
            urgency = 0.9f,
            causalAttribution = -0.5f,
            controllability = 0.2f,
            power = 0.2f,
            normConsistency = -0.6f,
            selfInvolvement = 1f,
            otherFocus = 0.3f,
        )
        val emotions = AffectEngine.appraise(AffectEngine.State(), ap, 0L).emotions
        val intensities = emotions.map { it.intensity }

        assertTrue("应至少并存两种情绪,实际 ${emotions.size}", emotions.size >= 2)
        assertTrue("一次事件最多并存三种,实际 ${emotions.size}", emotions.size <= 3)
        assertTrue("强度应落在 0..1,实际 $intensities", intensities.all { it in 0f..1f })
        assertEquals("应按强度降序返回", intensities.sortedDescending(), intensities)
    }

    @Test
    fun irrelevantEventChangesNothingMuch() {
        val ap = Appraisal(goalRelevance = 0.1f, novelty = 0.5f, pleasantness = 0.9f, goalConduciveness = 0.9f)
        val result = AffectEngine.appraise(AffectEngine.State(), ap, 0L)

        assertTrue(result.emotions.isEmpty())
        assertTrue("无关事件不该推动效价,实际 ${result.state.valence}", abs(result.state.valence) < 0.02f)
    }

    // ---------------- 30 天稳定性 ----------------

    @Test
    fun thirtyDaySimulationStaysBoundedAndAlive() {
        val rng = Random(7)
        var state = AffectEngine.State()
        var clock = 0L
        val valences = mutableListOf<Float>()
        val arousals = mutableListOf<Float>()
        var emotionCount = 0

        repeat(30) {
            val events = (0 until 6).map { i ->
                val at = (8 + i * 2) * hour + rng.nextLong(0, hour)
                val positive = rng.nextInt(100) >= 22
                val ap = if (positive) {
                    Appraisal(
                        goalRelevance = 0.6f + rng.nextFloat() * 0.3f,
                        novelty = 0.2f + rng.nextFloat() * 0.5f,
                        pleasantness = 0.3f + rng.nextFloat() * 0.4f,
                        goalConduciveness = 0.2f + rng.nextFloat() * 0.5f,
                        urgency = rng.nextFloat() * 0.4f,
                        causalAttribution = -0.3f,
                        controllability = 0.5f + rng.nextFloat() * 0.4f,
                        power = 0.5f + rng.nextFloat() * 0.4f,
                        normConsistency = 0.2f,
                        selfInvolvement = rng.nextFloat() * 0.7f,
                    )
                } else {
                    Appraisal(
                        goalRelevance = 0.7f + rng.nextFloat() * 0.2f,
                        novelty = 0.3f,
                        pleasantness = -0.6f,
                        goalConduciveness = -0.7f,
                        urgency = 0.5f + rng.nextFloat() * 0.4f,
                        causalAttribution = -0.6f,
                        controllability = rng.nextFloat() * 0.6f,
                        power = rng.nextFloat() * 0.5f,
                        normConsistency = -0.4f,
                        selfInvolvement = 0.6f + rng.nextFloat() * 0.3f,
                    )
                }
                at to ap
            }.sortedBy { it.first }

            for ((at, ap) in events) {
                // 推进到事件时刻
                while (clock + minute * 30 <= at) {
                    state = AffectEngine.decay(state, clock + minute * 30)
                    clock += minute * 30
                    valences += state.valence
                    arousals += state.arousal
                }
                val result = AffectEngine.appraise(state, ap, at)
                state = result.state
                clock = at
                emotionCount += result.emotions.size
            }
            // 睡过当晚
            while (clock < (it + 1) * 24 * hour) {
                state = AffectEngine.decay(state, clock + minute * 30)
                clock += minute * 30
                valences += state.valence
                arousals += state.arousal
            }
        }

        val pinned = valences.count { abs(it) > 0.95f }.toFloat() / valences.size
        val meanValence = valences.average().toFloat()
        val meanArousal = arousals.average()

        assertTrue("贴边样本比例应远低于 1%,实际 $pinned", pinned < 0.01f)
        assertTrue("平均效价应落在合理区间,实际 $meanValence", meanValence in -0.5f..0.6f)
        assertTrue("平均唤醒不该归零也不该一直亢奋,实际 $meanArousal", meanArousal in 0.10..0.35)
        assertTrue("30 天应产生足够多的情绪事件,实际 $emotionCount", emotionCount > 100)
        assertTrue(state.valence in -1f..1f)
        assertTrue(state.mood in -1f..1f)
    }

    // ---------------- 解析 ----------------

    @Test
    fun parseShortJsonKeys() {
        val ap = Appraisal.parse("""{"gr":0.8,"nv":0.4,"pl":-0.6,"gc":-0.7,"ur":0.9,"ca":-0.5,"ct":0.3,"si":0.7}""")
        assertNotNull(ap)
        assertEquals(0.8f, ap!!.goalRelevance, 1e-4f)
        assertEquals(-0.7f, ap.goalConduciveness, 1e-4f)
        assertEquals(-0.5f, ap.causalAttribution, 1e-4f)
        assertEquals(0.7f, ap.selfInvolvement, 1e-4f)
    }

    @Test
    fun parseToleratesFencesAndChineseKeys() {
        val raw = """
            好的,评价如下:
            ```json
            {"目标相关性":0.6,"新颖性":0.3,"目标促进":0.4,"归因":0.2,"可控性":0.7}
            ```
        """.trimIndent()
        val ap = Appraisal.parse(raw)
        assertNotNull(ap)
        assertEquals(0.6f, ap!!.goalRelevance, 1e-4f)
        assertEquals(0.4f, ap.goalConduciveness, 1e-4f)
    }

    @Test
    fun parseOtherFocusWithDefault() {
        // of 是新维度:给了就用,没给默认 0.5(不知道),不能默认成 1 或 0
        assertEquals(0.9f, Appraisal.parse("""{"gr":0.8,"of":0.9}""")!!.otherFocus, 1e-4f)
        assertEquals(0.5f, Appraisal.parse("""{"gr":0.8}""")!!.otherFocus, 1e-4f)
    }

    @Test
    fun parseRejectsJsonWithoutRelevance() {
        assertNull(Appraisal.parse("""{"nv":0.5,"pl":0.3}"""))
        assertNull(Appraisal.parse("这不是 JSON"))
    }

    @Test
    fun targetFollowsOtherFocus() {
        // of 高 = 事在对方身上 → 冲着你;of 低 = 事在我身上 → 冲着自己;居中不标。
        // 事件表里的 target 以前写死 "user",「我做了一件蠢事」也被标成冲着你,这里锁住。
        assertEquals("user", Appraisal.parse("""{"gr":0.8,"of":0.9}""")!!.targetOf)
        assertEquals("self", Appraisal.parse("""{"gr":0.8,"of":0.2}""")!!.targetOf)
        assertEquals("", Appraisal.parse("""{"gr":0.8,"of":0.5}""")!!.targetOf)
    }
}
