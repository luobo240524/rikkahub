package me.rerere.rikkahub.ui.applock

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Lock

private val AppLockBackground = Color(0xFF1C1415)
private val AppLockKey = Color.White.copy(alpha = 0.10f)
private val AppLockAccent = Color(0xFFFFD9DD)
private val AppLockMuted = Color.White.copy(alpha = 0.62f)
private val AppLockError = Color(0xFFFF9D9D)

/**
 * 全屏验证页：覆盖在被锁应用之上。PIN 输满即校验，成功由服务撤掉悬浮层。
 * onPin 返回 null 表示通过；返回文案表示失败原因。
 */
@Composable
fun AppLockVerifyOverlay(
    appLabel: String,
    appIcon: Drawable?,
    pinLength: Int,
    biometricAvailable: Boolean,
    userPinAllowed: Boolean,
    onPin: suspend (String) -> String?,
    onBiometric: () -> Unit,
) {
    val scheme = darkColorScheme(
        primary = AppLockAccent,
        background = AppLockBackground,
        surface = AppLockBackground,
        onBackground = Color.White,
        onSurface = Color.White,
    )
    MaterialTheme(colorScheme = scheme) {
        val density = LocalDensity.current
        val iconSize = 88.dp
        val bitmap = remember(appIcon, density) {
            appIcon?.let { drawable ->
                runCatching {
                    val px = with(density) { iconSize.roundToPx() }
                    drawable.toBitmap(px, px).asImageBitmap()
                }.getOrNull()
            }
        }
        var pin by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()

        fun submit(value: String) {
            if (busy) return
            scope.launch {
                busy = true
                val message = onPin(value)
                if (message == null) {
                    pin = ""
                } else {
                    error = message
                    pin = ""
                }
                busy = false
            }
        }

        fun append(digit: String) {
            if (busy) return
            error = null
            val next = (pin + digit).take(pinLength)
            pin = next
            if (next.length == pinLength) submit(next)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF2B2022), AppLockBackground),
                    )
                ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp, vertical = 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(48.dp))
                Box(
                    modifier = Modifier
                        .size(iconSize)
                        .clip(RoundedCornerShape(26.dp))
                        .background(Color(0xFF8E4955)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Text(
                            text = appLabel.take(1),
                            fontSize = 36.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = if (userPinAllowed) "$appLabel 已锁定" else "$appLabel 由 TA 保管",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (userPinAllowed) "输入 PIN 继续" else "回 RikkaHub 找 TA 解锁",
                    fontSize = 12.sp,
                    color = AppLockMuted,
                )
                Spacer(Modifier.height(26.dp))
                if (userPinAllowed) {
                    AppLockPinDots(
                        length = pinLength,
                        filled = pin.length,
                        activeColor = AppLockAccent,
                        inactiveColor = Color.White.copy(alpha = 0.55f),
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .height(22.dp)
                            .padding(top = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = error.orEmpty(),
                            fontSize = 12.sp,
                            color = AppLockError,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    AppLockPinKeypad(
                        enabled = !busy,
                        keyColor = AppLockKey,
                        contentColor = Color.White,
                        accentColor = AppLockAccent,
                        biometricAvailable = biometricAvailable,
                        onDigit = ::append,
                        onBackspace = {
                            if (!busy) {
                                error = null
                                pin = pin.dropLast(1)
                            }
                        },
                        onBiometric = onBiometric,
                        biometricLabel = "使用指纹解锁",
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = HugeIcons.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                                tint = AppLockAccent,
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "TA 保管着这个应用的钥匙",
                                fontSize = 14.sp,
                                color = Color.White,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "解锁后 TA 设定的时限内可进，到期自动重新锁上",
                                fontSize = 12.sp,
                                color = AppLockMuted,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = HugeIcons.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = Color.White.copy(alpha = 0.4f),
                    )
                    Text(
                        text = if (userPinAllowed) {
                            "忘记 PIN？可在 RikkaHub 的 App 锁设置中重置"
                        } else {
                            "想自己解锁？到 RikkaHub → App 锁 把解锁方改回「我」"
                        },
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.4f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
