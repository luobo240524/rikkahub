package me.rerere.rikkahub.data.applock

import android.os.SystemClock
import java.util.concurrent.ConcurrentHashMap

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
 * TA 通过 app_lock_unlock 发放的临时解锁窗口（内存态，进程重启即失效）。
 * 5 分钟窗口跨应用切换有效，不写进设置/备份。
 */
object AppLockGrantStore {
    private val expiresAt = ConcurrentHashMap<String, Long>()

    fun grant(packageName: String, minutes: Int) {
        val safeMinutes = minutes.coerceIn(1, 30)
        expiresAt[packageName] = SystemClock.elapsedRealtime() + safeMinutes * 60_000L
    }

    fun isGranted(packageName: String): Boolean {
        val expire = expiresAt[packageName] ?: return false
        if (SystemClock.elapsedRealtime() >= expire) {
            expiresAt.remove(packageName)
            return false
        }
        return true
    }

    fun remainingMinutes(packageName: String): Int {
        val expire = expiresAt[packageName] ?: return 0
        val left = expire - SystemClock.elapsedRealtime()
        return if (left <= 0) 0 else ((left + 59_999L) / 60_000L).toInt()
    }
}
