package me.rerere.rikkahub.data.applock

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * 生物识别 Activity 与无障碍服务之间的结果总线（同进程内存）。
 * 拉指纹前会先撤掉悬浮层，取消/失败时凭 cancelled 事件把验证页盖回来。
 */
object AppLockVerifyBus {
    private val _verified = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val verified = _verified.asSharedFlow()

    private val _cancelled = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val cancelled = _cancelled.asSharedFlow()

    fun notifyVerified(packageName: String) {
        _verified.tryEmit(packageName)
    }

    fun notifyCancelled(packageName: String) {
        _cancelled.tryEmit(packageName)
    }
}
