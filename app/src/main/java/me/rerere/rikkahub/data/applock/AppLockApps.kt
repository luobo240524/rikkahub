package me.rerere.rikkahub.data.applock

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.provider.Settings
import java.text.Collator
import java.util.Locale

data class LockableApp(
    val packageName: String,
    val label: String,
    val icon: Drawable?,
)

/** 只列出可从桌面启动的应用（系统组件、输入法不在列表里）。 */
fun loadLockableApps(context: Context): List<LockableApp> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val collator = Collator.getInstance(Locale.CHINA)
    return pm.queryIntentActivities(intent, 0)
        .asSequence()
        .mapNotNull { resolveInfo ->
            val activityInfo = resolveInfo.activityInfo ?: return@mapNotNull null
            val packageName = activityInfo.packageName ?: return@mapNotNull null
            if (packageName == context.packageName) return@mapNotNull null
            LockableApp(
                packageName = packageName,
                label = resolveInfo.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() }
                    ?: packageName,
                icon = runCatching { resolveInfo.loadIcon(pm) }.getOrNull(),
            )
        }
        .distinctBy { it.packageName }
        .sortedWith(compareBy(collator) { it.label })
        .toList()
}

/**
 * 不该触发 App 锁的包：自身、系统 UI、桌面启动器、当前输入法。
 * 这些窗口出现在已锁应用上方时（下拉通知、输入法）不改变锁定状态。
 */
fun isAppLockExemptPackage(context: Context, packageName: String?): Boolean {
    if (packageName.isNullOrBlank()) return true
    if (packageName == context.packageName) return true
    if (packageName == "android" || packageName == "com.android.systemui") return true
    // 系统权限/安装弹窗：盖在已解锁应用上时不应把它当成切换应用
    if (packageName.startsWith("com.android.permissioncontroller") ||
        packageName.startsWith("com.google.android.permissioncontroller") ||
        packageName == "com.android.packageinstaller" ||
        packageName == "com.google.android.packageinstaller"
    ) {
        return true
    }
    if (packageName in launcherPackages(context)) return true
    if (packageName == currentInputMethodPackage(context)) return true
    return false
}

private fun launcherPackages(context: Context): Set<String> {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    return context.packageManager.queryIntentActivities(intent, 0)
        .mapNotNull { it.activityInfo?.packageName }
        .toSet()
}

fun isLauncherPackage(context: Context, packageName: String?): Boolean {
    if (packageName.isNullOrBlank()) return false
    return packageName in launcherPackages(context)
}

private fun currentInputMethodPackage(context: Context): String? {
    val id = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.DEFAULT_INPUT_METHOD,
    ) ?: return null
    return id.substringBefore('/').takeIf { it.isNotBlank() }
}
