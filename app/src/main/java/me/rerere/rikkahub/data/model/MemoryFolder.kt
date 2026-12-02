package me.rerere.rikkahub.data.model

/**
 * 记忆文件夹(展示层模型)。
 *
 * 与 [MemoryFile] 的关系:文件夹是路径前缀,文件仍以完整 `.md` 路径归属;
 * 本模型只补「空文件夹/标题/排序」。任何 `/topics/xxx` 目录即使没有本记录,
 * 只要下面有文件也会被界面当成文件夹展示。
 */
data class MemoryFolder(
    val path: String,
    val title: String = "",
    val sortOrder: Int = 0,
    val createdAt: Long = 0,
) {
    /** 路径最后一段,用作默认标题 */
    val name: String get() = path.substringAfterLast('/')

    val displayTitle: String get() = title.ifBlank { memoryTitleOf(name) }

    companion object {
        const val TOPICS_ROOT = "/topics"
        private const val MAX_PATH_LENGTH = 128

        /** 只允许 /topics 下的一级或多级文件夹;不合法返回 null */
        fun normalizePath(raw: String): String? {
            val path = raw.trim().trimEnd('/').let { if (it.startsWith("/")) it else "/$it" }
            if (path.length > MAX_PATH_LENGTH) return null
            if (!path.startsWith("$TOPICS_ROOT/")) return null
            if (path.endsWith(".md")) return null
            if (path.any { it.isISOControl() || it == '\\' }) return null
            val segments = path.removePrefix("/").split("/")
            if (segments.any { it.isBlank() || it != it.trim() || it.startsWith(".") }) return null
            return path
        }
    }
}
