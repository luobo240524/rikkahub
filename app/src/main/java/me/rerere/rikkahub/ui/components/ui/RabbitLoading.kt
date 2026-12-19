package me.rerere.rikkahub.ui.components.ui

import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import me.rerere.rikkahub.ui.context.LocalSettings
import kotlin.math.cos
import kotlin.math.sin

/**
 * 生成中的加载指示器。
 * app 图标风格开启时画「星轨彗尾」:中心五角星 + 淡星轨圆环 + 拖着 120° 渐隐彗尾的光点绕轨旋转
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
                animation = tween(durationMillis = 1600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "sonderAngle",
        )
        val starScale by transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "sonderStarScale",
        )
        Canvas(modifier = modifier) {
            val s = size.minDimension
            if (s <= 0f) return@Canvas
            val center = Offset(size.width / 2f, size.height / 2f)
            val ringRadius = s * 0.35f
            val stroke = s * 0.067f
            val dotRadius = s * 0.083f
            // 星轨底环压淡,让彗尾成为主体
            drawCircle(
                color = color,
                radius = ringRadius,
                center = center,
                alpha = 0.2f,
                style = Stroke(width = stroke),
            )
            // 中心五角星轻微呼吸
            scale(scale = starScale, pivot = center) {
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
            }
            // 光点拖着 120° 渐隐彗尾沿星轨旋转
            val tailBrush = Brush.sweepGradient(
                240f / 360f to color.copy(alpha = 0f),
                1f to color,
                center = center,
            )
            rotate(degrees = angle, pivot = center) {
                drawArc(
                    brush = tailBrush,
                    startAngle = 240f,
                    sweepAngle = 120f,
                    useCenter = false,
                    topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                    size = Size(ringRadius * 2f, ringRadius * 2f),
                    style = Stroke(width = s * 0.095f),
                )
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
