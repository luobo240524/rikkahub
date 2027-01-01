package me.rerere.rikkahub.ui.pages.assistant.detail

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dokar.sonner.ToastType
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.Folder01
import me.rerere.hugeicons.stroke.FolderAdd
import me.rerere.hugeicons.stroke.MoreVertical
import me.rerere.hugeicons.stroke.PencilEdit01
import me.rerere.hugeicons.stroke.Settings03
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.model.MemoryFile
import me.rerere.rikkahub.data.model.MemoryFolder
import me.rerere.rikkahub.data.repository.MemoryWriteResult
import me.rerere.rikkahub.ui.components.ui.RikkaConfirmDialog
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.pages.memory.MemoryCircleButton
import me.rerere.rikkahub.ui.pages.memory.MemoryDiaryDayGroup
import me.rerere.rikkahub.ui.pages.memory.MemoryDiaryFileEditor
import me.rerere.rikkahub.ui.pages.memory.MemoryDiaryFrame
import me.rerere.rikkahub.ui.pages.memory.MemoryDiaryMessageScreen
import me.rerere.rikkahub.ui.pages.memory.MemoryDiaryReaderHost
import me.rerere.rikkahub.ui.pages.memory.MemoryDiarySection
import me.rerere.rikkahub.ui.pages.memory.MemoryDiarySettingsPage
import me.rerere.rikkahub.ui.pages.memory.MemoryDiaryTopicFolder
import me.rerere.rikkahub.ui.pages.memory.MemoryDiaryTopBar
import me.rerere.rikkahub.ui.pages.memory.MemoryFangSong
import me.rerere.rikkahub.ui.pages.memory.MemoryIndexTabs
import me.rerere.rikkahub.ui.pages.memory.MemoryLineHeight
import me.rerere.rikkahub.ui.pages.memory.MemoryOrnamentLine
import me.rerere.rikkahub.ui.pages.memory.MemoryScript
import me.rerere.rikkahub.ui.pages.memory.MemoryWenKai
import me.rerere.rikkahub.ui.pages.memory.LocalMemoryDiaryPalette
import me.rerere.rikkahub.ui.pages.memory.memoryPalette
import me.rerere.rikkahub.ui.pages.memory.buildMemoryDiarySections
import me.rerere.rikkahub.ui.pages.memory.buildMemoryDiaryTimeline
import me.rerere.rikkahub.ui.pages.memory.drawMemoryRuleLines
import me.rerere.rikkahub.ui.pages.memory.memoryDashedBorder
import me.rerere.rikkahub.ui.pages.memory.memoryDottedLine
import me.rerere.rikkahub.ui.pages.memory.memoryEntriesForSection
import me.rerere.rikkahub.ui.pages.memory.memorySectionKeyOfDirectory
import me.rerere.rikkahub.ui.pages.memory.memoryShortScriptDate
import me.rerere.rikkahub.ui.pages.memory.memoryTimeLabel
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantMemoryPage(id: String) {
    val vm: AssistantDetailVM = koinViewModel(
        parameters = { parametersOf(id) }
    )
    val assistant by vm.assistant.collectAsStateWithLifecycle()
    val memories by vm.memories.collectAsStateWithLifecycle()
    val folders by vm.memoryFolders.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    val context = LocalContext.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    val conflictMessage = stringResource(R.string.memory_file_page_path_conflict)

    val titleYou = stringResource(R.string.assistant_page_memory_section_you)
    val titleTopics = stringResource(R.string.assistant_page_memory_section_topics)
    val titleAreas = stringResource(R.string.assistant_page_memory_section_areas)
    val titlePeople = stringResource(R.string.assistant_page_memory_section_people)
    val sections = remember(memories, folders, titleYou, titleTopics, titleAreas, titlePeople) {
        buildMemoryDiarySections(memories, folders, titleYou, titleTopics, titleAreas, titlePeople)
    }
    val topicsSection = sections.firstOrNull { it.isTopics }
    val topicFolders = topicsSection?.folders.orEmpty()
    val hasUnfiledTopics = memories.any { it.directory == MemoryFolder.TOPICS_ROOT }
    val topicsPageIndex = 1 + sections.indexOfFirst { it.isTopics }.coerceAtLeast(0)
    val sectionIndexByKey = remember(sections) {
        sections.mapIndexed { index, section -> section.key to index + 1 }.toMap()
    }
    val pageCount = 1 + sections.size
    val pagerState = rememberPagerState { pageCount }

    var mode by rememberSaveable { mutableStateOf("pages") }
    var selectedTopicFolder by rememberSaveable { mutableStateOf("all") }
    var readerSectionKey by rememberSaveable { mutableStateOf("topics") }
    var readerFolder by rememberSaveable { mutableStateOf("all") }
    var readerPath by rememberSaveable { mutableStateOf<String?>(null) }
    var editorPath by rememberSaveable { mutableStateOf<String?>(null) }
    var editorIsNew by rememberSaveable { mutableStateOf(false) }
    var pendingPage by rememberSaveable { mutableStateOf<Int?>(null) }

    var pendingDeleteMemory by remember { mutableStateOf<MemoryFile?>(null) }
    var pendingMoveMemory by remember { mutableStateOf<MemoryFile?>(null) }
    var pendingDeleteFolder by remember { mutableStateOf<MemoryFolder?>(null) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var newFolderForMove by remember { mutableStateOf(false) }
    val moveSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // 话题分册已收进文件夹：不再提供「全部」，默认落在第一个分册（或上次浏览分册）；
    // 若仍有没分册的根目录话题文件，则提供「未分册」兜底，避免文件隐身。
    val effectiveTopicFolder = when {
        topicFolders.isNotEmpty() && selectedTopicFolder != "all" &&
            (topicFolders.any { it.path == selectedTopicFolder } ||
                (selectedTopicFolder == MemoryFolder.TOPICS_ROOT && hasUnfiledTopics)) -> selectedTopicFolder
        topicFolders.isNotEmpty() -> topicFolders.first().path
        selectedTopicFolder == MemoryFolder.TOPICS_ROOT && hasUnfiledTopics -> MemoryFolder.TOPICS_ROOT
        else -> "all"
    }
    LaunchedEffect(topicFolders, hasUnfiledTopics, selectedTopicFolder) {
        if (selectedTopicFolder != effectiveTopicFolder) {
            selectedTopicFolder = effectiveTopicFolder
        }
    }
    LaunchedEffect(pageCount) {
        if (pagerState.currentPage > pageCount - 1) {
            pagerState.scrollToPage(pageCount - 1)
        }
    }
    LaunchedEffect(mode, pendingPage, pageCount) {
        if (mode == "pages") {
            val target = pendingPage
            if (target != null) {
                if (target in 0 until pageCount && pagerState.currentPage != target) {
                    pagerState.animateScrollToPage(target)
                }
                pendingPage = null
            }
        }
    }

    fun handleSaveResult(result: MemoryWriteResult, creating: Boolean, savedPath: String) {
        when (result) {
            is MemoryWriteResult.Success -> {
                if (creating) {
                    val normalized = MemoryFile.normalizePath(savedPath) ?: savedPath
                    val directory = normalized.substringBeforeLast('/').ifEmpty { "/" }
                    val target = sections.firstOrNull { section ->
                        section.directory == directory ||
                            (section.isTopics && (directory == "/topics" || directory.startsWith("/topics/")))
                    }
                    if (target != null) {
                        if (target.isTopics) {
                            selectedTopicFolder = if (directory == MemoryFolder.TOPICS_ROOT || directory.startsWith("/topics/")) directory else "all"
                        }
                        val index = 1 + sections.indexOf(target)
                        if (index in 0 until pageCount) pendingPage = index
                    }
                    mode = "pages"
                } else {
                    editorPath = savedPath
                    readerPath = savedPath
                    mode = "reader"
                }
            }

            is MemoryWriteResult.Conflict -> toaster.show(
                message = conflictMessage,
                type = ToastType.Error,
            )

            is MemoryWriteResult.Rejected -> toaster.show(
                message = result.reason,
                type = ToastType.Error,
            )
        }
    }

    BackHandler(enabled = mode != "pages" || pagerState.currentPage > 0) {
        when (mode) {
            "reader" -> mode = "pages"
            "editor" -> {
                if (editorIsNew) {
                    mode = "pages"
                } else {
                    readerPath = editorPath
                    mode = "reader"
                }
            }
            "settings" -> mode = "pages"
            else -> {
                if (pagerState.currentPage > 0) {
                    scope.launch { pagerState.animateScrollToPage(0) }
                }
            }
        }
    }

    val currentSectionKey = if (pagerState.currentPage in 1 until pageCount) {
        sections.getOrNull(pagerState.currentPage - 1)?.key
    } else null

    MemoryDiaryFrame(styleKey = assistant.memoryDiaryStyle) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
        ) {
            when (mode) {
                "reader" -> {
                    val section = sections.find { it.key == readerSectionKey }
                    val path = readerPath
                    val readerFiles = remember(section, readerFolder, memories) {
                        section?.let { memoryEntriesForSection(it, readerFolder) }
                            ?.sortedByDescending { it.updatedAt }
                            .orEmpty()
                    }
                    if (section != null && path != null && readerFiles.any { it.path == path }) {
                        MemoryDiaryReaderHost(
                            files = readerFiles,
                            initialPath = path,
                            activeTabKey = memorySectionKeyOfDirectory(section.directory),
                            showIndexTabs = true,
                            onIndexTab = { key ->
                                val index = sectionIndexByKey[key]
                                if (index != null) pendingPage = index
                                mode = "pages"
                            },
                            onBack = { mode = "pages" },
                            onEdit = { file ->
                                editorPath = file.path
                                editorIsNew = false
                                mode = "editor"
                            },
                            onDeleteConfirmed = { file ->
                                vm.deleteMemory(file) {
                                    if (readerPath == file.path) mode = "pages"
                                }
                            },
                            onCurrentFileChanged = { file -> readerPath = file.path },
                        )
                    } else {
                        MemoryDiaryMessageScreen(
                            message = "此记忆已不存在",
                            onBack = { mode = "pages" },
                        )
                    }
                }

                "editor" -> {
                    val editingFile = if (editorIsNew) null else memories.find { it.path == editorPath }
                    if (!editorIsNew && editingFile == null) {
                        MemoryDiaryMessageScreen(
                            message = "此记忆已不存在",
                            onBack = { mode = "pages" },
                        )
                    } else {
                        key(editorIsNew, editingFile?.path) {
                            MemoryDiaryFileEditor(
                                initialFile = editingFile,
                                isNew = editorIsNew,
                                onCancel = {
                                    if (editorIsNew) {
                                        mode = "pages"
                                    } else {
                                        readerPath = editingFile?.path
                                        mode = "reader"
                                    }
                                },
                                onSave = { path, content, creating ->
                                    if (creating) {
                                        vm.createMemory(path, content) { result ->
                                            handleSaveResult(result, true, path)
                                        }
                                    } else {
                                        vm.saveMemory(path, content) { result ->
                                            handleSaveResult(result, false, path)
                                        }
                                    }
                                },
                            )
                        }
                    }
                }

                "settings" -> MemoryDiarySettingsPage(
                    assistant = assistant,
                    onUpdateAssistant = { vm.update(it) },
                    onBack = { mode = "pages" },
                )

                else -> {
                    MemoryDiaryTopBar(
                        onBack = {
                            if (pagerState.currentPage > 0) {
                                scope.launch { pagerState.animateScrollToPage(0) }
                            } else {
                                navController.popBackStack()
                            }
                        },
                        backDescription = stringResource(R.string.back),
                        rightActions = {
                            MemoryCircleButton(
                                icon = HugeIcons.Settings03,
                                contentDescription = "本子设置",
                                onClick = { mode = "settings" },
                            )
                        },
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                        ) { page ->
                            if (page == 0) {
                                MemoryDiaryTocPage(
                                    sections = sections,
                                    assistantName = assistant.name,
                                    memoryEnabled = assistant.enableMemory,
                                    totalCount = memories.size,
                                    latestUpdatedAt = memories.maxOfOrNull { it.updatedAt },
                                    onOpenSection = { key ->
                                        val index = sectionIndexByKey[key]
                                        if (index != null) {
                                            scope.launch { pagerState.animateScrollToPage(index) }
                                        }
                                    },
                                    onOpenFolder = { folder ->
                                        selectedTopicFolder = folder
                                        scope.launch { pagerState.animateScrollToPage(topicsPageIndex) }
                                    },
                                    onNewFile = {
                                        editorIsNew = true
                                        editorPath = null
                                        mode = "editor"
                                    },
                                    onOpenSettings = { mode = "settings" },
                                )
                            } else {
                                val section = sections.getOrNull(page - 1)
                                if (section != null) {
                                    MemoryDiarySectionPage(
                                        section = section,
                                        selectedFolder = if (section.isTopics) effectiveTopicFolder else "all",
                                        pageNumber = page + 1,
                                        onSelectFolder = { selectedTopicFolder = it },
                                        onCreateFolder = {
                                            newFolderForMove = false
                                            newFolderName = ""
                                            showNewFolderDialog = true
                                        },
                                        onDeleteFolder = { folder ->
                                            pendingDeleteFolder = MemoryFolder(
                                                path = folder.path,
                                                title = folder.title,
                                            )
                                        },
                                        onOpenFile = { file ->
                                            readerSectionKey = section.key
                                            readerFolder = if (section.isTopics) effectiveTopicFolder else "all"
                                            readerPath = file.path
                                            mode = "reader"
                                        },
                                        onNewFile = {
                                            editorIsNew = true
                                            editorPath = null
                                            mode = "editor"
                                        },
                                        onMoveRequest = { pendingMoveMemory = it },
                                        onDeleteRequest = { pendingDeleteMemory = it },
                                    )
                                }
                            }
                        }
                        MemoryIndexTabs(
                            activeKey = currentSectionKey,
                            onSelect = { key ->
                                val index = sectionIndexByKey[key]
                                if (index != null) {
                                    scope.launch { pagerState.animateScrollToPage(index) }
                                }
                            },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 110.dp),
                        )
                    }
                }
            }
        }

        // ================= 确认删除记忆 =================
        RikkaConfirmDialog(
            show = pendingDeleteMemory != null,
            title = stringResource(R.string.confirm_delete),
            confirmText = stringResource(R.string.confirm),
            dismissText = stringResource(R.string.cancel),
            onConfirm = {
                val memory = pendingDeleteMemory
                pendingDeleteMemory = null
                memory?.let { vm.deleteMemory(it) }
            },
            onDismiss = { pendingDeleteMemory = null },
            text = {
                Text(
                    text = pendingDeleteMemory?.path.orEmpty(),
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis,
                )
            },
        )

        // ================= 确认删除分册文件夹 =================
        pendingDeleteFolder?.let { folder ->
            RikkaConfirmDialog(
                show = true,
                title = stringResource(R.string.memory_folder_delete_confirm, folder.displayTitle),
                confirmText = stringResource(R.string.confirm),
                dismissText = stringResource(R.string.cancel),
                onConfirm = {
                    pendingDeleteFolder = null
                    vm.deleteMemoryFolder(folder) { ok ->
                        Toast.makeText(
                            context,
                            if (ok) R.string.memory_folder_deleted else R.string.memory_folder_not_empty,
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
                onDismiss = { pendingDeleteFolder = null },
                text = { Text(folder.path) },
            )
        }

        // ================= 移动到话题分册 =================
        pendingMoveMemory?.let { memory ->
            ModalBottomSheet(
                onDismissRequest = { pendingMoveMemory = null },
                sheetState = moveSheetState,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.memory_move_sheet_title, memory.title),
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
                        fontFamily = MemoryWenKai,
                        fontSize = 19.sp,
                        color = memoryPalette.ink,
                    )
                    Text(
                        text = "选择要放进的话题分册",
                        modifier = Modifier.padding(horizontal = 22.dp).padding(bottom = 8.dp),
                        fontFamily = MemoryFangSong,
                        fontSize = 11.sp,
                        color = memoryPalette.ink3,
                    )
                    topicFolders.forEach { folder ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    pendingMoveMemory = null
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
                                }
                                .padding(horizontal = 22.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = HugeIcons.Folder01,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = memoryPalette.ink2,
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = folder.title,
                                modifier = Modifier.weight(1f),
                                fontFamily = MemoryWenKai,
                                fontSize = 16.sp,
                                color = memoryPalette.ink,
                            )
                            Text(
                                text = "${folder.count} 篇",
                                fontFamily = MemoryFangSong,
                                fontSize = 11.sp,
                                color = memoryPalette.ink3,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                pendingMoveMemory = null
                                newFolderForMove = true
                                newFolderName = ""
                                showNewFolderDialog = true
                            }
                            .padding(horizontal = 22.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = HugeIcons.FolderAdd,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = memoryPalette.accent,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.memory_folder_new),
                            fontFamily = MemoryWenKai,
                            fontSize = 16.sp,
                            color = memoryPalette.accent,
                        )
                    }
                }
            }
        }

        // ================= 新建文件夹 =================
        if (showNewFolderDialog) {
            val slug = memoryFolderSlug(newFolderName)
            AlertDialog(
                onDismissRequest = { showNewFolderDialog = false },
                title = {
                    Text(
                        text = stringResource(R.string.memory_folder_new),
                        fontFamily = MemoryWenKai,
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = newFolderName,
                            onValueChange = { newFolderName = it },
                            label = { Text(stringResource(R.string.memory_folder_name)) },
                            placeholder = { Text(stringResource(R.string.memory_folder_name_hint)) },
                            singleLine = true,
                        )
                        if (slug.isNotBlank()) {
                            Text(
                                text = stringResource(R.string.memory_folder_path_hint, slug),
                                fontSize = 11.sp,
                                color = memoryPalette.ink3,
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
                                } else if (!newFolderForMove) {
                                    selectedTopicFolder = "/topics/$slug"
                                    scope.launch { pagerState.scrollToPage(topicsPageIndex) }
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
}

/** 文件夹名 → 路径 slug:中文原样保留,空白/路径分隔符换连字符 */
private fun memoryFolderSlug(raw: String): String =
    raw.trim()
        .replace(Regex("[/\\\\:*?\"<>|\\s]+"), "-")
        .trim('-')

// ================= 目录页 =================

@Composable
private fun MemoryDiaryTocPage(
    sections: List<MemoryDiarySection>,
    assistantName: String,
    memoryEnabled: Boolean,
    totalCount: Int,
    latestUpdatedAt: Long?,
    onOpenSection: (String) -> Unit,
    onOpenFolder: (String) -> Unit,
    onNewFile: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val hasAnything = totalCount > 0 || sections.any { it.folders.isNotEmpty() }
    val palette = LocalMemoryDiaryPalette.current
    val metaText = buildAnnotatedString {
        append("${assistantName.ifBlank { "记忆" }}的记忆 · 共 $totalCount 篇")
        if (latestUpdatedAt != null) {
            append(" · Updated ")
            withStyle(SpanStyle(fontFamily = MemoryScript, fontSize = 15.sp, color = palette.scriptColor)) {
                append(memoryShortScriptDate(latestUpdatedAt))
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 38.dp, top = 10.dp, bottom = 54.dp)
        ) {
            Text(
                text = "CONTENTS",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.8.sp,
                color = memoryPalette.gold,
            )
            Text(
                text = "目 录",
                modifier = Modifier.padding(top = 5.dp),
                fontFamily = MemoryWenKai,
                fontSize = 35.sp,
                lineHeight = 44.sp,
                letterSpacing = 9.sp,
                color = memoryPalette.ink,
            )
            Text(
                text = metaText,
                modifier = Modifier.padding(top = 5.dp),
                fontFamily = MemoryFangSong,
                fontSize = 12.sp,
                lineHeight = 24.sp,
                letterSpacing = 0.6.sp,
                color = memoryPalette.ink3,
            )
            MemoryOrnamentLine(Modifier.padding(top = 12.dp))
            if (hasAnything) {
                Spacer(Modifier.height(12.dp))
                sections.forEach { section ->
                    MemoryTocChapterRow(
                        section = section,
                        onClick = { onOpenSection(section.key) },
                    )
                    if (section.isTopics && section.folders.isNotEmpty()) {
                        MemoryTocTopicFolders(
                            folders = section.folders,
                            onOpenFolder = onOpenFolder,
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(56.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "这一本还没写下什么",
                        fontFamily = MemoryWenKai,
                        fontSize = 21.sp,
                        letterSpacing = 2.sp,
                        color = memoryPalette.ink2,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = if (memoryEnabled) {
                            "聊天时，助手会慢慢记下关于你的事。\n也可以先写下第一页。"
                        } else {
                            "此助手的记忆功能已关闭。\n打开后，它就能记住你告诉它的内容。"
                        },
                        fontFamily = MemoryFangSong,
                        fontSize = 12.5.sp,
                        lineHeight = 22.sp,
                        color = memoryPalette.ink3,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(16.dp))
                    val shape = RoundedCornerShape(50)
                    Box(
                        modifier = Modifier
                            .clip(shape)
                            .background(Brush.verticalGradient(listOf(memoryPalette.fabStart, memoryPalette.fabEnd)))
                            .clickable {
                                if (memoryEnabled) onNewFile() else onOpenSettings()
                            }
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = if (memoryEnabled) "写一页" else "本子设置",
                            fontFamily = MemoryWenKai,
                            fontSize = 13.5.sp,
                            letterSpacing = 2.sp,
                            color = memoryPalette.fabFg,
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 22.dp, end = 22.dp, bottom = 16.dp)
                .height(18.dp)
        ) {
            Text(
                text = "轻点章节翻开 · 左右滑动翻页",
                modifier = Modifier.align(Alignment.CenterStart),
                fontFamily = MemoryFangSong,
                fontSize = 10.5.sp,
                color = memoryPalette.ink3,
                letterSpacing = 0.8.sp,
            )
            Text(
                text = "— 1 —",
                modifier = Modifier.align(Alignment.Center),
                fontFamily = MemoryFangSong,
                fontSize = 10.5.sp,
                color = memoryPalette.ink3,
                letterSpacing = 1.5.sp,
            )
        }
    }
}

@Composable
private fun MemoryTocChapterRow(
    section: MemoryDiarySection,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = section.number,
            modifier = Modifier
                .width(32.dp)
                .padding(top = 9.dp),
            fontFamily = MemoryFangSong,
            fontSize = 11.sp,
            letterSpacing = 1.sp,
            color = memoryPalette.ink3,
        )
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = section.title,
                    fontFamily = MemoryWenKai,
                    fontSize = 27.sp,
                    lineHeight = 32.sp,
                    letterSpacing = 3.sp,
                    color = memoryPalette.ink,
                )
                if (section.english.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = section.english,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.7.sp,
                        color = memoryPalette.ink4,
                    )
                }
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(bottom = 2.dp)
                        .height(1.dp)
                        .memoryDottedLine(memoryPalette.dottedLine)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "${section.files.size} 篇",
                    fontFamily = MemoryFangSong,
                    fontSize = 12.sp,
                    letterSpacing = 0.5.sp,
                    color = memoryPalette.ink2,
                )
            }
            Text(
                text = section.description,
                fontFamily = MemoryFangSong,
                fontSize = 11.5.sp,
                letterSpacing = 0.3.sp,
                color = memoryPalette.ink3,
            )
        }
    }
}

@Composable
private fun MemoryTocTopicFolders(
    folders: List<MemoryDiaryTopicFolder>,
    onOpenFolder: (String) -> Unit,
) {
    val palette = LocalMemoryDiaryPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 32.dp)
            .drawBehind {
                val x = 0.5.dp.toPx()
                drawLine(
                    color = palette.dashedLine,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(
                        floatArrayOf(3.dp.toPx(), 4.dp.toPx()),
                        0f,
                    ),
                )
            }
            .padding(start = 14.dp, bottom = 4.dp)
    ) {
        Text(
            text = "话题分册",
            modifier = Modifier.padding(vertical = 4.dp),
            fontSize = 8.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.8.sp,
            color = memoryPalette.ink4,
        )
        folders.forEach { folder ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(3.dp))
                    .clickable { onOpenFolder(folder.path) }
                    .padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = folder.title,
                    fontFamily = MemoryWenKai,
                    fontSize = 16.5.sp,
                    letterSpacing = 1.sp,
                    color = memoryPalette.ink2,
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(bottom = 2.dp)
                        .height(1.dp)
                        .memoryDottedLine(memoryPalette.dottedLine)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "${folder.count} 篇",
                    fontFamily = MemoryFangSong,
                    fontSize = 11.sp,
                    color = memoryPalette.ink3,
                )
            }
        }
    }
}

// ================= 分册内页 =================

@Composable
private fun MemoryDiarySectionPage(
    section: MemoryDiarySection,
    selectedFolder: String,
    pageNumber: Int,
    onSelectFolder: (String) -> Unit,
    onCreateFolder: () -> Unit,
    onDeleteFolder: (MemoryDiaryTopicFolder) -> Unit,
    onOpenFile: (MemoryFile) -> Unit,
    onNewFile: () -> Unit,
    onMoveRequest: (MemoryFile) -> Unit,
    onDeleteRequest: (MemoryFile) -> Unit,
) {
    val palette = LocalMemoryDiaryPalette.current
    val entries = remember(section, selectedFolder) {
        memoryEntriesForSection(section, selectedFolder)
    }
    val timeline = remember(entries) { buildMemoryDiaryTimeline(entries) }
    val activeFolder = if (section.isTopics) section.folders.find { it.path == selectedFolder } else null
    val latestUpdatedAt = entries.maxOfOrNull { it.updatedAt }
    val metaText = buildAnnotatedString {
        if (activeFolder != null && selectedFolder != "all") {
            append("${activeFolder.title}分册 · 共 ${entries.size} 篇")
        } else {
            append("共 ${entries.size} 篇")
            if (latestUpdatedAt != null) {
                append(" · Updated ")
                withStyle(SpanStyle(fontFamily = MemoryScript, fontSize = 15.sp, color = palette.scriptColor)) {
                    append(memoryShortScriptDate(latestUpdatedAt))
                }
            }
        }
    }
    val scrollState = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 38.dp, top = 6.dp)
            ) {
                Text(
                    text = "${section.number} · ${section.english.ifBlank { "MEMORY" }}",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.8.sp,
                    color = memoryPalette.gold,
                )
                Row(
                    modifier = Modifier.padding(top = 3.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = section.title,
                        fontFamily = MemoryWenKai,
                        fontSize = 33.sp,
                        lineHeight = 40.sp,
                        letterSpacing = 5.sp,
                        color = memoryPalette.ink,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = metaText,
                        modifier = Modifier.padding(bottom = 5.dp),
                        fontFamily = MemoryFangSong,
                        fontSize = 11.5.sp,
                        letterSpacing = 0.4.sp,
                        color = memoryPalette.ink3,
                    )
                }
                if (section.isTopics) {
                    MemoryTopicFolderChips(
                        folders = section.folders,
                        unfiledCount = section.files.count { it.directory == MemoryFolder.TOPICS_ROOT },
                        selectedFolder = selectedFolder,
                        onSelectFolder = onSelectFolder,
                        onCreateFolder = onCreateFolder,
                        onDeleteFolder = onDeleteFolder,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val x = 70.dp.toPx()
                    drawLine(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                palette.marginLine,
                                palette.marginLine.copy(alpha = 0.63f),
                                Color.Transparent,
                            ),
                        ),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(start = 18.dp, end = 44.dp, bottom = 84.dp)
                ) {
                    if (timeline.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 70.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = if (section.isTopics && selectedFolder != "all") {
                                    "这个分册还是空白的……"
                                } else {
                                    "这一册还是空白的……"
                                },
                                fontFamily = MemoryWenKai,
                                fontSize = 20.sp,
                                letterSpacing = 1.5.sp,
                                color = memoryPalette.ink2,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "还没有记忆，点右下角「写一页」写下第一篇",
                                fontFamily = MemoryFangSong,
                                fontSize = 12.5.sp,
                                color = memoryPalette.ink3,
                            )
                        }
                    } else {
                        timeline.forEach { group ->
                            MemoryTimelineDayHeader(group)
                            group.entries.forEach { file ->
                                MemoryTimelineEntryRow(
                                    file = file,
                                    canMove = section.isTopics && section.folders.isNotEmpty(),
                                    onOpen = { onOpenFile(file) },
                                    onMove = { onMoveRequest(file) },
                                    onDelete = { onDeleteRequest(file) },
                                )
                            }
                        }
                    }
                }
                MemoryWriteFab(
                    onClick = onNewFile,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 37.dp, bottom = 24.dp),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(start = 22.dp, end = 22.dp, bottom = 16.dp)
                        .height(18.dp)
                ) {
                    Text(
                        text = "左右滑动翻页",
                        modifier = Modifier.align(Alignment.CenterStart),
                        fontFamily = MemoryFangSong,
                        fontSize = 10.5.sp,
                        color = memoryPalette.ink3,
                        letterSpacing = 0.8.sp,
                    )
                    Text(
                        text = "— $pageNumber —",
                        modifier = Modifier.align(Alignment.Center),
                        fontFamily = MemoryFangSong,
                        fontSize = 10.5.sp,
                        color = memoryPalette.ink3,
                        letterSpacing = 1.5.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun MemoryTopicFolderChips(
    folders: List<MemoryDiaryTopicFolder>,
    unfiledCount: Int,
    selectedFolder: String,
    onSelectFolder: (String) -> Unit,
    onCreateFolder: () -> Unit,
    onDeleteFolder: (MemoryDiaryTopicFolder) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(top = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        folders.forEach { folder ->
            MemoryFolderChip(
                label = folder.title,
                count = folder.count,
                active = selectedFolder == folder.path,
                onClick = { onSelectFolder(folder.path) },
            )
        }
        if (unfiledCount > 0) {
            MemoryFolderChip(
                label = "未分册",
                count = unfiledCount,
                active = selectedFolder == MemoryFolder.TOPICS_ROOT,
                onClick = { onSelectFolder(MemoryFolder.TOPICS_ROOT) },
            )
        }
        if (selectedFolder != "all") {
            folders.find { it.path == selectedFolder }?.let { active ->
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable { onDeleteFolder(active) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = HugeIcons.Delete01,
                        contentDescription = "删除文件夹",
                        modifier = Modifier.size(15.dp),
                        tint = memoryPalette.ink3,
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(3.dp))
                .memoryDashedBorder(color = memoryPalette.chipBorder, radius = 3.dp)
                .clickable(onClick = onCreateFolder)
                .padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Text(
                text = "＋ 分册",
                fontFamily = MemoryWenKai,
                fontSize = 12.sp,
                color = memoryPalette.ink3,
            )
        }
    }
}

@Composable
private fun MemoryFolderChip(
    label: String,
    count: Int,
    active: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(3.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(
                color = if (active) memoryPalette.activeChip else memoryPalette.paperHi.copy(alpha = 0.42f),
                shape = shape,
            )
            .then(if (active) Modifier else Modifier.border(1.dp, memoryPalette.chipBorder, shape))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontFamily = MemoryWenKai,
            fontSize = 12.5.sp,
            letterSpacing = 0.5.sp,
            color = if (active) memoryPalette.fabFg else memoryPalette.ink2,
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = count.toString(),
            fontFamily = MemoryFangSong,
            fontSize = 10.sp,
            color = if (active) memoryPalette.fabFg.copy(alpha = 0.7f) else memoryPalette.ink3,
        )
    }
}

@Composable
private fun MemoryTimelineDayHeader(group: MemoryDiaryDayGroup) {
    val palette = LocalMemoryDiaryPalette.current
    val density = LocalDensity.current
    val linePx = with(density) { MemoryLineHeight.toPx() }
    val lineDp = with(density) { MemoryLineHeight.toDp() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(lineDp)
            .drawBehind { drawMemoryRuleLines(linePx, palette.rule) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 62.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = group.scriptDate,
                fontFamily = MemoryScript,
                fontSize = 20.sp,
                lineHeight = MemoryLineHeight,
                color = palette.scriptColor,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = group.tag,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp,
                color = memoryPalette.ink3,
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(1.dp)
                    .memoryDottedLine(color = palette.dayRule)
            )
        }
    }
}

@Composable
private fun MemoryTimelineEntryRow(
    file: MemoryFile,
    canMove: Boolean,
    onOpen: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    val density = LocalDensity.current
    val lineDp = with(density) { MemoryLineHeight.toDp() }
    val linePx = with(density) { MemoryLineHeight.toPx() }
    val palette = LocalMemoryDiaryPalette.current
    var menuExpanded by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(lineDp)
                .drawBehind {
                    drawLine(
                        color = palette.rule,
                        start = Offset(0f, size.height - 0.5f),
                        end = Offset(size.width, size.height - 0.5f),
                        strokeWidth = 1.dp.toPx(),
                    )
                    val cx = 52.dp.toPx()
                    val cy = size.height / 2f
                    drawCircle(
                        color = palette.paper.copy(alpha = 0.95f),
                        radius = 5.5.dp.toPx(),
                        center = Offset(cx, cy),
                    )
                    drawCircle(
                        color = palette.dot,
                        radius = 3.5.dp.toPx(),
                        center = Offset(cx, cy),
                    )
                }
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = memoryTimeLabel(file.updatedAt),
                    modifier = Modifier.width(40.dp),
                    fontFamily = MemoryFangSong,
                    fontSize = 10.5.sp,
                    lineHeight = MemoryLineHeight,
                    letterSpacing = 0.4.sp,
                    color = memoryPalette.ink3,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
                Spacer(Modifier.width(22.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                ) {
                    Text(
                        text = file.title,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .fillMaxWidth()
                            .padding(end = 30.dp),
                        fontFamily = MemoryWenKai,
                        fontSize = 19.5.sp,
                        lineHeight = MemoryLineHeight,
                        letterSpacing = 0.6.sp,
                        color = memoryPalette.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(26.dp)
                            .clip(CircleShape)
                            .clickable { menuExpanded = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = HugeIcons.MoreVertical,
                            contentDescription = stringResource(R.string.more_options),
                            modifier = Modifier
                                .size(16.dp)
                                .graphicsLayer { rotationZ = 90f },
                            tint = memoryPalette.ink3.copy(alpha = 0.65f),
                        )
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            if (canMove) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.memory_move_to_folder),
                                            fontFamily = MemoryWenKai,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = HugeIcons.Folder01,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = memoryPalette.ink2,
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onMove()
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.delete),
                                        fontFamily = MemoryWenKai,
                                        color = memoryPalette.error,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = HugeIcons.Delete01,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = memoryPalette.error,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                },
                            )
                        }
                    }
                }
            }
        }
        if (file.description.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind { drawMemoryRuleLines(linePx, palette.rule) }
            ) {
                Text(
                    text = file.description,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 62.dp, end = 4.dp),
                    fontFamily = MemoryFangSong,
                    fontSize = 12.5.sp,
                    lineHeight = MemoryLineHeight,
                    color = memoryPalette.ink2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun MemoryWriteFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .shadow(3.dp, shape, clip = false)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(memoryPalette.fabStart, memoryPalette.fabEnd)))
            .border(1.dp, memoryPalette.fabBorder, shape)
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 15.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = HugeIcons.PencilEdit01,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = memoryPalette.fabFg,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "写一页",
            fontFamily = MemoryWenKai,
            fontSize = 14.sp,
            letterSpacing = 1.5.sp,
            color = memoryPalette.fabFg,
        )
    }
}
