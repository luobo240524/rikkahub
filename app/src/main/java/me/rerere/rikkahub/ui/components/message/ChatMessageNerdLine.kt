package me.rerere.rikkahub.ui.components.message

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.datetime.toJavaLocalDateTime
import me.rerere.ai.core.MessageRole
import me.rerere.ai.provider.Model
import me.rerere.ai.ui.UIMessage
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.ArrowUp01
import me.rerere.hugeicons.stroke.Clock02
import me.rerere.hugeicons.stroke.Download04
import me.rerere.hugeicons.stroke.Sparkles
import me.rerere.hugeicons.stroke.Upload02
import me.rerere.hugeicons.stroke.Zap
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.utils.formatNumber
import me.rerere.rikkahub.utils.toFixed
import java.time.Duration
import kotlin.math.roundToInt

/**
 * 显示消息的技术统计信息（模型/供应商、token、速度、耗时）。
 *
 * 默认折叠成一条极简摘要（模型 · 速度 · 耗时），只占一行；点一下展开完整明细，
 * 再点一下收起。每助手的 showFooterModelInfo 只决定「默认展开还是默认收起」，
 * 不再把整块完全藏掉——信息始终可看到，只是默认不占地方。
 */
@Composable
fun ChatMessageNerdLine(
    message: UIMessage,
    modifier: Modifier = Modifier,
    model: Model? = null,
    modelProviderName: String? = null,
    defaultExpanded: Boolean = false,
    color: Color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f),
) {
    val settings = LocalSettings.current.displaySetting
    if (message.role != MessageRole.ASSISTANT) return

    val usage = message.usage
    val showUsage = settings.showTokenUsage && usage != null
    val modelLabel = model?.displayName?.takeIf { it.isNotBlank() }
        ?: model?.modelId?.takeIf { it.isNotBlank() }
        ?: message.modelId?.toString()
    val fullModelLabel = modelLabel?.let { label ->
        modelProviderName?.takeIf { it.isNotBlank() }?.let { "$it · $label" } ?: label
    }
    if (fullModelLabel == null && !showUsage) return

    var expanded by remember(message.id, defaultExpanded) { mutableStateOf(defaultExpanded) }

    val duration = message.finishedAt?.let {
        Duration.between(message.createdAt.toJavaLocalDateTime(), it.toJavaLocalDateTime())
    }
    val tps = if (showUsage && duration != null && duration.toMillis() > 0) {
        usage!!.completionTokens.toFloat() / duration.toMillis() * 1000
    } else null
    val seconds = duration?.let { (it.toMillis() / 1000f).toFixed(1) }
    val cachePercent = if (showUsage && usage != null && usage.promptTokens > 0) {
        (usage.cachedTokens * 100f / usage.promptTokens).roundToInt()
    } else null
    // 折叠态只保留「模型 · 上下文 token(缓存百分比)」,不占第二行
    val compactTokens = if (showUsage && usage != null && usage.promptTokens > 0) {
        buildString {
            append(usage.promptTokens.formatNumber())
            if (usage.cachedTokens > 0 && cachePercent != null) append("(缓存${cachePercent}%)")
        }
    } else null

    if (!expanded) {
        val summary = listOfNotNull(modelLabel, compactTokens).joinToString(" · ")
        if (summary.isBlank()) return
        Row(
            modifier = modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = true }
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                imageVector = HugeIcons.Sparkles,
                contentDescription = null,
                tint = color.copy(alpha = 0.6f),
                modifier = Modifier.size(10.dp),
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.labelSmall,
                color = color.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = HugeIcons.ArrowDown01,
                contentDescription = "展开用量详情",
                tint = color.copy(alpha = 0.5f),
                modifier = Modifier.size(11.dp),
            )
        }
        return
    }

    ProvideTextStyle(MaterialTheme.typography.labelSmall.copy(color = color)) {
        CompositionLocalProvider(LocalContentColor provides color) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { expanded = false }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            ) {
                if (fullModelLabel != null) {
                    StatsItem(
                        icon = {
                            Icon(
                                imageVector = HugeIcons.Sparkles,
                                contentDescription = "Model",
                                tint = color,
                                modifier = Modifier.size(12.dp)
                            )
                        },
                        content = {
                            Text(text = fullModelLabel, maxLines = 1)
                        }
                    )
                }
                if (showUsage && usage != null) {
                    // Input tokens
                    StatsItem(
                        icon = {
                            Icon(
                                imageVector = HugeIcons.Upload02,
                                contentDescription = "Input",
                                tint = color,
                                modifier = Modifier.size(12.dp)
                            )
                        },
                        content = {
                            Text(text = "${usage.promptTokens.formatNumber()} tokens")
                            // 缓存占比(用户要求直接换算成百分比,不再显示原始 cached 数)
                            if (usage.cachedTokens > 0 && cachePercent != null) {
                                Text(text = "(缓存${cachePercent}%)")
                            }
                        }
                    )
                    // Output tokens
                    StatsItem(
                        icon = {
                            Icon(
                                imageVector = HugeIcons.Download04,
                                contentDescription = "Output",
                                tint = color,
                                modifier = Modifier.size(12.dp)
                            )
                        },
                        content = {
                            Text(text = "${usage.completionTokens.formatNumber()} tokens")
                        }
                    )
                    // TPS
                    if (tps != null) {
                        StatsItem(
                            icon = {
                                Icon(
                                    imageVector = HugeIcons.Zap,
                                    contentDescription = "Speed",
                                    tint = color,
                                    modifier = Modifier.size(12.dp)
                                )
                            },
                            content = {
                                Text(text = "${tps.toFixed(1)} tok/s")
                            }
                        )
                    }
                    if (seconds != null) {
                        StatsItem(
                            icon = {
                                Icon(
                                    imageVector = HugeIcons.Clock02,
                                    contentDescription = "Duration",
                                    tint = color,
                                    modifier = Modifier.size(12.dp)
                                )
                            },
                            content = {
                                Text(text = "${seconds}s")
                            }
                        )
                    }
                }
                Icon(
                    imageVector = HugeIcons.ArrowUp01,
                    contentDescription = "收起用量详情",
                    tint = color.copy(alpha = 0.6f),
                    modifier = Modifier.size(11.dp),
                )
            }
        }
    }
}

@Composable
fun StatsItem(
    icon: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        icon()
        content()
    }
}
