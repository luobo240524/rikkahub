package me.rerere.rikkahub.ui.pages.memory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.model.MemoryFile
import me.rerere.rikkahub.data.repository.MemoryRepository
import me.rerere.rikkahub.data.repository.MemoryWriteResult

/**
 * 单个记忆文件的查看与编辑（工具入口直接打开文件时使用）。
 *
 * [memoryId] 是记忆库的 id（助手 id 或全局记忆库），[path] 为 null 表示新建。
 * [files] 给出整个记忆库的文件，供文件页按同目录文件左右翻篇。
 */
class MemoryFileVM(
    private val memoryId: String,
    path: String?,
    private val memoryRepository: MemoryRepository,
    private val settingsStore: SettingsStore,
) : ViewModel() {
    val files: StateFlow<List<MemoryFile>?> = if (path == null) {
        flowOf<List<MemoryFile>?>(null)
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    } else {
        memoryRepository.getFilesFlow(memoryId)
            .map<List<MemoryFile>, List<MemoryFile>?> { files -> files }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    }

    /** 新建文件，路径已被占用时返回 [MemoryWriteResult.Conflict] */
    fun create(path: String, content: String, onResult: (MemoryWriteResult) -> Unit) {
        viewModelScope.launch {
            val result = memoryRepository.writeFile(memoryId, path, content, MemoryRepository.NEW_FILE_VERSION)
            if (result is MemoryWriteResult.Success) {
                // 记忆变更提醒:用户手动新建了记忆文件,下一轮对话告知助手
                runCatching { settingsStore.addMemoryChangeNotice(memoryId, "新增了记忆文件 $path") }
            }
            onResult(result)
        }
    }

    fun save(path: String, content: String, onResult: (MemoryWriteResult) -> Unit) {
        viewModelScope.launch {
            val result = memoryRepository.writeFile(memoryId, path, content)
            if (result is MemoryWriteResult.Success) {
                // 记忆变更提醒:用户手动改了记忆文件,下一轮对话告知助手
                runCatching { settingsStore.addMemoryChangeNotice(memoryId, "更新了记忆文件 $path") }
            }
            onResult(result)
        }
    }

    fun delete(path: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            memoryRepository.deleteFile(memoryId, path)
            // 记忆变更提醒:用户手动删了记忆文件,下一轮对话告知助手
            runCatching { settingsStore.addMemoryChangeNotice(memoryId, "删除了记忆文件 $path") }
            onDeleted()
        }
    }
}
