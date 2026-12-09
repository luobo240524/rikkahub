package me.rerere.rikkahub.ui.pages.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowLeft01
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.service.WakeLedger
import me.rerere.rikkahub.service.WakeLedgerEntry
import me.rerere.rikkahub.ui.context.LocalNavController
import org.koin.androidx.compose.koinViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * r437:唤醒记录台账独立页(用户拍板与唤醒任务面板分开)。
 * 所有形式的唤醒(含不进聊天的静默提醒/驱力冲顶/自主活动)全量列出,新的在前。
 */
data class WakeLedgerUiState(
    val entries: List<WakeLedgerEntry> = emptyList(),
)

class WakeLedgerVM(
    private val ledger: WakeLedger,
    settingsStore: SettingsStore,
) : ViewModel() {
    private val _state = MutableStateFlow(WakeLedgerUiState())
    val state: StateFlow<WakeLedgerUiState> = _state.asStateFlow()

    private val subject: String =
        settingsStore.settingsFlow.value.getCurrentAssistant().id.toString()

    init {
        viewModelScope.launch {
            _state.value = WakeLedgerUiState(entries = ledger.list(subject))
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
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = "所有形式的唤醒都会记在这里,包括不进聊天的;" +
                    "共 ${ui.entries.size} 条,新的在上",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            if (ui.entries.isEmpty()) {
                Text(
                    text = "暂无记录。静默提醒、驱力冲顶、自主活动、唤醒事项触发后都会记在这里。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(ui.entries, key = { it.t.toString() + it.src }) { e ->
                    WakeLedgerRow(e, fmt)
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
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
                    Spacer(Modifier.height(0.dp))
                }
                Text(
                    text = e.note.ifBlank { e.src },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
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
                    "选择聊天", "已回复", "期待开口" -> MaterialTheme.colorScheme.primary
                    "失败重试" -> MaterialTheme.colorScheme.tertiary
                    "失败放弃", "被上限拦截", "失败" -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}
