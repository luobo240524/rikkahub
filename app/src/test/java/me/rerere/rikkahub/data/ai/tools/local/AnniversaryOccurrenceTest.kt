package me.rerere.rikkahub.data.ai.tools.local

import me.rerere.rikkahub.data.db.entity.AnniversaryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class AnniversaryOccurrenceTest {

    private fun anniversary(
        month: Int,
        day: Int,
        targetYear: Int? = null,
        repeatYearly: Boolean = targetYear == null,
    ) = AnniversaryEntity(
        name = "test",
        month = month,
        day = day,
        targetYear = targetYear,
        repeatYearly = repeatYearly,
        createdAt = 0L,
    )

    @Test
    fun `yearly before this year's date counts down and reports last year`() {
        val a = anniversary(12, 18)
        val today = LocalDate.of(2026, 12, 6)

        val next = nextOccurrence(a, today)
        assertEquals(LocalDate.of(2026, 12, 18), next?.first)
        assertEquals(12L, next?.second)

        val since = daysSinceLastOccurrence(a, today)
        assertEquals(LocalDate.of(2025, 12, 18), since?.first)
        assertEquals(353L, since?.second)

        assertEquals("还有12天 · 已经353天", anniversaryStatusLabel(a, today))
    }

    @Test
    fun `yearly after this year's date counts down to next year and since this year`() {
        val a = anniversary(12, 18)
        val today = LocalDate.of(2026, 12, 20)

        val next = nextOccurrence(a, today)
        assertEquals(LocalDate.of(2027, 12, 18), next?.first)
        assertEquals(363L, next?.second)

        val since = daysSinceLastOccurrence(a, today)
        assertEquals(LocalDate.of(2026, 12, 18), since?.first)
        assertEquals(2L, since?.second)

        assertEquals("还有363天 · 已经2天", anniversaryStatusLabel(a, today))
    }

    @Test
    fun `yearly today is just today without duplicate since`() {
        val a = anniversary(12, 6)
        val today = LocalDate.of(2026, 12, 6)

        assertEquals(0L, nextOccurrence(a, today)?.second)
        assertEquals(0L, daysSinceLastOccurrence(a, today)?.second)
        assertEquals("就是今天", anniversaryStatusLabel(a, today))
    }

    @Test
    fun `single future date shows only countdown`() {
        val a = anniversary(3, 1, targetYear = 2027)
        val today = LocalDate.of(2026, 12, 6)

        assertEquals(85L, nextOccurrence(a, today)?.second)
        assertNull(daysSinceLastOccurrence(a, today))
        assertEquals("还有85天", anniversaryStatusLabel(a, today))
    }

    @Test
    fun `single past date shows only days passed`() {
        val a = anniversary(1, 12, targetYear = 2025)
        val today = LocalDate.of(2026, 12, 6)

        assertNull(nextOccurrence(a, today))
        assertEquals(693L, daysSinceLastOccurrence(a, today)?.second)
        assertEquals("已经693天", anniversaryStatusLabel(a, today))
    }

    @Test
    fun `feb 29 clamps to month end in non-leap years`() {
        val a = anniversary(2, 29)
        val today = LocalDate.of(2026, 2, 27)

        // 2026 非闰年,2/29 截到 2/28
        assertEquals(LocalDate.of(2026, 2, 28), nextOccurrence(a, today)?.first)
        assertEquals(1L, nextOccurrence(a, today)?.second)

        val since = daysSinceLastOccurrence(a, LocalDate.of(2026, 3, 1))
        assertEquals(LocalDate.of(2026, 2, 28), since?.first)
        assertEquals(1L, since?.second)
    }
}
