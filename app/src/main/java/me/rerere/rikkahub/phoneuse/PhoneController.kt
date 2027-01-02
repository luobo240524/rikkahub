package me.rerere.rikkahub.phoneuse

import android.content.ComponentName
import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 屏幕上一个可以操作或带文字的元素，[index] 在下一次 [PhoneController.captureScreen] 之前有效，坐标是屏幕像素 */
data class PhoneElement(
    val index: Int,
    val className: String,
    val label: String,
    /** 布局里的资源 ID 名（如 btn_send），应用没有设置或被系统隐藏时为空 */
    val resourceId: String?,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val checked: Boolean?,
    val focused: Boolean,
)

data class PhoneScreen(
    val packageName: String?,
    val appLabel: String?,
    /** 这份元素来自哪些应用的窗口，[packageName] 只是最上层的那个 */
    val packages: Set<String>,
    val width: Int,
    val height: Int,
    val keyboardVisible: Boolean,
    val elements: List<PhoneElement>,
    /** 元素太多时只保留前面的一部分 */
    val truncated: Boolean,
)

data class PhoneApp(val packageName: String, val label: String)

enum class PhoneKey { BACK, HOME, RECENTS, NOTIFICATIONS, ENTER }

/**
 * Phone Use 允许操作的应用白名单：界面出现其它应用时一律拒绝读取和操作。
 * 第一版固定为小红书 / 抖音 / 微博，后续要加应用改这里（或做设置项）。
 */
val PHONE_USE_ALLOWED_PACKAGES: Set<String> = linkedSetOf(
    "com.xingin.xhs", // 小红书
    "com.ss.android.ugc.aweme", // 抖音
    "com.sina.weibo", // 微博
)

val PHONE_USE_ALLOWED_APP_NAMES: Map<String, String> = linkedMapOf(
    "com.xingin.xhs" to "小红书",
    "com.ss.android.ugc.aweme" to "抖音",
    "com.sina.weibo" to "微博",
)

/** Phone Use 截图的 displayName 标记（存储管理用来归类“手机操作截图”） */
const val PHONE_USE_SCREENSHOT_NAME = "phone_use_screenshot.jpg"

/** 模型可能用别名/品牌名找应用，统一归一化到白名单包名 */
private val PHONE_USE_APP_ALIASES: Map<String, List<String>> = mapOf(
    "com.xingin.xhs" to listOf("小红书", "xhs", "xiaohongshu", "rednote", "red"),
    "com.ss.android.ugc.aweme" to listOf("抖音", "douyin", "aweme", "tiktok"),
    "com.sina.weibo" to listOf("微博", "weibo", "sinaweibo"),
)

fun phoneUseResolveAllowedPackage(query: String): String? {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return null
    if (q in PHONE_USE_ALLOWED_PACKAGES) return q
    return PHONE_USE_ALLOWED_PACKAGES.firstOrNull { pkg ->
        PHONE_USE_APP_ALIASES[pkg].orEmpty().any { alias -> q == alias || q.contains(alias) }
    }
}

/**
 * 操作手机的底层能力，坐标都是屏幕像素。
 * 实现是应用内的无障碍服务，用户在系统设置里开启后才存在；Android 11 以下不启用。
 */
interface PhoneController {
    /**
     * 屏幕上所有可见窗口所属的应用，和 [captureScreen] 读取的窗口范围一致，不算本应用自己的悬浮窗。
     * 分屏或下拉通知栏时不止一个；只用来判断屏幕上有谁，不影响元素编号
     */
    fun visiblePackages(): Set<String>

    /** 读取当前屏幕上的元素，不包含本应用自己的悬浮窗 */
    suspend fun captureScreen(): PhoneScreen

    /** JPEG 截图，长边不超过 [maxSide] */
    suspend fun screenshot(maxSide: Int): ByteArray

    /** 起点和终点相同时是点击，[durationMs] 决定是轻点还是长按 */
    suspend fun gesture(fromX: Float, fromY: Float, toX: Float, toY: Float, durationMs: Long): Boolean

    /** 把文字填进 [elementIndex] 指向的输入框；为空时填进当前有输入焦点的输入框 */
    suspend fun setText(elementIndex: Int?, text: String): Boolean

    suspend fun pressKey(key: PhoneKey): Boolean

    fun listApps(): List<PhoneApp>

    fun openApp(packageName: String): Boolean
}

// 服务类按名字找，方便设置页与工具在没拿到实例时做状态判断
private const val PHONE_USE_SERVICE_CLASS = "me.rerere.rikkahub.phoneuse.PhoneUseAccessibilityService"

/**
 * 系统无障碍设置里是否勾选了 Phone Use。勾选了不代表服务在运行：
 * ColorOS 等系统在最近任务里划掉应用后会停掉服务，设置里却仍显示开启，也不会再自动绑定，只能让用户关掉重开。
 */
fun isPhoneUseCheckedInSystem(context: Context): Boolean {
    val enabled = android.provider.Settings.Secure.getString(
        context.contentResolver,
        android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ) ?: return false
    val target = ComponentName(context.packageName, PHONE_USE_SERVICE_CLASS)
    return enabled.split(':').any { ComponentName.unflattenFromString(it) == target }
}

/** 无障碍服务连接后把自己登记在这里，工具和设置页从这里拿 */
class PhoneUseManager {
    companion object {
        /** 截图和回车键是 Android 11 才有的接口，更低的版本不提供 */
        val isSupported: Boolean
            get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    }

    private val _controller = MutableStateFlow<PhoneController?>(null)
    val controller: StateFlow<PhoneController?> = _controller.asStateFlow()

    private val _acting = MutableStateFlow(false)

    /** 正在截图或执行手势时置 true，给未来悬浮提示用 */
    val acting: StateFlow<Boolean> = _acting.asStateFlow()

    // 最近用过 Phone Use 的会话（conversationId -> 最后使用时间）
    // 生成结束/等待审批时用来把 RikkaHub 拉回前台
    private val usedConversations = java.util.concurrent.ConcurrentHashMap<String, Long>()

    fun markUsed(conversationId: String?) {
        if (!conversationId.isNullOrBlank()) {
            usedConversations[conversationId] = System.currentTimeMillis()
        }
    }

    /** 消费标记：true 表示该会话刚用过 Phone Use（30 分钟内有效） */
    fun consumeUsed(conversationId: String): Boolean {
        val ts = usedConversations.remove(conversationId) ?: return false
        return System.currentTimeMillis() - ts < 30 * 60_000L
    }

    fun attach(controller: PhoneController) {
        _controller.value = controller
    }

    fun detach(controller: PhoneController) {
        _controller.compareAndSet(controller, null)
    }

    fun setActing(acting: Boolean) {
        _acting.value = acting
    }
}
