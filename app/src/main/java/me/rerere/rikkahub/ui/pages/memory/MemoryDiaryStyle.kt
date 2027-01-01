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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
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

// ================= 纸面调色板（原版暖纸 / 白色类纸） =================

const val MEMORY_DIARY_STYLE_WARM = "warm"
const val MEMORY_DIARY_STYLE_WHITE = "white"

/** 记忆日记纸面样式调色板；暖纸/白纸共用同一套版式，只换颜色 token。 */
@Immutable
data class MemoryDiaryPalette(
    val paper: Color,
    val paperHi: Color,
    val paperLo: Color,
    val ink: Color,
    val ink2: Color,
    val ink3: Color,
    val ink4: Color,
    val rule: Color,
    val marginLine: Color,
    val accent: Color,
    val gold: Color,
    val dot: Color,
    val ribbon: Color,
    val error: Color,
    val toggleOff: Color,
    val tabText: Color,
    val tabYou: List<Color>,
    val tabTopics: List<Color>,
    val tabAreas: List<Color>,
    val tabPeople: List<Color>,
    val scriptColor: Color,
    val activeChip: Color,
    val fabStart: Color,
    val fabEnd: Color,
    val fabFg: Color,
    val fabBorder: Color,
    val toggleOnStart: Color,
    val toggleOnEnd: Color,
    val toggleBorderOn: Color,
    val toggleBorderOff: Color,
    val summaryBorder: Color,
    val summaryLabel: Color,
    val aliasBorder: Color,
    val chipBorder: Color,
    val dashedLine: Color,
    val dottedLine: Color,
    val dayRule: Color,
    val divider: Color,
    val spineStart: Color,
    val spineMid: Color,
    val pageEdgeA: Color,
    val pageEdgeB: Color,
    val pageEdgeC: Color,
    val outlineVariant: Color,
)

/** 原版：固定暖色纸墨（不随应用主题变化） */
val MemoryWarmPalette = MemoryDiaryPalette(
    paper = Color(0xFFF6EFDD),
    paperHi = Color(0xFFFBF6E9),
    paperLo = Color(0xFFE9DEC4),
    ink = Color(0xFF332B21),
    ink2 = Color(0xFF574B3A),
    ink3 = Color(0xFF8A7A63),
    ink4 = Color(0xFFB3A58A),
    rule = Color(0x267E653F),
    marginLine = Color(0x4DA6584A),
    accent = Color(0xFF7A4A30),
    gold = Color(0xFF9A7A4A),
    dot = Color(0xFF6B4D36),
    ribbon = Color(0xFF8F3C32),
    error = Color(0xFF8A3E34),
    toggleOff = Color(0x22906E48),
    tabText = Color(0xFF4F3E2B),
    tabYou = listOf(Color(0xFFE2C8AE), Color(0xFFD8BC9E)),
    tabTopics = listOf(Color(0xFFD3CDA9), Color(0xFFC7C093)),
    tabAreas = listOf(Color(0xFFC3D0C8), Color(0xFFB4C3BA)),
    tabPeople = listOf(Color(0xFFDFC0B9), Color(0xFFD3B0A7)),
    scriptColor = Color(0xFF7A4A30),
    activeChip = Color(0xFF4C3829),
    fabStart = Color(0xFF5C4432),
    fabEnd = Color(0xFF432F22),
    fabFg = Color(0xFFF5E9CD),
    fabBorder = Color(0x61C9A76B),
    toggleOnStart = Color(0xFF6A4E38),
    toggleOnEnd = Color(0xFF4C3626),
    toggleBorderOn = Color(0xFF443022),
    toggleBorderOff = Color(0x66906448),
    summaryBorder = Color(0x3D80643E),
    summaryLabel = Color(0xFF9B5546),
    aliasBorder = Color(0x80765C38),
    chipBorder = Color(0x52624C30),
    dashedLine = Color(0x598C7048),
    dottedLine = Color(0x6B695234),
    dayRule = Color(0x526E5A3C),
    divider = Color(0x4D78603C),
    spineStart = Color(0x384A3019),
    spineMid = Color(0x124A3019),
    pageEdgeA = Color(0xFFE9DFC8),
    pageEdgeB = Color(0xFFCDBF9F),
    pageEdgeC = Color(0xFFE2D6BC),
    outlineVariant = Color(0xFFD8CCB4),
)

/** 白色类纸：冷白纸底 + 浅灰蓝横线/页边线 + 蓝灰墨色 */
val MemoryWhitePalette = MemoryDiaryPalette(
    paper = Color(0xFFFBFAF8),
    paperHi = Color(0xFFFFFFFF),
    paperLo = Color(0xFFEFEEE9),
    ink = Color(0xFF2B2C2A),
    ink2 = Color(0xFF555550),
    ink3 = Color(0xFF8D8C86),
    ink4 = Color(0xFFBCBBB5),
    rule = Color(0x297A8494),
    marginLine = Color(0x5792A8BE),
    accent = Color(0xFF5C6B7D),
    gold = Color(0xFF8B95A3),
    dot = Color(0xFF7D8B9B),
    ribbon = Color(0xFF7E8794),
    error = Color(0xFF9B4B42),
    toggleOff = Color(0x218C98A8),
    tabText = Color(0xFF3F4650),
    tabYou = listOf(Color(0xFFE4E9EF), Color(0xFFD8DFE7)),
    tabTopics = listOf(Color(0xFFDDE6E2), Color(0xFFCEDBD5)),
    tabAreas = listOf(Color(0xFFDEE2EF), Color(0xFFCFD5E7)),
    tabPeople = listOf(Color(0xFFEBE0E2), Color(0xFFDFD0D4)),
    scriptColor = Color(0xFF5C6B7D),
    activeChip = Color(0xFF46525F),
    fabStart = Color(0xFF5B697B),
    fabEnd = Color(0xFF46525F),
    fabFg = Color(0xFFF7F9FB),
    fabBorder = Color(0x59FFFFFF),
    toggleOnStart = Color(0xFF66778B),
    toggleOnEnd = Color(0xFF4A586A),
    toggleBorderOn = Color(0xFF46525F),
    toggleBorderOff = Color(0x66808CA0),
    summaryBorder = Color(0x3D8C98A8),
    summaryLabel = Color(0xFF6B7A8D),
    aliasBorder = Color(0x808090A6),
    chipBorder = Color(0x52808CA0),
    dashedLine = Color(0x59828C9C),
    dottedLine = Color(0x57828C9C),
    dayRule = Color(0x52828C9C),
    divider = Color(0x4D828C9C),
    spineStart = Color(0x1F5A606A),
    spineMid = Color(0x095A606A),
    pageEdgeA = Color(0xFFF1F0EC),
    pageEdgeB = Color(0xFFD5D4CF),
    pageEdgeC = Color(0xFFE9E8E3),
    outlineVariant = Color(0xFFE3E1DB),
)

fun memoryDiaryPaletteOf(styleKey: String?): MemoryDiaryPalette =
    if (styleKey == MEMORY_DIARY_STYLE_WHITE) MemoryWhitePalette else MemoryWarmPalette

val LocalMemoryDiaryPalette = staticCompositionLocalOf { MemoryWarmPalette }

/** 当前纸面调色板（只能在 @Composable 内使用；drawBehind/Canvas 等非组合 lambda 里请先 val p = LocalMemoryDiaryPalette.current 捕获） */
val memoryPalette: MemoryDiaryPalette
    @Composable
    @ReadOnlyComposable
    get() = LocalMemoryDiaryPalette.current

private fun memoryDiaryColorScheme(p: MemoryDiaryPalette) = lightColorScheme(
    primary = p.accent,
    onPrimary = p.paperHi,
    primaryContainer = p.paperLo,
    onPrimaryContainer = p.ink,
    secondary = p.ink2,
    onSecondary = p.paperHi,
    secondaryContainer = p.paperLo,
    onSecondaryContainer = p.ink,
    tertiary = p.accent,
    onTertiary = p.paperHi,
    background = p.paper,
    onBackground = p.ink,
    surface = p.paper,
    onSurface = p.ink,
    surfaceVariant = p.paperLo,
    onSurfaceVariant = p.ink2,
    outline = p.ink3,
    outlineVariant = p.outlineVariant,
    error = p.error,
    onError = p.paperHi,
    surfaceContainerLowest = p.paperHi,
    surfaceContainerLow = p.paperHi,
    surfaceContainer = p.paper,
    surfaceContainerHigh = p.paperHi,
    surfaceContainerHighest = p.paperHi,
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
 * 记忆日记页统一外壳：按 [styleKey] 选暖纸（原版）/白色类纸调色板，切 MaterialTheme 并铺纸张渐变
 * + 左侧书脊阴影 + 右侧书页叠边；状态栏与导航栏图标切成深色。
 */
@Composable
fun MemoryDiaryFrame(
    styleKey: String = MEMORY_DIARY_STYLE_WARM,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = memoryDiaryPaletteOf(styleKey)
    CompositionLocalProvider(LocalMemoryDiaryPalette provides palette) {
        MaterialTheme(colorScheme = memoryDiaryColorScheme(palette)) {
            MemoryDiarySystemBars()
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(palette.paperHi, palette.paper, palette.paperLo)))
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    // 左侧书脊装订阴影
                    val spineWidth = 28.dp.toPx()
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(palette.spineStart, palette.spineMid, Color.Transparent),
                            startX = 0f,
                            endX = spineWidth,
                        ),
                        topLeft = Offset.Zero,
                        size = Size(spineWidth, size.height),
                    )
                    // 右侧书页叠边
                    val edgeWidth = 4.dp.toPx()
                    drawRect(
                        color = palette.pageEdgeA,
                        topLeft = Offset(size.width - edgeWidth, 0f),
                        size = Size(edgeWidth, size.height),
                    )
                    drawLine(
                        color = palette.pageEdgeB,
                        start = Offset(size.width - 3.dp.toPx(), 0f),
                        end = Offset(size.width - 3.dp.toPx(), size.height),
                        strokeWidth = 1.dp.toPx(),
                    )
                    drawLine(
                        color = palette.pageEdgeC,
                        start = Offset(size.width - 1.5.dp.toPx(), 0f),
                        end = Offset(size.width - 1.5.dp.toPx(), size.height),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
                content()
            }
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
    tint: Color = memoryPalette.ink,
) {
    val shape = CircleShape
    var m = modifier.size(34.dp)
    if (solid) {
        m = m.shadow(1.dp, shape, clip = false)
    }
    Box(
        modifier = m
            .clip(shape)
            .background(if (solid) memoryPalette.paperHi.copy(alpha = 0.72f) else Color.Transparent)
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
fun Modifier.memoryDottedLine(color: Color): Modifier = drawBehind {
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
    color: Color,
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
fun Modifier.memoryDashedDivider(color: Color): Modifier = drawBehind {
    drawLine(
        color = color,
        start = Offset(0f, size.height / 2f),
        end = Offset(size.width, size.height / 2f),
        strokeWidth = 1.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()), 0f),
    )
}

/** 在 DrawScope 里按 32sp 行网格画横线（底边对齐每行行框底部） */
fun DrawScope.drawMemoryRuleLines(linePx: Float, color: Color) {
    var y = linePx
    while (y <= size.height + 0.5f) {
        drawLine(
            color = color,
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
    color: Color = memoryPalette.gold,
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
