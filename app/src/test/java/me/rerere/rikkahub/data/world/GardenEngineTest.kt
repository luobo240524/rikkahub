package me.rerere.rikkahub.data.world

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 花园 v3 结算引擎纯函数测试:按时间生长/干透暂停/虫草减速/品质扣减/阶段与凋谢/星级与收成/茬数。
 * 全部可追溯:结果只由时长和状态决定,不引入随机。
 */
class GardenEngineTest {

    private val DAI = WorldConstants.FLOWERS.getValue("dai").growHours // 48h
    private val ROS = WorldConstants.FLOWERS.getValue("ros").growHours // 144h
    private val HOUR = GardenEngine.HOUR_MS

    private fun settle(
        growth: Int = 0,
        thirst: Int = 0,
        pest: Boolean = false,
        weed: Boolean = false,
        quality: Int = 100,
        bloomAt: Long = 0L,
        growHours: Int = DAI,
        hours: Float,
    ) = GardenEngine.settle(growth, thirst, pest, weed, quality, bloomAt, growHours, hours)

    // ---- 按时间生长 ----

    @Test
    fun `浇足水的雏菊24小时长一半`() {
        // 干透要 25 小时,24 小时内全程有水:24 × 1000 / 48 = 500
        val s = settle(hours = 24f)
        assertEquals(500, s.growth)
        assertEquals(96, s.thirst)
        assertEquals(100, s.quality)
        assertFalse(s.justBloomed)
    }

    @Test
    fun `慢花长得慢_玫瑰24小时只涨一成多`() {
        val s = settle(growHours = ROS, hours = 24f)
        assertEquals(167, s.growth)
    }

    @Test
    fun `干透后暂停生长但不倒退`() {
        val s = settle(growth = 400, thirst = 100, hours = 48f)
        assertEquals(400, s.growth)
        assertEquals(100, s.thirst)
    }

    @Test
    fun `半干只在还有水的那几小时长`() {
        // 剩 10 点水 = 2.5 小时后干透;10 小时里只有 2.5 小时在长:2.5 × 1000 / 48 ≈ 52
        val s = settle(thirst = 90, hours = 10f)
        assertEquals(52, s.growth)
        assertEquals(100, s.thirst)
        // 干透 7.5 小时:100 - 0.5 × 7.5 = 96.25 → 96
        assertEquals(96, s.quality)
    }

    @Test
    fun `负时长不改变任何状态`() {
        val s = settle(growth = 300, thirst = 40, hours = -5f)
        assertEquals(300, s.growth)
        assertEquals(40, s.thirst)
        assertEquals(100, s.quality)
    }

    // ---- 虫草与品质 ----

    @Test
    fun `生虫生长减半且掉品质`() {
        val s = settle(pest = true, hours = 24f)
        assertEquals(250, s.growth)
        // 24 小时带虫:100 - 0.25 × 24 = 94
        assertEquals(94, s.quality)
    }

    @Test
    fun `长草生长七成但不掉品质`() {
        val s = settle(weed = true, hours = 24f)
        assertEquals(350, s.growth)
        assertEquals(100, s.quality)
    }

    @Test
    fun `虫草都有按三五成长`() {
        val s = settle(pest = true, weed = true, hours = 24f)
        assertEquals(175, s.growth)
    }

    @Test
    fun `品质不会掉成负数`() {
        val s = settle(thirst = 100, quality = 1, hours = 100f)
        assertEquals(0, s.quality)
    }

    // ---- 盛放 ----

    @Test
    fun `长满时报一次刚开花`() {
        val s = settle(growth = 990, hours = 12f)
        assertEquals(1000, s.growth)
        assertTrue(s.justBloomed)
    }

    @Test
    fun `开过的花不再长也不再报开花`() {
        val s = settle(growth = 1000, bloomAt = HOUR, hours = 24f)
        assertEquals(1000, s.growth)
        assertFalse(s.justBloomed)
    }

    // ---- 阶段 ----

    @Test
    fun `六段门槛`() {
        assertEquals(0, GardenEngine.stageOf(0, 0L, 0L))
        assertEquals(0, GardenEngine.stageOf(59, 0L, 0L))
        assertEquals(1, GardenEngine.stageOf(60, 0L, 0L))
        assertEquals(1, GardenEngine.stageOf(279, 0L, 0L))
        assertEquals(2, GardenEngine.stageOf(280, 0L, 0L))
        assertEquals(3, GardenEngine.stageOf(550, 0L, 0L))
        assertEquals(3, GardenEngine.stageOf(779, 0L, 0L))
        assertEquals(4, GardenEngine.stageOf(780, 0L, 0L))
        assertEquals(5, GardenEngine.stageOf(1000, 0L, 0L))
    }

    @Test
    fun `盛放48小时没剪就凋谢`() {
        val bloomAt = 10 * HOUR
        assertEquals(5, GardenEngine.stageOf(1000, bloomAt, bloomAt + 48 * HOUR - 1))
        assertEquals(GardenEngine.STAGE_WILTED, GardenEngine.stageOf(1000, bloomAt, bloomAt + 48 * HOUR))
        assertEquals(GardenEngine.STAGE_WILTED, GardenEngine.stageOf(1000, bloomAt, bloomAt + 200 * HOUR))
    }

    @Test
    fun `段内进度`() {
        assertEquals(0, GardenEngine.stageProgress(0))
        assertEquals(50, GardenEngine.stageProgress(30)) // 种子段 0~60
        assertEquals(0, GardenEngine.stageProgress(60)) // 刚进发芽段
        assertEquals(100, GardenEngine.stageProgress(1000))
        assertEquals(99, GardenEngine.stageProgress(999)) // 打苞段 780~1000
    }

    // ---- 星级 / 收成 / 茬数 ----

    @Test
    fun `品质折算星级`() {
        assertEquals(3, GardenEngine.tierOf(100))
        assertEquals(3, GardenEngine.tierOf(85))
        assertEquals(2, GardenEngine.tierOf(84))
        assertEquals(2, GardenEngine.tierOf(60))
        assertEquals(1, GardenEngine.tierOf(59))
        assertEquals(1, GardenEngine.tierOf(0))
    }

    @Test
    fun `三星得两支其余一支`() {
        assertEquals(2, GardenEngine.harvestCount(3))
        assertEquals(1, GardenEngine.harvestCount(2))
        assertEquals(1, GardenEngine.harvestCount(1))
    }

    @Test
    fun `多年生能再开两茬一年生不能`() {
        assertTrue(GardenEngine.canRegrow("ros", 0))
        assertTrue(GardenEngine.canRegrow("ros", 1))
        assertFalse(GardenEngine.canRegrow("ros", 2)) // 第 3 茬剪完就到头
        assertFalse(GardenEngine.canRegrow("tul", 0))
        assertFalse(GardenEngine.canRegrow("unknown", 0))
    }

    @Test
    fun `八种花时长都在2到6天且花语非空`() {
        WorldConstants.FLOWERS.values.forEach { spec ->
            assertTrue("${spec.name} ${spec.growHours}h", spec.growHours in 48..144)
            assertTrue(spec.name.isNotBlank())
            assertTrue(spec.meaning.isNotBlank())
            assertTrue(spec.en.isNotBlank())
        }
        assertEquals(8, WorldConstants.FLOWERS.size)
        assertEquals(WorldConstants.COMPOST_INITIAL, 2)
    }

    // ---- 时间文案 ----

    @Test
    fun `剩余时间文案`() {
        assertEquals("1天8小时", GardenEngine.leftText(32 * HOUR))
        assertEquals("5小时", GardenEngine.leftText(5 * HOUR))
        assertEquals("2天", GardenEngine.leftText(48 * HOUR))
        assertEquals("0小时", GardenEngine.leftText(0))
    }

    @Test
    fun `盛放剩余可剪时间不为负`() {
        val bloomAt = HOUR
        assertEquals(48 * HOUR, GardenEngine.bloomLeftMs(bloomAt, bloomAt))
        assertEquals(0L, GardenEngine.bloomLeftMs(bloomAt, bloomAt + 100 * HOUR))
    }
}
