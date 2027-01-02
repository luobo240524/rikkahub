package me.rerere.rikkahub.data.files

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.db.dao.MessageNodeDAO
import me.rerere.rikkahub.data.model.Avatar

/** 存储管理的文件引用快照，用来区分“锁定头像/背景 / 聊天引用 / 未引用” */
data class FileReferenceSnapshot(
    /** 受保护的头像/背景：upload/xxx -> 标签（头像 / 背景 / 头像/背景） */
    val lockedLabels: Map<String, String>,
    /** 被聊天消息引用的相对路径（upload/xxx），所有分支消息 JSON 中出现的都算 */
    val messageReferences: Set<String>,
)

/**
 * 扫描 upload/ 文件的引用关系：
 * - 助手/用户头像、聊天背景（Settings.assistants + displaySetting.userAvatar）→ 锁定；
 * - message_node.messages JSON 中出现的 upload/ 文件名 → 聊天引用。
 * 消息按主键游标分页扫描，避免大表一次性载入内存。
 */
class FileReferenceScanner(
    private val settingsStore: SettingsStore,
    private val messageNodeDAO: MessageNodeDAO,
) {
    suspend fun scan(folder: String = FileFolders.UPLOAD): FileReferenceSnapshot = withContext(Dispatchers.IO) {
        val lockedLabels = mutableMapOf<String, String>()
        fun lock(url: String?, label: String) {
            val relativePath = uploadRelativePath(url, folder) ?: return
            val existing = lockedLabels[relativePath]
            lockedLabels[relativePath] = when {
                existing == null -> label
                existing == label -> existing
                else -> "头像/背景"
            }
        }
        // 从 DataStore 读当前设置，避免初始化窗口里 settingsFlow 还是 placeholder/dummy
        val settings = runCatching { settingsStore.settingsFlowRaw.first() }.getOrNull()
        if (settings != null) {
            (settings.displaySetting.userAvatar as? Avatar.Image)?.url?.let { lock(it, "头像") }
            settings.assistants.forEach { assistant ->
                (assistant.avatar as? Avatar.Image)?.url?.let { lock(it, "头像") }
                (assistant.userAvatar as? Avatar.Image)?.url?.let { lock(it, "头像") }
                assistant.background?.let { lock(it, "背景") }
            }
        }

        val messageReferences = mutableSetOf<String>()
        val needle = "$folder/"
        val pattern = Regex("""(?:^|[^A-Za-z0-9._-])${Regex.escape(folder)}/([A-Za-z0-9._-]+)""")
        var afterId = ""
        while (true) {
            val rows = messageNodeDAO.getMessageBlobsContainingAfter(
                needle = needle,
                afterId = afterId,
                limit = 100,
            )
            if (rows.isEmpty()) break
            rows.forEach { row ->
                pattern.findAll(row.messages).forEach { match ->
                    val name = match.groupValues[1]
                    if (name.isNotBlank()) messageReferences += "$folder/$name"
                }
                afterId = row.id
            }
        }
        FileReferenceSnapshot(
            lockedLabels = lockedLabels,
            messageReferences = messageReferences,
        )
    }

    private fun uploadRelativePath(url: String?, folder: String): String? {
        if (url.isNullOrBlank()) return null
        val path = when {
            url.startsWith("file:") -> runCatching { Uri.parse(url).path }.getOrNull()
            url.startsWith("/") -> url
            else -> null
        } ?: return null
        val marker = "/$folder/"
        val index = path.indexOf(marker)
        if (index < 0) return null
        val name = path.substring(index + marker.length).substringBefore('/')
        return name.takeIf { it.isNotBlank() && !it.contains("..") }?.let { "$folder/$it" }
    }
}
