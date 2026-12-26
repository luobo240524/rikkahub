package me.rerere.rikkahub.utils

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import me.rerere.common.android.Logging
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * 主线程卡顿看门狗。
 *
 * ANR 的堆栈在系统 /data/anr 里，普通应用拿不到；诊断报告只有退出原因时，
 * 根本不知道主线程卡在哪一行。这里每 2 秒向主线程 post 一个 tick，若超过
 * [STALL_THRESHOLD_MS] 没跑，就从看门狗线程读取主线程栈并落进 crash-safe 日志。
 * 只抓主线程栈，不挂起、不修改任何状态，失败静默。
 */
object MainThreadWatchdog {
    private const val INTERVAL_MS = 2_000L
    private const val STALL_THRESHOLD_MS = 6_000L
    private const val COOLDOWN_MS = 10_000L
    private const val MAX_STACK_FRAMES = 40

    private val started = AtomicBoolean(false)
    private val lastTick = AtomicLong(0L)
    private val reporting = AtomicBoolean(false)

    fun start() {
        if (!started.compareAndSet(false, true)) return
        lastTick.set(SystemClock.uptimeMillis())
        val mainHandler = Handler(Looper.getMainLooper())
        Thread({
            while (true) {
                mainHandler.post { lastTick.set(SystemClock.uptimeMillis()) }
                try {
                    Thread.sleep(INTERVAL_MS)
                } catch (_: InterruptedException) {
                    break
                }
                val stalled = SystemClock.uptimeMillis() - lastTick.get()
                if (stalled >= STALL_THRESHOLD_MS && reporting.compareAndSet(false, true)) {
                    try {
                        val stack = Looper.getMainLooper().thread.stackTrace
                            .take(MAX_STACK_FRAMES)
                            .joinToString("\n") { "    at $it" }
                        Logging.logSync("MainStall", "main thread stalled ${stalled}ms\n$stack")
                    } catch (_: Throwable) {
                    } finally {
                        // 冷却，避免同一次卡顿被反复抓栈刷屏
                        try {
                            Thread.sleep(COOLDOWN_MS)
                        } catch (_: InterruptedException) {
                        }
                        reporting.set(false)
                    }
                }
            }
        }, "main-thread-watchdog").apply { isDaemon = true }.start()
    }
}
