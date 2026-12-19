package me.rerere.rikkahub.service

import android.os.SystemClock
import me.rerere.rikkahub.R

/**
 * 星轨通知图标帧:小光点绕中心星星旋转。
 * Android 通知的小图标是静态资源,按帧轮换 smallIcon 并高频更新同一通知即可产生转动效果。
 */
object SonderSpin {
    /** 每帧持续时间(约 2s 一圈,避免过密地刷通知) */
    const val FRAME_MS = 250L

    private val frames = intArrayOf(
        R.drawable.ic_stat_sonder_0,
        R.drawable.ic_stat_sonder_1,
        R.drawable.ic_stat_sonder_2,
        R.drawable.ic_stat_sonder_3,
        R.drawable.ic_stat_sonder_4,
        R.drawable.ic_stat_sonder_5,
        R.drawable.ic_stat_sonder_6,
        R.drawable.ic_stat_sonder_7,
    )

    fun frameRes(elapsedMs: Long = SystemClock.elapsedRealtime()): Int {
        val safe = if (elapsedMs < 0L) 0L else elapsedMs
        val index = ((safe / FRAME_MS) % frames.size).toInt()
        return frames[index]
    }
}
