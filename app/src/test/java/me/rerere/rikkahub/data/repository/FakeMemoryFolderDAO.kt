package me.rerere.rikkahub.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import me.rerere.rikkahub.data.db.dao.MemoryFolderDAO
import me.rerere.rikkahub.data.db.entity.MemoryFolderEntity

internal class FakeMemoryFolderDAO : MemoryFolderDAO {
    private val folders = MutableStateFlow<List<MemoryFolderEntity>>(emptyList())

    override fun getFoldersFlow(assistantId: String): Flow<List<MemoryFolderEntity>> =
        folders.map { all -> all.filter { it.assistantId == assistantId }.sortedWith(compareBy({ it.sortOrder }, { it.path })) }

    override suspend fun getFolders(assistantId: String): List<MemoryFolderEntity> =
        folders.value.filter { it.assistantId == assistantId }.sortedWith(compareBy({ it.sortOrder }, { it.path }))

    override suspend fun getFolder(assistantId: String, path: String): MemoryFolderEntity? =
        folders.value.find { it.assistantId == assistantId && it.path == path }

    override suspend fun upsertFolder(folder: MemoryFolderEntity) {
        folders.value = folders.value.filterNot {
            it.assistantId == folder.assistantId && it.path == folder.path
        } + folder
    }

    override suspend fun deleteFolder(assistantId: String, path: String) {
        folders.value = folders.value.filterNot { it.assistantId == assistantId && it.path == path }
    }

    override suspend fun deleteFoldersOfAssistant(assistantId: String) {
        folders.value = folders.value.filterNot { it.assistantId == assistantId }
    }
}
