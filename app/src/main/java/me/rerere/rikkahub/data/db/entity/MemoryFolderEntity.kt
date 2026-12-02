package me.rerere.rikkahub.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity

/**
 * 记忆文件夹(仅用于「话题」等目录的收纳展示)。
 *
 * 文件本身仍以 [MemoryFileEntity.path] 为唯一归属;本表只解决「空文件夹」与
 * 「重命名/排序」这类纯路径无法表达的信息。同一路径也允许只靠文件目录派生,
 * 所以本表可以为空。
 */
@Entity(tableName = "memory_folder", primaryKeys = ["assistant_id", "path"])
data class MemoryFolderEntity(
    @ColumnInfo("assistant_id")
    val assistantId: String,
    @ColumnInfo("path")
    val path: String,
    @ColumnInfo("title")
    val title: String = "",
    @ColumnInfo("sort_order")
    val sortOrder: Int = 0,
    @ColumnInfo("created_at")
    val createdAt: Long = 0,
)
