package me.rerere.rikkahub.ui.components.message

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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

    val primary = MaterialTheme.colorScheme.primary
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val containerColor = when {
        confirmed -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.50f)
        ignored -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val borderColor = when {
        confirmed -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f)
        ignored -> onSurfaceVariant.copy(alpha = 0.14f)
        else -> primary.copy(alpha = 0.22f)
    }
    val iconBg = when {
        confirmed -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f)
        ignored -> onSurfaceVariant.copy(alpha = 0.12f)
        else -> primary.copy(alpha = 0.12f)
    }
    val titleColor = when {
        confirmed -> MaterialTheme.colorScheme.tertiary
        ignored -> onSurfaceVariant
        else -> primary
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
        else -> "未生效"
    }
    val badgeBg = when {
        confirmed -> MaterialTheme.colorScheme.tertiaryContainer
        ignored -> onSurfaceVariant.copy(alpha = 0.10f)
        else -> primary.copy(alpha = 0.10f)
    }
    val badgeFg = when {
        confirmed -> MaterialTheme.colorScheme.onTertiaryContainer
        ignored -> onSurfaceVariant
        else -> primary
    }
    val bodyBg = when {
        confirmed -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.30f)
        ignored -> onSurfaceVariant.copy(alpha = 0.06f)
        else -> primary.copy(alpha = 0.06f)
    }
    val bodyBorder = when {
        confirmed -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f)
        ignored -> onSurfaceVariant.copy(alpha = 0.10f)
        else -> primary.copy(alpha = 0.12f)
    }
    val textColor = if (ignored) onSurfaceVariant else MaterialTheme.colorScheme.onSurface

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.widthIn(max = 320.dp).fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(iconBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (confirmed) "✓" else "⏰",
                        fontSize = 14.sp,
                        color = titleColor,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = titleColor,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeBg,
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = bodyBg,
                border = BorderStroke(1.dp, bodyBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Text(
                        text = proposal.scheduleLabel(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = textColor,
                    )
                    Text(
                        text = "事项：${proposal.note.ifBlank { "（未填写事项）" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ignored) onSurfaceVariant else onSurfaceVariant.copy(alpha = 0.9f),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (pending) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text(
                        text = "确认后才会生效",
                        style = MaterialTheme.typography.labelSmall,
                        color = onSurfaceVariant.copy(alpha = 0.75f),
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(primary.copy(alpha = 0.10f))
                            .clickable(enabled = !busy) {
                                busy = true
                                scope.launch {
                                    try {
                                        chatService.ignoreWakeProposal(proposal.id)
                                    } finally {
                                        busy = false
                                    }
                                }
                            }
                            .padding(horizontal = 13.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "忽略",
                            style = MaterialTheme.typography.labelMedium,
                            color = onSurfaceVariant,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(primary)
                            .clickable(enabled = !busy) {
                                busy = true
                                scope.launch {
                                    try {
                                        chatService.confirmWakeProposal(proposal.id)
                                    } finally {
                                        busy = false
                                    }
                                }
                            }
                            .padding(horizontal = 13.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "确认设置",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            } else {
                Text(
                    text = if (confirmed) "已告诉${assistantName}已确认生效" else "已告诉${assistantName}不再重复提议",
                    style = MaterialTheme.typography.labelSmall,
                    color = onSurfaceVariant.copy(alpha = 0.82f),
                )
            }
        }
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
    val primary = MaterialTheme.colorScheme.primary
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val showName = assistantName.ifBlank { "TA" }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 16.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("⏰", fontSize = 18.sp)
                        }
                        Column {
                            Text(
                                text = "${showName}想设置 ${proposals.size} 个唤醒",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "确认后才会真正开始计时",
                                style = MaterialTheme.typography.bodySmall,
                                color = onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = "看看下面这些安排，没问题再点确认；不想让 TA 定的话点「全部忽略」就好。",
                        style = MaterialTheme.typography.bodySmall,
                        color = onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp, bottom = 10.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        proposals.forEach { p ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = primary.copy(alpha = 0.06f),
                                border = BorderStroke(1.dp, primary.copy(alpha = 0.10f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 5.dp)
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(primary),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${p.scheduleLabel()} · ${p.typeLabel()}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "事项：${p.note.ifBlank { "（未填写事项）" }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = onSurfaceVariant,
                                            modifier = Modifier.padding(top = 2.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Text(
                        text = "点确认和忽略都会告诉${showName}结果——确认会告知已生效，忽略会告知不再重复提议。",
                        style = MaterialTheme.typography.labelSmall,
                        color = onSurfaceVariant.copy(alpha = 0.8f),
                        modifier = Modifier.padding(top = 11.dp, bottom = 12.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(21.dp))
                                .background(primary.copy(alpha = 0.10f))
                                .clickable(onClick = onIgnore),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "全部忽略",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1.45f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(21.dp))
                                .background(primary)
                                .clickable(onClick = onConfirm),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "确认设置",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}
