package me.rerere.rikkahub.ui.pages.memory

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.model.Assistant

@Composable
fun MemoryDiarySettingsPage(
    assistant: Assistant,
    onUpdateAssistant: (Assistant) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showIntervalDialog by remember(assistant.id) { mutableStateOf(false) }
    var intervalInput by remember(assistant.id) { mutableStateOf("") }

    Column(modifier.fillMaxSize()) {
        MemoryDiaryTopBar(
            onBack = onBack,
            backDescription = stringResource(R.string.back),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 38.dp, top = 6.dp)
        ) {
            Text(
                text = "APPENDIX",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.8.sp,
                color = MemoryGold,
            )
            Text(
                text = "本子设置",
                modifier = Modifier.padding(top = 2.dp),
                fontFamily = MemoryWenKai,
                fontSize = 31.sp,
                lineHeight = 40.sp,
                letterSpacing = 6.sp,
                color = MemoryInk,
            )
            Text(
                text = "关于这本记忆日记的开关，都在这一页",
                modifier = Modifier.padding(top = 4.dp),
                fontFamily = MemoryFangSong,
                fontSize = 11.5.sp,
                color = MemoryInk3,
            )
            MemoryOrnamentLine(Modifier.padding(top = 10.dp, bottom = 4.dp))

            MemorySwitchRow(
                title = stringResource(R.string.assistant_page_memory),
                desc = stringResource(R.string.assistant_page_memory_desc),
                checked = assistant.enableMemory,
                enabled = true,
                onToggle = { onUpdateAssistant(assistant.copy(enableMemory = it)) },
            )
            MemorySwitchRow(
                title = stringResource(R.string.assistant_page_global_memory),
                desc = stringResource(R.string.assistant_page_global_memory_desc),
                checked = assistant.useGlobalMemory,
                enabled = assistant.enableMemory,
                onToggle = { onUpdateAssistant(assistant.copy(useGlobalMemory = it)) },
            )
            MemorySwitchRow(
                title = stringResource(R.string.assistant_page_recent_chats),
                desc = stringResource(R.string.assistant_page_recent_chats_desc),
                checked = assistant.enableRecentChatsReference,
                enabled = true,
                onToggle = { onUpdateAssistant(assistant.copy(enableRecentChatsReference = it)) },
            )
            MemorySwitchRow(
                title = stringResource(R.string.assistant_page_time_reminder),
                desc = stringResource(R.string.assistant_page_time_reminder_desc),
                checked = assistant.enableTimeReminder,
                enabled = true,
                onToggle = { onUpdateAssistant(assistant.copy(enableTimeReminder = it)) },
                showDivider = assistant.enableTimeReminder,
            )
            if (assistant.enableTimeReminder) {
                MemoryValueRow(
                    title = stringResource(R.string.assistant_page_time_reminder_interval),
                    desc = stringResource(R.string.assistant_page_time_reminder_interval_desc),
                    value = stringResource(
                        R.string.assistant_page_time_reminder_interval_value,
                        assistant.timeReminderIntervalMinutes,
                    ),
                    onClick = {
                        intervalInput = assistant.timeReminderIntervalMinutes.toString()
                        showIntervalDialog = true
                    },
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp)
                    .height(20.dp)
            ) {
                Text(
                    text = "设置即时生效",
                    modifier = Modifier.align(Alignment.CenterStart),
                    fontFamily = MemoryFangSong,
                    fontSize = 10.5.sp,
                    color = MemoryInk3,
                )
                Text(
                    text = "— 8 —",
                    modifier = Modifier.align(Alignment.Center),
                    fontFamily = MemoryFangSong,
                    fontSize = 10.5.sp,
                    color = MemoryInk3,
                )
            }
        }
    }

    if (showIntervalDialog) {
        val interval = intervalInput.toIntOrNull()?.takeIf { it > 0 }
        AlertDialog(
            onDismissRequest = { showIntervalDialog = false },
            title = { Text(stringResource(R.string.assistant_page_time_reminder_interval)) },
            text = {
                OutlinedTextField(
                    value = intervalInput,
                    onValueChange = { intervalInput = it },
                    label = { Text(stringResource(R.string.assistant_page_time_reminder_interval_label)) },
                    supportingText = { Text(stringResource(R.string.assistant_page_time_reminder_interval_hint)) },
                    isError = interval == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = interval != null,
                    onClick = {
                        interval?.let {
                            onUpdateAssistant(assistant.copy(timeReminderIntervalMinutes = it))
                        }
                        showIntervalDialog = false
                    },
                ) {
                    Text(stringResource(R.string.assistant_page_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showIntervalDialog = false }) {
                    Text(stringResource(R.string.assistant_page_cancel))
                }
            },
        )
    }
}

@Composable
private fun MemorySwitchRow(
    title: String,
    desc: String,
    checked: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    showDivider: Boolean = true,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled) { onToggle(!checked) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = MemoryWenKai,
                    fontSize = 18.5.sp,
                    lineHeight = 25.sp,
                    color = MemoryInk,
                )
                Text(
                    text = desc,
                    modifier = Modifier.padding(top = 3.dp),
                    fontFamily = MemoryFangSong,
                    fontSize = 11.sp,
                    lineHeight = 18.sp,
                    color = MemoryInk3,
                )
            }
            Spacer(Modifier.width(18.dp))
            MemoryToggle(
                checked = checked,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .memoryDashedDivider()
            )
        }
    }
}

@Composable
private fun MemoryValueRow(
    title: String,
    desc: String,
    value: String,
    onClick: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = MemoryWenKai,
                    fontSize = 18.5.sp,
                    lineHeight = 25.sp,
                    color = MemoryInk,
                )
                Text(
                    text = desc,
                    modifier = Modifier.padding(top = 3.dp),
                    fontFamily = MemoryFangSong,
                    fontSize = 11.sp,
                    lineHeight = 18.sp,
                    color = MemoryInk3,
                )
            }
            Spacer(Modifier.width(18.dp))
            Row(
                modifier = Modifier.padding(top = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = value,
                    fontFamily = MemoryFangSong,
                    fontSize = 12.5.sp,
                    color = MemoryAccent,
                    maxLines = 1,
                )
                Icon(
                    imageVector = HugeIcons.ArrowRight01,
                    contentDescription = null,
                    modifier = Modifier.padding(start = 4.dp),
                    tint = MemoryInk3,
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .memoryDashedDivider()
        )
    }
}
