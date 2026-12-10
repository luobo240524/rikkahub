package me.rerere.rikkahub.data.ai.tools.local

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.applock.AppLockGrantStore
import me.rerere.rikkahub.data.applock.AppLockOwner
import me.rerere.rikkahub.data.datastore.SettingsStore

private fun packageLabel(context: Context, packageName: String): String = runCatching {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
}.getOrNull()?.takeIf { it.isNotBlank() } ?: packageName

private fun appLockSnapshot(context: Context, settings: me.rerere.rikkahub.data.datastore.Settings) = buildJsonObject {
    put("enabled", settings.appLockEnabled)
    put("pin_set", settings.appLockPinHash.isNotBlank())
    put("apps", buildJsonArray {
        settings.appLockPackages.sorted().forEach { packageName ->
            add(buildJsonObject {
                put("package", packageName)
                put("label", packageLabel(context, packageName))
                put("owner", AppLockOwner.of(settings.appLockOwners, packageName))
                val minutesLeft = AppLockGrantStore.remainingMinutes(settings.appLockGrants, packageName)
                if (minutesLeft > 0) put("unlock_minutes_left", minutesLeft)
            })
        }
    })
}

private fun packageArg(args: kotlinx.serialization.json.JsonElement): String =
    ((args as? JsonObject)?.get("package") as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

/**
 * app_lock_list:读取 App 锁名单与开关状态。
 */
internal fun buildAppLockListTool(context: Context, settingsStore: SettingsStore): Tool = Tool(
    name = "app_lock_list",
    description = "List the apps protected by the App Lock (apps that require the phone owner's PIN before " +
        "opening), plus whether App Lock is enabled and whether a PIN has been set.",
    parameters = {
        InputSchema.Obj(properties = buildJsonObject {}, required = listOf())
    },
    systemPrompt = { _, _ ->
        "app_lock_list 读取 App 锁名单：哪些应用被锁、App 锁是否启用、是否已设 PIN。" +
            "想确认某个应用是否受保护、或调整名单前先读一下。"
    },
    execute = { _ ->
        val settings = withContext(Dispatchers.IO) { settingsStore.settingsFlow.first() }
        listOf(UIMessagePart.Text(appLockSnapshot(context, settings).toString()))
    }
)

/**
 * app_lock_add:把应用加入 App 锁名单（按包名）。
 */
internal fun buildAppLockAddTool(context: Context, settingsStore: SettingsStore): Tool = Tool(
    name = "app_lock_add",
    description = "Add an installed app to the App Lock list by its Android package name " +
        "(for example com.tencent.mm). By default the app is locked as assistant-held: only you can " +
        "open it later via app_lock_unlock (the phone owner's PIN cannot unlock it). Pass owner " +
        "(user/assistant/both) to override. Returns an error if the package is not installed.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("package", buildJsonObject {
                    put("type", "string")
                    put("description", "Android package name, e.g. com.tencent.mm")
                })
                put("owner", buildJsonObject {
                    put("type", "string")
                    put("description", "Optional unlock owner: assistant (default, only TA can unlock), "
                        + "user (phone owner PIN), both. Only applied when adding")
                })
            },
            required = listOf("package"),
        )
    },
    systemPrompt = { _, _ ->
        "app_lock_add 按包名把应用加入 App 锁名单，默认「TA 保管」——只有你能用 app_lock_unlock " +
            "临时解锁（时长自定，到期强制锁上），用户 PIN 解不开；想留给用户自己解锁才传 owner=user。" +
            "包名不确定时先问，别猜；系统组件、输入法不能锁。"
    },
    execute = { args ->
        val packageName = packageArg(args)
        if (packageName.isBlank()) {
            listOf(UIMessagePart.Text("""{"ok":false,"error":"missing package"}"""))
        } else {
            val installed = runCatching {
                context.packageManager.getApplicationInfo(packageName, 0)
            }.isSuccess
            if (!installed) {
                listOf(
                    UIMessagePart.Text(
                        buildJsonObject {
                            put("ok", false)
                            put("error", "package_not_installed")
                            put("package", packageName)
                        }.toString()
                    )
                )
            } else {
                val ownerArg = ((args as? JsonObject)?.get("owner") as? JsonPrimitive)?.contentOrNull?.trim()
                val owner = ownerArg?.takeIf {
                    it == AppLockOwner.USER || it == AppLockOwner.ASSISTANT || it == AppLockOwner.BOTH
                }
                var existed = false
                val updated = withContext(Dispatchers.IO) {
                    settingsStore.update { settings ->
                        existed = packageName in settings.appLockPackages
                        val newPackages = if (existed) settings.appLockPackages
                        else settings.appLockPackages + packageName
                        // 默认 TA 保管：助手添加的应用只有 TA 能解锁；已有应用不覆盖解锁方，除非显式传 owner
                        val newOwners = when {
                            owner != null -> settings.appLockOwners + (packageName to owner)
                            !existed -> settings.appLockOwners + (packageName to AppLockOwner.ASSISTANT)
                            else -> settings.appLockOwners
                        }
                        settings.copy(appLockPackages = newPackages, appLockOwners = newOwners)
                    }
                    settingsStore.settingsFlow.first()
                }
                listOf(
                    UIMessagePart.Text(
                        buildJsonObject {
                            put("ok", true)
                            put("package", packageName)
                            put("label", packageLabel(context, packageName))
                            put("owner", AppLockOwner.of(updated.appLockOwners, packageName))
                            put("already_present", existed)
                            put("total", updated.appLockPackages.size)
                        }.toString()
                    )
                )
            }
        }
    }
)

/**
 * app_lock_remove:把应用移出 App 锁名单（按包名）。
 */
internal fun buildAppLockRemoveTool(context: Context, settingsStore: SettingsStore): Tool = Tool(
    name = "app_lock_remove",
    description = "Remove an app from the App Lock list by its Android package name. The app will open " +
        "without a PIN afterwards. Returns whether the package was in the list.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("package", buildJsonObject {
                    put("type", "string")
                    put("description", "Android package name, e.g. com.tencent.mm")
                })
            },
            required = listOf("package"),
        )
    },
    systemPrompt = { _, _ ->
        "app_lock_remove 按包名把应用移出 App 锁名单。用户说「解锁某个应用」时用它。"
    },
    execute = { args ->
        val packageName = packageArg(args)
        if (packageName.isBlank()) {
            listOf(UIMessagePart.Text("""{"ok":false,"error":"missing package"}"""))
        } else {
            var existed = false
            val updated = withContext(Dispatchers.IO) {
                settingsStore.update { settings ->
                    existed = packageName in settings.appLockPackages
                    if (existed) settings.copy(
                        appLockPackages = settings.appLockPackages - packageName,
                        appLockOwners = settings.appLockOwners - packageName,
                        appLockDefaultMinutes = settings.appLockDefaultMinutes - packageName,
                        appLockGrants = settings.appLockGrants - packageName,
                    )
                    else settings
                }
                settingsStore.settingsFlow.first()
            }
            listOf(
                UIMessagePart.Text(
                    buildJsonObject {
                        put("ok", true)
                        put("package", packageName)
                        put("was_present", existed)
                        put("total", updated.appLockPackages.size)
                    }.toString()
                )
            )
        }
    }
)

/**
 * app_lock_unlock:TA 为用户临时解锁一个应用（默认 5 分钟，时长由 TA 自定、不设上限）。
 * 只对「解锁方 = TA / 都可以」的应用生效；「我」的应用 TA 不能代开。
 */
internal fun buildAppLockUnlockTool(context: Context, settingsStore: SettingsStore): Tool = Tool(
    name = "app_lock_unlock",
    description = "Temporarily unlock a protected app for the phone owner. Only works when the app's unlock " +
        "owner is 'assistant' or 'both'; grants a window of the requested length (default 5 minutes, no " +
        "upper limit) during which the app opens without a PIN. Use only when the user explicitly asks to " +
        "open or unlock that app.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("package", buildJsonObject {
                    put("type", "string")
                    put("description", "Android package name, e.g. com.tencent.mm")
                })
                put("minutes", buildJsonObject {
                    put("type", "integer")
                    put("description", "Unlock window in minutes (defaults to the app's configured default, then 5; no upper limit)")
                })
            },
            required = listOf("package"),
        )
    },
    systemPrompt = { _, _ ->
        "app_lock_unlock 给用户临时解锁某个已锁应用（默认用该应用的 TA 默认时长，再缺省 5 分钟；" +
            "不设上限，到期强制锁上——" +
            "即使一直停留在应用里也会被立即盖回验证页）。" +
            "只有用户明确说「帮我开/解锁某个应用」时才调用；不要主动解锁，也不要把它当成绕过限制的手段。" +
            "若返回 assistant_not_authorized，说明该应用设的是「我」解锁，请让用户到 RikkaHub → App 锁 里把解锁方改成「TA」或「都可以」。"
    },
    execute = { args ->
        val packageName = packageArg(args)
        if (packageName.isBlank()) {
            listOf(UIMessagePart.Text("""{"ok":false,"error":"missing package"}"""))
        } else {
            val settings = withContext(Dispatchers.IO) { settingsStore.settingsFlow.first() }
            // 未显式传 minutes 时用该应用的 TA 默认时长，再缺省 5 分钟；不设上限
            val minutes = (((args as? JsonObject)?.get("minutes") as? JsonPrimitive)
                ?.contentOrNull?.toIntOrNull()
                ?: settings.appLockDefaultMinutes[packageName]
                ?: 5).coerceAtLeast(1)
            val response = when {
                !settings.appLockEnabled || settings.appLockPinHash.isBlank() -> buildJsonObject {
                    put("ok", false)
                    put("error", "app_lock_not_enabled")
                }
                packageName !in settings.appLockPackages -> buildJsonObject {
                    put("ok", false)
                    put("error", "not_locked")
                    put("package", packageName)
                }
                AppLockOwner.of(settings.appLockOwners, packageName) == AppLockOwner.USER -> buildJsonObject {
                    put("ok", false)
                    put("error", "assistant_not_authorized")
                    put("package", packageName)
                    put("message", "This app is set to user-only unlock; change the owner in RikkaHub App Lock settings first.")
                }
                else -> {
                    // 持久化到设置：进程被杀/重启/重启手机后解锁窗口仍然有效
                    settingsStore.update { s ->
                        s.copy(
                            appLockGrants = AppLockGrantStore.withGrant(
                                s.appLockGrants, packageName, minutes,
                            )
                        )
                    }
                    buildJsonObject {
                        put("ok", true)
                        put("package", packageName)
                        put("label", packageLabel(context, packageName))
                        put("minutes", minutes)
                        put("owner", AppLockOwner.of(settings.appLockOwners, packageName))
                    }
                }
            }
            listOf(UIMessagePart.Text(response.toString()))
        }
    }
)
