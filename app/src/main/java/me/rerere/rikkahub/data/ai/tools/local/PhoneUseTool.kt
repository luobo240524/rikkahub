package me.rerere.rikkahub.data.ai.tools.local

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.phoneuse.PHONE_USE_ALLOWED_APP_NAMES
import me.rerere.rikkahub.phoneuse.PHONE_USE_ALLOWED_PACKAGES
import me.rerere.rikkahub.phoneuse.PhoneApp
import me.rerere.rikkahub.phoneuse.PhoneController
import me.rerere.rikkahub.phoneuse.PhoneElement
import me.rerere.rikkahub.phoneuse.PhoneKey
import me.rerere.rikkahub.phoneuse.PhoneScreen
import me.rerere.rikkahub.phoneuse.PhoneUseManager
import me.rerere.rikkahub.phoneuse.phoneUseResolveAllowedPackage

const val PHONE_USE_TOOL_NAME = "phone_use"

// 坐标统一用 0-1000 的网格：截图发给模型前会被缩放，像素坐标对不上
private const val GRID = 1000

// 操作之后等界面稳定再读屏幕，结果直接带回新界面，省掉模型再调一次 observe
private const val SETTLE_MS = 800L
private const val TAP_MS = 60L
private const val LONG_PRESS_MS = 700L
private const val SWIPE_MS = 350L
private const val SCREENSHOT_MAX_SIDE = 1568

// 应用刚被拉起时系统还在绑定无障碍服务，稍等一下再判定服务没在运行
private const val SERVICE_CONNECT_WAIT_MS = 2000L
// 打开应用后轮询等待它真正到前台（启动途中可能是桌面/系统界面）
private const val OPEN_APP_WAIT_MS = 4000L
private const val OPEN_APP_RETRY_WAIT_MS = 2500L
private const val OPEN_APP_POLL_MS = 200L
// 审批/返回后自动切回被操作应用，等它回到前台再继续
private const val RESUME_APP_WAIT_MS = 3000L

private val ACTIONS = listOf(
    "observe", "screenshot", "tap", "long_press", "swipe", "scroll", "type", "press", "open_app", "list_apps", "wait",
)

/** 隐私敏感动作：执行前由本地工具审批框架暂停，等用户确认（重要隐私事项需审批） */
internal val PHONE_USE_APPROVAL_ACTIONS = setOf("type", "long_press")

/** 悬浮窗和通知里显示当前在做哪个动作；参数还在流式输出时解析不出来，返回 null */
fun phoneUseActionOf(input: String): String? = runCatching {
    Json.parseToJsonElement(input).jsonObject["action"]?.jsonPrimitive?.contentOrNull
}.getOrNull()

internal fun phoneUseNeedsApproval(input: JsonElement): Boolean = runCatching {
    val action = ((input as? JsonObject)?.get("action") as? JsonPrimitive)?.contentOrNull
    action != null && action in PHONE_USE_APPROVAL_ACTIONS
}.getOrDefault(false)

/**
 * 白名单应用的展示文本，错误提示与工具描述共用。
 * 白名单只包含小红书 / 抖音 / 微博；界面上出现其它应用一律拒绝读取和操作。
 */
private fun allowedAppsText(): String =
    PHONE_USE_ALLOWED_PACKAGES.joinToString(", ") { pkg ->
        val name = PHONE_USE_ALLOWED_APP_NAMES[pkg] ?: pkg
        "$name ($pkg)"
    }

private fun isAllowedPackages(packages: Set<String>): Boolean =
    packages.isNotEmpty() && packages.all { it in PHONE_USE_ALLOWED_PACKAGES }

private fun notAllowedMessage(packages: Set<String>): String {
    val shown = packages.joinToString(", ").ifEmpty { "unknown" }
    return "Screen is outside the Phone Use allowlist ($shown). Allowed apps: ${allowedAppsText()}. " +
        "Nothing was read or operated. Open an allowed app with open_app, or ask the user to switch back."
}

/**
 * [saveScreenshot] 把 JPEG 存成聊天文件并返回地址；[isSelfInForeground] 判断本应用是否在前台，单测里替换。
 * [isCheckedInSystem] 是系统无障碍设置里有没有勾选，用来区分「没开」和「开了但被系统停掉」。
 */
internal fun buildPhoneUseTool(
    ownPackageName: String,
    manager: PhoneUseManager,
    saveScreenshot: (ByteArray) -> String,
    isCheckedInSystem: () -> Boolean,
    conversationId: String? = null,
    isSelfInForeground: suspend () -> Boolean = ::isAppInForeground,
): Tool {
    val session = PhoneUseSession(
        ownPackageName,
        manager,
        conversationId,
        saveScreenshot,
        isCheckedInSystem,
        isSelfInForeground,
    )
    return Tool(
        name = PHONE_USE_TOOL_NAME,
        description = """
            Operate the user's Android phone, limited to an allowlist of apps: ${allowedAppsText()}.
            Any other app or system screen on display blocks reading and acting; use open_app to switch to an allowed app.
            Sensitive privacy actions (type, long_press) require the user's approval before they run.
            Workflow: open_app (or press home) first, then observe to get the on-screen elements, then act.
            Every action that changes the screen returns the new element list, so you rarely need to call observe again.
            Prefer targeting elements by their index from the latest element list; indexes are only valid for that list.
            Coordinates are on a $GRID x $GRID grid: (0,0) is the top-left of the screen and ($GRID,$GRID) the bottom-right,
            in both the element list and screenshots.
            Use screenshot only when the element list is not enough (images, video covers, canvas, custom views).
            This app itself cannot be operated; leave it with open_app before acting.
            Notifications and recent apps are disabled for privacy.
            If pressing back leaves the app (launcher or RikkaHub), the tool automatically reopens the last allowlisted app.
            When the task is finished, stop calling tools and reply normally; RikkaHub returns to the foreground automatically.
            Use press home only if you need the phone's home screen.
            Stop and ask the user before irreversible steps such as liking, commenting, sending messages, paying or deleting data,
            unless they already told you to do exactly that.
        """.trimIndent().replace("\n", " "),
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("action", buildJsonObject {
                        put("type", "string")
                        put("enum", buildJsonArray { ACTIONS.forEach { add(it) } })
                        put(
                            "description",
                            "observe: list on-screen elements. screenshot: capture the screen as an image. " +
                                "tap / long_press: on 'element' or at 'x','y' (long_press requires approval). " +
                                "swipe: drag from 'x','y' to 'to_x','to_y'. " +
                                "scroll: scroll the content in 'direction', optionally inside 'element'. " +
                                "type: replace the text of an input field ('element', or the focused field) with 'text' (requires approval). " +
                                "press: press 'key'. open_app: launch an allowed app by 'app' (name or package). " +
                                "list_apps: list allowed installed apps. wait: wait 'seconds' for loading."
                        )
                    })
                    put("element", buildJsonObject {
                        put("type", "integer")
                        put("description", "Element index from the latest element list")
                    })
                    put("x", buildJsonObject { put("type", "number"); put("description", "0-$GRID") })
                    put("y", buildJsonObject { put("type", "number"); put("description", "0-$GRID") })
                    put("to_x", buildJsonObject { put("type", "number"); put("description", "0-$GRID, swipe end") })
                    put("to_y", buildJsonObject { put("type", "number"); put("description", "0-$GRID, swipe end") })
                    put("direction", buildJsonObject {
                        put("type", "string")
                        put("enum", buildJsonArray { listOf("up", "down", "left", "right").forEach { add(it) } })
                        put("description", "For scroll: 'down' reveals content further down the page")
                    })
                    put("text", buildJsonObject { put("type", "string"); put("description", "Text for type") })
                    put("submit", buildJsonObject {
                        put("type", "boolean")
                        put("description", "For type: press enter afterwards (search, send)")
                    })
                    put("key", buildJsonObject {
                        put("type", "string")
                        put("enum", buildJsonArray {
                            listOf("back", "home", "enter").forEach { add(it) }
                        })
                        put("description", "Supported keys: back, home, enter (notifications/recents are disabled)")
                    })
                    put("app", buildJsonObject {
                        put("type", "string")
                        put("description", "Allowed app name or package name for open_app: ${allowedAppsText()}")
                    })
                    put("seconds", buildJsonObject { put("type", "number"); put("description", "For wait, up to 10") })
                },
                required = listOf("action"),
            )
        },
        needsApproval = { phoneUseNeedsApproval(it) },
        execute = { session.execute(it.jsonObject) },
    )
}

private suspend fun isAppInForeground(): Boolean = withContext(Dispatchers.Main) {
    ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
}

private class PhoneUseSession(
    private val ownPackageName: String,
    private val manager: PhoneUseManager,
    private val conversationId: String?,
    private val saveScreenshot: (ByteArray) -> String,
    private val isCheckedInSystem: () -> Boolean,
    private val isSelfInForeground: suspend () -> Boolean,
) {
    // 模型可能一次发出多个调用，手势和元素编号都依赖顺序
    private val mutex = Mutex()

    // 元素编号和坐标换算都以模型最后看到的那份为准
    private var lastScreen: PhoneScreen? = null

    // 最近一次允许界面所属包名，用于审批后切回被操作应用
    private var lastAllowedPackage: String? = null

    private suspend fun awaitController(): PhoneController {
        check(isCheckedInSystem()) {
            "Phone Use is not enabled. Ask the user to turn on \"RikkaHub Phone Use\" (「RikkaHub 手机操作」) in the system accessibility settings."
        }
        return withTimeoutOrNull(SERVICE_CONNECT_WAIT_MS) { manager.controller.filterNotNull().first() } ?: error(
            "\"RikkaHub Phone Use\" is on in the system accessibility settings, but the system has stopped the service " +
                "(some phones do this when the app is swiped away from recent apps) and will not restart it by itself. " +
                "Ask the user to turn it off and on again in the accessibility settings. To keep it from happening again, " +
                "they can lock RikkaHub in recent apps and allow it to auto-start."
        )
    }

    suspend fun execute(params: JsonObject): List<UIMessagePart> = mutex.withLock {
        val controller = manager.controller.value ?: awaitController()
        val action = params.string("action") ?: error("action is required")
        manager.markUsed(conversationId)
        // type/long_press 走用户审批：点确认时 RikkaHub 在前台，先切回被操作应用再执行
        if (action in PHONE_USE_APPROVAL_ACTIONS) {
            resumeAllowedAppAfterApproval(controller)
        }
        when (action) {
            "list_apps" -> {
                val apps = allowedInstalledApps(controller)
                if (apps.isEmpty()) {
                    text("None of the allowlisted apps are installed: ${allowedAppsText()}.")
                } else {
                    text(apps.joinToString("\n") { "${it.label} (${it.packageName})" })
                }
            }

            "open_app" -> {
                val app = resolveAllowedApp(controller, params.string("app") ?: error("app is required"))
                check(app.packageName != ownPackageName) { "This app itself cannot be operated." }
                check(controller.openApp(app.packageName)) { "Failed to open ${app.label}" }
                if (!waitForAppVisible(controller, app.packageName, OPEN_APP_WAIT_MS)) {
                    // 启动途中可能停在桌面/系统界面；再拉起一次并等待
                    controller.openApp(app.packageName)
                    waitForAppVisible(controller, app.packageName, OPEN_APP_RETRY_WAIT_MS)
                }
                text("Opened ${app.label}.\n" + describeCurrent(controller))
            }

            "wait" -> {
                delay(((params.number("seconds") ?: 2.0).coerceIn(0.5, 10.0) * 1000).toLong())
                text(describeCurrent(controller))
            }

            "press" -> {
                val key = params.string("key")?.let { name -> PhoneKey.entries.find { it.name.equals(name, true) } }
                    ?: error("key must be one of back, home, enter")
                when (key) {
                    PhoneKey.NOTIFICATIONS, PhoneKey.RECENTS ->
                        error("press ${key.name.lowercase()} is disabled for privacy; notifications and recent apps may show other apps' private content.")
                    // 回到桌面是离开当前应用的办法；之后界面不在白名单内，模型若要继续需重新 open_app
                    PhoneKey.HOME -> {}
                    else -> ensureOperable(controller)
                }
                val result = act(controller, "press ${key.name.lowercase()}") { controller.pressKey(key) }
                // 返回可能退出到桌面/RikkaHub：自动重新打开上一个白名单应用继续，不再报“app 在前台不能操作”
                if (key == PhoneKey.BACK && !isAllowedPackages(controller.visiblePackages())) {
                    reopenLastAllowedApp(controller)?.let { return@withLock text(it) }
                }
                result
            }

            "observe" -> {
                ensureOperable(controller)
                text(describeCurrent(controller))
            }

            "screenshot" -> {
                ensureOperable(controller)
                val screen = capture(controller)
                val bytes = manager.withActing { controller.screenshot(SCREENSHOT_MAX_SIDE) }
                listOf(
                    UIMessagePart.Image(url = saveScreenshot(bytes)),
                    UIMessagePart.Text(
                        "Screenshot of ${screen.appName()}. Locate points on a $GRID x $GRID grid: " +
                            "x = horizontal position / image width * $GRID, y = vertical position / image height * $GRID."
                    ),
                )
            }

            "tap", "long_press" -> {
                ensureOperable(controller)
                val (x, y) = targetPoint(controller, params)
                val duration = if (action == "tap") TAP_MS else LONG_PRESS_MS
                act(controller, action) { controller.gesture(x, y, x, y, duration) }
            }

            "swipe" -> {
                ensureOperable(controller)
                val screen = lastScreen ?: capture(controller)
                val (fromX, fromY) = targetPoint(controller, params)
                val toX = screen.gridToX(params.number("to_x") ?: error("to_x is required"))
                val toY = screen.gridToY(params.number("to_y") ?: error("to_y is required"))
                act(controller, action) { controller.gesture(fromX, fromY, toX, toY, SWIPE_MS) }
            }

            "scroll" -> {
                ensureOperable(controller)
                val screen = lastScreen ?: capture(controller)
                val area = params.int("element")?.let { screen.element(it) }
                val left = area?.left ?: 0
                val top = area?.top ?: 0
                val width = area?.let { it.right - it.left } ?: screen.width
                val height = area?.let { it.bottom - it.top } ?: screen.height
                val centerX = left + width / 2f
                val centerY = top + height / 2f
                // 手指移动方向和内容滚动方向相反；只滑中间一段，避开屏幕边缘的系统手势
                val dx = width * 0.3f
                val dy = height * 0.3f
                val (fromX, fromY, toX, toY) = when (params.string("direction") ?: "down") {
                    "down" -> listOf(centerX, centerY + dy, centerX, centerY - dy)
                    "up" -> listOf(centerX, centerY - dy, centerX, centerY + dy)
                    "right" -> listOf(centerX + dx, centerY, centerX - dx, centerY)
                    "left" -> listOf(centerX - dx, centerY, centerX + dx, centerY)
                    else -> error("direction must be one of up, down, left, right")
                }
                act(controller, action) { controller.gesture(fromX, fromY, toX, toY, SWIPE_MS) }
            }

            "type" -> {
                ensureOperable(controller)
                val input = params.string("text") ?: error("text is required")
                val element = params.int("element")?.also { (lastScreen ?: capture(controller)).element(it) }
                act(controller, action) {
                    controller.setText(element, input) &&
                        (params.boolean("submit") != true || controller.pressKey(PhoneKey.ENTER))
                }
            }

            else -> error("unknown action: $action, must be one of $ACTIONS")
        }
    }

    /** 执行一个会改变界面的动作，返回执行后的新界面 */
    private suspend fun act(
        controller: PhoneController,
        name: String,
        block: suspend () -> Boolean,
    ): List<UIMessagePart> {
        val done = manager.withActing { block() }
        if (!done) {
            return text("$name failed: the system rejected it. Observe the screen and try another way.")
        }
        delay(SETTLE_MS)
        return text("$name done.\n" + describeCurrent(controller))
    }

    private suspend fun <T> PhoneUseManager.withActing(block: suspend () -> T): T {
        setActing(true)
        return try {
            block()
        } finally {
            setActing(false)
        }
    }

    private suspend fun capture(controller: PhoneController): PhoneScreen =
        controller.captureScreen().also { lastScreen = it }

    // 本应用在前台时不操作：模型不能替用户点自己的工具审批，也不该改动应用设置
    private suspend fun ensureNotSelf() {
        check(!isSelfInForeground()) {
            "This app is in the foreground and cannot be operated. Use open_app or press home first."
        }
    }

    /**
     * 用户回到 RikkaHub 确认敏感操作时本应用在前台，ensureNotSelf 会拒绝执行；
     * 这里先重新拉起最近操作的白名单应用并稍等，让被操作界面回到前台再继续。
     */
    private suspend fun resumeAllowedAppAfterApproval(controller: PhoneController) {
        if (!isSelfInForeground()) return
        val pkg = lastAllowedPackage ?: lastScreen?.packageName?.takeIf { it in PHONE_USE_ALLOWED_PACKAGES }
        if (pkg != null && controller.openApp(pkg)) {
            waitForAppVisible(controller, pkg, RESUME_APP_WAIT_MS)
            // 重新读屏：审批前抓的节点对象可能已失效，顺便刷新 lastScreen 的元素编号
            runCatching { capture(controller) }
        }
    }

    /** press back 退出到桌面/RikkaHub 等非白名单界面后，自动重新打开上一个允许应用并返回新界面 */
    private suspend fun reopenLastAllowedApp(controller: PhoneController): String? {
        val pkg = lastAllowedPackage ?: lastScreen?.packageName?.takeIf { it in PHONE_USE_ALLOWED_PACKAGES }
            ?: return null
        if (!controller.openApp(pkg)) return null
        waitForAppVisible(controller, pkg, OPEN_APP_WAIT_MS)
        val name = PHONE_USE_ALLOWED_APP_NAMES[pkg] ?: pkg
        return "Back left the app; reopened $name.\n" + describeCurrent(controller)
    }

    /** 轮询等待目标白名单应用稳定到前台（过渡期可能是桌面/系统界面/尚无窗口） */
    private suspend fun waitForAppVisible(
        controller: PhoneController,
        packageName: String,
        timeoutMs: Long,
    ): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            val visible = controller.visiblePackages()
            if (packageName in visible && visible.all { it in PHONE_USE_ALLOWED_PACKAGES }) return true
            if (System.currentTimeMillis() >= deadline) return false
            delay(OPEN_APP_POLL_MS)
        }
    }

    // 每次操作前都看一眼屏幕上有谁：只允许白名单应用；分屏或下拉通知栏时最上层是别的应用也会被拦下
    private suspend fun ensureOperable(controller: PhoneController) {
        ensureNotSelf()
        val visible = controller.visiblePackages()
        if (!isAllowedPackages(visible)) error(notAllowedMessage(visible))
    }

    /** 读取并描述当前界面；不在白名单里时不把界面内容交给模型 */
    private suspend fun describeCurrent(controller: PhoneController): String {
        val screen = capture(controller)
        return if (!isAllowedPackages(screen.packages)) {
            notAllowedMessage(screen.packages)
        } else {
            screen.packageName?.takeIf { it in PHONE_USE_ALLOWED_PACKAGES }?.let { lastAllowedPackage = it }
                ?: screen.packages.firstOrNull { it in PHONE_USE_ALLOWED_PACKAGES }?.let { lastAllowedPackage = it }
            describe(screen)
        }
    }

    private fun allowedInstalledApps(controller: PhoneController): List<PhoneApp> =
        controller.listApps()
            .filter { it.packageName in PHONE_USE_ALLOWED_PACKAGES }
            .sortedBy { it.packageName }

    private fun resolveAllowedApp(controller: PhoneController, query: String): PhoneApp {
        val apps = controller.listApps()
        val allowed = apps.filter { it.packageName in PHONE_USE_ALLOWED_PACKAGES }
        val resolvedPackage = phoneUseResolveAllowedPackage(query)
        val match = allowed.find { it.packageName == query }
            ?: resolvedPackage?.let { pkg -> allowed.find { it.packageName == pkg } }
            ?: allowed.find { it.label.equals(query, ignoreCase = true) }
            ?: allowed.find { it.label.contains(query, ignoreCase = true) }
        if (match != null) return match

        // 能匹配到已安装应用但不在白名单：明确告诉模型被白名单挡住
        val notAllowed = apps.find { it.packageName == query }
            ?: apps.find { it.label.equals(query, ignoreCase = true) }
            ?: apps.find { it.label.contains(query, ignoreCase = true) }
        if (notAllowed != null) {
            error("${notAllowed.label} (${notAllowed.packageName}) is not in the Phone Use allowlist. Only these apps are allowed: ${allowedAppsText()}.")
        }
        error("App not found among allowlisted apps: $query. Allowed apps: ${allowedAppsText()}.")
    }

    private suspend fun targetPoint(controller: PhoneController, params: JsonObject): Pair<Float, Float> {
        val screen = lastScreen ?: capture(controller)
        params.int("element")?.let { index ->
            val element = screen.element(index)
            return (element.left + element.right) / 2f to (element.top + element.bottom) / 2f
        }
        val x = params.number("x") ?: error("element or x,y is required")
        val y = params.number("y") ?: error("element or x,y is required")
        return screen.gridToX(x) to screen.gridToY(y)
    }
}

private fun text(text: String) = listOf(UIMessagePart.Text(text))

private fun PhoneScreen.element(index: Int): PhoneElement =
    elements.getOrNull(index) ?: error("Element $index is not in the latest element list. Observe the screen again.")

private fun PhoneScreen.gridToX(value: Double) = (value.coerceIn(0.0, GRID.toDouble()) / GRID * width).toFloat()

private fun PhoneScreen.gridToY(value: Double) = (value.coerceIn(0.0, GRID.toDouble()) / GRID * height).toFloat()

private fun PhoneScreen.appName() = when {
    packageName == null -> "unknown app"
    appLabel != null -> "$appLabel ($packageName)"
    else -> packageName
}

internal fun describe(screen: PhoneScreen): String = buildString {
    appendLine("App: ${screen.appName()}")
    if (screen.keyboardVisible) appendLine("Keyboard: visible")
    if (screen.elements.isEmpty()) {
        append("No elements found. The screen may still be loading (wait), or needs a screenshot.")
        return@buildString
    }
    appendLine("Elements as [index] type \"label\" (or #resource-id when unlabeled) flags @(x,y):")
    screen.elements.forEach { element ->
        append("[${element.index}] ${element.className}")
        if (element.label.isNotEmpty()) {
            append(" \"${element.label}\"")
        } else {
            // 没有文字的图标按钮只剩资源 ID 能说明用途；有文字时不带，省些篇幅
            element.resourceId?.let { append(" #$it") }
        }
        if (element.clickable) append(" clickable")
        if (element.editable) append(" editable")
        if (element.scrollable) append(" scrollable")
        element.checked?.let { append(if (it) " checked" else " unchecked") }
        if (element.focused) append(" focused")
        val x = (element.left + element.right) / 2 * GRID / screen.width.coerceAtLeast(1)
        val y = (element.top + element.bottom) / 2 * GRID / screen.height.coerceAtLeast(1)
        appendLine(" @($x,$y)")
    }
    if (screen.truncated) append("More elements were omitted; scroll or take a screenshot to see the rest.")
}.trimEnd()

// 模型有时把数字写成字符串，按内容解析
private fun JsonObject.string(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.number(key: String) = string(key)?.toDoubleOrNull()

private fun JsonObject.int(key: String) = number(key)?.toInt()

private fun JsonObject.boolean(key: String) = string(key)?.toBooleanStrictOrNull()
