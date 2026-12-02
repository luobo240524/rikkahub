package me.rerere.rikkahub.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import me.rerere.rikkahub.data.db.entity.MemoryFolderEntity

@Dao
interface MemoryFolderDAO {
    @Query("SELECT * FROM memory_folder WHERE assistant_id = :assistantId ORDER BY sort_order, path")
    fun getFoldersFlow(assistantId: String): Flow<List<MemoryFolderEntity>>

    @Query("SELECT * FROM memory_folder WHERE assistant_id = :assistantId ORDER BY sort_order, path")
    suspend fun getFolders(assistantId: String): List<MemoryFolderEntity>

    @Query("SELECT * FROM memory_folder WHERE assistant_id = :assistantId AND path = :path")
    suspend fun getFolder(assistantId: String, path: String): MemoryFolderEntity?

    @Upsert
    suspend fun upsertFolder(folder: MemoryFolderEntity)

    @Query("DELETE FROM memory_folder WHERE assistant_id = :assistantId AND path = :path")
    suspend fun deleteFolder(assistantId: String, path: String)

    @Query("DELETE FROM memory_folder WHERE assistant_id = :assistantId")
    suspend fun deleteFoldersOfAssistant(assistantId: String)
}
