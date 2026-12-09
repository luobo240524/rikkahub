package me.rerere.rikkahub.ui.applock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.FingerPrint

@Composable
fun AppLockPinDots(
    length: Int,
    filled: Int,
    activeColor: Color,
    inactiveColor: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        repeat(length) { index ->
            val isFilled = index < filled
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(if (isFilled) activeColor else Color.Transparent)
                    .then(
                        if (isFilled) Modifier
                        else Modifier.border(1.5.dp, inactiveColor, CircleShape)
                    ),
            )
        }
    }
}

/**
 * 数字键盘：1-9 / 生物识别(可选) 0 删除。App 锁的悬浮验证页与设置 PIN 弹层共用。
 */
@Composable
fun AppLockPinKeypad(
    enabled: Boolean,
    keyColor: Color,
    contentColor: Color,
    accentColor: Color,
    biometricAvailable: Boolean,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onBiometric: () -> Unit,
    biometricLabel: String? = null,
    keyWidth: androidx.compose.ui.unit.Dp = 72.dp,
    keyHeight: androidx.compose.ui.unit.Dp = 56.dp,
    keyGap: androidx.compose.ui.unit.Dp = 26.dp,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
        ).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(keyGap)) {
                row.forEach { digit ->
                    PinKey(
                        enabled = enabled,
                        keyColor = keyColor,
                        keyWidth = keyWidth,
                        keyHeight = keyHeight,
                        onClick = { onDigit(digit) },
                    ) {
                        Text(digit, fontSize = 22.sp, color = contentColor)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(keyGap)) {
            if (biometricAvailable) {
                PinKey(
                    enabled = enabled,
                    keyColor = accentColor.copy(alpha = 0.14f),
                    keyWidth = keyWidth,
                    keyHeight = keyHeight,
                    onClick = onBiometric,
                ) {
                    Icon(
                        imageVector = HugeIcons.FingerPrint,
                        contentDescription = biometricLabel ?: "使用生物识别解锁",
                        modifier = Modifier.size(24.dp),
                        tint = accentColor,
                    )
                }
            } else {
                Spacer(Modifier.width(keyWidth).height(keyHeight))
            }
            PinKey(
                enabled = enabled,
                keyColor = keyColor,
                keyWidth = keyWidth,
                keyHeight = keyHeight,
                onClick = { onDigit("0") },
            ) {
                Text("0", fontSize = 22.sp, color = contentColor)
            }
            PinKey(
                enabled = enabled,
                keyColor = keyColor,
                keyWidth = keyWidth,
                keyHeight = keyHeight,
                onClick = onBackspace,
            ) {
                Icon(
                    imageVector = HugeIcons.Delete01,
                    contentDescription = "删除",
                    modifier = Modifier.size(24.dp),
                    tint = contentColor,
                )
            }
        }
        if (biometricAvailable && biometricLabel != null) {
            Text(text = biometricLabel, fontSize = 12.sp, color = contentColor.copy(alpha = 0.62f))
        }
    }
}

@Composable
private fun PinKey(
    enabled: Boolean,
    keyColor: Color,
    keyWidth: androidx.compose.ui.unit.Dp,
    keyHeight: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(keyWidth)
            .height(keyHeight)
            .clip(RoundedCornerShape(16.dp))
            .background(keyColor)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
