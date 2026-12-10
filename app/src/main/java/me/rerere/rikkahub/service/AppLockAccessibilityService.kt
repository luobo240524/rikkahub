package me.rerere.rikkahub.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.biometric.BiometricManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.rerere.rikkahub.data.applock.AppLockCrypto
import me.rerere.rikkahub.data.applock.AppLockGrantStore
import me.rerere.rikkahub.data.applock.AppLockOwner
import me.rerere.rikkahub.data.applock.AppLockVerifyBus
import me.rerere.rikkahub.data.applock.isAppLockExemptPackage
import me.rerere.rikkahub.data.applock.isLauncherPackage
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.ui.activity.AppLockBiometricActivity
import me.rerere.rikkahub.ui.applock.AppLockVerifyOverlay
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * App 锁前台监听：读窗口事件包名与各窗口归属包名（根节点 packageName，不读控件内容）。
 * 命中锁列表时用 TYPE_ACCESSIBILITY_OVERLAY 全屏覆盖被锁应用，验证通过后 30 秒内返回不再验证。
 */
class AppLockAccessibilityService : AccessibilityService(), KoinComponent {
    companion object {
        private const val TAG = "AppLockService"
        const val MAX_ATTEMPTS = 5
        const val COOLDOWN_MS = 30_000L

        /** 无障碍服务是否已连接（设置页用来区分「已开启但服务没运行」） */
        val connected = MutableStateFlow(false)

        /** 无障碍服务是否已在系统设置中启用（设置页用来显示状态） */
        fun isEnabled(context: Context): Boolean {
            val expected = ComponentName(context, AppLockAccessibilityService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == expected }
        }
    }

    private val settingsStore: SettingsStore by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val windowManager by lazy { getSystemService(Context.WINDOW_SERVICE) as WindowManager }

    private var overlayView: OverlayComposeView? = null
    private var overlayPackage: String? = null

    /** 可见性复检任务：防 ROM 漏发窗口事件（从最近任务/小窗/分屏打开时可能收不到被锁应用的事件） */
    private var visibleRecheckJob: Job? = null

    /** 屏幕是否亮着：熄屏期间暂停周期复检，亮屏由 receiver 唤醒 */
    private val screenOn = MutableStateFlow(true)

    /** 每包一个「到期强制锁上」任务；续期/撤销时替换或取消，互不阻塞 */
    private val forceLockJobs = mutableMapOf<String, Job>()
    private val forceLockDeadlines = mutableMapOf<String, Long>()

    /** 上一次看到的授权表：用于识别「用户点了立即锁定」这种撤销事件 */
    private var lastGrants: Map<String, Long> = emptyMap()

    /** 当前前台包名：同一应用内 Activity 切换不重复触发验证 */
    private var foregroundPackage: String? = null

    /** 每个应用最近一次验证通过的时刻（elapsedRealtime） */
    private val lastUnlockAt = mutableMapOf<String, Long>()
    private var failedAttempts = 0
    private var cooldownUntil = 0L

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenOn.value = false
                    removeOverlay()
                }
                Intent.ACTION_SCREEN_ON -> {
                    screenOn.value = true
                    // 熄屏前停在已锁应用上：亮屏后重新盖验证层（期间可能已超出宽限）
                    val packageName = foregroundPackage ?: return
                    val settings = settingsStore.settingsFlow.value
                    if (settings.init ||
                        !settings.appLockEnabled ||
                        settings.appLockPinHash.isBlank() ||
                        packageName !in settings.appLockPackages
                    ) {
                        return
                    }
                    val last = lastUnlockAt[packageName]
                    val now = SystemClock.elapsedRealtime()
                    if (AppLockGrantStore.isGranted(settings.appLockGrants, packageName)) return
                    if (last == null || now - last > graceMs(settings)) {
                        showOverlay(packageName)
                    }
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        connected.value = true
        screenOn.value = (getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        scope.launch {
            settingsStore.settingsFlow.collect { settings ->
                val revokedGrants = lastGrants.keys - settings.appLockGrants.keys
                lastGrants = settings.appLockGrants
                if (!settings.appLockEnabled || settings.appLockPinHash.isBlank()) {
                    removeOverlay()
                } else {
                    val current = overlayPackage
                    if (current != null && (current !in settings.appLockPackages ||
                            AppLockGrantStore.isGranted(settings.appLockGrants, current))
                    ) {
                        removeOverlay()
                    }
                }
                // 授权表是到期强制锁上的唯一事实来源：每次设置变化都对齐一次每包任务
                reconcileForceLockJobs(settings)
                // 用户点「立即锁定」：撤销授权后，若正停在该应用里要马上盖回验证层
                val fg = foregroundPackage
                if (fg != null && fg in revokedGrants && fg in settings.appLockPackages &&
                    overlayPackage == null
                ) {
                    showOverlay(fg)
                }
            }
        }
        scope.launch {
            // 周期复检：部分 ROM(如荣耀 MagicOS)从最近任务/分屏/小窗打开应用可能完全不发窗口事件,
            // 事件驱动会漏——无论事件来不来,被锁应用可见就盖回验证层。
            // 自适应节流：锁关闭/未设 PIN/名单为空或熄屏时不轮询；其余情况 2 秒（前台是锁定应用）
            // 或 5 秒（其它）复检一次。
            while (true) {
                val settings = settingsStore.settingsFlow.value
                if (!isLockActive(settings)) {
                    settingsStore.settingsFlow.first { isLockActive(it) }
                    continue
                }
                if (!screenOn.value) {
                    screenOn.first { it }
                    continue
                }
                val lockedForeground = foregroundPackage?.let { it in settings.appLockPackages } == true
                val interval = if (overlayPackage != null || lockedForeground) {
                    2_000L
                } else {
                    5_000L
                }
                delay(interval)
                recheckVisibleLocked()
            }
        }
        scope.launch {
            AppLockVerifyBus.verified.collect { packageName ->
                // 拉指纹前悬浮层已撤掉（overlayPackage=null），用前台包名兜底
                if (packageName == overlayPackage || packageName == foregroundPackage) {
                    grantUnlock(packageName)
                }
            }
        }
        scope.launch {
            AppLockVerifyBus.cancelled.collect { packageName ->
                val settings = settingsStore.settingsFlow.value
                if (settings.init ||
                    !settings.appLockEnabled ||
                    settings.appLockPinHash.isBlank() ||
                    packageName !in settings.appLockPackages ||
                    packageName != foregroundPackage ||
                    AppLockGrantStore.isGranted(settings.appLockGrants, packageName) ||
                    overlayPackage != null
                ) {
                    return@collect
                }
                showOverlay(packageName)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val packageName = event.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return
        val settings = settingsStore.settingsFlow.value
        if (settings.init) return
        if (!settings.appLockEnabled || settings.appLockPinHash.isBlank()) {
            removeOverlay()
            return
        }
        if (packageName == this.packageName) {
            // 用户切回 RikkaHub 找 TA 解锁时撤掉悬浮层；拉指纹时悬浮层已提前撤掉，不动前台包名
            // 只认 Activity 类窗口：悬浮验证窗一旦抢到焦点，系统也会派发自身包名的窗口事件，
            // 其 className 是 FrameLayout 不是 Activity；不区分会盖上→撤下→再盖上死循环=持续闪屏
            val isActivityWindow = event.className?.toString()?.endsWith("Activity") == true
            if (overlayPackage != null && isActivityWindow) {
                removeOverlay()
                foregroundPackage = packageName
            }
            return
        }

        if (isLauncherPackage(this, packageName)) {
            foregroundPackage = packageName
            // 分屏/小窗：被锁应用可能仍在另一个窗口可见——可见就不撤层
            if (visibleLockedPackages(settings.appLockPackages).isEmpty()) {
                removeOverlay()
            }
            scheduleVisibleRecheck()
            return
        }
        // 系统 UI / 输入法弹层不改变锁定状态，也不触发新验证
        if (isAppLockExemptPackage(this, packageName)) return

        if (packageName !in settings.appLockPackages) {
            if (packageName != foregroundPackage) {
                foregroundPackage = packageName
                // 分屏/小窗：被锁应用可能仍在另一个窗口可见——可见就不撤层，防从旁窗绕过
                if (visibleLockedPackages(settings.appLockPackages).isEmpty()) {
                    removeOverlay()
                }
            }
            scheduleVisibleRecheck()
            return
        }

        val previous = foregroundPackage
        foregroundPackage = packageName
        // TA 发放的临时解锁窗口（时长自定）内直接放行
        if (AppLockGrantStore.isGranted(settings.appLockGrants, packageName)) {
            removeOverlay()
            return
        }
        if (packageName == previous && overlayPackage == null) return

        val now = SystemClock.elapsedRealtime()
        val lastUnlock = lastUnlockAt[packageName]
        if (lastUnlock != null && now - lastUnlock <= graceMs(settings)) {
            removeOverlay()
            return
        }
        if (packageName == overlayPackage) return
        showOverlay(packageName)
        scheduleVisibleRecheck()
    }

    override fun onInterrupt() {
        removeOverlay()
    }

    override fun onDestroy() {
        connected.value = false
        runCatching { unregisterReceiver(screenReceiver) }
        removeOverlay()
        scope.cancel()
        super.onDestroy()
    }

    /** 当前屏幕上可见的被锁应用包名（分屏/小窗/自由窗口下被锁应用可能与其他应用同屏） */
    private fun visibleLockedPackages(locked: Set<String>): Set<String> = runCatching {
        windows.mapNotNull { w ->
            // 窗口本身没有包名 API（AccessibilityWindowInfo 无 getPackageName），取根节点的包名（只读归属包，不读内容）
            if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION) return@mapNotNull null
            val pkg = runCatching { w.root?.packageName?.toString() }.getOrNull()
            if (pkg != null && pkg in locked) pkg else null
        }.toSet()
    }.getOrDefault(emptySet())

    private fun pastGrace(
        packageName: String,
        graceMs: Long,
        now: Long = SystemClock.elapsedRealtime(),
    ): Boolean {
        val last = lastUnlockAt[packageName]
        return last == null || now - last > graceMs
    }

    private fun graceMs(settings: me.rerere.rikkahub.data.datastore.Settings): Long =
        settings.appLockGraceSeconds.coerceIn(0, 600).toLong() * 1_000L

    /** 事件后延迟复检：被锁应用窗口仍可见（哪怕没收到它的事件）就盖回验证层 */
    private fun scheduleVisibleRecheck(delayMs: Long = 600L) {
        visibleRecheckJob?.cancel()
        visibleRecheckJob = scope.launch {
            delay(delayMs)
            recheckVisibleLocked()
        }
    }

    /** 复检本体：屏幕上有被锁应用窗口可见（分屏/小窗/自由窗口/最近任务打开）就盖回验证层；用户在 RikkaHub 里找 TA 解锁时不打扰 */
    private suspend fun recheckVisibleLocked() {
        if (!screenOn.value) return
        val settings = settingsStore.settingsFlow.value
        if (!isLockActive(settings)) return
        if (overlayPackage != null || foregroundPackage == packageName) return
        val visible = visibleLockedPackages(settings.appLockPackages)
            .filter { pastGrace(it, graceMs(settings)) }
        val pkg = visible.firstOrNull { !AppLockGrantStore.isGranted(settings.appLockGrants, it) } ?: return
        showOverlay(pkg)
    }

    private fun showOverlay(packageName: String) {
        removeOverlay()
        val appInfo = runCatching {
            packageManager.getApplicationInfo(packageName, 0)
        }.getOrNull()
        val label = appInfo?.let { runCatching { packageManager.getApplicationLabel(it).toString() }.getOrNull() }
            ?.takeIf { it.isNotBlank() }
            ?: packageName
        val icon: Drawable? = runCatching {
            if (appInfo != null) packageManager.getApplicationIcon(appInfo) else null
        }.getOrNull()
        val pinLength = settingsStore.settingsFlow.value.appLockPinLength.coerceIn(4, 8)
        val owner = AppLockOwner.of(settingsStore.settingsFlow.value.appLockOwners, packageName)
        val userPinAllowed = owner != AppLockOwner.ASSISTANT
        val biometricAvailable = userPinAllowed && runCatching {
            BiometricManager.from(this)
                .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
                BiometricManager.BIOMETRIC_SUCCESS
        }.getOrDefault(false)

        val view = OverlayComposeView(this).apply {
            setContent {
                AppLockVerifyOverlay(
                    appLabel = label,
                    appIcon = icon,
                    pinLength = pinLength,
                    biometricAvailable = biometricAvailable,
                    userPinAllowed = userPinAllowed,
                    onPin = { pin -> verifyPin(pin) },
                    onBiometric = { launchBiometric() },
                )
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = "AppLock"
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
        }
        runCatching {
            windowManager.addView(view, params)
            overlayView = view
            overlayPackage = packageName
            // 每次为新应用弹验证时从零开始计尝试次数，冷却仍全局生效
            if (SystemClock.elapsedRealtime() >= cooldownUntil) {
                failedAttempts = 0
            }
        }.onFailure {
            Log.e(TAG, "Failed to add app lock overlay", it)
            view.dispose()
        }
    }

    private fun removeOverlay() {
        val view = overlayView ?: run {
            overlayPackage = null
            return
        }
        overlayView = null
        overlayPackage = null
        runCatching { windowManager.removeView(view) }
        view.dispose()
    }

    private suspend fun verifyPin(pin: String): String? {
        val packageName = overlayPackage ?: return "验证页已关闭"
        val settings = settingsStore.settingsFlow.value
        if (settings.appLockPinHash.isBlank()) return "尚未设置 PIN"
        val now = SystemClock.elapsedRealtime()
        if (cooldownUntil > now) {
            val seconds = ((cooldownUntil - now + 999) / 1000).coerceAtLeast(1)
            return "尝试次数过多，请 $seconds 秒后再试"
        }
        if (cooldownUntil != 0L) {
            cooldownUntil = 0L
            failedAttempts = 0
        }
        val ok = withContext(Dispatchers.Default) {
            AppLockCrypto.verifyPin(pin, settings.appLockPinHash)
        }
        if (ok) {
            grantUnlock(packageName)
            return null
        }
        failedAttempts += 1
        return if (failedAttempts >= MAX_ATTEMPTS) {
            cooldownUntil = now + COOLDOWN_MS
            failedAttempts = 0
            "尝试次数过多，请 30 秒后再试"
        } else {
            "PIN 错误，还可尝试 ${MAX_ATTEMPTS - failedAttempts} 次"
        }
    }

    /** 锁是否处于启用状态（未初始化/关闭/未设 PIN/名单为空都视为未启用） */
    private fun isLockActive(settings: me.rerere.rikkahub.data.datastore.Settings): Boolean =
        !settings.init &&
            settings.appLockEnabled &&
            settings.appLockPinHash.isNotBlank() &&
            settings.appLockPackages.isNotEmpty()

    /** 按当前授权表对齐每包到期任务：新增/续期/撤销都会替换对应 Job，互不阻塞 */
    private fun reconcileForceLockJobs(settings: me.rerere.rikkahub.data.datastore.Settings) {
        if (!isLockActive(settings)) {
            forceLockJobs.values.forEach { it.cancel() }
            forceLockJobs.clear()
            forceLockDeadlines.clear()
            return
        }
        val now = System.currentTimeMillis()
        val grants = settings.appLockGrants.filterValues { it > now }
        (forceLockJobs.keys - grants.keys).forEach { pkg ->
            forceLockJobs.remove(pkg)?.cancel()
            forceLockDeadlines.remove(pkg)
        }
        grants.forEach { (pkg, expiry) ->
            if (forceLockDeadlines[pkg] == expiry && forceLockJobs[pkg]?.isActive == true) return@forEach
            forceLockJobs.remove(pkg)?.cancel()
            forceLockDeadlines[pkg] = expiry
            forceLockJobs[pkg] = scope.launch {
                // 循环等待而不是只 delay 一次：时钟回拨时重新对齐到真实到期时刻
                while (true) {
                    val wait = expiry - System.currentTimeMillis()
                    if (wait <= 0) break
                    delay(wait)
                }
                forceLockIfNeeded(pkg)
            }
        }
    }

    /** 到期强制锁上：即使一直停留在应用内（没有新的窗口事件）也会被盖回验证层 */
    private fun forceLockIfNeeded(packageName: String) {
        val settings = settingsStore.settingsFlow.value
        if (!isLockActive(settings)) return
        if (packageName !in settings.appLockPackages) return
        if (AppLockGrantStore.isGranted(settings.appLockGrants, packageName)) return
        if (foregroundPackage != packageName) return
        if (overlayPackage != null) return
        showOverlay(packageName)
    }

    private fun grantUnlock(packageName: String) {
        lastUnlockAt[packageName] = SystemClock.elapsedRealtime()
        failedAttempts = 0
        cooldownUntil = 0L
        foregroundPackage = packageName
        removeOverlay()
    }

    private fun launchBiometric() {
        val packageName = overlayPackage ?: return
        // 指纹弹窗是 Activity 子窗口，会被 TYPE_ACCESSIBILITY_OVERLAY 盖住；先撤悬浮层再拉
        removeOverlay()
        runCatching {
            startActivity(
                Intent(this, AppLockBiometricActivity::class.java)
                    .putExtra(AppLockBiometricActivity.EXTRA_PACKAGE, packageName)
                    .addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION or
                            Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                    )
            )
        }.onFailure {
            Log.e(TAG, "Failed to launch biometric prompt", it)
            showOverlay(packageName)
        }
    }
}

/**
 * 无障碍悬浮层里的 Compose 宿主：Window 没有 Activity，需要自己补 Lifecycle/ViewModel/SavedState。
 * ComposeView 是 final 类，用 FrameLayout 包一层。
 */
private class OverlayComposeView(context: Context) : FrameLayout(context),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val composeView = ComposeView(context).apply {
        setViewTreeLifecycleOwner(this@OverlayComposeView)
        setViewTreeViewModelStoreOwner(this@OverlayComposeView)
        setViewTreeSavedStateRegistryOwner(this@OverlayComposeView)
    }
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore = ViewModelStore()
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    init {
        savedStateRegistryController.performAttach()
        savedStateRegistryController.performRestore(null)
        setViewTreeLifecycleOwner(this)
        setViewTreeViewModelStoreOwner(this)
        setViewTreeSavedStateRegistryOwner(this)
        addView(
            composeView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
    }

    fun setContent(content: @Composable () -> Unit) {
        composeView.setContent(content)
    }

    fun dispose() {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        viewModelStore.clear()
    }
}
