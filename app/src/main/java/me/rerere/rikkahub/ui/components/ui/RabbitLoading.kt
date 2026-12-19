package me.rerere.rikkahub.ui.components.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import me.rerere.rikkahub.ui.context.LocalSettings
import kotlin.math.cos
import kotlin.math.sin

/**
 * 生成中的加载指示器。
 * app 图标风格开启时画「星轨旋转」:中心五角星 + 星轨圆环 + 绕轨道转动的小光点
 * (与通知/灵动岛生成图标 ic_stat_sonder 同一形象);关闭时回退到默认的 ContainedLoadingIndicator。
 */
@Composable
fun RabbitLoadingIndicator(modifier: Modifier = Modifier) {
    val useAppIconStyleLoadingIndicator = LocalSettings.current.displaySetting.useAppIconStyleLoadingIndicator

    if (useAppIconStyleLoadingIndicator) {
        val color = MaterialTheme.colorScheme.primary
        val transition = rememberInfiniteTransition(label = "sonder")
        val angle by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "sonderAngle",
        )
        Canvas(modifier = modifier) {
            val s = size.minDimension
            if (s <= 0f) return@Canvas
            val center = Offset(size.width / 2f, size.height / 2f)
            val ringRadius = s * 0.35f
            val stroke = s * 0.067f
            val dotRadius = s * 0.083f
            drawCircle(
                color = color,
                radius = ringRadius,
                center = center,
                style = Stroke(width = stroke),
            )
            val starOuter = s * 0.20f
            val starInner = s * 0.085f
            val star = Path()
            for (i in 0 until 10) {
                val r = if (i % 2 == 0) starOuter else starInner
                val rad = Math.toRadians((-90 + i * 36).toDouble())
                val x = center.x + cos(rad).toFloat() * r
                val y = center.y + sin(rad).toFloat() * r
                if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
            }
            star.close()
            drawPath(star, color)
            // 小光点沿星轨转动
            rotate(degrees = angle, pivot = center) {
                drawCircle(
                    color = color,
                    radius = dotRadius,
                    center = Offset(center.x + ringRadius, center.y),
                )
            }
        }
    } else {
        ContainedLoadingIndicator(
            modifier = modifier,
        )
    }
}
