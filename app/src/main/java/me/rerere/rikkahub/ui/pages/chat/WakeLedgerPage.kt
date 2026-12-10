package me.rerere.rikkahub.ui.pages.chat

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowLeft01
import me.rerere.hugeicons.stroke.Search01
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.service.ChatService
import me.rerere.rikkahub.service.WakeLedger
import me.rerere.rikkahub.service.WakeLedgerEntry
import me.rerere.rikkahub.service.WakeRecord
import me.rerere.rikkahub.service.WakeRegistry
import me.rerere.rikkahub.ui.components.ui.RikkaConfirmDialog
import me.rerere.rikkahub.ui.context.LocalNavController
import org.koin.androidx.compose.koinViewModel
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

/** 台账来源筛选;FAILED 跨来源只留失败条目 */
enum class WakeSourceFilter(val label: String) {
    ALL("全部"),
    SCHEDULE("事项"),
    IDLE("静默"),
    DRIVE("冲顶"),
    ACTIVITY("活动"),
    FAILED("失败");

    fun matches(e: WakeLedgerEntry): Boolean = when (this) {
        ALL -> true
        SCHEDULE -> e.src == "唤醒事项"
        IDLE -> e.src == "静默提醒"
        DRIVE -> e.src == "驱力冲顶"
        ACTIVITY -> e.src == "自主活动"
        FAILED -> e.outcome.contains("失败")
    }
}

/**
 * r437:唤醒记录台账独立页(用户拍板与唤醒任务面板分开)。
 * 所有形式的唤醒(含不进聊天的静默提醒/驱力冲顶/自主活动)全量列出,新的在前;
 * r455:新增待触发区(取消/快捷改期)与搜索/来源/失败筛选。
 */
data class WakeLedgerUiState(
    val entries: List<WakeLedgerEntry> = emptyList(),
    val pending: List<WakeRecord> = emptyList(),
    val query: String = "",
    val filter: WakeSourceFilter = WakeSourceFilter.ALL,
)

class WakeLedgerVM(
    private val ledger: WakeLedger,
    private val wakeRegistry: WakeRegistry,
    private val chatService: ChatService,
    settingsStore: SettingsStore,
) : ViewModel() {
    private val _state = MutableStateFlow(WakeLedgerUiState())
    val state: StateFlow<WakeLedgerUiState> = _state.asStateFlow()

    private val subject: String =
        settingsStore.settingsFlow.value.getCurrentAssistant().id.toString()

    init {
        refresh()
    }

    fun refresh() {
        _state.value = _state.value.copy(
            entries = ledger.list(subject),
            pending = wakeRegistry.list(assistantId = subject)
                .filter { it.status == "PENDING" || it.status == "RETRYING" }
                .sortedBy { it.fireAt },
        )
    }

    fun setQuery(query: String) {
        _state.value = _state.value.copy(query = query)
    }

    fun setFilter(filter: WakeSourceFilter) {
        _state.value = _state.value.copy(filter = filter)
    }

    /** 取消待触发任务(登记表 + WorkManager 同步,记一笔台账) */
    fun cancel(record: WakeRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            if (chatService.cancelPendingWake(record.taskKey)) refresh()
        }
    }

    /** 快捷延后:已过期任务从「现在」起算,避免改完仍然立刻触发 */
    fun defer(record: WakeRecord, minutes: Long) {
        val base = maxOf(record.fireAt, System.currentTimeMillis())
        viewModelScope.launch(Dispatchers.IO) {
            if (chatService.reschedulePendingWake(record.taskKey, base + minutes * 60_000L)) refresh()
        }
    }

    /** 明天同一时间(按 fireAt 的壁钟时分;已过期任务从今天起算,避免落到过去) */
    fun deferToTomorrow(record: WakeRecord) {
        val zoned = Instant.ofEpochMilli(record.fireAt).atZone(ZoneId.systemDefault())
        val today = LocalDate.now()
        val baseDate = if (zoned.toLocalDate().isBefore(today)) today else zoned.toLocalDate()
        val target = baseDate
            .plusDays(1)
            .atTime(zoned.hour, zoned.minute)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        viewModelScope.launch(Dispatchers.IO) {
            if (chatService.reschedulePendingWake(record.taskKey, target)) refresh()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WakeLedgerPage(
    vm: WakeLedgerVM = koinViewModel(),
) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    val fmt = remember { SimpleDateFormat("M月d日 HH:mm:ss", Locale.getDefault()) }
    var cancelTarget by remember { mutableStateOf<WakeRecord?>(null) }
    var rescheduleTarget by remember { mutableStateOf<WakeRecord?>(null) }

    val visibleEntries = remember(ui.entries, ui.query, ui.filter) {
        val q = ui.query.trim()
        ui.entries.filter { e ->
            ui.filter.matches(e) && (
                q.isBlank() ||
                    e.note.contains(q, ignoreCase = true) ||
                    e.detail.contains(q, ignoreCase = true) ||
                    e.outcome.contains(q, ignoreCase = true) ||
                    e.src.contains(q, ignoreCase = true)
                )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("唤醒台账") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(HugeIcons.ArrowLeft01, null)
                    }
                },
            )
        },
    ) { pv ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(pv)
                .padding(horizontal = 16.dp)
                .imePadding(),
        ) {
            OutlinedTextField(
                value = ui.query,
                onValueChange = vm::setQuery,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("搜索事项 / 结果") },
                leadingIcon = {
                    Icon(HugeIcons.Search01, contentDescription = null)
                },
                singleLine = true,
                shape = RoundedCornerShape(50),
            )
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                items(WakeSourceFilter.entries) { filter ->
                    FilterChip(
                        selected = ui.filter == filter,
                        onClick = { vm.setFilter(filter) },
                        label = { Text(filter.label) },
                    )
                }
            }
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (ui.pending.isNotEmpty()) {
                    item(key = "pending") {
                        PendingWakeCard(
                            pending = ui.pending,
                            onReschedule = { rescheduleTarget = it },
                            onCancel = { cancelTarget = it },
                        )
                    }
                }
                item(key = "history_head") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "历史记录 · 新的在上",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = if (visibleEntries.size == ui.entries.size) {
                                "${ui.entries.size} 条"
                            } else {
                                "${visibleEntries.size} / ${ui.entries.size} 条"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (visibleEntries.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            text = if (ui.entries.isEmpty()) {
                                "暂无记录。静默提醒、驱力冲顶、自主活动、唤醒事项触发后都会记在这里。"
                            } else {
                                "没有匹配的记录"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(visibleEntries) { e ->
                    WakeLedgerRow(e, fmt)
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    // 取消先确认(所有删除统一确认弹层)
    cancelTarget?.let { record ->
        RikkaConfirmDialog(
            show = true,
            title = "取消唤醒",
            confirmText = "取消唤醒",
            dismissText = "保留",
            onConfirm = {
                vm.cancel(record)
                cancelTarget = null
            },
            onDismiss = { cancelTarget = null },
            text = {
                Text("「${record.note.ifBlank { "这个唤醒" }}」将不再触发。")
            },
        )
    }

    // 改期弹层:快捷延后,不改事项原文
    rescheduleTarget?.let { record ->
        ModalBottomSheet(onDismissRequest = { rescheduleTarget = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
            ) {
                Text(
                    text = "改期 · ${record.note.ifBlank { "唤醒事项" }}",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "当前：${fireLabel(record.fireAt)} · ${typeLabel(record.type)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                listOf(
                    10L to "延后 10 分钟",
                    30L to "延后 30 分钟",
                    60L to "延后 1 小时",
                ).forEach { (minutes, label) ->
                    WakeSheetOption(label) {
                        vm.defer(record, minutes)
                        rescheduleTarget = null
                    }
                }
                WakeSheetOption("明天同一时间") {
                    vm.deferToTomorrow(record)
                    rescheduleTarget = null
                }
                WakeSheetOption("取消", muted = true) {
                    rescheduleTarget = null
                }
            }
        }
    }
}

/** 待触发区:每项可改期/取消 */
@Composable
private fun PendingWakeCard(
    pending: List<WakeRecord>,
    onReschedule: (WakeRecord) -> Unit,
    onCancel: (WakeRecord) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Text(
                text = "⏰ 待触发 · ${pending.size} 个",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            )
            pending.forEachIndexed { index, record ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Text("⏰", style = MaterialTheme.typography.bodyMedium)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = record.note.ifBlank { "唤醒事项" },
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = buildString {
                                append(fireLabel(record.fireAt))
                                append(" · ")
                                append(typeLabel(record.type))
                                if (record.status == "RETRYING") append(" · 重试中")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    WakeActionChip(
                        text = "改期",
                        color = MaterialTheme.colorScheme.primary,
                        background = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                        onClick = { onReschedule(record) },
                    )
                    WakeActionChip(
                        text = "取消",
                        color = MaterialTheme.colorScheme.error,
                        background = MaterialTheme.colorScheme.error.copy(alpha = 0.1f),
                        onClick = { onCancel(record) },
                    )
                }
            }
        }
    }
}

@Composable
private fun WakeActionChip(
    text: String,
    color: Color,
    background: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
        )
    }
}

@Composable
private fun WakeSheetOption(
    text: String,
    muted: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (muted) Color.Transparent
                else MaterialTheme.colorScheme.surfaceContainerHigh
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun WakeLedgerRow(e: WakeLedgerEntry, fmt: SimpleDateFormat) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = when (e.src) {
                    "唤醒事项" -> "⏰"
                    "静默提醒" -> "💤"
                    "驱力冲顶" -> "🌊"
                    "自主活动" -> "🌱"
                    else -> "🚧"
                }
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = e.src,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
                Text(
                    text = e.note.ifBlank { e.src },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = fmt.format(Date(e.t)) + if (e.detail.isNotBlank()) " · " + e.detail else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = e.outcome,
                style = MaterialTheme.typography.labelSmall,
                color = when (e.outcome) {
                    "选择聊天", "已回复", "期待开口", "已改期" -> MaterialTheme.colorScheme.primary
                    "失败重试" -> MaterialTheme.colorScheme.tertiary
                    "失败放弃", "被上限拦截", "失败" -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

/** 待触发时间人话:今天/明天 HH:mm,更远写月日 */
private fun fireLabel(fireAt: Long): String {
    val target = Instant.ofEpochMilli(fireAt).atZone(ZoneId.systemDefault())
    val today = LocalDate.now()
    val datePart = when (target.toLocalDate()) {
        today -> "今天"
        today.plusDays(1) -> "明天"
        else -> "${target.monthValue}月${target.dayOfMonth}日"
    }
    return "$datePart ${"%02d:%02d".format(target.hour, target.minute)}"
}

private fun typeLabel(type: String): String = when (type) {
    "daily" -> "每天"
    "weekly" -> "每周"
    "monthly" -> "每月"
    else -> "一次性"
}
