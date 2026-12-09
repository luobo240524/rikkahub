package me.rerere.rikkahub.ui.pages.vitals

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowLeft01
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.data.innerworld.DriveEngine
import me.rerere.rikkahub.service.AffectLedger
import me.rerere.rikkahub.service.AffectLedgerEntry
import me.rerere.rikkahub.service.AffectRecorder
import me.rerere.rikkahub.service.InnerWorldRecorder
import org.koin.androidx.compose.koinViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * r435 数值变动档案:每个值为什么变,一目了然。
 * 数据来自 AffectLedger(每助手一个 JSON 文件,新的在前)。
 * 支持按类别过滤(全部/驱力/情绪/关系)与「清零回归初始值」。
 */
data class AffectLedgerUiState(
    val subject: String = "",
    val entries: List<AffectLedgerEntry> = emptyList(),
    val filter: String = "全部", // 全部/驱力/情绪/关系
)

class AffectLedgerVM(
    private val ledger: AffectLedger,
    private val affectRecorder: AffectRecorder,
    private val innerWorldRecorder: InnerWorldRecorder,
    settingsStore: SettingsStore,
) : ViewModel() {
    private val _state = MutableStateFlow(AffectLedgerUiState())
    val state: StateFlow<AffectLedgerUiState> = _state.asStateFlow()

    private val subject: String = settingsStore.settingsFlow.value.getCurrentAssistant().id.toString()

    init {
        reload()
    }

    fun reload() {
        viewModelScope.launch {
            _state.value = _state.value.copy(subject = subject, entries = ledger.list(subject))
        }
    }

    fun setFilter(f: String) {
        _state.value = _state.value.copy(filter = f)
    }

    /** 清零回归初始值:情绪三表清空 + 11 股归 0 + 档案重开(留一条清零标记) */
    fun resetAll() {
        viewModelScope.launch {
            runCatching {
                affectRecorder.resetAll(subject)
                innerWorldRecorder.resetDrives(subject)
            }
            reload()
        }
    }
}

private val STATE_LABELS = mapOf(
    "valence" to "效价", "arousal" to "唤醒", "dominance" to "支配感",
    "mood" to "心境", "baseline" to "气质基线",
    "trust" to "信任", "intimacy" to "亲密", "debt" to "亏欠",
)

private fun keyLabel(k: String): String =
    DriveEngine.DRIVES.firstOrNull { it.key == k }?.label ?: STATE_LABELS[k] ?: k

private fun categoryOfKey(k: String): String = when (k) {
    "trust", "intimacy", "debt" -> "关系"
    in DriveEngine.DRIVES.map { it.key } -> "驱力"
    else -> "情绪"
}

private val TIME_FMT = SimpleDateFormat("M月d日 HH:mm:ss", Locale.CHINESE)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AffectLedgerPage(
    initialKey: String? = null,
    vm: AffectLedgerVM = koinViewModel(),
) {
    val ui by vm.state.collectAsStateWithLifecycle()
    var showResetDialog by remember { mutableStateOf(false) }
    val navController = me.rerere.rikkahub.ui.context.LocalNavController.current

    // 从某张卡片点进来时,预选对应类别过滤
    androidx.compose.runtime.LaunchedEffect(initialKey) {
        initialKey?.let { vm.setFilter(categoryOfKey(it)) }
    }

    val filters = listOf("全部", "驱力", "情绪", "关系")
    val initialCat = initialKey?.let { categoryOfKey(it) }
    val activeFilter = ui.filter
    val shown = ui.entries.filter { e ->
        when (activeFilter) {
            "全部" -> true
            else -> e.keys.keys.any { categoryOfKey(it) == activeFilter } ||
                (e.keys.isEmpty() && activeFilter == "全部")
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("数值变动档案") },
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
                .padding(horizontal = 16.dp),
        ) {
            // 过滤条
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                filters.forEach { f ->
                    FilterChip(
                        selected = activeFilter == f,
                        onClick = { vm.setFilter(f) },
                        label = { Text(f) },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (shown.isEmpty()) {
                Text(
                    "还没有变动记录。\n和 TA 聊几轮,或者等一段时间后回来看——\n每次结算/情绪/事件都会记在这里。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(shown) { e ->
                    LedgerEntryCard(e, highlightKey = initialKey)
                }
                item {
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = { showResetDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("清零回归初始值(驱力归 0 · 情绪/关系回基线)", color = MaterialTheme.colorScheme.error)
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("确认清零?") },
            text = {
                Text(
                    "11 股驱力全部归 0,情绪状态/事件清空,关系账本回到初始基线" +
                        "(信任 0.35 / 亲密 0.20 / 亏欠 0),变动档案清空重新记录。\n此操作不可撤销。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showResetDialog = false
                    vm.resetAll()
                }) { Text("确认清零", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun LedgerEntryCard(e: AffectLedgerEntry, highlightKey: String?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    TIME_FMT.format(Date(e.t)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    e.src,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
            e.keys.forEach { (k, ba) ->
                val delta = ba[1] - ba[0]
                val sign = if (delta >= 0) "+" else ""
                Text(
                    buildString {
                        append(keyLabel(k))
                        if (highlightKey == k) append(" ◀")
                        append("  ")
                        append(fmt100(ba[0]))
                        append(" → ")
                        append(fmt100(ba[1]))
                        append("  (")
                        append(sign)
                        append(fmt100(delta))
                        append(")")
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    color = if (highlightKey == k) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }
            if (e.note.isNotBlank()) {
                Text(
                    e.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 0..1 显示为 0-100,保留 1 位小数 */
private fun fmt100(v: Float): String = "%.1f".format(v * 100f)
