package me.rerere.rikkahub.ui.pages.assistant.detail

import android.text.format.DateUtils
import android.widget.Toast
import androidx.annotation.StringRes
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.Brain02
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.Folder01
import me.rerere.hugeicons.stroke.FolderAdd
import me.rerere.hugeicons.stroke.Settings03
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.MemoryFile
import me.rerere.rikkahub.data.model.MemoryFolder
import me.rerere.rikkahub.data.model.memoryTitleOf
import me.rerere.rikkahub.data.repository.MemoryWriteResult
import kotlinx.coroutines.launch
import me.rerere.rikkahub.ui.components.ai.ExtensionEmptyState
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.FastScrollbar
import me.rerere.rikkahub.ui.components.ui.ItemAction
import me.rerere.rikkahub.ui.components.ui.ItemActionMenu
import me.rerere.rikkahub.ui.components.ui.PagerTab
import me.rerere.rikkahub.ui.components.ui.PagerTabs
import me.rerere.rikkahub.ui.components.ui.switchItem
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.components.ui.RikkaConfirmDialog
import me.rerere.rikkahub.ui.theme.CustomColors
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

// 记忆文件放第一页
private enum class MemoryTab(
    override val icon: ImageVector,
    @param:StringRes private val labelRes: Int,
) : PagerTab {
    FILES(HugeIcons.Brain02, R.string.assistant_page_manage_memory_title),
    SETTINGS(HugeIcons.Settings03, R.string.settings);

    override val label: String
        @Composable get() = stringResource(labelRes)
}

@Composable
fun AssistantMemoryPage(id: String) {
    val vm: AssistantDetailVM = koinViewModel(
        parameters = {
            parametersOf(id)
        }
    )
    val assistant by vm.assistant.collectAsStateWithLifecycle()
    val memories by vm.memories.collectAsStateWithLifecycle()
    val folders by vm.memoryFolders.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val pagerState = rememberPagerState { MemoryTab.entries.size }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var showAddMenu by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Text(stringResource(R.string.assistant_page_tab_memory))
                },
                navigationIcon = {
                    BackButton()
                },
                actions = {
                    if (MemoryTab.entries[pagerState.currentPage] == MemoryTab.FILES) {
                        Box {
                            IconButton(onClick = { showAddMenu = true }) {
                                Icon(HugeIcons.Add01, contentDescription = stringResource(R.string.add))
                            }
                            DropdownMenu(
                                expanded = showAddMenu,
                                onDismissRequest = { showAddMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.memory_file_page_new)) },
                                    leadingIcon = {
                                        Icon(HugeIcons.Add01, contentDescription = null, modifier = Modifier.size(20.dp))
                                    },
                                    onClick = {
                                        showAddMenu = false
                                        navController.navigate(Screen.MemoryFile(vm.memoryId, null))
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.memory_folder_new)) },
                                    leadingIcon = {
                                        Icon(HugeIcons.FolderAdd, contentDescription = null, modifier = Modifier.size(20.dp))
                                    },
                                    onClick = {
                                        showAddMenu = false
                                        newFolderName = ""
                                        showNewFolderDialog = true
                                    },
                                )
                            }
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PagerTabs(
                pagerState = pagerState,
                tabs = MemoryTab.entries,
                modifier = Modifier.padding(bottom = 4.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
            )

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { page ->
                when (MemoryTab.entries[page]) {
                    MemoryTab.FILES -> MemoryFilesTab(
                        memories = memories,
                        folders = folders,
                        memoryEnabled = assistant.enableMemory,
                        onOpenMemory = { path -> navController.navigate(Screen.MemoryFile(vm.memoryId, path)) },
                        onDeleteMemory = { vm.deleteMemory(it) },
                        onMoveMemory = { memory, folder ->
                            scope.launch {
                                when (val result = vm.moveMemoryIntoFolder(memory, folder.path)) {
                                    is MemoryWriteResult.Success ->
                                        Toast.makeText(context, R.string.memory_move_success, Toast.LENGTH_SHORT).show()

                                    is MemoryWriteResult.Conflict ->
                                        Toast.makeText(context, R.string.memory_move_conflict, Toast.LENGTH_SHORT).show()

                                    is MemoryWriteResult.Rejected ->
                                        Toast.makeText(context, result.reason, Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onDeleteFolder = { folder ->
                            vm.deleteMemoryFolder(folder) { ok ->
                                Toast.makeText(
                                    context,
                                    if (ok) R.string.memory_folder_deleted else R.string.memory_folder_not_empty,
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                        onNewFolderRequest = {
                            newFolderName = ""
                            showNewFolderDialog = true
                        },
                        onOpenSettings = {
                            scope.launch { pagerState.animateScrollToPage(MemoryTab.SETTINGS.ordinal) }
                        },
                    )

                    MemoryTab.SETTINGS -> MemorySettingsTab(
                        assistant = assistant,
                        onUpdateAssistant = { vm.update(it) },
                    )
                }
            }
        }
    }

    if (showNewFolderDialog) {
        val slug = memoryFolderSlug(newFolderName)
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text(stringResource(R.string.memory_folder_new)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextField(
                        value = newFolderName,
                        onValueChange = { newFolderName = it },
                        label = { Text(stringResource(R.string.memory_folder_name)) },
                        placeholder = { Text(stringResource(R.string.memory_folder_name_hint)) },
                        singleLine = true,
                    )
                    if (slug.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.memory_folder_path_hint, slug),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = slug.isNotBlank(),
                    onClick = {
                        showNewFolderDialog = false
                        vm.createMemoryFolder("/topics/$slug", newFolderName.trim()) { ok ->
                            if (!ok) {
                                Toast.makeText(context, R.string.memory_folder_name_hint, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                ) {
                    Text(stringResource(R.string.confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

/** 文件夹名 → 路径 slug:中文原样保留,空白/路径分隔符换连字符 */
private fun memoryFolderSlug(raw: String): String =
    raw.trim()
        .replace(Regex("[/\\\\:*?\"<>|\\s]+"), "-")
        .trim('-')

@Composable
private fun MemorySettingsTab(
    assistant: Assistant,
    onUpdateAssistant: (Assistant) -> Unit,
) {
    var showTimeReminderIntervalDialog by remember(assistant.id) { mutableStateOf(false) }
    var timeReminderIntervalInput by remember(assistant.id) { mutableStateOf("") }

    if (showTimeReminderIntervalDialog) {
        val interval = timeReminderIntervalInput.toIntOrNull()?.takeIf { it > 0 }
        AlertDialog(
            onDismissRequest = { showTimeReminderIntervalDialog = false },
            title = { Text(stringResource(R.string.assistant_page_time_reminder_interval)) },
            text = {
                TextField(
                    value = timeReminderIntervalInput,
                    onValueChange = { timeReminderIntervalInput = it },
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
                        showTimeReminderIntervalDialog = false
                    },
                ) {
                    Text(stringResource(R.string.assistant_page_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimeReminderIntervalDialog = false }) {
                    Text(stringResource(R.string.assistant_page_cancel))
                }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CardGroup {
            switchItem(
                checked = assistant.enableMemory,
                onCheckedChange = {
                    onUpdateAssistant(
                        assistant.copy(
                            enableMemory = it
                        )
                    )
                },
                supportingContent = { Text(stringResource(R.string.assistant_page_memory_desc)) },
                headlineContent = { Text(stringResource(R.string.assistant_page_memory)) },
            )
            switchItem(
                checked = assistant.useGlobalMemory,
                onCheckedChange = {
                    onUpdateAssistant(
                        assistant.copy(
                            useGlobalMemory = it
                        )
                    )
                },
                enabled = assistant.enableMemory,
                supportingContent = { Text(stringResource(R.string.assistant_page_global_memory_desc)) },
                headlineContent = { Text(stringResource(R.string.assistant_page_global_memory)) },
            )
            switchItem(
                checked = assistant.enableRecentChatsReference,
                onCheckedChange = {
                    onUpdateAssistant(
                        assistant.copy(
                            enableRecentChatsReference = it
                        )
                    )
                },
                supportingContent = { Text(stringResource(R.string.assistant_page_recent_chats_desc)) },
                headlineContent = { Text(stringResource(R.string.assistant_page_recent_chats)) },
            )
        }

        CardGroup {
            switchItem(
                checked = assistant.enableTimeReminder,
                onCheckedChange = {
                    onUpdateAssistant(
                        assistant.copy(
                            enableTimeReminder = it
                        )
                    )
                },
                supportingContent = { Text(stringResource(R.string.assistant_page_time_reminder_desc)) },
                headlineContent = { Text(stringResource(R.string.assistant_page_time_reminder)) },
            )
            if (assistant.enableTimeReminder) {
                item(
                    headlineContent = { Text(stringResource(R.string.assistant_page_time_reminder_interval)) },
                    supportingContent = { Text(stringResource(R.string.assistant_page_time_reminder_interval_desc)) },
                    trailingContent = {
                        Text(
                            text = stringResource(
                                R.string.assistant_page_time_reminder_interval_value,
                                assistant.timeReminderIntervalMinutes
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    },
                    onClick = {
                        timeReminderIntervalInput = assistant.timeReminderIntervalMinutes.toString()
                        showTimeReminderIntervalDialog = true
                    },
                )
            }
        }
    }
}

private data class MemoryGroup(
    val directory: String,
    val folder: MemoryFolder?,
    val files: List<MemoryFile>,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MemoryFilesTab(
    memories: List<MemoryFile>,
    folders: List<MemoryFolder>,
    memoryEnabled: Boolean,
    onOpenMemory: (path: String) -> Unit,
    onDeleteMemory: (MemoryFile) -> Unit,
    onMoveMemory: (MemoryFile, MemoryFolder) -> Unit,
    onDeleteFolder: (MemoryFolder) -> Unit,
    onNewFolderRequest: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var pendingDeleteMemory by remember { mutableStateOf<MemoryFile?>(null) }
    var pendingDeleteFolder by remember { mutableStateOf<MemoryFolder?>(null) }
    var pendingMoveMemory by remember { mutableStateOf<MemoryFile?>(null) }
    // 话题文件夹默认收起,只显示文件夹名+文件数;点标题行展开
    var expandedFolders by remember { mutableStateOf(setOf<String>()) }
    val moveSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // /topics 下的文件夹 = 显式文件夹表 ∪ 文件路径派生目录;其余目录仍按原 groupByDirectory
    val topicFolders = remember(memories, folders) {
        val byPath = folders.associateBy { it.path }
        val derived = memories.map { it.directory }.filter { it.startsWith("/topics/") }
        (folders.map { it.path } + derived).distinct()
            .map { byPath[it] ?: MemoryFolder(path = it) }
            .sortedWith(compareBy({ it.sortOrder }, { it.path }))
    }
    val groups = remember(memories, folders, topicFolders) {
        val byDir = memories.groupBy { it.directory }
        val result = mutableListOf<MemoryGroup>()
        fun add(directory: String, folder: MemoryFolder? = null) {
            result += MemoryGroup(directory, folder, byDir[directory].orEmpty())
        }
        add("/")
        add("/topics")
        topicFolders.forEach { add(it.path, it) }
        add("/areas")
        add("/people")
        byDir.keys
            .filter {
                it != "/" && it != "/topics" && it != "/areas" && it != "/people" &&
                    !it.startsWith("/topics/")
            }
            .sorted()
            .forEach { add(it) }
        result.filter { it.folder != null || it.files.isNotEmpty() }
    }

    // 空列表不滚动，占位才能在剩余空间里居中
    if (groups.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                ExtensionEmptyState(
                    message = listOf(
                        stringResource(R.string.assistant_page_memory_empty),
                        stringResource(
                            if (memoryEnabled) {
                                R.string.assistant_page_memory_empty_hint
                            } else {
                                R.string.assistant_page_memory_empty_disabled_hint
                            }
                        ),
                    ).joinToString("\n"),
                    buttonText = stringResource(R.string.settings).takeIf { !memoryEnabled },
                    onAction = onOpenSettings.takeIf { !memoryEnabled },
                )
            }
        }
        return
    }

    val scrollState = rememberScrollState()
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            groups.fastForEach { group ->
                val folder = group.folder
                val expanded = folder == null || folder.path in expandedFolders
                CardGroup(
                    title = {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (folder != null) {
                                        Modifier.clickable {
                                            expandedFolders = if (expanded) {
                                                expandedFolders - folder.path
                                            } else {
                                                expandedFolders + folder.path
                                            }
                                        }
                                    } else Modifier
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (folder != null) {
                                Icon(
                                    imageVector = if (expanded) HugeIcons.ArrowDown01 else HugeIcons.ArrowRight01,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                if (folder != null) folder.displayTitle
                                else memorySectionTitle(group.directory)
                            )
                            if (folder != null) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = group.files.size.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline,
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = { pendingDeleteFolder = folder },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        HugeIcons.Delete01,
                                        contentDescription = stringResource(R.string.delete),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    },
                ) {
                    if (!expanded) return@CardGroup
                    if (group.files.isEmpty()) {
                        item(
                            leadingContent = { Icon(HugeIcons.Folder01, contentDescription = null) },
                            headlineContent = { Text(stringResource(R.string.memory_folder_empty)) },
                            supportingContent = { Text(stringResource(R.string.memory_folder_empty_hint)) },
                        )
                    }
                    group.files.fastForEach { memory ->
                        item(
                            onClick = { onOpenMemory(memory.path) },
                            trailingContent = {
                                ItemActionMenu(
                                    actions = buildList {
                                        if (topicFolders.isNotEmpty() &&
                                            (memory.directory == "/topics" || memory.directory.startsWith("/topics/"))
                                        ) {
                                            add(
                                                ItemAction(
                                                    text = stringResource(R.string.memory_move_to_folder),
                                                    icon = HugeIcons.Folder01,
                                                    onClick = { pendingMoveMemory = memory },
                                                )
                                            )
                                        }
                                        add(
                                            ItemAction(
                                                text = stringResource(R.string.delete),
                                                icon = HugeIcons.Delete01,
                                                destructive = true,
                                                onClick = { pendingDeleteMemory = memory },
                                            )
                                        )
                                    }
                                )
                            },
                            headlineContent = {
                                Text(
                                    text = memory.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            supportingContent = {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    if (memory.description.isNotEmpty()) {
                                        Text(
                                            text = memory.description,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(
                                        text = stringResource(
                                            R.string.assistant_page_memory_updated_at,
                                            relativeTimeOf(memory.updatedAt),
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.outline,
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
        // 快速滚动条:记忆文件多时拖一下就到底,不用长距离划动(Profile 那组通常最长)
        FastScrollbar(
            scrollState = scrollState,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(vertical = 8.dp),
        )
    }

    pendingMoveMemory?.let { memory ->
        ModalBottomSheet(
            onDismissRequest = { pendingMoveMemory = null },
            sheetState = moveSheetState,
        ) {
            Text(
                text = stringResource(R.string.memory_move_sheet_title, memory.title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            topicFolders.fastForEach { folder ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            pendingMoveMemory = null
                            onMoveMemory(memory, folder)
                        }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(HugeIcons.Folder01, contentDescription = null)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(folder.displayTitle)
                        Text(
                            text = stringResource(
                                R.string.assistant_page_memory_count,
                                memories.count { it.directory == folder.path },
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        pendingMoveMemory = null
                        onNewFolderRequest()
                    }
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(HugeIcons.FolderAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = stringResource(R.string.memory_folder_new),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(modifier = Modifier.size(20.dp))
        }
    }

    RikkaConfirmDialog(
        show = pendingDeleteMemory != null,
        title = stringResource(R.string.confirm_delete),
        confirmText = stringResource(R.string.confirm),
        dismissText = stringResource(R.string.cancel),
        onConfirm = {
            pendingDeleteMemory?.let(onDeleteMemory)
            pendingDeleteMemory = null
        },
        onDismiss = { pendingDeleteMemory = null },
        text = {
            Text(
                text = pendingDeleteMemory?.path.orEmpty(),
                maxLines = 8,
                overflow = TextOverflow.Ellipsis
            )
        }
    )

    pendingDeleteFolder?.let { folder ->
        RikkaConfirmDialog(
            show = true,
            title = stringResource(R.string.memory_folder_delete_confirm, folder.displayTitle),
            confirmText = stringResource(R.string.confirm),
            dismissText = stringResource(R.string.cancel),
            onConfirm = {
                pendingDeleteFolder = null
                onDeleteFolder(folder)
            },
            onDismiss = { pendingDeleteFolder = null },
            text = { Text(folder.path) },
        )
    }
}

// 根目录下是 profile 和 preferences，都是关于用户本人的；记忆格式约定的几个目录有译名，其余的从目录名推
@Composable
private fun memorySectionTitle(directory: String): String = when (directory) {
    "/" -> stringResource(R.string.assistant_page_memory_section_you)
    "/topics" -> stringResource(R.string.assistant_page_memory_section_topics)
    "/areas" -> stringResource(R.string.assistant_page_memory_section_areas)
    "/people" -> stringResource(R.string.assistant_page_memory_section_people)
    else -> memoryTitleOf(directory.removePrefix("/"))
}

// 一周内显示"41 分钟前"这样的相对时间，更早的显示日期
private fun relativeTimeOf(time: Long): String = DateUtils.getRelativeTimeSpanString(
    time,
    System.currentTimeMillis(),
    DateUtils.MINUTE_IN_MILLIS,
    DateUtils.FORMAT_ABBREV_MONTH,
).toString()
