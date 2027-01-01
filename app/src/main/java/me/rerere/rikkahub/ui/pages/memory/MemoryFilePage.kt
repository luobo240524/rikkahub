package me.rerere.rikkahub.ui.pages.memory

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dokar.sonner.ToastType
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.model.MemoryFile
import me.rerere.rikkahub.data.repository.MemoryWriteResult
import me.rerere.rikkahub.data.repository.memoryId
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalToaster
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * 记忆文件的独立页面（聊天工具结果点进来时使用）。
 *
 * 列表页里点开文件阅读/编辑在 AssistantMemoryPage 内部完成；这里复用同一套纸页组件，
 * 按文件所在目录左右滑动翻篇。
 *
 * @param memoryId 记忆库的 id（助手 id 或全局记忆库）
 * @param path 文件路径，为 null 时新建
 */
@Composable
fun MemoryFilePage(memoryId: String, path: String?) {
    val vm: MemoryFileVM = koinViewModel(
        parameters = {
            parametersOf(memoryId, path)
        }
    )
    val files by vm.files.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    val toaster = LocalToaster.current
    val conflictMessage = stringResource(R.string.memory_file_page_path_conflict)
    val settings = LocalSettings.current
    val styleKey = settings.assistants.firstOrNull { it.memoryId == memoryId && it.id == settings.assistantId }?.memoryDiaryStyle
        ?: settings.assistants.firstOrNull { it.memoryId == memoryId }?.memoryDiaryStyle
        ?: MEMORY_DIARY_STYLE_WARM

    var mode by rememberSaveable { mutableStateOf(if (path == null) "editor" else "reader") }
    var currentPath by rememberSaveable { mutableStateOf(path?.let(MemoryFile::normalizePath) ?: path) }
    var editingPath by rememberSaveable { mutableStateOf(path?.let(MemoryFile::normalizePath) ?: path) }
    var editingNew by rememberSaveable { mutableStateOf(path == null) }

    fun handleResult(result: MemoryWriteResult, savedPath: String, creating: Boolean) {
        when (result) {
            is MemoryWriteResult.Success -> {
                if (creating) {
                    navController.popBackStack()
                } else {
                    currentPath = savedPath
                    editingPath = savedPath
                    editingNew = false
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

    // 编辑已有文件时，返回是放弃修改回到阅读页
    BackHandler(enabled = mode == "editor" && !editingNew) {
        editingPath?.let { currentPath = it }
        mode = "reader"
    }

    MemoryDiaryFrame(styleKey = styleKey) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
        ) {
            when {
                editingNew -> {
                    MemoryDiaryFileEditor(
                        initialFile = null,
                        isNew = true,
                        onCancel = { navController.popBackStack() },
                        onSave = { savedPath, content, _ ->
                            vm.create(savedPath, content) { result ->
                                handleResult(result, savedPath, creating = true)
                            }
                        },
                    )
                }

                mode == "editor" -> {
                    val targetPath = editingPath
                    val editingFile = files?.find { it.path == targetPath }
                    when {
                        files == null -> MemoryDiaryMessageScreen(
                            message = "正在翻开这一页…",
                            onBack = { navController.popBackStack() },
                        )

                        editingFile == null || targetPath == null -> MemoryDiaryMessageScreen(
                            message = "此记忆已不存在",
                            onBack = { navController.popBackStack() },
                        )

                        else -> key(editingFile.path) {
                            MemoryDiaryFileEditor(
                                initialFile = editingFile,
                                isNew = false,
                                onCancel = {
                                    currentPath = editingFile.path
                                    editingPath = editingFile.path
                                    mode = "reader"
                                },
                                onSave = { savedPath, content, _ ->
                                    vm.save(savedPath, content) { result ->
                                        handleResult(result, savedPath, creating = false)
                                    }
                                },
                            )
                        }
                    }
                }

                else -> {
                    val loadedFiles = files
                    val normalizedPath = path?.let(MemoryFile::normalizePath) ?: currentPath
                    when {
                        loadedFiles == null -> MemoryDiaryMessageScreen(
                            message = "正在翻开这一页…",
                            onBack = { navController.popBackStack() },
                        )

                        normalizedPath == null || loadedFiles.none { it.path == normalizedPath } -> MemoryDiaryMessageScreen(
                            message = "此记忆已不存在",
                            onBack = { navController.popBackStack() },
                        )

                        else -> {
                            val group = remember(loadedFiles, currentPath) {
                                memoryDiaryFileGroup(loadedFiles, currentPath ?: normalizedPath)
                            }
                            if (group.isEmpty()) {
                                MemoryDiaryMessageScreen(
                                    message = "此记忆已不存在",
                                    onBack = { navController.popBackStack() },
                                )
                            } else {
                                MemoryDiaryReaderHost(
                                    files = group,
                                    initialPath = currentPath ?: normalizedPath,
                                    activeTabKey = memorySectionKeyOfDirectory(group.first().directory),
                                    showIndexTabs = false,
                                    onIndexTab = {},
                                    onBack = { navController.popBackStack() },
                                    onEdit = { file ->
                                        editingPath = file.path
                                        editingNew = false
                                        mode = "editor"
                                    },
                                    onDeleteConfirmed = { file ->
                                        vm.delete(file.path) { navController.popBackStack() }
                                    },
                                    onCurrentFileChanged = { file -> currentPath = file.path },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
