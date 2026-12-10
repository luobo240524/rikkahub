package me.rerere.rikkahub.data.applock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * App 锁授权表的纯逻辑回归：时长不设上限、保底 1 分钟、到期判定与剩余时间。
 * 授权表持久化在 Settings.appLockGrants，这里只验证映射/时间计算。
 */
class AppLockGrantStoreTest {

    private val now = 1_000_000L
    private val minute = 60_000L

    @Test
    fun grantKeepsArbitraryLongDurations() {
        val sixty = AppLockGrantStore.withGrant(emptyMap(), "com.example.app", 60, now)
        assertEquals(now + 60 * minute, sixty["com.example.app"])

        val week = AppLockGrantStore.withGrant(emptyMap(), "com.example.app", 7 * 24 * 60, now)
        assertEquals(now + 7 * 24 * 60 * minute, week["com.example.app"])
    }

    @Test
    fun grantHasOneMinuteFloor() {
        val zero = AppLockGrantStore.withGrant(emptyMap(), "pkg", 0, now)
        assertEquals(now + minute, zero["pkg"])

        val negative = AppLockGrantStore.withGrant(emptyMap(), "pkg", -10, now)
        assertEquals(now + minute, negative["pkg"])
    }

    @Test
    fun grantPrunesExpiredButKeepsLiveEntries() {
        val grants = mapOf(
            "expired" to now - 1,
            "live" to now + 5 * minute,
        )
        val updated = AppLockGrantStore.withGrant(grants, "new", 10, now)

        assertFalse("expired" in updated)
        assertEquals(now + 5 * minute, updated["live"])
        assertEquals(now + 10 * minute, updated["new"])
    }

    @Test
    fun grantExtendsSamePackage() {
        val first = AppLockGrantStore.withGrant(emptyMap(), "pkg", 5, now)
        val second = AppLockGrantStore.withGrant(first, "pkg", 120, now)
        assertEquals(now + 120 * minute, second["pkg"])
        assertEquals(1, second.size)
    }

    @Test
    fun expiresAndGrantCheckUseWallClock() {
        val grants = mapOf("pkg" to now + 5 * minute)

        assertTrue(AppLockGrantStore.isGranted(grants, "pkg", now))
        assertTrue(AppLockGrantStore.isGranted(grants, "pkg", now + 5 * minute - 1))
        assertFalse(AppLockGrantStore.isGranted(grants, "pkg", now + 5 * minute))

        assertEquals(now + 5 * minute, AppLockGrantStore.expiresAtMillis(grants, "pkg", now))
        assertNull(AppLockGrantStore.expiresAtMillis(grants, "pkg", now + 5 * minute))
    }

    @Test
    fun remainingMinutesRoundsUpAndStopsAtZero() {
        val grants = mapOf("pkg" to now + 61_000L, "expired" to now - 1)

        assertEquals(2, AppLockGrantStore.remainingMinutes(grants, "pkg", now))
        assertEquals(0, AppLockGrantStore.remainingMinutes(grants, "expired", now))
        assertEquals(0, AppLockGrantStore.remainingMinutes(grants, "missing", now))
    }

    @Test
    fun remainingMinutesGuardsHugeDurations() {
        val grants = mapOf("pkg" to Long.MAX_VALUE)
        assertTrue(AppLockGrantStore.remainingMinutes(grants, "pkg", now) > 0)
    }
}
