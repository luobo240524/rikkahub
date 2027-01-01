package me.rerere.rikkahub.ui.pages.memory

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowLeft01

@Composable
fun MemoryDiaryTopBar(
    onBack: () -> Unit,
    backDescription: String,
    modifier: Modifier = Modifier,
    rightActions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        MemoryCircleButton(
            icon = HugeIcons.ArrowLeft01,
            contentDescription = backDescription,
            onClick = onBack,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            content = rightActions,
        )
    }
}

private data class MemoryIndexTab(
    val key: String,
    val label: String,
)

private val memoryIndexTabs = listOf(
    MemoryIndexTab("you", "你"),
    MemoryIndexTab("topics", "话题"),
    MemoryIndexTab("areas", "事务"),
    MemoryIndexTab("people", "人物"),
)

private fun MemoryDiaryPalette.indexTabColors(key: String): List<Color> = when (key) {
    "you" -> tabYou
    "topics" -> tabTopics
    "areas" -> tabAreas
    else -> tabPeople
}

/** 右侧索引标签：你 / 话题 / 事务 / 人物，竖排两字，高亮当前分册 */
@Composable
fun MemoryIndexTabs(
    activeKey: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        memoryIndexTabs.forEach { tab ->
            val active = tab.key == activeKey
            val shape = RoundedCornerShape(topStart = 7.dp, bottomStart = 7.dp)
            Box(
                modifier = Modifier
                    .width(if (active) 31.dp else 27.dp)
                    .height(52.dp)
                    .shadow(2.dp, shape, clip = false)
                    .clip(shape)
                    .background(
                        if (active) {
                            Brush.verticalGradient(listOf(memoryPalette.paper, memoryPalette.paper))
                        } else {
                            Brush.verticalGradient(memoryPalette.indexTabColors(tab.key))
                        }
                    )
                    .clickable { onSelect(tab.key) },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    tab.label.forEach { char ->
                        Text(
                            text = char.toString(),
                            fontFamily = MemoryWenKai,
                            fontSize = 13.sp,
                            lineHeight = 15.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) memoryPalette.ink else memoryPalette.tabText,
                        )
                    }
                }
            }
        }
    }
}

/** 纸面手写风开关（只负责展示，点击由外层行处理） */
@Composable
fun MemoryToggle(
    checked: Boolean,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .size(width = 42.dp, height = 24.dp)
            .clip(shape)
            .background(
                if (checked) {
                    Brush.verticalGradient(listOf(memoryPalette.toggleOnStart, memoryPalette.toggleOnEnd))
                } else {
                    Brush.verticalGradient(listOf(memoryPalette.toggleOff, memoryPalette.toggleOff))
                }
            )
            .border(
                width = 1.dp,
                color = if (checked) memoryPalette.toggleBorderOn else memoryPalette.toggleBorderOff,
                shape = shape,
            ),
    ) {
        Box(
            modifier = Modifier
                .align(if (checked) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = 2.dp)
                .size(18.dp)
                .shadow(1.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(memoryPalette.paperHi, memoryPalette.paperLo)))
        )
    }
}
