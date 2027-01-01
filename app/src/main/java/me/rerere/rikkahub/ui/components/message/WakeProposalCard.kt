package me.rerere.rikkahub.ui.components.message

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.service.ChatService
import me.rerere.rikkahub.service.WAKE_PROPOSAL_CONFIRMED
import me.rerere.rikkahub.service.WAKE_PROPOSAL_IGNORED
import me.rerere.rikkahub.service.WAKE_PROPOSAL_PENDING
import me.rerere.rikkahub.service.WakeProposal
import me.rerere.rikkahub.service.WakeProposalStore
import me.rerere.rikkahub.ui.context.LocalSettings
import org.koin.compose.koinInject

private enum class WakeGlyphKind { CLOCK, CHECK, INFO }

/** 轻量自绘图标：避免为界面引新图标依赖，也保持与卡片描边一致的线宽 */
@Composable
private fun WakeGlyph(
    kind: WakeGlyphKind,
    tint: Color,
    glyphSize: Dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.size(glyphSize)) {
        val w = size.width
        val h = size.height
        val strokeWidth = 1.9.dp.toPx()
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        when (kind) {
            WakeGlyphKind.CLOCK -> {
                drawCircle(
                    color = tint,
                    radius = w * 0.34f,
                    center = Offset(w / 2f, h / 2f),
                    style = stroke,
                )
                drawLine(tint, Offset(w / 2f, h * 0.30f), Offset(w / 2f, h * 0.52f), strokeWidth, StrokeCap.Round)
                drawLine(tint, Offset(w / 2f, h * 0.52f), Offset(w * 0.62f, h * 0.60f), strokeWidth, StrokeCap.Round)
            }

            WakeGlyphKind.CHECK -> {
                val path = Path().apply {
                    moveTo(w * 0.18f, h * 0.52f)
                    lineTo(w * 0.42f, h * 0.74f)
                    lineTo(w * 0.82f, h * 0.28f)
                }
                drawPath(path, color = tint, style = stroke)
            }

            WakeGlyphKind.INFO -> {
                drawCircle(
                    color = tint,
                    radius = w * 0.34f,
                    center = Offset(w / 2f, h / 2f),
                    style = stroke,
                )
                drawLine(tint, Offset(w / 2f, h * 0.46f), Offset(w / 2f, h * 0.68f), strokeWidth, StrokeCap.Round)
                drawCircle(color = tint, radius = 1.15.dp.toPx(), center = Offset(w / 2f, h * 0.32f))
            }
        }
    }
}

/**
 * r496:待确认唤醒卡片（挂在助手消息的 part 上，带 wake_proposal_id 元数据）。
 * 用户点确认才真正排程；忽略只写隐藏备注告知助手。状态由 WakeProposalStore 驱动刷新。
 */
@Composable
fun WakeProposalCard(
    proposalId: String,
    fallbackText: String,
    modifier: Modifier = Modifier,
) {
    val store: WakeProposalStore = koinInject()
    val chatService: ChatService = koinInject()
    val revision by store.revision.collectAsState()
    val proposal = remember(proposalId, revision) { store.find(proposalId) }
    if (proposal == null) {
        Text(
            text = fallbackText.ifBlank { "⏰ 待确认唤醒" },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
        return
    }
    val settings = LocalSettings.current
    val assistantName = settings.assistants
        .firstOrNull { it.id.toString() == proposal.assistantId }
        ?.name?.takeIf { it.isNotBlank() }
        ?: settings.getCurrentAssistant().name.ifBlank { "TA" }
    val scope = rememberCoroutineScope()
    var busy by remember(proposal.id) { mutableStateOf(false) }

    val pending = proposal.status == WAKE_PROPOSAL_PENDING
    val confirmed = proposal.status == WAKE_PROPOSAL_CONFIRMED
    val ignored = proposal.status == WAKE_PROPOSAL_IGNORED

    val colors = MaterialTheme.colorScheme
    val accent = when {
        confirmed -> colors.tertiary
        ignored -> colors.onSurfaceVariant
        else -> colors.primary
    }
    val accentSoft = when {
        confirmed -> colors.tertiary.copy(alpha = 0.13f)
        ignored -> colors.onSurfaceVariant.copy(alpha = 0.09f)
        else -> colors.primary.copy(alpha = 0.11f)
    }
    val title = when {
        confirmed -> "已设置唤醒"
        ignored -> "已忽略唤醒"
        else -> "待确认唤醒"
    }
    val subtitle = when {
        pending -> "${assistantName}想设置 · ${proposal.typeLabel()}"
        else -> "${proposal.typeLabel()} · $assistantName"
    }
    val badgeText = when {
        confirmed -> "已确认"
        ignored -> "已忽略"
        else -> "待确认"
    }
    val panelBg = when {
        confirmed -> colors.tertiary.copy(alpha = 0.07f)
        ignored -> colors.onSurfaceVariant.copy(alpha = 0.05f)
        else -> colors.onSurface.copy(alpha = 0.045f)
    }
    val titleColor = if (ignored) colors.onSurfaceVariant else colors.onSurface
    val scheduleColor = if (ignored) colors.onSurfaceVariant else colors.onSurface
    val noteColor = colors.onSurfaceVariant
    val noteAlpha = if (ignored) 0.78f else 1f

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainerHigh,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f)),
        shadowElevation = 1.dp,
        modifier = modifier.widthIn(max = 332.dp).fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 13.dp, bottom = 12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    WakeGlyph(
                        kind = when {
                            confirmed -> WakeGlyphKind.CHECK
                            else -> WakeGlyphKind.CLOCK
                        },
                        tint = accent,
                        glyphSize = 17.dp,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = titleColor,
                    )
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(accentSoft)
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = badgeText,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(panelBg)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WakeGlyph(
                        kind = WakeGlyphKind.CLOCK,
                        tint = if (ignored) colors.onSurfaceVariant else accent,
                        glyphSize = 15.dp,
                    )
                    Text(
                        text = proposal.scheduleLabel(),
                        fontSize = 16.5.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = scheduleColor,
                    )
                }
                Text(
                    text = proposal.note.ifBlank { "（未填写事项）" },
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = noteColor.copy(alpha = noteAlpha),
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            if (pending) {
                Row(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text(
                        text = "确认后才会生效",
                        fontSize = 11.sp,
                        color = colors.onSurfaceVariant.copy(alpha = 0.82f),
                        modifier = Modifier.weight(1f),
                    )
                    WakeActionPill(
                        text = "忽略",
                        primary = false,
                        enabled = !busy,
                        onClick = {
                            busy = true
                            scope.launch {
                                try {
                                    chatService.ignoreWakeProposal(proposal.id)
                                } finally {
                                    busy = false
                                }
                            }
                        },
                    )
                    WakeActionPill(
                        text = "确认设置",
                        primary = true,
                        enabled = !busy,
                        onClick = {
                            busy = true
                            scope.launch {
                                try {
                                    chatService.confirmWakeProposal(proposal.id)
                                } finally {
                                    busy = false
                                }
                            }
                        },
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 1.dp)
                        .height(1.dp)
                        .background(colors.onSurface.copy(alpha = 0.07f))
                )
                Row(
                    modifier = Modifier.padding(top = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    WakeGlyph(
                        kind = if (confirmed) WakeGlyphKind.CHECK else WakeGlyphKind.INFO,
                        tint = if (confirmed) accent else colors.onSurfaceVariant,
                        glyphSize = 12.dp,
                    )
                    Text(
                        text = if (confirmed) "已告知${assistantName}：已确认生效" else "已告知${assistantName}：不再重复提议",
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun WakeActionPill(
    text: String,
    primary: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(50)
    val base = if (primary) {
        Modifier
            .clip(shape)
            .background(colors.primary)
    } else {
        Modifier
            .clip(shape)
            .background(Color.Transparent)
            .border(1.dp, colors.outline.copy(alpha = 0.22f), shape)
    }
    Box(
        modifier = base
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 12.5.sp,
            lineHeight = 16.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
            color = if (primary) colors.onPrimary else colors.onSurfaceVariant,
        )
    }
}

/**
 * r496:助手回复完成后立即弹出的确认框，汇总当前会话所有待确认唤醒。
 * 确认/忽略都会经 ChatService 写隐藏备注告知助手。
 */
@Composable
fun WakeProposalDialog(
    proposals: List<WakeProposal>,
    assistantName: String,
    onConfirm: () -> Unit,
    onIgnore: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (proposals.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val showName = assistantName.ifBlank { "TA" }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 26.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = colors.surfaceContainerHigh,
                border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.5f)),
                shadowElevation = 14.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(colors.primary.copy(alpha = 0.11f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            WakeGlyph(kind = WakeGlyphKind.CLOCK, tint = colors.primary, glyphSize = 19.dp)
                        }
                        Column {
                            Text(
                                text = "${showName}想设置 ${proposals.size} 个唤醒",
                                fontSize = 17.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.onSurface,
                            )
                            Text(
                                text = "确认后才会真正开始计时",
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(colors.onSurface.copy(alpha = 0.045f))
                    ) {
                        proposals.forEachIndexed { index, p ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 7.dp)
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(colors.primary)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = p.scheduleLabel(),
                                            fontSize = 14.5.sp,
                                            lineHeight = 20.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.onSurface,
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(colors.surface.copy(alpha = 0.65f))
                                                .border(
                                                    1.dp,
                                                    colors.outlineVariant.copy(alpha = 0.55f),
                                                    RoundedCornerShape(50),
                                                )
                                                .padding(horizontal = 7.dp, vertical = 1.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = p.typeLabel(),
                                                fontSize = 10.5.sp,
                                                lineHeight = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = colors.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    Text(
                                        text = p.note.ifBlank { "（未填写事项）" },
                                        fontSize = 12.5.sp,
                                        lineHeight = 19.sp,
                                        color = colors.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                }
                            }
                            if (index < proposals.lastIndex) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(colors.onSurface.copy(alpha = 0.07f))
                                )
                            }
                        }
                    }
                    Text(
                        text = "确认或忽略都会告知${showName}结果——确认会立刻生效，忽略则不再重复提议。",
                        fontSize = 11.sp,
                        lineHeight = 17.sp,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp, bottom = 12.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        val ghostShape = RoundedCornerShape(50)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(ghostShape)
                                .background(colors.onSurface.copy(alpha = 0.06f))
                                .border(1.dp, colors.outline.copy(alpha = 0.10f), ghostShape)
                                .clickable(onClick = onIgnore),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "全部忽略",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1.4f)
                                .height(44.dp)
                                .clip(ghostShape)
                                .background(colors.primary)
                                .clickable(onClick = onConfirm),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "确认设置",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.onPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}
