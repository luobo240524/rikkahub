package me.rerere.rikkahub.ui.pages.assistant.detail

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dokar.sonner.ToastType
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.tools.local.LocalToolOption
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.phoneuse.PhoneUseManager
import me.rerere.rikkahub.phoneuse.isPhoneUseCheckedInSystem
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.permission.PermissionInfo
import me.rerere.rikkahub.ui.components.ui.permission.PermissionManager
import me.rerere.rikkahub.ui.components.ui.permission.rememberPermissionState
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.utils.hasUsageStatsPermission
import me.rerere.rikkahub.utils.openUsageAccessSettings
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf

@Composable
fun AssistantLocalToolPage(id: String) {
    val vm: AssistantDetailVM = koinViewModel(
        parameters = {
            parametersOf(id)
        }
    )
    val assistant by vm.assistant.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Text(stringResource(R.string.assistant_page_tab_local_tools))
                },
                navigationIcon = {
                    BackButton()
                },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { innerPadding ->
        AssistantLocalToolContent(
            innerPadding = innerPadding,
            assistant = assistant,
            onUpdate = { vm.update(it) }
        )
    }
}

@Composable
private fun AssistantLocalToolContent(
    innerPadding: PaddingValues,
    assistant: Assistant,
    onUpdate: (Assistant) -> Unit
) {
    val context = LocalContext.current
    val toaster = LocalToaster.current
    val phoneUseManager: PhoneUseManager = koinInject()
    val phoneUseServiceOn = phoneUseManager.controller.collectAsStateWithLifecycle().value != null
    var phoneUseCheckedInSystem by remember { mutableStateOf(isPhoneUseCheckedInSystem(context)) }
    LifecycleResumeEffect(Unit) {
        phoneUseCheckedInSystem = isPhoneUseCheckedInSystem(context)
        onPauseOrDispose {}
    }
    val phoneUseServiceStopped = !phoneUseServiceOn && phoneUseCheckedInSystem
    val phoneUseEnableServiceText = "请在系统无障碍设置里开启「RikkaHub 手机操作」"
    val phoneUseRestartServiceText =
        "系统已停掉无障碍服务（部分机型划掉应用后会这样）：请到系统无障碍设置里关闭再重开「RikkaHub 手机操作」，并在最近任务里锁定 RikkaHub、允许自启动"
    val permissionRequiredText =
        stringResource(R.string.assistant_page_local_tools_screen_time_permission_required)

    val calendarPermissionState = rememberPermissionState(
        permissions = setOf(
            PermissionInfo(
                permission = Manifest.permission.READ_CALENDAR,
                displayName = { Text(stringResource(R.string.permission_calendar_read)) },
                usage = { Text(stringResource(R.string.permission_calendar_read_desc)) },
                required = true
            ),
            PermissionInfo(
                permission = Manifest.permission.WRITE_CALENDAR,
                displayName = { Text(stringResource(R.string.permission_calendar_write)) },
                usage = { Text(stringResource(R.string.permission_calendar_write_desc)) },
                required = true
            ),
        )
    )
    PermissionManager(permissionState = calendarPermissionState)

    fun toggleLocalTool(option: LocalToolOption, enabled: Boolean) {
        // 无障碍服务还没开时带用户去系统设置；开关照常打开，开启后即可使用
        if (enabled && option == LocalToolOption.PhoneUse && !phoneUseServiceOn) {
            toaster.show(
                message = if (phoneUseServiceStopped) phoneUseRestartServiceText else phoneUseEnableServiceText,
                type = ToastType.Warning,
            )
            runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        if (enabled && option == LocalToolOption.ScreenTime && !context.hasUsageStatsPermission()) {
            toaster.show(message = permissionRequiredText, type = ToastType.Warning)
            context.openUsageAccessSettings()
        }
        if (enabled && option == LocalToolOption.Calendar && !calendarPermissionState.allPermissionsGranted) {
            calendarPermissionState.requestPermissions()
            return
        }
        val newLocalTools = if (enabled) {
            assistant.localTools + option
        } else {
            assistant.localTools - option
        }
        onUpdate(assistant.copy(localTools = newLocalTools))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(innerPadding)
            .imePadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CardGroup {
            item(
                headlineContent = {
                    Text(stringResource(R.string.assistant_page_local_tools_javascript_engine_title))
                },
                supportingContent = {
                    Text(stringResource(R.string.assistant_page_local_tools_javascript_engine_desc))
                },
                trailingContent = {
                    Switch(
                        checked = assistant.localTools.contains(LocalToolOption.JavascriptEngine),
                        onCheckedChange = { toggleLocalTool(LocalToolOption.JavascriptEngine, it) }
                    )
                }
            )
            item(
                headlineContent = {
                    Text(stringResource(R.string.assistant_page_local_tools_time_info_title))
                },
                supportingContent = {
                    Text(stringResource(R.string.assistant_page_local_tools_time_info_desc))
                },
                trailingContent = {
                    Switch(
                        checked = assistant.localTools.contains(LocalToolOption.TimeInfo),
                        onCheckedChange = { toggleLocalTool(LocalToolOption.TimeInfo, it) }
                    )
                }
            )
            item(
                headlineContent = {
                    Text(stringResource(R.string.assistant_page_local_tools_clipboard_title))
                },
                supportingContent = {
                    Text(stringResource(R.string.assistant_page_local_tools_clipboard_desc))
                },
                trailingContent = {
                    Switch(
                        checked = assistant.localTools.contains(LocalToolOption.Clipboard),
                        onCheckedChange = { toggleLocalTool(LocalToolOption.Clipboard, it) }
                    )
                }
            )
            // 长文模式:社交/语音类工具整组收纳(勾选值保留,切回小手机模式恢复)
            if (!assistant.isLongFormMode) {
                item(
                    headlineContent = {
                        Text(stringResource(R.string.assistant_page_local_tools_tts_title))
                    },
                    supportingContent = {
                        Text(stringResource(R.string.assistant_page_local_tools_tts_desc))
                    },
                    trailingContent = {
                        Switch(
                            checked = assistant.localTools.contains(LocalToolOption.Tts),
                            onCheckedChange = { toggleLocalTool(LocalToolOption.Tts, it) }
                        )
                    }
                )
            }
            item(
                headlineContent = {
                    Text(stringResource(R.string.assistant_page_local_tools_ask_user_title))
                },
                supportingContent = {
                    Text(stringResource(R.string.assistant_page_local_tools_ask_user_desc))
                },
                trailingContent = {
                    Switch(
                        checked = assistant.localTools.contains(LocalToolOption.AskUser),
                        onCheckedChange = { toggleLocalTool(LocalToolOption.AskUser, it) }
                    )
                }
            )
            if (PhoneUseManager.isSupported) {
                item(
                    headlineContent = { Text("手机操作（Phone Use）") },
                    supportingContent = {
                        Column {
                            Text("让 TA 操作小红书、抖音、微博（输入/长按需确认）。")
                            if (assistant.localTools.contains(LocalToolOption.PhoneUse) && !phoneUseServiceOn) {
                                Text(
                                    text = if (phoneUseServiceStopped) phoneUseRestartServiceText else phoneUseEnableServiceText,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    },
                    trailingContent = {
                        Switch(
                            checked = assistant.localTools.contains(LocalToolOption.PhoneUse),
                            onCheckedChange = { toggleLocalTool(LocalToolOption.PhoneUse, it) }
                        )
                    }
                )
            }
            item(
                headlineContent = {
                    Text(stringResource(R.string.assistant_page_local_tools_screen_time_title))
                },
                supportingContent = {
                    Text(stringResource(R.string.assistant_page_local_tools_screen_time_desc))
                },
                trailingContent = {
                    Switch(
                        checked = assistant.localTools.contains(LocalToolOption.ScreenTime),
                        onCheckedChange = { toggleLocalTool(LocalToolOption.ScreenTime, it) }
                    )
                }
            )
            item(
                headlineContent = {
                    Text(stringResource(R.string.assistant_page_local_tools_calendar_title))
                },
                supportingContent = {
                    Text(stringResource(R.string.assistant_page_local_tools_calendar_desc))
                },
                trailingContent = {
                    Switch(
                        checked = assistant.localTools.contains(LocalToolOption.Calendar),
                        onCheckedChange = { toggleLocalTool(LocalToolOption.Calendar, it) }
                    )
                }
            )
            item(
                headlineContent = {
                    Text(stringResource(R.string.assistant_page_local_tools_chart_display_title))
                },
                supportingContent = {
                    Text(stringResource(R.string.assistant_page_local_tools_chart_display_desc))
                },
                trailingContent = {
                    Switch(
                        checked = assistant.localTools.contains(LocalToolOption.ChartDisplay),
                        onCheckedChange = { toggleLocalTool(LocalToolOption.ChartDisplay, it) }
                    )
                }
            )
            item(
                headlineContent = {
                    Text(stringResource(R.string.assistant_page_local_tools_send_sticker_title))
                },
                supportingContent = {
                    Text(stringResource(R.string.assistant_page_local_tools_send_sticker_desc))
                },
                trailingContent = {
                    Switch(
                        checked = assistant.localTools.contains(LocalToolOption.SendSticker),
                        onCheckedChange = { toggleLocalTool(LocalToolOption.SendSticker, it) }
                    )
                }
            )
            if (!assistant.isLongFormMode) {
                item(
                    headlineContent = { Text("语音条") },
                    supportingContent = {
                        Text("让 TA 可以发语音条给你。")
                    },
                    trailingContent = {
                        Switch(
                            checked = assistant.localTools.contains(LocalToolOption.SendVoice),
                            onCheckedChange = { toggleLocalTool(LocalToolOption.SendVoice, it) }
                        )
                    }
                )
                item(
                    headlineContent = { Text("一起听") },
                    supportingContent = {
                        Text("TA 可点歌切歌、暂停，陪你听歌。")
                    },
                    trailingContent = {
                        Switch(
                            checked = assistant.localTools.contains(LocalToolOption.MusicControl),
                            onCheckedChange = { toggleLocalTool(LocalToolOption.MusicControl, it) }
                        )
                    }
                )
                item(
                    headlineContent = { Text("共同阅读") },
                    supportingContent = {
                        Text("TA 能和你同步读书、写批注。")
                    },
                    trailingContent = {
                        Switch(
                            checked = assistant.localTools.contains(LocalToolOption.ReadTogether),
                            onCheckedChange = { toggleLocalTool(LocalToolOption.ReadTogether, it) }
                        )
                    }
                )
                if (assistant.localTools.contains(LocalToolOption.ReadTogether)) {
                    item(
                        headlineContent = { Text("共读时自动学习") },
                        supportingContent = {
                            Text("翻新章节时自动精读并记笔记。")
                        },
                        trailingContent = {
                            Switch(
                                checked = assistant.readTogetherAutoStudy,
                                onCheckedChange = { onUpdate(assistant.copy(readTogetherAutoStudy = it)) }
                            )
                        }
                    )
                }
            }
            item(
                headlineContent = { Text("纪念日") },
                supportingContent = {
                    Text("TA 能记住纪念日并在当天提起。")
                },
                trailingContent = {
                    Switch(
                        checked = assistant.localTools.contains(LocalToolOption.Anniversary),
                        onCheckedChange = { toggleLocalTool(LocalToolOption.Anniversary, it) }
                    )
                }
            )
            item(
                headlineContent = { Text("App 锁名单") },
                supportingContent = {
                    Text("TA 可管理 App 锁名单；验证仍由你完成。")
                },
                trailingContent = {
                    Switch(
                        checked = assistant.localTools.contains(LocalToolOption.AppLock),
                        onCheckedChange = { toggleLocalTool(LocalToolOption.AppLock, it) }
                    )
                }
            )
            item(
                headlineContent = { Text("定闹钟") },
                supportingContent = {
                    Text("TA 可帮你定系统闹钟（支持重复与备注）。")
                },
                trailingContent = {
                    Switch(
                        checked = assistant.localTools.contains(LocalToolOption.Alarm),
                        onCheckedChange = { toggleLocalTool(LocalToolOption.Alarm, it) }
                    )
                }
            )
            item(
                headlineContent = {
                    Text(stringResource(R.string.assistant_page_local_tools_search_messages_title))
                },
                supportingContent = {
                    Text(stringResource(R.string.assistant_page_local_tools_search_messages_desc))
                },
                trailingContent = {
                    Switch(
                        checked = assistant.localTools.contains(LocalToolOption.SearchMessages),
                        onCheckedChange = { toggleLocalTool(LocalToolOption.SearchMessages, it) }
                    )
                }
            )
            if (!assistant.isLongFormMode) {
                item(
                    headlineContent = {
                        Text(stringResource(R.string.assistant_page_local_tools_mood_checkin_title))
                    },
                    supportingContent = {
                        Text(stringResource(R.string.assistant_page_local_tools_mood_checkin_desc))
                    },
                    trailingContent = {
                        Switch(
                            checked = assistant.localTools.contains(LocalToolOption.MoodCheckin),
                            onCheckedChange = { toggleLocalTool(LocalToolOption.MoodCheckin, it) }
                        )
                    }
                )
                item(
                    headlineContent = {
                        Text(stringResource(R.string.assistant_page_local_tools_moments_title))
                    },
                    supportingContent = {
                        Text(stringResource(R.string.assistant_page_local_tools_moments_desc))
                    },
                    trailingContent = {
                        Switch(
                            checked = assistant.localTools.contains(LocalToolOption.Moments),
                            onCheckedChange = { toggleLocalTool(LocalToolOption.Moments, it) }
                        )
                    }
                )
                // 心里话四件套:回归开关门控(此前无条件注入,没开发现页工具的助手也能调,工具越权)
                item(
                    headlineContent = {
                        Text("心里话")
                    },
                    supportingContent = {
                        Text("TA 可读写、互动心里话便签墙。")
                    },
                    trailingContent = {
                        Switch(
                            checked = assistant.localTools.contains(LocalToolOption.Secrets),
                            onCheckedChange = { toggleLocalTool(LocalToolOption.Secrets, it) }
                        )
                    }
                )
            }
            if (assistant.localTools.contains(LocalToolOption.SendSticker)) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(stringResource(R.string.assistant_page_sticker_tool_limit_title))
                        OutlinedTextField(
                            value = if (assistant.stickerToolLimit == 0) "" else assistant.stickerToolLimit.toString(),
                            onValueChange = { text ->
                                val limit = text.filter { it.isDigit() }.toIntOrNull() ?: 0
                                onUpdate(assistant.copy(stickerToolLimit = limit.coerceIn(0, 200)))
                            },
                            placeholder = { Text("50") },
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            stringResource(R.string.assistant_page_sticker_tool_limit_desc),
                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}
