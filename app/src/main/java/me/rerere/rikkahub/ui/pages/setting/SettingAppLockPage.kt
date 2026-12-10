package me.rerere.rikkahub.ui.pages.setting

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.AlertCircle
import me.rerere.hugeicons.stroke.Check
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.Lock
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.applock.AppLockCrypto
import me.rerere.rikkahub.data.applock.AppLockOwner
import me.rerere.rikkahub.service.AppLockAccessibilityService
import me.rerere.rikkahub.ui.applock.AppLockAppIcon
import me.rerere.rikkahub.ui.applock.AppLockPinDots
import me.rerere.rikkahub.ui.applock.AppLockPinKeypad
import me.rerere.rikkahub.ui.applock.rememberAppLabel
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.switchItem
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.theme.CustomColors
import org.koin.androidx.compose.koinViewModel

/**
 * App 锁设置页：总开关、无障碍状态、PIN、已锁应用名单。
 * 只读取前台包名，不读取窗口内容；验证页由无障碍服务全屏覆盖。
 */
@Composable
fun SettingAppLockPage(vm: SettingVM = koinViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var accessibilityEnabled by remember { mutableStateOf(AppLockAccessibilityService.isEnabled(context)) }
    var showPinDialog by remember { mutableStateOf(false) }
    var enableAfterPin by remember { mutableStateOf(false) }
    var ownerDialogPackage by remember { mutableStateOf<String?>(null) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessibilityEnabled = AppLockAccessibilityService.isEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("App 锁") },
                navigationIcon = { BackButton() },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = 8.dp,
                vertical = 8.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item("enable") {
                CardGroup(modifier = Modifier.padding(horizontal = 8.dp)) {
                    switchItem(
                        checked = settings.appLockEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && settings.appLockPinHash.isBlank()) {
                                enableAfterPin = true
                                showPinDialog = true
                            } else {
                                vm.updateSettings(settings.copy(appLockEnabled = enabled))
                            }
                        },
                        headlineContent = { Text("启用 App 锁") },
                        supportingContent = {
                            Text("打开列表内的应用前先验证；只读前台包名，不读取屏幕内容")
                        },
                        leadingContent = {
                            Icon(HugeIcons.Lock, contentDescription = null)
                        },
                    )
                }
            }

            item("accessibility") {
                if (!accessibilityEnabled) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = HugeIcons.AlertCircle,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("无障碍服务未开启", fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "App 锁依赖无障碍服务识别前台应用。Android 13+ 侧载安装还需在「应用信息 → 允许受限设置」中放行，否则服务开启了也不生效。",
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                )
                                Spacer(Modifier.height(10.dp))
                                TextButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                        }
                                    },
                                ) {
                                    Text("去开启")
                                }
                            }
                        }
                    }
                } else {
                    CardGroup(modifier = Modifier.padding(horizontal = 8.dp)) {
                        item(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                }
                            },
                            headlineContent = { Text("无障碍服务已开启") },
                            supportingContent = { Text("点按可前往系统设置调整") },
                            leadingContent = {
                                Icon(HugeIcons.Check, contentDescription = null)
                            },
                        )
                    }
                }
            }

            item("verify") {
                CardGroup(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    title = { Text("验证方式") },
                ) {
                    item(
                        onClick = {
                            enableAfterPin = false
                            showPinDialog = true
                        },
                        headlineContent = { Text("PIN 码") },
                        supportingContent = {
                            Text(
                                if (settings.appLockPinHash.isBlank()) {
                                    "未设置，App 锁不会拦截任何应用"
                                } else {
                                    "已设置 · ${settings.appLockPinLength} 位数字"
                                }
                            )
                        },
                        trailingContent = {
                            Text(if (settings.appLockPinHash.isBlank()) "设置" else "修改")
                        },
                    )
                    item(
                        headlineContent = { Text("宽限期") },
                        supportingContent = { Text("验证后 30 秒内回到同一应用不再验证") },
                        trailingContent = { Text("30 秒") },
                    )
                }
            }

            item("apps") {
                CardGroup(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    title = { Text("已锁定应用 · ${settings.appLockPackages.size} 个") },
                ) {
                    settings.appLockPackages.sorted().forEach { packageName ->
                        val owner = AppLockOwner.of(settings.appLockOwners, packageName)
                        item(
                            onClick = { ownerDialogPackage = packageName },
                            headlineContent = { Text(rememberAppLabel(packageName)) },
                            supportingContent = {
                                Text(packageName, fontSize = 11.sp)
                            },
                            leadingContent = { AppLockAppIcon(packageName) },
                            trailingContent = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = AppLockOwner.label(owner),
                                        fontSize = 12.sp,
                                        color = if (owner == AppLockOwner.USER) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        },
                                    )
                                    IconButton(
                                        onClick = {
                                            vm.updateSettings(
                                                settings.copy(
                                                    appLockPackages = settings.appLockPackages - packageName,
                                                    appLockOwners = settings.appLockOwners - packageName,
                                                )
                                            )
                                        }
                                    ) {
                                        Icon(HugeIcons.Delete01, contentDescription = "移出名单")
                                    }
                                }
                            },
                        )
                    }
                    if (settings.appLockPackages.isEmpty()) {
                        item(
                            headlineContent = { Text("还没有锁定任何应用") },
                            supportingContent = { Text("点下面的「添加应用」挑一个试试") },
                        )
                    }
                    item(
                        onClick = { navController.navigate(Screen.AppLockPicker) },
                        headlineContent = { Text("添加应用") },
                        leadingContent = { Icon(HugeIcons.Add01, contentDescription = null) },
                    )
                }
            }

            item("note") {
                Text(
                    text = "只监听前台应用包名，不读取屏幕内容，也不上传数据；桌面启动器与输入法不会触发验证，分屏/画中画仍按前台应用判断。",
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }
    }

    if (showPinDialog) {
        PinSetupDialog(
            pinLength = settings.appLockPinLength.coerceIn(4, 8),
            isChanging = settings.appLockPinHash.isNotBlank(),
            onDismiss = { showPinDialog = false },
            onSave = { pin ->
                scope.launch {
                    val hash = withContext(Dispatchers.Default) { AppLockCrypto.hashPin(pin) }
                    vm.updateSettings(
                        settings.copy(
                            appLockPinHash = hash,
                            appLockPinLength = pin.length,
                            appLockEnabled = settings.appLockEnabled || enableAfterPin,
                        )
                    )
                    showPinDialog = false
                }
            },
        )
    }

    ownerDialogPackage?.let { packageName ->
        UnlockOwnerDialog(
            packageName = packageName,
            current = AppLockOwner.of(settings.appLockOwners, packageName),
            onSelect = { owner ->
                vm.updateSettings(
                    settings.copy(
                        appLockOwners = settings.appLockOwners + (packageName to owner)
                    )
                )
                ownerDialogPackage = null
            },
            onDismiss = { ownerDialogPackage = null },
        )
    }
}

@Composable
private fun UnlockOwnerDialog(
    packageName: String,
    current: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = listOf(
        AppLockOwner.USER to ("我自己解锁" to "打开时显示 PIN 键盘；TA 不能代开"),
        AppLockOwner.ASSISTANT to ("交给 TA 解锁" to "打开时提示回 RikkaHub 找 TA；TA 解锁后可在 TA 设定的时限内进入"),
        AppLockOwner.BOTH to ("我和 TA 都可以" to "PIN 与 TA 的临时解锁窗口都能进"),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("解锁方 · ${rememberAppLabel(packageName)}") },
        text = {
            Column {
                options.forEach { (value, texts) ->
                    val (title, description) = texts
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(value) }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = current == value,
                            onClick = { onSelect(value) },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, fontSize = 15.sp)
                            Text(
                                text = description,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun PinSetupDialog(
    pinLength: Int,
    isChanging: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var firstPin by remember { mutableStateOf<String?>(null) }
    var current by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    fun append(digit: String) {
        error = null
        val next = (current + digit).take(pinLength)
        current = next
        if (next.length == pinLength) {
            val first = firstPin
            if (first == null) {
                firstPin = next
                current = ""
            } else if (first == next) {
                onSave(next)
            } else {
                error = "两次输入不一致，请重新设置"
                firstPin = null
                current = ""
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when {
                    firstPin == null && isChanging -> "修改 PIN"
                    firstPin == null -> "设置 PIN"
                    else -> "再次输入 PIN"
                }
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (firstPin == null) "$pinLength 位数字，用于打开已锁应用" else "再输入一次确认",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(18.dp))
                AppLockPinDots(
                    length = pinLength,
                    filled = current.length,
                    activeColor = MaterialTheme.colorScheme.primary,
                    inactiveColor = MaterialTheme.colorScheme.outline,
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier.height(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = error.orEmpty(),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(6.dp))
                AppLockPinKeypad(
                    enabled = true,
                    keyColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    accentColor = MaterialTheme.colorScheme.primary,
                    biometricAvailable = false,
                    keyWidth = 56.dp,
                    keyHeight = 48.dp,
                    keyGap = 16.dp,
                    onDigit = ::append,
                    onBackspace = {
                        error = null
                        current = current.dropLast(1)
                    },
                    onBiometric = {},
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

