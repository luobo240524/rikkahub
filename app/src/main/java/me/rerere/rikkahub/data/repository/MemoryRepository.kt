package me.rerere.rikkahub.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import me.rerere.rikkahub.data.db.dao.MemoryDAO
import me.rerere.rikkahub.data.db.dao.MemoryFolderDAO
import me.rerere.rikkahub.data.db.entity.MemoryFileEntity
import me.rerere.rikkahub.data.db.entity.MemoryFolderEntity
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.MemoryFile
import me.rerere.rikkahub.data.model.MemoryFolder

sealed interface MemoryWriteResult {
    /** [file] 为 null 表示文件已被删除 */
    data class Success(val file: MemoryFile?) : MemoryWriteResult

    /** 版本对不上；[current] 是最新内容，为 null 表示文件不存在 */
    data class Conflict(val current: MemoryFile?) : MemoryWriteResult

    data class Rejected(val reason: String) : MemoryWriteResult
}

/**
 * 记忆库：每个助手（或全局）一组 Markdown 文件。
 *
 * 写操作都带 ifVersion 做乐观锁：传 [NEW_FILE_VERSION] 表示新建，传版本号表示基于该版本修改，
 * 传 null 则不校验（用户在界面里直接编辑）。
 */
class MemoryRepository(
    private val memoryDAO: MemoryDAO,
    private val memoryFolderDAO: MemoryFolderDAO,
) {
    companion object {
        const val GLOBAL_MEMORY_ID = "__global__"
        const val NEW_FILE_VERSION = "new"
    }

    // 读取、校验版本、写入必须一起完成，否则两个写入方会互相覆盖
    private val writeLock = Mutex()

    fun getFilesFlow(assistantId: String): Flow<List<MemoryFile>> =
        memoryDAO.getFilesOfAssistantFlow(assistantId).map { entities -> entities.map { it.toMemoryFile() } }

    suspend fun getFiles(assistantId: String): List<MemoryFile> =
        memoryDAO.getFilesOfAssistant(assistantId).map { it.toMemoryFile() }

    suspend fun getFile(assistantId: String, path: String): MemoryFile? {
        val normalized = MemoryFile.normalizePath(path) ?: return null
        return memoryDAO.getFile(assistantId, normalized)?.toMemoryFile()
    }

    // ================= 文件夹(只用于「话题」收纳) =================

    fun getFoldersFlow(assistantId: String): Flow<List<MemoryFolder>> =
        memoryFolderDAO.getFoldersFlow(assistantId).map { list -> list.map { it.toMemoryFolder() } }

    suspend fun getFolders(assistantId: String): List<MemoryFolder> =
        memoryFolderDAO.getFolders(assistantId).map { it.toMemoryFolder() }

    /** 新建/更新文件夹(空文件夹也能先建);路径不合法返回 null */
    suspend fun createFolder(assistantId: String, path: String, title: String? = null): MemoryFolder? {
        val normalized = MemoryFolder.normalizePath(path) ?: return null
        val existing = memoryFolderDAO.getFolder(assistantId, normalized)
        val entity = MemoryFolderEntity(
            assistantId = assistantId,
            path = normalized,
            title = title?.trim()?.takeIf { it.isNotEmpty() } ?: existing?.title.orEmpty(),
            sortOrder = existing?.sortOrder ?: 0,
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
        )
        memoryFolderDAO.upsertFolder(entity)
        return entity.toMemoryFolder()
    }

    /** 删除空文件夹;下面还有记忆文件时返回 false,不静默丢文件 */
    suspend fun deleteFolder(assistantId: String, path: String): Boolean {
        val normalized = MemoryFolder.normalizePath(path) ?: return false
        val hasFiles = memoryDAO.getFilesOfAssistant(assistantId)
            .any { it.path.startsWith("$normalized/") }
        if (hasFiles) return false
        memoryFolderDAO.deleteFolder(assistantId, normalized)
        return true
    }

    /** 移动记忆文件到新路径;目标已存在或版本不符返回 Conflict,不覆盖 */
    suspend fun moveFile(
        assistantId: String,
        fromPath: String,
        toPath: String,
        ifVersion: String? = null,
    ): MemoryWriteResult = writeLock.withLock {
        val from = MemoryFile.normalizePath(fromPath) ?: return invalidPath(fromPath)
        val to = MemoryFile.normalizePath(toPath) ?: return invalidPath(toPath)
        if (from == to) {
            return MemoryWriteResult.Success(memoryDAO.getFile(assistantId, from)?.toMemoryFile())
        }
        val currentEntity = memoryDAO.getFile(assistantId, from)
        val current = currentEntity?.toMemoryFile()
        if (current == null || (ifVersion != null && ifVersion != current.version)) {
            return MemoryWriteResult.Conflict(current)
        }
        if (memoryDAO.getFile(assistantId, to) != null) {
            return MemoryWriteResult.Conflict(memoryDAO.getFile(assistantId, to)?.toMemoryFile())
        }
        val moved = currentEntity.copy(path = to, updatedAt = System.currentTimeMillis())
        memoryDAO.upsertFile(moved)
        memoryDAO.deleteFile(assistantId, from)
        MemoryWriteResult.Success(moved.toMemoryFile())
    }

    /** 新建或整体覆盖 */
    suspend fun writeFile(
        assistantId: String,
        path: String,
        content: String,
        ifVersion: String? = null,
    ): MemoryWriteResult = update(assistantId, path, ifVersion, allowCreate = true) { Edit.Content(content) }

    /** 把唯一匹配的 [oldStr] 换成 [newStr]，[newStr] 为空即删除 */
    suspend fun replaceInFile(
        assistantId: String,
        path: String,
        oldStr: String,
        newStr: String,
        ifVersion: String?,
    ): MemoryWriteResult = update(assistantId, path, ifVersion) { current ->
        if (oldStr.isEmpty()) return@update Edit.Reject("old_str must not be empty.")
        val index = current.indexOf(oldStr)
        when {
            index < 0 -> Edit.Reject("old_str was not found in $path.")
            current.indexOf(oldStr, index + 1) >= 0 ->
                Edit.Reject(
                    "old_str matches more than one place in $path; include more surrounding text to make it unique."
                )

            else -> Edit.Content(current.replaceAt(index, oldStr.length, newStr))
        }
    }

    /** 在文件末尾追加一行 */
    suspend fun appendToFile(
        assistantId: String,
        path: String,
        line: String,
        ifVersion: String?,
    ): MemoryWriteResult = update(assistantId, path, ifVersion) { current ->
        val separator = if (current.isEmpty() || current.endsWith("\n")) "" else "\n"
        Edit.Content(current + separator + line.trimEnd('\n', '\r') + "\n")
    }

    suspend fun deleteFile(
        assistantId: String,
        path: String,
        ifVersion: String? = null,
    ): MemoryWriteResult = writeLock.withLock {
        val normalized = MemoryFile.normalizePath(path) ?: return invalidPath(path)
        val current = memoryDAO.getFile(assistantId, normalized)?.toMemoryFile()
        if (current == null || (ifVersion != null && ifVersion != current.version)) {
            return MemoryWriteResult.Conflict(current)
        }
        memoryDAO.deleteFile(assistantId, normalized)
        MemoryWriteResult.Success(null)
    }

    suspend fun deleteFilesOfAssistant(assistantId: String) {
        memoryDAO.deleteFilesOfAssistant(assistantId)
        memoryFolderDAO.deleteFoldersOfAssistant(assistantId)
    }

    suspend fun copyFiles(fromAssistantId: String, toAssistantId: String) {
        val files = memoryDAO.getFilesOfAssistant(fromAssistantId)
        if (files.isNotEmpty()) {
            memoryDAO.upsertFiles(files.map { it.copy(assistantId = toAssistantId) })
        }
        val folders = memoryFolderDAO.getFolders(fromAssistantId)
        if (folders.isNotEmpty()) {
            folders.forEach { memoryFolderDAO.upsertFolder(it.copy(assistantId = toAssistantId)) }
        }
    }

    private sealed interface Edit {
        data class Content(val content: String) : Edit
        data class Reject(val reason: String) : Edit
    }

    private suspend fun update(
        assistantId: String,
        path: String,
        ifVersion: String?,
        allowCreate: Boolean = false,
        edit: (current: String) -> Edit,
    ): MemoryWriteResult = writeLock.withLock {
        val normalized = MemoryFile.normalizePath(path) ?: return invalidPath(path)
        val current = memoryDAO.getFile(assistantId, normalized)?.toMemoryFile()
        val versionMatches = when (ifVersion) {
            null -> current != null || allowCreate
            NEW_FILE_VERSION -> current == null && allowCreate
            else -> current?.version == ifVersion
        }
        if (!versionMatches) return MemoryWriteResult.Conflict(current)

        val content = when (val result = edit(current?.content.orEmpty())) {
            is Edit.Reject -> return MemoryWriteResult.Rejected(result.reason)
            is Edit.Content -> result.content
        }
        val entity = MemoryFileEntity(
            assistantId = assistantId,
            path = normalized,
            content = content,
            updatedAt = System.currentTimeMillis(),
        )
        memoryDAO.upsertFile(entity)
        MemoryWriteResult.Success(entity.toMemoryFile())
    }

    private fun invalidPath(path: String) = MemoryWriteResult.Rejected(
        "Invalid path \"$path\". Use an absolute path ending in .md, e.g. /topics/food.md."
    )
}

/** 助手读写的记忆库：开启全局记忆后所有助手共用一份 */
val Assistant.memoryId: String
    get() = if (useGlobalMemory) MemoryRepository.GLOBAL_MEMORY_ID else id.toString()

private fun MemoryFileEntity.toMemoryFile() = MemoryFile(path = path, content = content, updatedAt = updatedAt)

private fun MemoryFolderEntity.toMemoryFolder() = MemoryFolder(
    path = path,
    title = title,
    sortOrder = sortOrder,
    createdAt = createdAt,
)

// 删掉的是完整一行时连换行一起去掉，不留空行
private fun String.replaceAt(index: Int, length: Int, replacement: String): String {
    var start = index
    var end = index + length
    if (replacement.isEmpty()) {
        val atLineStart = start == 0 || this[start - 1] == '\n'
        val atLineEnd = end == this.length || this[end] == '\n'
        if (atLineStart && atLineEnd) {
            if (end < this.length) {
                end++
            } else if (start > 0) {
                start--
            }
        }
    }
    return substring(0, start) + replacement + substring(end)
}
