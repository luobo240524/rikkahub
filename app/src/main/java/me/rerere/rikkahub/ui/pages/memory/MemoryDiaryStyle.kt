package me.rerere.rikkahub.ui.pages.memory

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import me.rerere.rikkahub.R
import me.rerere.rikkahub.utils.getActivity

// ================= 纸面配色（固定暖色纸墨，不随应用主题变化） =================

val MemoryPaper = Color(0xFFF6EFDD)
val MemoryPaperHi = Color(0xFFFBF6E9)
val MemoryPaperLo = Color(0xFFE9DEC4)
val MemoryInk = Color(0xFF332B21)
val MemoryInk2 = Color(0xFF574B3A)
val MemoryInk3 = Color(0xFF8A7A63)
val MemoryInk4 = Color(0xFFB3A58A)
val MemoryRule = Color(0x267E653F)
val MemoryMarginLine = Color(0x4DA6584A)
val MemoryAccent = Color(0xFF7A4A30)
val MemoryGold = Color(0xFF9A7A4A)
val MemoryDot = Color(0xFF6B4D36)
val MemoryRibbon = Color(0xFF8F3C32)
val MemoryRibbonDark = Color(0xFF6D271E)
val MemoryError = Color(0xFF8A3E34)
val MemoryBorder = Color(0x52706441)
val MemoryChipBorder = Color(0x665A4A32)
val MemoryToggleOff = Color(0x22906E48)

val MemoryTabYou = listOf(Color(0xFFE2C8AE), Color(0xFFD8BC9E))
val MemoryTabTopics = listOf(Color(0xFFD3CDA9), Color(0xFFC7C093))
val MemoryTabAreas = listOf(Color(0xFFC3D0C8), Color(0xFFB4C3BA))
val MemoryTabPeople = listOf(Color(0xFFDFC0B9), Color(0xFFD3B0A7))

private val MemoryDiaryColorScheme = lightColorScheme(
    primary = MemoryAccent,
    onPrimary = MemoryPaperHi,
    primaryContainer = MemoryPaperLo,
    onPrimaryContainer = MemoryInk,
    secondary = MemoryInk2,
    onSecondary = MemoryPaperHi,
    secondaryContainer = MemoryPaperLo,
    onSecondaryContainer = MemoryInk,
    tertiary = MemoryAccent,
    onTertiary = MemoryPaperHi,
    background = MemoryPaper,
    onBackground = MemoryInk,
    surface = MemoryPaper,
    onSurface = MemoryInk,
    surfaceVariant = MemoryPaperLo,
    onSurfaceVariant = MemoryInk2,
    outline = MemoryInk3,
    outlineVariant = Color(0xFFD8CCB4),
    error = MemoryError,
    onError = MemoryPaperHi,
    surfaceContainerLowest = MemoryPaperHi,
    surfaceContainerLow = MemoryPaperHi,
    surfaceContainer = MemoryPaper,
    surfaceContainerHigh = MemoryPaperHi,
    surfaceContainerHighest = MemoryPaperHi,
    surfaceTint = Color.Transparent,
)

// ================= 字体 =================

val MemoryWenKai = FontFamily(Font(R.font.lxgw_wenkai))
val MemoryFangSong = FontFamily(Font(R.font.fz_fangsong))
val MemoryScript = FontFamily(Font(R.font.great_vibes))
val MemoryMono = FontFamily(Font(R.font.jetbrains_mono))

/** 纸页行高：分册时间线与文件正文都以 32sp 为一行网格 */
val MemoryLineHeight = 32.sp

// ================= 页面框架 =================

/**
 * 记忆日记页统一外壳：MaterialTheme 切到固定暖色纸墨配色（弹层/输入框/对话框都实底纸色），
 * 状态栏与导航栏图标切成深色，底层铺纸张渐变 + 左侧书脊阴影 + 右侧书页叠边。
 */
@Composable
fun MemoryDiaryFrame(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    MaterialTheme(colorScheme = MemoryDiaryColorScheme) {
        MemoryDiarySystemBars()
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(MemoryPaperHi, MemoryPaper, MemoryPaperLo)))
        ) {
            Canvas(Modifier.fillMaxSize()) {
                // 左侧书脊装订阴影
                val spineWidth = 28.dp.toPx()
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color(0x384A3019), Color(0x124A3019), Color.Transparent),
                        startX = 0f,
                        endX = spineWidth,
                    ),
                    topLeft = Offset.Zero,
                    size = Size(spineWidth, size.height),
                )
                // 右侧书页叠边
                val edgeWidth = 4.dp.toPx()
                drawRect(
                    color = Color(0xFFE9DFC8),
                    topLeft = Offset(size.width - edgeWidth, 0f),
                    size = Size(edgeWidth, size.height),
                )
                drawLine(
                    color = Color(0xFFCDBF9F),
                    start = Offset(size.width - 3.dp.toPx(), 0f),
                    end = Offset(size.width - 3.dp.toPx(), size.height),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = Color(0xFFE2D6BC),
                    start = Offset(size.width - 1.5.dp.toPx(), 0f),
                    end = Offset(size.width - 1.5.dp.toPx(), size.height),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            content()
        }
    }
}

/** 页面转场期间新旧记忆页会同时存在：用计数保证最后一个页面退出时才恢复系统栏原状态 */
private object MemoryDiarySystemBarOwners {
    var owners: Int = 0
    var previousLightStatusBars: Boolean? = null
    var previousLightNavigationBars: Boolean? = null
}

@Composable
private fun MemoryDiarySystemBars() {
    val view = LocalView.current
    val activity = view.context.getActivity()
    if (!view.isInEditMode && activity != null) {
        DisposableEffect(view, activity) {
            val controller = WindowCompat.getInsetsController(activity.window, view)
            if (MemoryDiarySystemBarOwners.owners == 0) {
                MemoryDiarySystemBarOwners.previousLightStatusBars = controller.isAppearanceLightStatusBars
                MemoryDiarySystemBarOwners.previousLightNavigationBars = controller.isAppearanceLightNavigationBars
            }
            MemoryDiarySystemBarOwners.owners += 1
            controller.isAppearanceLightStatusBars = true
            controller.isAppearanceLightNavigationBars = true
            onDispose {
                MemoryDiarySystemBarOwners.owners = (MemoryDiarySystemBarOwners.owners - 1).coerceAtLeast(0)
                if (MemoryDiarySystemBarOwners.owners == 0) {
                    MemoryDiarySystemBarOwners.previousLightStatusBars?.let {
                        controller.isAppearanceLightStatusBars = it
                    }
                    MemoryDiarySystemBarOwners.previousLightNavigationBars?.let {
                        controller.isAppearanceLightNavigationBars = it
                    }
                }
            }
        }
    }
}

// ================= 通用小组件 =================

/** 纸面圆形图标按钮（自绘 34dp，避开 M3 IconButton 的 48dp 最小触摸尺寸） */
@Composable
fun MemoryCircleButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    solid: Boolean = false,
    tint: Color = MemoryInk,
) {
    val shape = CircleShape
    var m = modifier.size(34.dp)
    if (solid) {
        m = m.shadow(1.dp, shape, clip = false)
    }
    Box(
        modifier = m
            .clip(shape)
            .background(if (solid) MemoryPaperHi.copy(alpha = 0.72f) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** 点状引导线（目录章节 / 分册计数之间） */
fun Modifier.memoryDottedLine(color: Color = Color(0x6B695234)): Modifier = drawBehind {
    drawLine(
        color = color,
        start = Offset(0f, size.height / 2f),
        end = Offset(size.width, size.height / 2f),
        strokeWidth = 1.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx()), 0f),
    )
}

/** 虚线圆角边框（别名标签 / 新建分册 chip） */
fun Modifier.memoryDashedBorder(
    color: Color = MemoryChipBorder,
    radius: Dp = 3.dp,
    strokeWidth: Dp = 1.dp,
): Modifier = drawBehind {
    val stroke = strokeWidth.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(stroke / 2f, stroke / 2f),
        size = Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(
            width = stroke,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()), 0f),
        ),
    )
}

/** 横向虚线分隔（设置行） */
fun Modifier.memoryDashedDivider(color: Color = Color(0x4D78603C)): Modifier = drawBehind {
    drawLine(
        color = color,
        start = Offset(0f, size.height / 2f),
        end = Offset(size.width, size.height / 2f),
        strokeWidth = 1.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()), 0f),
    )
}

/** 在 DrawScope 里按 32sp 行网格画横线（底边对齐每行行框底部） */
fun DrawScope.drawMemoryRuleLines(linePx: Float) {
    var y = linePx
    while (y <= size.height + 0.5f) {
        drawLine(
            color = MemoryRule,
            start = Offset(0f, y - 0.5f),
            end = Offset(size.width, y - 0.5f),
            strokeWidth = 1.dp.toPx(),
        )
        y += linePx
    }
}

/** 居中的菱形装饰线 */
@Composable
fun MemoryOrnamentLine(
    modifier: Modifier = Modifier,
    color: Color = MemoryGold,
) {
    Canvas(modifier.fillMaxWidth().height(7.dp)) {
        val cy = size.height / 2f
        val cx = size.width / 2f
        val gap = 8.dp.toPx()
        val diamond = 3.dp.toPx()
        drawLine(
            color = color.copy(alpha = 0.45f),
            start = Offset(0f, cy),
            end = Offset(cx - gap - diamond, cy),
            strokeWidth = 1.dp.toPx(),
        )
        drawLine(
            color = color.copy(alpha = 0.22f),
            start = Offset(cx + gap + diamond, cy),
            end = Offset(size.width, cy),
            strokeWidth = 1.dp.toPx(),
        )
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(cx, cy - diamond)
            lineTo(cx + diamond, cy)
            lineTo(cx, cy + diamond)
            lineTo(cx - diamond, cy)
            close()
        }
        drawPath(path = path, color = color.copy(alpha = 0.7f), style = Stroke(width = 1.dp.toPx()))
    }
}
