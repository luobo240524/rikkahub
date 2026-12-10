package me.rerere.rikkahub.data.applock

/** 每个已锁应用由谁解锁 */
object AppLockOwner {
    const val USER = "user"
    const val ASSISTANT = "assistant"
    const val BOTH = "both"

    fun of(owners: Map<String, String>, packageName: String): String =
        owners[packageName]?.takeIf { it in setOf(USER, ASSISTANT, BOTH) } ?: USER

    fun label(owner: String): String = when (owner) {
        ASSISTANT -> "TA"
        BOTH -> "都可以"
        else -> "我"
    }
}

/**
 * TA 通过 app_lock_unlock 发放的临时解锁窗口。
 * 解锁时长由 TA 自定（默认 5 分钟，不设上限）；到期时间以 epoch 毫秒持久化在
 * Settings.appLockGrants，进程被杀/重启/手机重启后仍然有效，跨应用切换有效。
 */
object AppLockGrantStore {
    fun expiresAtMillis(
        grants: Map<String, Long>,
        packageName: String,
        now: Long = System.currentTimeMillis(),
    ): Long? = grants[packageName]?.takeIf { it > now }

    fun isGranted(
        grants: Map<String, Long>,
        packageName: String,
        now: Long = System.currentTimeMillis(),
    ): Boolean = (grants[packageName] ?: 0L) > now

    fun remainingMinutes(
        grants: Map<String, Long>,
        packageName: String,
        now: Long = System.currentTimeMillis(),
    ): Int {
        val expire = grants[packageName] ?: return 0
        val left = expire - now
        return if (left <= 0) 0 else ((left + 59_999L) / 60_000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    /** 写入/续期某个应用的解锁窗口，顺手清掉已过期条目。minutes 保底 1，不设上限。 */
    fun withGrant(
        grants: Map<String, Long>,
        packageName: String,
        minutes: Int,
        now: Long = System.currentTimeMillis(),
    ): Map<String, Long> {
        val safeMinutes = minutes.coerceAtLeast(1)
        return grants.filterValues { it > now } + (packageName to now + safeMinutes * 60_000L)
    }
}
